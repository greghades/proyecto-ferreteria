package com.ferreteriavm.api.ar;

import java.time.Instant;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CustomerPaymentRepository extends JpaRepository<CustomerPayment, Long> {

    boolean existsByAccountReceivableId(Long accountReceivableId);

    List<CustomerPayment> findByAccountReceivableIdOrderByPaidAtAscIdAsc(Long accountReceivableId);

    @Query("""
            SELECT cp FROM CustomerPayment cp
            JOIN FETCH cp.paymentMethod pm
            JOIN cp.accountReceivable ar
            WHERE cp.paidAt >= :startInclusive
              AND cp.paidAt < :endExclusive
              AND ar.status <> com.ferreteriavm.api.ar.AccountReceivableStatus.CANCELLED
            ORDER BY cp.paidAt ASC, cp.id ASC
            """)
    List<CustomerPayment> findActivePaymentsBetween(
            @Param("startInclusive") Instant startInclusive,
            @Param("endExclusive") Instant endExclusive);
}
