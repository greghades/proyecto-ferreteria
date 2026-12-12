package com.ferreteriavm.api.ar;

import com.ferreteriavm.api.ar.dto.AccountReceivableDetailResponse;
import com.ferreteriavm.api.ar.dto.AccountReceivableSummaryResponse;
import com.ferreteriavm.api.ar.dto.RegisterCustomerPaymentRequest;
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
public class AccountReceivableService {

    private final AccountReceivableRepository accountReceivableRepository;
    private final CustomerPaymentRepository customerPaymentRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final ExchangeRateRepository exchangeRateRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;

    public AccountReceivableService(
            AccountReceivableRepository accountReceivableRepository,
            CustomerPaymentRepository customerPaymentRepository,
            PaymentMethodRepository paymentMethodRepository,
            ExchangeRateRepository exchangeRateRepository,
            UserRepository userRepository,
            AuditService auditService) {
        this.accountReceivableRepository = accountReceivableRepository;
        this.customerPaymentRepository = customerPaymentRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.exchangeRateRepository = exchangeRateRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<AccountReceivableSummaryResponse> list(
            String q,
            Long customerId,
            AccountReceivableStatus status,
            String currency,
            boolean overdueOnly) {
        LocalDate today = LocalDate.now();
        String normalizedQ = q != null ? q.trim() : null;
        String normalizedCurrency =
                currency != null && !currency.isBlank() ? currency.trim().toUpperCase() : null;
        return accountReceivableRepository
                .search(normalizedQ, customerId, status, normalizedCurrency, overdueOnly, today)
                .stream()
                .map(ar -> AccountReceivableSummaryResponse.from(ar, today))
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountReceivableDetailResponse getDetail(Long id, AuthenticatedUser currentUser) {
        AccountReceivable ar = accountReceivableRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cuenta por cobrar no encontrada: " + id));
        List<CustomerPayment> payments =
                customerPaymentRepository.findByAccountReceivableIdOrderByPaidAtAscIdAsc(id);
        return AccountReceivableDetailResponse.from(
                ar, payments, isAdmin(currentUser), LocalDate.now());
    }

    @Transactional
    public AccountReceivableDetailResponse registerPayment(
            Long id, RegisterCustomerPaymentRequest request, AuthenticatedUser currentUser) {
        AccountReceivable ar = accountReceivableRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Cuenta por cobrar no encontrada: " + id));

        if (ar.getStatus() == AccountReceivableStatus.PAID
                || ar.getStatus() == AccountReceivableStatus.CANCELLED) {
            throw new BusinessException(
                    "No se pueden registrar abonos sobre una cuenta por cobrar en estado "
                            + ar.getStatus());
        }

        PaymentMethod pm = paymentMethodRepository
                .findById(request.paymentMethodId())
                .orElseThrow(() -> new BusinessException(
                        "Método de pago no encontrado: " + request.paymentMethodId()));
        if (!pm.isActive()) {
            throw new BusinessException("El método de pago " + pm.getName() + " está inactivo");
        }
        if (!pm.getCurrency().equalsIgnoreCase(ar.getCurrency())) {
            throw new BusinessException("Moneda incompatible: la cuenta por cobrar es en "
                    + ar.getCurrency()
                    + " y el método seleccionado es en "
                    + pm.getCurrency());
        }

        BigDecimal amount = request.amount().setScale(4, RoundingMode.HALF_UP);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new BusinessException("El monto del abono debe ser mayor a cero");
        }
        if (amount.compareTo(ar.getOutstandingAmount()) > 0) {
            throw new BusinessException("El abono supera el saldo pendiente de la cuenta");
        }

        ExchangeRate exchangeRate = exchangeRateRepository
                .findTopByOrderByRecordedAtDescIdDesc()
                .orElseThrow(() -> new BusinessException(
                        "No existe una tasa de cambio registrada para procesar el abono"));
        BigDecimal exchangeRateValue =
                exchangeRate.getRateVesPerUsd().setScale(4, RoundingMode.HALF_UP);
        BigDecimal amountReferenceUsd = "USD".equalsIgnoreCase(ar.getCurrency())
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

        BigDecimal previousOutstanding = ar.getOutstandingAmount();
        AccountReceivableStatus previousStatus = ar.getStatus();

        CustomerPayment payment = customerPaymentRepository.save(new CustomerPayment(
                ar,
                pm,
                exchangeRate,
                user,
                ar.getCurrency(),
                amount,
                exchangeRateValue,
                amountReferenceUsd,
                Instant.now(),
                reference));

        ar.applyPayment(amount, amountReferenceUsd);
        AccountReceivable savedAr = accountReceivableRepository.save(ar);

        Map<String, Object> oldValues = new LinkedHashMap<>();
        oldValues.put("outstandingAmount", previousOutstanding);
        oldValues.put("status", previousStatus.name());

        Map<String, Object> newValues = new LinkedHashMap<>();
        newValues.put("paymentId", payment.getId());
        newValues.put("paymentMethod", pm.getName());
        newValues.put("currency", ar.getCurrency());
        newValues.put("amount", amount);
        newValues.put("amountReferenceUsd", amountReferenceUsd);
        newValues.put("outstandingAmount", savedAr.getOutstandingAmount());
        newValues.put("status", savedAr.getStatus().name());

        auditService.log(
                user.getId(),
                "ACCOUNT_RECEIVABLE",
                savedAr.getId(),
                "REGISTER_CUSTOMER_PAYMENT",
                oldValues,
                newValues,
                "Abono a cuenta por cobrar " + savedAr.getSale().getReceiptNumber());

        List<CustomerPayment> payments =
                customerPaymentRepository.findByAccountReceivableIdOrderByPaidAtAscIdAsc(id);
        return AccountReceivableDetailResponse.from(
                savedAr, payments, isAdmin(currentUser), LocalDate.now());
    }

    private boolean isAdmin(AuthenticatedUser user) {
        return user != null && "ADMIN".equalsIgnoreCase(user.getRole());
    }
}
