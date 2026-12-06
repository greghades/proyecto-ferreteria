package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.ferreteriavm.api.auth.RoleRepository;
import com.ferreteriavm.api.auth.UserRepository;
import com.ferreteriavm.api.exchangerate.ExchangeRateRepository;
import com.ferreteriavm.api.paymentmethod.PaymentMethod;
import com.ferreteriavm.api.paymentmethod.PaymentMethodRepository;
import com.ferreteriavm.api.settings.SystemSettingRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class FlywaySeedVerificationTest {

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PaymentMethodRepository paymentMethodRepository;

    @Autowired
    private ExchangeRateRepository exchangeRateRepository;

    @Autowired
    private SystemSettingRepository systemSettingRepository;

    @Test
    void initialMigrationSeedsRolesUsersPaymentMethodsRateAndSettings() {
        assertThat(roleRepository.findByName("ADMIN")).isPresent();
        assertThat(roleRepository.findByName("OPERATOR")).isPresent();

        assertThat(userRepository.findByUsernameIgnoreCase("admin"))
                .isPresent()
                .get()
                .satisfies(u -> assertThat(u.getRole().getName()).isEqualTo("ADMIN"));
        assertThat(userRepository.findByUsernameIgnoreCase("operador"))
                .isPresent()
                .get()
                .satisfies(u -> assertThat(u.getRole().getName()).isEqualTo("OPERATOR"));

        List<PaymentMethod> methods = paymentMethodRepository.findByActiveTrueOrderByIdAsc();
        assertThat(methods).hasSize(6);
        Map<String, String> byName = methods.stream()
                .collect(Collectors.toMap(PaymentMethod::getName, PaymentMethod::getCurrency));
        assertThat(byName).containsExactlyInAnyOrderEntriesOf(Map.of(
                "Zelle", "USD",
                "Binance", "USD",
                "Efectivo USD", "USD",
                "Punto de Venta", "VES",
                "Transferencia VES", "VES",
                "Efectivo VES", "VES"));

        assertThat(exchangeRateRepository.findTopByOrderByRecordedAtDescIdDesc())
                .isPresent()
                .get()
                .satisfies(r -> assertThat(r.getRateVesPerUsd())
                        .isEqualByComparingTo(new BigDecimal("60.0000")));

        assertThat(systemSettingRepository.findBySettingKey("company_name"))
                .isPresent()
                .get()
                .satisfies(s -> assertThat(s.getSettingValue()).isEqualTo("Ferretería V&M"));
        assertThat(systemSettingRepository.findBySettingKey("company_slogan"))
                .isPresent()
                .get()
                .satisfies(s -> assertThat(s.getSettingValue()).isEqualTo("Construimos tus sueños"));
    }
}
