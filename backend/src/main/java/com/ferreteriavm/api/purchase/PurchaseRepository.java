package com.ferreteriavm.api.purchase;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PurchaseRepository extends JpaRepository<Purchase, Long> {

    @Query(value = "SELECT NEXTVAL('purchase_number_seq')", nativeQuery = true)
    Long nextPurchaseSequence();

    @Query("""
            SELECT p FROM Purchase p
            JOIN FETCH p.supplier s
            WHERE (:supplierId IS NULL OR s.id = :supplierId)
              AND (:status IS NULL OR p.purchaseStatus = :status)
              AND (
                :q IS NULL OR :q = '' OR
                LOWER(p.purchaseNumber) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(COALESCE(p.supplierReference, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(s.name) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            ORDER BY p.registeredAt DESC, p.id DESC
            """)
    List<Purchase> search(
            @Param("q") String q,
            @Param("supplierId") Long supplierId,
            @Param("status") PurchaseStatus status);
}
