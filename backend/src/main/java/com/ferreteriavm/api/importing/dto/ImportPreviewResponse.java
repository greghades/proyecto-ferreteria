package com.ferreteriavm.api.importing.dto;

import java.util.List;
import java.util.Map;

public record ImportPreviewResponse(
        String fileName,
        String selectedSheet,
        List<String> availableSheets,
        int headerRowNumber,
        Map<String, String> detectedColumns,
        int totalRows,
        int readyCount,
        int pricePendingCount,
        int skippedDuplicateCount,
        int errorCount,
        List<String> newCategories,
        List<ImportPreviewRowResponse> rows
) {}
