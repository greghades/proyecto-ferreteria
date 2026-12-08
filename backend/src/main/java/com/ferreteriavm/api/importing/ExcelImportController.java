package com.ferreteriavm.api.importing;

import com.ferreteriavm.api.common.BusinessException;
import com.ferreteriavm.api.importing.dto.ImportBatchDetailResponse;
import com.ferreteriavm.api.importing.dto.ImportBatchSummaryResponse;
import com.ferreteriavm.api.importing.dto.ImportPreviewResponse;
import com.ferreteriavm.api.security.AuthenticatedUser;
import java.util.List;
import java.util.Locale;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/imports")
@PreAuthorize("hasRole('ADMIN')")
public class ExcelImportController {

    private static final MediaType XLSX_MEDIA_TYPE = MediaType.parseMediaType(
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
    private static final MediaType CSV_MEDIA_TYPE = MediaType.parseMediaType("text/csv; charset=UTF-8");

    private final ExcelImportService excelImportService;
    private final ExcelTemplateGenerator templateGenerator;

    public ExcelImportController(
            ExcelImportService excelImportService, ExcelTemplateGenerator templateGenerator) {
        this.excelImportService = excelImportService;
        this.templateGenerator = templateGenerator;
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> downloadTemplate(
            @RequestParam(defaultValue = "xlsx") String format) {
        String normalized = format.trim().toLowerCase(Locale.ROOT);
        if ("csv".equals(normalized)) {
            byte[] bytes = templateGenerator.generateCsvTemplate();
            return ResponseEntity.ok()
                    .contentType(CSV_MEDIA_TYPE)
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment()
                                    .filename("plantilla_productos_ferreteria_vm.csv")
                                    .build()
                                    .toString())
                    .body(bytes);
        }
        if ("xlsx".equals(normalized)) {
            byte[] bytes = templateGenerator.generateXlsxTemplate();
            return ResponseEntity.ok()
                    .contentType(XLSX_MEDIA_TYPE)
                    .header(
                            HttpHeaders.CONTENT_DISPOSITION,
                            ContentDisposition.attachment()
                                    .filename("plantilla_productos_ferreteria_vm.xlsx")
                                    .build()
                                    .toString())
                    .body(bytes);
        }
        throw new BusinessException("Formato de plantilla no soportado. Usa 'xlsx' o 'csv'");
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ImportPreviewResponse preview(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String sheetName) {
        return excelImportService.previewImport(file, sheetName);
    }

    @PostMapping(value = "/confirm", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImportBatchDetailResponse confirm(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String sheetName,
            @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return excelImportService.confirmImport(file, sheetName, currentUser);
    }

    @GetMapping("/batches")
    public List<ImportBatchSummaryResponse> listBatches() {
        return excelImportService.listBatches();
    }

    @GetMapping("/batches/{id}")
    public ImportBatchDetailResponse getBatchDetail(@PathVariable Long id) {
        return excelImportService.getBatchDetail(id);
    }
}
