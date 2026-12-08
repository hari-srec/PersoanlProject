package com.bakeflow.inventory.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.inventory.InventoryPermissions;
import com.bakeflow.inventory.api.dto.BatchResponse;
import com.bakeflow.inventory.api.dto.ReceiptRequest;
import com.bakeflow.inventory.application.StockReceiptService;
import com.bakeflow.shared.security.RequiresBranchWritePermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Stock receipt into a new batch (inventory-api.md §3); branch scope per ADR-048, checked before the body. */
@RestController
@RequestMapping("/api/v1/branches/{branchId}/inventory/receipts")
@Tag(name = "Inventory – stock receipt")
public class StockReceiptController {

    private final StockReceiptService receipts;

    public StockReceiptController(StockReceiptService receipts) {
        this.receipts = receipts;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresBranchWritePermission(InventoryPermissions.INVENTORY_STOCK_RECEIVE)
    @Operation(summary = "Receive stock into a new batch (server batch number, RECEIPT_IN movement)")
    public BatchResponse receive(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @Valid @RequestBody ReceiptRequest body) {
        return receipts.receive(caller, branchId, body);
    }
}
