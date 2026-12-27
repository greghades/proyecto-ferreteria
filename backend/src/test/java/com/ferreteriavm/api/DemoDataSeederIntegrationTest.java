package com.ferreteriavm.api;

import static org.assertj.core.api.Assertions.assertThat;

import com.ferreteriavm.api.aiadmin.AdminNotificationRepository;
import com.ferreteriavm.api.aiadmin.WhatsappConversationRepository;
import com.ferreteriavm.api.ar.AccountReceivableRepository;
import com.ferreteriavm.api.ap.AccountPayableRepository;
import com.ferreteriavm.api.catalog.ProductRepository;
import com.ferreteriavm.api.config.DemoDataSeeder;
import com.ferreteriavm.api.customer.CustomerRepository;
import com.ferreteriavm.api.inventory.InventoryMovementRepository;
import com.ferreteriavm.api.inventory.ProductStock;
import com.ferreteriavm.api.inventory.ProductStockRepository;
import com.ferreteriavm.api.purchase.PurchaseRepository;
import com.ferreteriavm.api.sales.SaleRepository;
import com.ferreteriavm.api.supplier.SupplierRepository;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;

@SpringBootTest
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "app.demo.enabled=true",
        "spring.datasource.url=jdbc:h2:mem:ferreteria_demo_seeder_test;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1"
})
class DemoDataSeederIntegrationTest {

    @Autowired
    private DemoDataSeeder demoDataSeeder;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private ProductStockRepository productStockRepository;

    @Autowired
    private InventoryMovementRepository inventoryMovementRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private SupplierRepository supplierRepository;

    @Autowired
    private PurchaseRepository purchaseRepository;

    @Autowired
    private SaleRepository saleRepository;

    @Autowired
    private AccountReceivableRepository accountReceivableRepository;

    @Autowired
    private AccountPayableRepository accountPayableRepository;

    @Autowired
    private WhatsappConversationRepository conversationRepository;

    @Autowired
    private AdminNotificationRepository notificationRepository;

    @Test
    void seedsRealisticDataWithInvariantsAndIsIdempotent() {
        long productsCount = productRepository.count();
        long movementsCount = inventoryMovementRepository.count();
        long salesCount = saleRepository.count();
        long purchasesCount = purchaseRepository.count();
        long customersCount = customerRepository.count();
        long suppliersCount = supplierRepository.count();

        assertThat(productsCount).isGreaterThanOrEqualTo(12);
        assertThat(movementsCount).isGreaterThanOrEqualTo(productsCount);
        assertThat(salesCount).isGreaterThanOrEqualTo(3);
        assertThat(purchasesCount).isGreaterThanOrEqualTo(2);
        assertThat(customersCount).isGreaterThanOrEqualTo(3);
        assertThat(suppliersCount).isGreaterThanOrEqualTo(2);
        assertThat(accountReceivableRepository.count()).isGreaterThanOrEqualTo(1);
        assertThat(accountPayableRepository.count()).isGreaterThanOrEqualTo(1);
        assertThat(conversationRepository.count()).isGreaterThanOrEqualTo(2);
        assertThat(notificationRepository.count()).isGreaterThanOrEqualTo(2);

        List<ProductStock> allStock = productStockRepository.findAll();
        assertThat(allStock).isNotEmpty();
        assertThat(allStock).allSatisfy(s -> assertThat(s.getQuantityBase()).isGreaterThanOrEqualTo(BigDecimal.ZERO));

        // Verificar idempotencia estricta: segunda ejecución no inserta ni duplica nada
        boolean seededAgain = demoDataSeeder.seedIfEmpty();
        assertThat(seededAgain).isFalse();
        assertThat(productRepository.count()).isEqualTo(productsCount);
        assertThat(inventoryMovementRepository.count()).isEqualTo(movementsCount);
        assertThat(saleRepository.count()).isEqualTo(salesCount);
        assertThat(purchaseRepository.count()).isEqualTo(purchasesCount);
    }
}
