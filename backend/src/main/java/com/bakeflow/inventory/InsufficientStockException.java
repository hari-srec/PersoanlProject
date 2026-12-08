package com.bakeflow.inventory;

import com.bakeflow.inventory.domain.InventoryErrorCode;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.FieldErrorItem;
import java.util.List;

/**
 * An allocation could not be filled; nothing was changed (ADR-065). HTTP form: {@code 409
 * INVENTORY_INSUFFICIENT_STOCK} with one {@code errors[]} entry per short line.
 */
public class InsufficientStockException extends BusinessRuleException {

    /** A short request line: what was asked for and what could be allocated at that moment. */
    public record Shortage(int lineNo, long variantId, int requested, int sellable) {}

    private final transient List<Shortage> shortages;

    public InsufficientStockException(List<Shortage> shortages) {
        super(
                InventoryErrorCode.INSUFFICIENT_STOCK,
                "Not enough sellable stock for " + shortages.size() + " line(s).",
                shortages.stream()
                        .map(s -> new FieldErrorItem(
                                "lines[" + s.lineNo() + "].quantity",
                                "Requested " + s.requested() + ", sellable " + s.sellable()))
                        .toList());
        this.shortages = List.copyOf(shortages);
    }

    public List<Shortage> shortages() {
        return shortages;
    }
}
