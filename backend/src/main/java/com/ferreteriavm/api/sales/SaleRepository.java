package com.ferreteriavm.api.sales;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface SaleRepository extends JpaRepository<Sale, Long> {

    @Query(value = "SELECT NEXTVAL('sale_receipt_number_seq')", nativeQuery = true)
    Long nextReceiptSequence();

    List<Sale> findBySaleDateOrderByRegisteredAtDescIdDesc(LocalDate saleDate);

    List<Sale> findBySaleDateAndSaleStatusOrderByRegisteredAtDescIdDesc(
            LocalDate saleDate, SaleStatus saleStatus);

    List<Sale> findBySaleStatusOrderByRegisteredAtDescIdDesc(SaleStatus saleStatus);

    List<Sale> findTop100ByOrderByRegisteredAtDescIdDesc();
}
