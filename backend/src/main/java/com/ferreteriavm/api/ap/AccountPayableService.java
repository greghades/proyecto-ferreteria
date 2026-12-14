package com.ferreteriavm.api.ap;

import com.ferreteriavm.api.ap.dto.AccountPayableDetailResponse;
import com.ferreteriavm.api.ap.dto.AccountPayableSummaryResponse;
import com.ferreteriavm.api.ap.dto.RegisterSupplierPaymentRequest;
import com.ferreteriavm.api.audit.AuditService;
import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.auth.UserRepository;
import com.ferreteriavm.api.common.BusinessException;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import com.ferreteriavm.api.exchangerate.ExchangeRate;
import com.ferreteriavm.api.exchangerate.ExchangeRateRepository;
import com.ferreteriavm.api.paymentmethod.PaymentMethod;
import com.ferreteriavm.api.paymentmethod.PaymentMethodRepository;
import com.ferreteriavm.api.security.AuthenticatedUser;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountPayableService {

    private static final int DUE_SOON_DAYS = 7;

    private final AccountPayableRepository accountPayableRepository;
    private final SupplierPaymentRepository supplierPaymentRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final ExchangeRateRepository exchangeRateRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public AccountPayableService(
            AccountPayableRepository accountPayableRepository,
            SupplierPaymentRepository supplierPaymentRepository,
            PaymentMethodRepository paymentMethodRepository,
            ExchangeRateRepository exchangeRateRepository,
            UserRepository userRepository,
            AuditService auditService) {
        this.accountPayableRepository = accountPayableRepository;
        this.supplierPaymentRepository = supplierPaymentRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.exchangeRateRepository = exchangeRateRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AccountPayableSummaryResponse> list(
            String q,
            Long supplierId,
            AccountPayableStatus status,
            String currency,
            boolean overdueOnly,
            boolean dueSoonOnly) {
        LocalDate today = LocalDate.now();
        LocalDate dueSoonLimit = today.plusDays(DUE_SOON_DAYS);
        String normalizedQ = q != null ? q.trim() : null;
        String normalizedCurrency =
                currency != null && !currency.isBlank() ? currency.trim().toUpperCase() : null;
        return accountPayableRepository
                .search(
                        normalizedQ,
                        supplierId,
                        status,
                        normalizedCurrency,
                        overdueOnly,
                        dueSoonOnly,
                        today,
                        dueSoonLimit)
                .stream()
                .map(ap -> AccountPayableSummaryResponse.from(ap, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountPayableDetailResponse getDetail(Long id) {
        AccountPayable ap = accountPayableRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cuenta por pagar no encontrada: " + id));
        List<SupplierPayment> payments =
                supplierPaymentRepository.findByAccountPayableIdOrderByPaidAtAscIdAsc(id);
        return AccountPayableDetailResponse.from(ap, payments, LocalDate.now());
    }

    @Transactional
    public AccountPayableDetailResponse registerPayment(
            Long id, RegisterSupplierPaymentRequest request, AuthenticatedUser currentUser) {
        AccountPayable ap = accountPayableRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cuenta por pagar no encontrada: " + id));

        if (ap.getStatus() == AccountPayableStatus.PAID
                || ap.getStatus() == AccountPayableStatus.CANCELLED) {
            throw new BusinessException(
                    "No se pueden registrar pagos sobre una cuenta por pagar en estado "
                            + ap.getStatus());
        }

        PaymentMethod pm = paymentMethodRepository
                .findById(request.paymentMethodId())
                .orElseThrow(() -> new BusinessException(
                        "Método de pago no encontrado: " + request.paymentMethodId()));
        if (!pm.isActive()) {
            throw new BusinessException("El método de pago " + pm.getName() + " está inactivo");
        }
        if (!pm.getCurrency().equalsIgnoreCase(ap.getCurrency())) {
            throw new BusinessException("Moneda incompatible: la cuenta por pagar es en "
                    + ap.getCurrency()
                    + " y el método seleccionado es en "
                    + pm.getCurrency());
        }

        BigDecimal amount = request.amount().setScale(4, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("El monto del pago debe ser mayor a cero");
        }
        if (amount.compareTo(ap.getOutstandingAmount()) > 0) {
            throw new BusinessException("El pago supera el saldo pendiente de la cuenta");
        }

        ExchangeRate exchangeRate = exchangeRateRepository
                .findTopByOrderByRecordedAtDescIdDesc()
                .orElseThrow(() -> new BusinessException(
                        "No existe una tasa de cambio registrada para procesar el pago"));
        BigDecimal exchangeRateValue =
                exchangeRate.getRateVesPerUsd().setScale(4, RoundingMode.HALF_UP);
        BigDecimal amountReferenceUsd = "USD".equalsIgnoreCase(ap.getCurrency())
                ? amount
                : amount.divide(exchangeRateValue, 4, RoundingMode.HALF_UP);

        User user = userRepository
                .findById(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Usuario no encontrado: " + currentUser.getId()));

        String reference =
                request.reference() != null && !request.reference().isBlank()
                        ? request.reference().trim()
                        : null;

        BigDecimal previousOutstanding = ap.getOutstandingAmount();
        AccountPayableStatus previousStatus = ap.getStatus();

        SupplierPayment payment = supplierPaymentRepository.save(new SupplierPayment(
                ap,
                pm,
                exchangeRate,
                user,
                ap.getCurrency(),
                amount,
                exchangeRateValue,
                amountReferenceUsd,
                Instant.now(),
                reference));

        ap.applyPayment(amount, amountReferenceUsd);
        AccountPayable savedAp = accountPayableRepository.save(ap);

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("outstandingAmount", previousOutstanding);
        oldValues.put("status", previousStatus.name());

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("paymentId", payment.getId());
        newValues.put("paymentMethod", pm.getName());
        newValues.put("currency", ap.getCurrency());
        newValues.put("amount", amount);
        newValues.put("amountReferenceUsd", amountReferenceUsd);
        newValues.put("outstandingAmount", savedAp.getOutstandingAmount());
        newValues.put("status", savedAp.getStatus().name());

        auditService.log(
                user.getId(),
                "ACCOUNT_PAYABLE",
                savedAp.getId(),
                "REGISTER_SUPPLIER_PAYMENT",
                oldValues,
                newValues,
                "Pago a proveedor " + savedAp.getPurchase().getPurchaseNumber());

        List<SupplierPayment> payments =
                supplierPaymentRepository.findByAccountPayableIdOrderByPaidAtAscIdAsc(id);
        return AccountPayableDetailResponse.from(savedAp, payments, LocalDate.now());
    }
}
