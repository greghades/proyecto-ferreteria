package com.ferreteriavm.api.paymentmethod;

import com.ferreteriavm.api.paymentmethod.dto.PaymentMethodResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payment-methods")
public class PaymentMethodController {

    private final PaymentMethodRepository paymentMethodRepository;

    public PaymentMethodController(PaymentMethodRepository paymentMethodRepository) {
        this.paymentMethodRepository = paymentMethodRepository;
    }

    @GetMapping
    public List<PaymentMethodResponse> listActivePaymentMethods() {
        return paymentMethodRepository.findByActiveTrueOrderByIdAsc().stream()
                .map(PaymentMethodResponse::from)
                .toList();
    }
}
