package com.ferreteriavm.api.importing.dto;

import com.ferreteriavm.api.importing.ImportBatchItem;
import com.ferreteriavm.api.importing.ImportItemStatus;
import java.math.BigDecimal;

public record ImportBatchItemResponse(
        Long id,
        int rowNumber,
        ImportItemStatus status,
        String rawCode,
        String resolvedCode,
        Long productId,
        String productName,
        String categoryName,
        String baseUnitAbbreviation,
        BigDecimal initialStock,
        boolean pricePending,
        String detailMessage
) {
    public static ImportBatchItemResponse from(ImportBatchItem item) {
        return new ImportBatchItemResponse(
                item.getId(),
                item.getRowNumber(),
                item.getStatus(),
                item.getRawCode(),
                item.getResolvedCode(),
                item.getProduct() != null ? item.getProduct().getId() : null,
                item.getProductName(),
                item.getCategoryName(),
                item.getBaseUnitAbbreviation(),
                item.getInitialStock(),
                item.isPricePending(),
                item.getDetailMessage());
    }
}
