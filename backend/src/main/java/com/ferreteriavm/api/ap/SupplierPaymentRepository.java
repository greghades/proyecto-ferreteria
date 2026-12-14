package com.ferreteriavm.api.ap;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SupplierPaymentRepository extends JpaRepository<SupplierPayment, Long> {

    boolean existsByAccountPayableId(Long accountPayableId);

    List<SupplierPayment> findByAccountPayableIdOrderByPaidAtAscIdAsc(Long accountPayableId);
}
