package com.ferreteriavm.api.importing;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ImportBatchRepository extends JpaRepository<ImportBatch, Long> {

    @EntityGraph(attributePaths = {"user"})
    List<ImportBatch> findAllByOrderByImportedAtDescIdDesc();

    @EntityGraph(attributePaths = {"user"})
    Optional<ImportBatch> findWithUserById(Long id);
}
