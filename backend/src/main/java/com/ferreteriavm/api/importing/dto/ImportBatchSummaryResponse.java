package com.ferreteriavm.api.importing.dto;

import com.ferreteriavm.api.importing.ImportBatch;
import java.time.Instant;

public record ImportBatchSummaryResponse(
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
        int categoriesCreatedCount
) {
    public static ImportBatchSummaryResponse from(ImportBatch batch) {
        return new ImportBatchSummaryResponse(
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
                batch.getCategoriesCreatedCount());
    }
}
