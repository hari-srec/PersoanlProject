package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;

/**
 * Owner design change 3 / ADR-047 rule 6: two simultaneous removals of the last two active ORG_ADMINs are serialised on
 * the organization row lock, so exactly one succeeds and the other gets {@code 422 ORGANIZATION_LAST_ORG_ADMIN}.
 * Repeated over several organizations to give the race many chances.
 */
@IntegrationTest
class LastOrgAdminConcurrencyIT extends StaffItSupport {

    private static final int ROUNDS = 5;

    @Test
    void simultaneousDeactivationsOfTheLastTwoAdmins() throws Exception {
        OrganizationApi api = newApi();
        String superToken = api.accessTokenOf(api.staff("SUPER_ADMIN", null));
        for (int round = 0; round < ROUNDS; round++) {
            BranchWorld world = newWorld(api, "Race Bakery " + round);
            StaffUser second = api.staff("ORG_ADMIN", world.organizationId);

            List<MvcResult> results = race(
                    () -> api.call(
                            HttpMethod.POST,
                            staffPath(world.admin.getId()) + "/deactivate",
                            superToken,
                            Map.of("version", 0)),
                    () -> api.call(
                            HttpMethod.POST,
                            staffPath(second.getId()) + "/deactivate",
                            superToken,
                            Map.of("version", 0)));

            assertExactlyOneSucceeded(api, results, world);
        }
    }

    @Test
    void simultaneousDeactivationAndDemotion() throws Exception {
        OrganizationApi api = newApi();
        String superToken = api.accessTokenOf(api.staff("SUPER_ADMIN", null));
        for (int round = 0; round < ROUNDS; round++) {
            BranchWorld world = newWorld(api, "Demote Bakery " + round);
            StaffUser second = api.staff("ORG_ADMIN", world.organizationId);

            List<MvcResult> results = race(
                    () -> api.call(
                            HttpMethod.POST,
                            staffPath(world.admin.getId()) + "/deactivate",
                            superToken,
                            Map.of("version", 0)),
                    () -> api.call(
                            HttpMethod.PUT,
                            staffPath(second.getId()) + "/role",
                            superToken,
                            Map.of(
                                    "roleCode",
                                    "BRANCH_MANAGER",
                                    "branchIds",
                                    List.of(world.tng.getId()),
                                    "version",
                                    0)));

            assertExactlyOneSucceeded(api, results, world);
        }
    }

    private void assertExactlyOneSucceeded(OrganizationApi api, List<MvcResult> results, BranchWorld world)
            throws Exception {
        List<Integer> statuses = new ArrayList<>();
        for (MvcResult result : results) {
            statuses.add(result.getResponse().getStatus());
            if (result.getResponse().getStatus() == 422) {
                assertThat(api.body(result).get("code").asString()).isEqualTo("ORGANIZATION_LAST_ORG_ADMIN");
            }
        }
        assertThat(statuses).containsExactlyInAnyOrder(200, 422);
        Integer activeAdmins = jdbc.queryForObject(
                "SELECT COUNT(*) FROM staff_user s JOIN role r ON r.id = s.role_id WHERE s.organization_id = ?"
                        + " AND s.is_active = TRUE AND r.code = 'ORG_ADMIN'",
                Integer.class,
                world.organizationId);
        assertThat(activeAdmins).isEqualTo(1);
    }

    /** Starts both calls at the same moment. */
    @SafeVarargs
    private static List<MvcResult> race(Callable<MvcResult>... calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<MvcResult>> futures = new ArrayList<>();
            for (Callable<MvcResult> call : calls) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return call.call();
                }));
            }
            start.countDown();
            List<MvcResult> results = new ArrayList<>();
            for (Future<MvcResult> future : futures) {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }
}
