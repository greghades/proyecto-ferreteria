package com.ferreteriavm.api.importing;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportBatchItemRepository extends JpaRepository<ImportBatchItem, Long> {

    @EntityGraph(attributePaths = {"product"})
    List<ImportBatchItem> findByBatchIdOrderByRowNumberAsc(Long batchId);
}
