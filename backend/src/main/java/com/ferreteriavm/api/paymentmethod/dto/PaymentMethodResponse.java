package com.ferreteriavm.api.paymentmethod.dto;

import com.ferreteriavm.api.paymentmethod.PaymentMethod;

public record PaymentMethodResponse(Long id, String name, String currency, boolean active) {

    public static PaymentMethodResponse from(PaymentMethod paymentMethod) {
        return new PaymentMethodResponse(
                paymentMethod.getId(),
                paymentMethod.getName(),
                paymentMethod.getCurrency(),
                paymentMethod.isActive());
    }
}
