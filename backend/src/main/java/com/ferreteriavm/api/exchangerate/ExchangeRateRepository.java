package com.ferreteriavm.api.exchangerate;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExchangeRateRepository extends JpaRepository<ExchangeRate, Long> {
    Optional<ExchangeRate> findTopByOrderByRecordedAtDescIdDesc();

    List<ExchangeRate> findTop50ByOrderByRecordedAtDescIdDesc();
}
