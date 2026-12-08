package com.ferreteriavm.api.importing;

import com.ferreteriavm.api.auth.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "import_batches")
public class ImportBatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(name = "file_name", nullable = false, length = 255)
    private String fileName;

    @Column(name = "sheet_name", length = 120)
    private String sheetName;

    @Column(name = "total_rows", nullable = false)
    private int totalRows;

    @Column(name = "imported_count", nullable = false)
    private int importedCount;

    @Column(name = "price_pending_count", nullable = false)
    private int pricePendingCount;

    @Column(name = "skipped_duplicate_count", nullable = false)
    private int skippedDuplicateCount;

    @Column(name = "error_count", nullable = false)
    private int errorCount;

    @Column(name = "categories_created_count", nullable = false)
    private int categoriesCreatedCount;

    @Column(name = "imported_at", nullable = false, updatable = false)
    private Instant importedAt;

    protected ImportBatch() {}

    public ImportBatch(
            User user,
            String fileName,
            String sheetName,
            int totalRows,
            int importedCount,
            int pricePendingCount,
            int skippedDuplicateCount,
            int errorCount,
            int categoriesCreatedCount) {
        this.user = user;
        this.fileName = fileName;
        this.sheetName = sheetName;
        this.totalRows = totalRows;
        this.importedCount = importedCount;
        this.pricePendingCount = pricePendingCount;
        this.skippedDuplicateCount = skippedDuplicateCount;
        this.errorCount = errorCount;
        this.categoriesCreatedCount = categoriesCreatedCount;
    }

    @PrePersist
    void onCreate() {
        if (this.importedAt == null) {
            this.importedAt = Instant.now();
        }
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getFileName() {
        return fileName;
    }

    public String getSheetName() {
        return sheetName;
    }

    public int getTotalRows() {
        return totalRows;
    }

    public int getImportedCount() {
        return importedCount;
    }

    public int getPricePendingCount() {
        return pricePendingCount;
    }

    public int getSkippedDuplicateCount() {
        return skippedDuplicateCount;
    }

    public int getErrorCount() {
        return errorCount;
    }

    public int getCategoriesCreatedCount() {
        return categoriesCreatedCount;
    }

    public Instant getImportedAt() {
        return importedAt;
    }
}
