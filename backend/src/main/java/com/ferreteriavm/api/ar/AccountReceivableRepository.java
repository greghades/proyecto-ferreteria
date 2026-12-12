package com.ferreteriavm.api.ar;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AccountReceivableRepository extends JpaRepository<AccountReceivable, Long> {

    Optional<AccountReceivable> findBySaleId(Long saleId);

    @Query("""
            SELECT ar FROM AccountReceivable ar
            JOIN FETCH ar.customer c
            JOIN FETCH ar.sale s
            WHERE (:customerId IS NULL OR c.id = :customerId)
              AND (:status IS NULL OR ar.status = :status)
              AND (:currency IS NULL OR :currency = '' OR ar.currency = :currency)
              AND (:overdueOnly = false OR (
                    ar.dueDate IS NOT NULL
                    AND ar.dueDate < :today
                    AND ar.status IN (com.ferreteriavm.api.ar.AccountReceivableStatus.UNPAID, com.ferreteriavm.api.ar.AccountReceivableStatus.PARTIALLY_PAID)
              ))
              AND (
                :q IS NULL OR :q = '' OR
                LOWER(c.name) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(COALESCE(c.documentId, '')) LIKE LOWER(CONCAT('%', :q, '%')) OR
                LOWER(s.receiptNumber) LIKE LOWER(CONCAT('%', :q, '%'))
              )
            ORDER BY ar.createdAt DESC, ar.id DESC
            """)
    List<AccountReceivable> search(
            @Param("q") String q,
            @Param("customerId") Long customerId,
            @Param("status") AccountReceivableStatus status,
            @Param("currency") String currency,
            @Param("overdueOnly") boolean overdueOnly,
            @Param("today") LocalDate today);
}
