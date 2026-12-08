package com.bakeflow.inventory.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.inventory.InventoryPermissions;
import com.bakeflow.inventory.api.dto.BatchResponse;
import com.bakeflow.inventory.api.dto.BatchStatusRequest;
import com.bakeflow.inventory.api.dto.WriteOffRequest;
import com.bakeflow.inventory.api.dto.WriteOffResponse;
import com.bakeflow.inventory.application.ExpiryService;
import com.bakeflow.shared.security.RequiresBranchWritePermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Expiry write-off and batch block/unblock (inventory-api.md §10 – §11, ADR-067); branch scope per ADR-048. */
@RestController
@RequestMapping("/api/v1/branches/{branchId}/inventory")
@Tag(name = "Inventory – expiry and batch status")
public class ExpiryController {

    private final ExpiryService expiry;

    public ExpiryController(ExpiryService expiry) {
        this.expiry = expiry;
    }

    @PostMapping("/expiry-write-offs")
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresBranchWritePermission(InventoryPermissions.INVENTORY_EXPIRY_WRITE_OFF)
    @Operation(summary = "Write off the available units of expired batches (all-or-nothing)")
    public List<WriteOffResponse> writeOff(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @Valid @RequestBody WriteOffRequest body) {
        return expiry.writeOff(caller, branchId, body.batchIds());
    }

    @PostMapping("/batches/{batchId}/block")
    @RequiresBranchWritePermission(InventoryPermissions.INVENTORY_BATCH_BLOCK)
    @Operation(summary = "Block a batch with a reason (never allocated while blocked)")
    public BatchResponse block(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @PathVariable long batchId,
            @Valid @RequestBody BatchStatusRequest body) {
        return expiry.block(caller, branchId, batchId, body);
    }

    @PostMapping("/batches/{batchId}/unblock")
    @RequiresBranchWritePermission(InventoryPermissions.INVENTORY_BATCH_BLOCK)
    @Operation(summary = "Unblock a batch with a reason")
    public BatchResponse unblock(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @PathVariable long batchId,
            @Valid @RequestBody BatchStatusRequest body) {
        return expiry.unblock(caller, branchId, batchId, body);
    }
}
