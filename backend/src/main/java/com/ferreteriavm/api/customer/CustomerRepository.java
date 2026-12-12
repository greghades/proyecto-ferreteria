package com.ferreteriavm.api.customer;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    @Query("""
            SELECT c FROM Customer c
            WHERE (:includeInactive = true OR c.active = true)
              AND (
                :q IS NULL OR :q = '' OR
                LOWER(c.name) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(COALESCE(c.documentId, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(COALESCE(c.phone, '')) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            ORDER BY c.name ASC, c.id ASC
            """)
    List<Customer> search(
            @Param("q") String q, @Param("includeInactive") boolean includeInactive);
}
