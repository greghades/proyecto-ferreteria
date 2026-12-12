package com.ferreteriavm.api.sales;

import com.ferreteriavm.api.ar.CustomerPayment;
import com.ferreteriavm.api.ar.CustomerPaymentRepository;
import com.ferreteriavm.api.paymentmethod.PaymentMethod;
import com.ferreteriavm.api.paymentmethod.PaymentMethodRepository;
import com.ferreteriavm.api.sales.dto.CashDailySummaryResponse;
import com.ferreteriavm.api.sales.dto.PaymentMethodSummaryResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CashSummaryService {

    private final SaleRepository saleRepository;
    private final SalePaymentRepository salePaymentRepository;
    private final CustomerPaymentRepository customerPaymentRepository;
    private final PaymentMethodRepository paymentMethodRepository;

    public CashSummaryService(
            SaleRepository saleRepository,
            SalePaymentRepository salePaymentRepository,
            CustomerPaymentRepository customerPaymentRepository,
            PaymentMethodRepository paymentMethodRepository) {
        this.saleRepository = saleRepository;
        this.salePaymentRepository = salePaymentRepository;
        this.customerPaymentRepository = customerPaymentRepository;
        this.paymentMethodRepository = paymentMethodRepository;
    }

    @Transactional(readOnly = true)
    public CashDailySummaryResponse getDailySummary(LocalDate date) {
        LocalDate targetDate = date != null ? date : LocalDate.now();
        List<Sale> sales = saleRepository.findBySaleDateOrderByRegisteredAtDescIdDesc(targetDate);

        int confirmedCount = 0;
        int cancelledCount = 0;
        BigDecimal totalSalesUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal totalSalesVes = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        for (Sale sale : sales) {
            if (sale.getSaleStatus() == SaleStatus.CONFIRMED) {
                confirmedCount++;
                totalSalesUsd = totalSalesUsd.add(sale.getTotalAmountUsd()).setScale(4, RoundingMode.HALF_UP);
                BigDecimal saleVes = sale.getTotalAmountUsd()
                        .multiply(sale.getExchangeRateValue())
                        .setScale(4, RoundingMode.HALF_UP);
                totalSalesVes = totalSalesVes.add(saleVes).setScale(4, RoundingMode.HALF_UP);
            } else if (sale.getSaleStatus() == SaleStatus.CANCELLED) {
                cancelledCount++;
            }
        }

        List<PaymentMethod> activeMethods = paymentMethodRepository.findByActiveTrueOrderByIdAsc();
        Map<Long, MethodAccumulator> accumulators = new LinkedHashMap<>();
        for (PaymentMethod pm : activeMethods) {
            accumulators.put(pm.getId(), new MethodAccumulator(pm));
        }

        List<SalePayment> confirmedPayments =
                salePaymentRepository.findBySaleSaleDateAndSaleSaleStatus(targetDate, SaleStatus.CONFIRMED);

        BigDecimal totalCollectedUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal totalCollectedVes = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal totalCollectedReferenceUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        for (SalePayment payment : confirmedPayments) {
            if ("USD".equalsIgnoreCase(payment.getCurrency())) {
                totalCollectedUsd = totalCollectedUsd.add(payment.getAmount()).setScale(4, RoundingMode.HALF_UP);
            } else if ("VES".equalsIgnoreCase(payment.getCurrency())) {
                totalCollectedVes = totalCollectedVes.add(payment.getAmount()).setScale(4, RoundingMode.HALF_UP);
            }
            totalCollectedReferenceUsd = totalCollectedReferenceUsd
                    .add(payment.getAmountReferenceUsd())
                    .setScale(4, RoundingMode.HALF_UP);

            PaymentMethod pm = payment.getPaymentMethod();
            MethodAccumulator acc = accumulators.computeIfAbsent(pm.getId(), id -> new MethodAccumulator(pm));
            acc.add(payment.getAmount(), payment.getAmountReferenceUsd());
        }

        List<CustomerPayment> customerPayments = customerPaymentRepository.findActivePaymentsBetween(
                targetDate.atStartOfDay(ZoneId.systemDefault()).toInstant(),
                targetDate.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant());

        int collectionsCount = 0;
        BigDecimal collectionsCollectedUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        BigDecimal collectionsCollectedVes = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        for (CustomerPayment cp : customerPayments) {
            collectionsCount++;
            if ("USD".equalsIgnoreCase(cp.getCurrency())) {
                collectionsCollectedUsd =
                        collectionsCollectedUsd.add(cp.getAmount()).setScale(4, RoundingMode.HALF_UP);
                totalCollectedUsd =
                        totalCollectedUsd.add(cp.getAmount()).setScale(4, RoundingMode.HALF_UP);
            } else if ("VES".equalsIgnoreCase(cp.getCurrency())) {
                collectionsCollectedVes =
                        collectionsCollectedVes.add(cp.getAmount()).setScale(4, RoundingMode.HALF_UP);
                totalCollectedVes =
                        totalCollectedVes.add(cp.getAmount()).setScale(4, RoundingMode.HALF_UP);
            }
            totalCollectedReferenceUsd = totalCollectedReferenceUsd
                    .add(cp.getAmountReferenceUsd())
                    .setScale(4, RoundingMode.HALF_UP);

            PaymentMethod pm = cp.getPaymentMethod();
            MethodAccumulator acc = accumulators.computeIfAbsent(pm.getId(), id -> new MethodAccumulator(pm));
            acc.add(cp.getAmount(), cp.getAmountReferenceUsd());
        }

        List<PaymentMethodSummaryResponse> byMethod = accumulators.values().stream()
                .map(MethodAccumulator::toResponse)
                .toList();

        return new CashDailySummaryResponse(
                targetDate,
                confirmedCount,
                cancelledCount,
                totalSalesUsd,
                totalSalesVes,
                totalCollectedUsd,
                totalCollectedVes,
                totalCollectedReferenceUsd,
                collectionsCount,
                collectionsCollectedUsd,
                collectionsCollectedVes,
                byMethod);
    }

    private static final class MethodAccumulator {
        private final PaymentMethod paymentMethod;
        private int count = 0;
        private BigDecimal originalAmount = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        private BigDecimal referenceUsd = BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);

        private MethodAccumulator(PaymentMethod paymentMethod) {
            this.paymentMethod = paymentMethod;
        }

        private void add(BigDecimal amount, BigDecimal amountReferenceUsd) {
            this.count++;
            this.originalAmount = this.originalAmount.add(amount).setScale(4, RoundingMode.HALF_UP);
            this.referenceUsd = this.referenceUsd.add(amountReferenceUsd).setScale(4, RoundingMode.HALF_UP);
        }

        private PaymentMethodSummaryResponse toResponse() {
            return new PaymentMethodSummaryResponse(
                    paymentMethod.getId(),
                    paymentMethod.getName(),
                    paymentMethod.getCurrency(),
                    count,
                    originalAmount,
                    referenceUsd);
        }
    }
}
