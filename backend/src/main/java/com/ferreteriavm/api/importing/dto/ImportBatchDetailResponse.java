package com.ferreteriavm.api.importing.dto;

import com.ferreteriavm.api.importing.ImportBatch;
import java.time.Instant;
import java.util.List;

public record ImportBatchDetailResponse(
        Long id,
        String fileName,
        String sheetName,
        Long importedByUserId,
        String importedByFullName,
        Instant importedAt,
        int totalRows,
        int importedCount,
        int pricePendingCount,
        int skippedDuplicateCount,
        int errorCount,
        int categoriesCreatedCount,
        List<String> createdCategories,
        List<ImportBatchItemResponse> items
) {
    public static ImportBatchDetailResponse from(
            ImportBatch batch, List<String> createdCategories, List<ImportBatchItemResponse> items) {
        return new ImportBatchDetailResponse(
                batch.getId(),
                batch.getFileName(),
                batch.getSheetName(),
                batch.getUser().getId(),
                batch.getUser().getFullName(),
                batch.getImportedAt(),
                batch.getTotalRows(),
                batch.getImportedCount(),
                batch.getPricePendingCount(),
                batch.getSkippedDuplicateCount(),
                batch.getErrorCount(),
                batch.getCategoriesCreatedCount(),
                createdCategories,
                items);
    }
}
