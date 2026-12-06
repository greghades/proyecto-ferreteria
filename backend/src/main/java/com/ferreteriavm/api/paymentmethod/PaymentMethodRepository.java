package com.ferreteriavm.api.paymentmethod;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentMethodRepository extends JpaRepository<PaymentMethod, Long> {
    List<PaymentMethod> findByActiveTrueOrderByIdAsc();
}
