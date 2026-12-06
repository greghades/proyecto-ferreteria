package com.ferreteriavm.api.exchangerate;

import java.math.BigDecimal;
import java.util.Optional;

public interface BcvRateClient {
    Optional<BigDecimal> fetchCurrentUsdRate();
}
