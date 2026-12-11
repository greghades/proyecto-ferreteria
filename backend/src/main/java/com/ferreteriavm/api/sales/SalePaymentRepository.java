package com.ferreteriavm.api.sales;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SalePaymentRepository extends JpaRepository<SalePayment, Long> {

    List<SalePayment> findBySaleSaleDateAndSaleSaleStatus(LocalDate saleDate, SaleStatus saleStatus);
}
