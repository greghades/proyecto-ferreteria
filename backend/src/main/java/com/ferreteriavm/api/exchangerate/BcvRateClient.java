package com.ferreteriavm.api.exchangerate;

import java.util.Optional;

public interface BcvRateClient {
    Optional<BcvQuote> fetchCurrentUsdQuote();
}
