package com.ferreteriavm.api.agent;

import com.ferreteriavm.api.agent.dto.AgentProductDto;
import com.ferreteriavm.api.agent.dto.AgentQuoteRequest;
import com.ferreteriavm.api.agent.dto.AgentQuoteResponse;
import com.ferreteriavm.api.agent.dto.AgentRateDto;
import com.ferreteriavm.api.catalog.ProductService;
import com.ferreteriavm.api.catalog.dto.ProductResponse;
import com.ferreteriavm.api.exchangerate.ExchangeRateService;
import com.ferreteriavm.api.exchangerate.dto.ExchangeRateResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Servicio de solo lectura para el agente IA (n8n).
 * Nunca expone costos ni modifica inventario o caja.
 */
@Service
@Transactional(readOnly = true)
public class AgentService {

    private final ProductService productService;
    private final ExchangeRateService exchangeRateService;

    public AgentService(ProductService productService, ExchangeRateService exchangeRateService) {
        this.productService = productService;
        this.exchangeRateService = exchangeRateService;
    }

    public List<AgentProductDto> searchProducts(String q) {
        return productService.listProducts(q, null, false, null, false, false).stream()
                .map(this::toAgentProduct)
                .toList();
    }

    public AgentRateDto getCurrentRate() {
        ExchangeRateResponse rate = exchangeRateService.getCurrentRate();
        return new AgentRateDto(
                rate.rateVesPerUsd(),
                rate.source() != null ? rate.source().name() : null,
                rate.referenceDate());
    }

    public AgentQuoteResponse calculateQuote(AgentQuoteRequest request) {
        BigDecimal rate = exchangeRateService.getCurrentRate().rateVesPerUsd();
        List<AgentQuoteResponse.QuotedItem> quotedItems = new ArrayList<>();
        BigDecimal totalUsd = BigDecimal.ZERO;
        BigDecimal totalVes = BigDecimal.ZERO;
        BigDecimal totalOfferUsd = BigDecimal.ZERO;

        for (AgentQuoteRequest.Item reqItem : request.items()) {
            ProductResponse product = productService.getProduct(reqItem.productId(), false);
            BigDecimal qty = reqItem.quantity();
            BigDecimal unitPriceUsd = product.salePrice();
            BigDecimal unitPriceVes = unitPriceUsd.multiply(rate).setScale(2, RoundingMode.HALF_UP);
            BigDecimal offerUnitPriceUsd =
                    product.offerPriceUsd() != null ? product.offerPriceUsd() : unitPriceUsd;

            BigDecimal subtotalUsd = unitPriceUsd.multiply(qty).setScale(2, RoundingMode.HALF_UP);
            BigDecimal subtotalVes = unitPriceVes.multiply(qty).setScale(2, RoundingMode.HALF_UP);
            BigDecimal subtotalOfferUsd =
                    offerUnitPriceUsd.multiply(qty).setScale(2, RoundingMode.HALF_UP);

            BigDecimal availableStock =
                    product.currentStock() != null ? product.currentStock() : BigDecimal.ZERO;
            boolean sufficientStock = availableStock.compareTo(qty) >= 0;

            quotedItems.add(
                    new AgentQuoteResponse.QuotedItem(
                            product.id(),
                            product.code(),
                            product.name(),
                            product.baseUnitName(),
                            qty,
                            unitPriceUsd,
                            unitPriceVes,
                            offerUnitPriceUsd,
                            subtotalUsd,
                            subtotalVes,
                            subtotalOfferUsd,
                            availableStock,
                            sufficientStock));

            totalUsd = totalUsd.add(subtotalUsd);
            totalVes = totalVes.add(subtotalVes);
            totalOfferUsd = totalOfferUsd.add(subtotalOfferUsd);
        }

        return new AgentQuoteResponse(
                rate,
                quotedItems,
                totalUsd.setScale(2, RoundingMode.HALF_UP),
                totalVes.setScale(2, RoundingMode.HALF_UP),
                totalOfferUsd.setScale(2, RoundingMode.HALF_UP));
    }

    private AgentProductDto toAgentProduct(ProductResponse p) {
        return new AgentProductDto(
                p.id(),
                p.code(),
                p.name(),
                p.categoryName(),
                p.baseUnitName(),
                p.salePrice(),
                p.salePriceVes(),
                p.offerPriceUsd(),
                p.currentStock(),
                p.baseUnitAllowsFraction());
    }
}
