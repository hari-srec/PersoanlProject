package com.bakeflow.system.application;

import com.bakeflow.system.api.dto.SystemInfoResponse;
import java.time.Clock;
import java.time.Instant;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.stereotype.Service;

/** Provides basic, non-sensitive information about the running application. */
@Service
public class SystemInfoService {

    private final String applicationName;
    private final String version;
    private final Clock clock;

    public SystemInfoService(
            @Value("${spring.application.name}") String applicationName,
            ObjectProvider<BuildProperties> buildProperties,
            Clock clock) {
        this.applicationName = applicationName;
        BuildProperties build = buildProperties.getIfAvailable();
        this.version = build != null ? build.getVersion() : "dev";
        this.clock = clock;
    }

    public SystemInfoResponse info() {
        return new SystemInfoResponse(applicationName, version, Instant.now(clock));
    }
}
