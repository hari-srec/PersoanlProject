package com.bakeflow.system.api;

import com.bakeflow.shared.security.PublicEndpoint;
import com.bakeflow.system.api.dto.SystemInfoResponse;
import com.bakeflow.system.application.SystemInfoService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Public operational endpoints (permitted without login by the temporary SecurityConfig). */
@RestController
@RequestMapping("/api/v1/system")
@Tag(name = "System", description = "Operational information")
public class SystemInfoController {

    private final SystemInfoService systemInfoService;

    public SystemInfoController(SystemInfoService systemInfoService) {
        this.systemInfoService = systemInfoService;
    }

    @GetMapping("/info")
    @PublicEndpoint
    @Operation(summary = "Application name, version and current server time (UTC)")
    public SystemInfoResponse info() {
        return systemInfoService.info();
    }
}
