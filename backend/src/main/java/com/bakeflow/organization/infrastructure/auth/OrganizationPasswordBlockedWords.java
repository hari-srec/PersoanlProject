package com.bakeflow.organization.infrastructure.auth;

import com.bakeflow.auth.PasswordBlockedWordsProvider;
import com.bakeflow.organization.domain.Branch;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Branch names and codes (active and inactive) and the organization's display name are blocked password words for
 * its staff (ADR-050), read on every check so a new branch counts immediately. Runs in auth's transaction.
 */
@Component
class OrganizationPasswordBlockedWords implements PasswordBlockedWordsProvider {

    private final OrganizationRepository organizations;
    private final BranchRepository branches;

    OrganizationPasswordBlockedWords(OrganizationRepository organizations, BranchRepository branches) {
        this.organizations = organizations;
        this.branches = branches;
    }

    @Override
    public Collection<String> blockedWords(long organizationId) {
        List<String> words = new ArrayList<>();
        organizations.findById(organizationId).ifPresent(o -> words.add(o.getDisplayName()));
        for (Branch branch : branches.findAllByOrganizationIdOrderByCodeAsc(organizationId)) {
            words.add(branch.getName());
            words.add(branch.getCode());
        }
        return words;
    }
}
