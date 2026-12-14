package com.ferreteriavm.api.supplier;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SupplierRepository extends JpaRepository<Supplier, Long> {

    @Query("""
            SELECT s FROM Supplier s
            WHERE (:includeInactive = true OR s.active = true)
              AND (
                :q IS NULL OR :q = '' OR
                LOWER(s.name) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(COALESCE(s.documentId, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(COALESCE(s.contactName, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(COALESCE(s.phone, '')) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            ORDER BY s.name ASC, s.id ASC
            """)
    List<Supplier> search(
            @Param("q") String q, @Param("includeInactive") boolean includeInactive);
}
