package com.ferreteriavm.api.ap;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountPayableRepository extends JpaRepository<AccountPayable, Long> {

    Optional<AccountPayable> findByPurchaseId(Long purchaseId);

    @Query("""
            SELECT ap FROM AccountPayable ap
            JOIN FETCH ap.supplier s
            JOIN FETCH ap.purchase p
            WHERE (:supplierId IS NULL OR s.id = :supplierId)
              AND (:status IS NULL OR ap.status = :status)
              AND (:currency IS NULL OR :currency = '' OR ap.currency = :currency)
              AND (:overdueOnly = false OR (
                    ap.dueDate IS NOT NULL
                    AND ap.dueDate < :today
                    AND ap.status IN (com.ferreteriavm.api.ap.AccountPayableStatus.UNPAID, com.ferreteriavm.api.ap.AccountPayableStatus.PARTIALLY_PAID)
              ))
              AND (:dueSoonOnly = false OR (
                    ap.dueDate IS NOT NULL
                    AND ap.dueDate >= :today
                    AND ap.dueDate <= :dueSoonLimit
                    AND ap.status IN (com.ferreteriavm.api.ap.AccountPayableStatus.UNPAID, com.ferreteriavm.api.ap.AccountPayableStatus.PARTIALLY_PAID)
              ))
              AND (
                :q IS NULL OR :q = '' OR
                LOWER(s.name) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(COALESCE(s.documentId, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(p.purchaseNumber) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(COALESCE(p.supplierReference, '')) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            ORDER BY ap.createdAt DESC, ap.id DESC
            """)
    List<AccountPayable> search(
            @Param("q") String q,
            @Param("supplierId") Long supplierId,
            @Param("status") AccountPayableStatus status,
            @Param("currency") String currency,
            @Param("overdueOnly") boolean overdueOnly,
            @Param("dueSoonOnly") boolean dueSoonOnly,
            @Param("today") LocalDate today,
            @Param("dueSoonLimit") LocalDate dueSoonLimit);
}
