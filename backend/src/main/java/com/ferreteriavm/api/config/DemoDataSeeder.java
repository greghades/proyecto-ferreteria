package com.ferreteriavm.api.config;

import com.ferreteriavm.api.aiadmin.AdminNotification;
import com.ferreteriavm.api.aiadmin.AdminNotificationRepository;
import com.ferreteriavm.api.aiadmin.ConversationStatus;
import com.ferreteriavm.api.aiadmin.MessageSenderRole;
import com.ferreteriavm.api.aiadmin.NotificationSeverity;
import com.ferreteriavm.api.aiadmin.NotificationType;
import com.ferreteriavm.api.aiadmin.WhatsappConversation;
import com.ferreteriavm.api.aiadmin.WhatsappConversationRepository;
import com.ferreteriavm.api.aiadmin.WhatsappMessage;
import com.ferreteriavm.api.aiadmin.WhatsappMessageRepository;
import com.ferreteriavm.api.auth.User;
import com.ferreteriavm.api.auth.UserRepository;
import com.ferreteriavm.api.catalog.Category;
import com.ferreteriavm.api.catalog.CategoryRepository;
import com.ferreteriavm.api.catalog.ProductRepository;
import com.ferreteriavm.api.catalog.ProductService;
import com.ferreteriavm.api.catalog.Unit;
import com.ferreteriavm.api.catalog.UnitRepository;
import com.ferreteriavm.api.catalog.dto.ProductRequest;
import com.ferreteriavm.api.catalog.dto.ProductResponse;
import com.ferreteriavm.api.customer.CustomerService;
import com.ferreteriavm.api.customer.dto.CustomerRequest;
import com.ferreteriavm.api.customer.dto.CustomerResponse;
import com.ferreteriavm.api.exchangerate.ExchangeRateRepository;
import com.ferreteriavm.api.inventory.InventoryService;
import com.ferreteriavm.api.inventory.MovementType;
import com.ferreteriavm.api.inventory.dto.ManualMovementRequest;
import com.ferreteriavm.api.paymentmethod.PaymentMethod;
import com.ferreteriavm.api.paymentmethod.PaymentMethodRepository;
import com.ferreteriavm.api.purchase.PurchaseCurrency;
import com.ferreteriavm.api.purchase.PurchaseService;
import com.ferreteriavm.api.purchase.dto.CreatePurchaseItemRequest;
import com.ferreteriavm.api.purchase.dto.CreatePurchaseRequest;
import com.ferreteriavm.api.sales.PaymentCondition;
import com.ferreteriavm.api.sales.SaleCurrency;
import com.ferreteriavm.api.sales.SaleService;
import com.ferreteriavm.api.sales.dto.CreateSaleItemRequest;
import com.ferreteriavm.api.sales.dto.CreateSalePaymentRequest;
import com.ferreteriavm.api.sales.dto.CreateSaleRequest;
import com.ferreteriavm.api.security.AuthenticatedUser;
import com.ferreteriavm.api.supplier.SupplierService;
import com.ferreteriavm.api.supplier.dto.SupplierRequest;
import com.ferreteriavm.api.supplier.dto.SupplierResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sembrador transaccional e idempotente para entornos de demostración (APP_DEMO_MODE=true).
 * Solo inserta datos si el catálogo está completamente vacío.
 */
@Component
@ConditionalOnProperty(prefix = "app.demo", name = "enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final UnitRepository unitRepository;
    private final UserRepository userRepository;
    private final PaymentMethodRepository paymentMethodRepository;
    private final ExchangeRateRepository exchangeRateRepository;
    private final ProductService productService;
    private final InventoryService inventoryService;
    private final CustomerService customerService;
    private final SupplierService supplierService;
    private final PurchaseService purchaseService;
    private final SaleService saleService;
    private final WhatsappConversationRepository conversationRepository;
    private final WhatsappMessageRepository messageRepository;
    private final AdminNotificationRepository notificationRepository;

    public DemoDataSeeder(
            ProductRepository productRepository,
            CategoryRepository categoryRepository,
            UnitRepository unitRepository,
            UserRepository userRepository,
            PaymentMethodRepository paymentMethodRepository,
            ExchangeRateRepository exchangeRateRepository,
            ProductService productService,
            InventoryService inventoryService,
            CustomerService customerService,
            SupplierService supplierService,
            PurchaseService purchaseService,
            SaleService saleService,
            WhatsappConversationRepository conversationRepository,
            WhatsappMessageRepository messageRepository,
            AdminNotificationRepository notificationRepository) {
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.unitRepository = unitRepository;
        this.userRepository = userRepository;
        this.paymentMethodRepository = paymentMethodRepository;
        this.exchangeRateRepository = exchangeRateRepository;
        this.productService = productService;
        this.inventoryService = inventoryService;
        this.customerService = customerService;
        this.supplierService = supplierService;
        this.purchaseService = purchaseService;
        this.saleService = saleService;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.notificationRepository = notificationRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedIfEmpty();
    }

    @Transactional
    public boolean seedIfEmpty() {
        if (productRepository.count() > 0) {
            log.info("DemoDataSeeder: catálogo no vacío ({} productos), omitiendo sembrado demo.", productRepository.count());
            return false;
        }

        User adminUser = userRepository.findByUsernameIgnoreCase("admin")
                .orElseThrow(() -> new IllegalStateException("Usuario admin requerido para DemoDataSeeder"));
        AuthenticatedUser actor = AuthenticatedUser.fromUser(adminUser);

        BigDecimal rateVesPerUsd = exchangeRateRepository.findTopByOrderByRecordedAtDescIdDesc()
                .map(r -> r.getRateVesPerUsd().setScale(4, RoundingMode.HALF_UP))
                .orElse(new BigDecimal("60.0000"));

        // Categorías y unidades existentes (creadas por Flyway V2/V8)
        Category catGeneral = findCategory("General");
        Category catTornilleria = findCategory("Tornillería");
        Category catElectrico = findCategory("Material eléctrico");
        Category catPlomeria = findCategory("Plomería");
        Category catHerramientas = findCategory("Herramientas");
        Category catPinturas = findCategory("Pinturas");

        Unit unitUnd = findUnit("Unidad");
        Unit unitMetro = findUnit("Metro");
        Unit unitKg = findUnit("Kilogramo");
        Unit unitGalon = findUnit("Galón");
        Unit unitSaco = findUnit("Saco");
        Unit unitRollo = findUnit("Rollo");

        // 1. Productos realistas de ferretería (con BigDecimal y ofertas en divisas)
        ProductResponse tornillo = createProductWithStock(
                actor, catTornilleria, unitUnd, "TOR-1001", "Tornillo drywall 1\" negro (caja 100u)",
                "2.500000", "40.0000", "3.5000", null, "10.0000", "45.0000");

        ProductResponse discoCorte = createProductWithStock(
                actor, catHerramientas, unitUnd, "HER-2001", "Disco de corte metal 4-1/2\" x 1mm",
                "1.100000", "45.4545", "1.6000", null, "15.0000", "60.0000");

        ProductResponse martillo = createProductWithStock(
                actor, catHerramientas, unitUnd, "HER-2002", "Martillo de uña 16 oz mango fibra",
                "6.000000", "50.0000", "9.0000", "8.0000", "5.0000", "14.0000");

        ProductResponse pinturaBlanca = createProductWithStock(
                actor, catPinturas, unitGalon, "PIN-3001", "Pintura caucho blanco mate Galón",
                "14.000000", "35.7143", "19.0000", "17.5000", "6.0000", "22.0000");

        ProductResponse brocha = createProductWithStock(
                actor, catPinturas, unitUnd, "PIN-3002", "Brocha profesional 3\" cerda natural",
                "2.200000", "50.0000", "3.3000", null, "10.0000", "8.0000"); // Stock bajo

        ProductResponse tuboPvc = createProductWithStock(
                actor, catPlomeria, unitUnd, "PLO-4001", "Tubo PVC presión 1/2\" x 3m",
                "3.400000", "38.2353", "4.7000", null, "12.0000", "36.0000");

        ProductResponse llavePaso = createProductWithStock(
                actor, catPlomeria, unitUnd, "PLO-4002", "Llave de paso esfera bronce 1/2\"",
                "4.500000", "44.4444", "6.5000", null, "8.0000", "4.0000"); // Stock bajo

        ProductResponse cableThw = createProductWithStock(
                actor, catElectrico, unitMetro, "ELE-5001", "Cable eléctrico THW #12 AWG cobre",
                "0.650000", "38.4615", "0.9000", null, "50.0000", "250.0000");

        ProductResponse bombilloLed = createProductWithStock(
                actor, catElectrico, unitUnd, "ELE-5002", "Bombillo LED 15W luz fría E27",
                "1.800000", "50.0000", "2.7000", "2.4000", "12.0000", "50.0000");

        ProductResponse breaker = createProductWithStock(
                actor, catElectrico, unitUnd, "ELE-5003", "Breaker termomagnético 1P 20A",
                "5.200000", "40.3846", "7.3000", null, "6.0000", "3.0000"); // Stock bajo

        ProductResponse cemento = createProductWithStock(
                actor, catGeneral, unitSaco, "CON-6001", "Cemento gris Portland tipo I (42.5 kg)",
                "7.800000", "28.2051", "10.0000", null, "20.0000", "80.0000");

        createProductWithStock(
                actor, catTornilleria, unitKg, "TOR-1002", "Clavos con cabeza 2-1/2\" para madera",
                "2.400000", "41.6667", "3.4000", null, "10.0000", "35.5000");

        createProductWithStock(
                actor, catPinturas, unitRollo, "PIN-3003", "Cinta tirro enmascarar 1\" x 40m",
                "1.250000", "44.0000", "1.8000", null, "10.0000", "28.0000");

        // 2. Clientes
        CustomerResponse custConstructora = customerService.create(
                new CustomerRequest(
                        "Constructora Andes C.A.",
                        "J-40123456-7",
                        "+58 414-5550101",
                        "compras@constructoraandes.example",
                        "Av. Principal Las Mercedes, Local 4",
                        "Cliente frecuente con línea de crédito aprobada"),
                actor);

        customerService.create(
                new CustomerRequest(
                        "Carlos Mendoza (Maestro de Obra)",
                        "V-18456789",
                        "+58 412-5550202",
                        "cmendoza@example.com",
                        "Sector Los Robles, Calle 3",
                        "Compra materiales de plomería y electricidad"),
                actor);

        customerService.create(
                new CustomerRequest(
                        "Inversiones El Taladro C.A.",
                        "J-30987654-1",
                        "+58 424-5550303",
                        "administracion@eltaladro.example",
                        "Zona Industrial Norte, Galpón 12",
                        "Retiros programados los martes y viernes"),
                actor);

        // 3. Proveedores
        SupplierResponse supDistribuidora = supplierService.create(
                new SupplierRequest(
                        "Distribuidora Ferretera Central C.A.",
                        "J-29111222-3",
                        "María López",
                        "+58 212-5550404",
                        "ventas@ferreteracentral.example",
                        "Av. Libertador, Galpón 7",
                        "Proveedor principal de herramientas y fijaciones"),
                actor);

        SupplierResponse supPinturas = supplierService.create(
                new SupplierRequest(
                        "ColorMax Pinturas & Químicos",
                        "J-31555666-8",
                        "José Ramírez",
                        "+58 212-5550505",
                        "pedidos@colormax.example",
                        "Parque Industrial La Urbina",
                        "Despacho en 24h, crédito a 15 días"),
                actor);

        // Métodos de pago seed de V1
        List<PaymentMethod> methods = paymentMethodRepository.findByActiveTrueOrderByIdAsc();
        PaymentMethod efectivoUsd = findPaymentMethod(methods, "Efectivo USD", "USD");
        PaymentMethod zelleUsd = findPaymentMethod(methods, "Zelle", "USD");
        PaymentMethod puntoVes = findPaymentMethod(methods, "Punto de Venta", "VES");

        // 4. Compras confirmadas (1 contado USD + 1 crédito CxP USD)
        purchaseService.create(
                new CreatePurchaseRequest(
                        supDistribuidora.id(),
                        LocalDate.now().minusDays(2),
                        "FAC-DEMO-0101",
                        PurchaseCurrency.USD,
                        PaymentCondition.CASH,
                        false,
                        null,
                        "Reposición inicial de discos y tornillería",
                        true,
                        efectivoUsd.getId(),
                        List.of(
                                new CreatePurchaseItemRequest(discoCorte.id(), null, new BigDecimal("20.0000"), new BigDecimal("1.1000")),
                                new CreatePurchaseItemRequest(tornillo.id(), null, new BigDecimal("10.0000"), new BigDecimal("2.5000")))),
                actor);

        purchaseService.create(
                new CreatePurchaseRequest(
                        supPinturas.id(),
                        LocalDate.now().minusDays(1),
                        "FAC-DEMO-0205",
                        PurchaseCurrency.USD,
                        PaymentCondition.CREDIT,
                        false,
                        LocalDate.now().plusDays(15),
                        "Compra a crédito para exhibición de pinturas",
                        true,
                        null,
                        List.of(
                                new CreatePurchaseItemRequest(pinturaBlanca.id(), null, new BigDecimal("6.0000"), new BigDecimal("14.0000")),
                                new CreatePurchaseItemRequest(brocha.id(), null, new BigDecimal("4.0000"), new BigDecimal("2.2000")))),
                actor);

        // 5. Ventas de muestra (1 contado USD, 1 pago mixto USD+VES, 1 crédito CxC moneda única USD)
        // 5a. Contado USD: 2 martillos en oferta ($8.00 c/u = $16.00) + 1 bombillo LED en oferta ($2.40) = $18.40
        BigDecimal sale1TotalUsd = new BigDecimal("18.40");
        saleService.createCashSale(
                new CreateSaleRequest(
                        List.of(
                                new CreateSaleItemRequest(martillo.id(), null, new BigDecimal("2.0000"), null),
                                new CreateSaleItemRequest(bombilloLed.id(), null, new BigDecimal("1.0000"), null)),
                        List.of(new CreateSalePaymentRequest(efectivoUsd.getId(), sale1TotalUsd, "EF-DEMO-01")),
                        PaymentCondition.CASH,
                        null,
                        null,
                        null),
                actor);

        // 5b. Pago mixto USD + VES: al incluir VES se aplica precio regular (sin oferta en divisas):
        //     1 pintura blanca ($19.00 regular) + 10m cable THW ($9.00) = $28.00
        BigDecimal mixedUsdPart = new BigDecimal("15.00");
        BigDecimal mixedRemainingUsd = new BigDecimal("28.00").subtract(mixedUsdPart);
        BigDecimal mixedVesPart = mixedRemainingUsd.multiply(rateVesPerUsd).setScale(2, RoundingMode.HALF_UP);
        saleService.createCashSale(
                new CreateSaleRequest(
                        List.of(
                                new CreateSaleItemRequest(pinturaBlanca.id(), null, new BigDecimal("1.0000"), null),
                                new CreateSaleItemRequest(cableThw.id(), null, new BigDecimal("10.0000"), null)),
                        List.of(
                                new CreateSalePaymentRequest(zelleUsd.getId(), mixedUsdPart, "ZEL-DEMO-8841"),
                                new CreateSalePaymentRequest(puntoVes.getId(), mixedVesPart, "POS-DEMO-1129")),
                        PaymentCondition.CASH,
                        null,
                        null,
                        null),
                actor);

        // 5c. Venta a crédito moneda única (USD) -> genera Cuenta por Cobrar
        saleService.createCashSale(
                new CreateSaleRequest(
                        List.of(
                                new CreateSaleItemRequest(cemento.id(), null, new BigDecimal("10.0000"), null),
                                new CreateSaleItemRequest(tuboPvc.id(), null, new BigDecimal("5.0000"), null)),
                        null,
                        PaymentCondition.CREDIT,
                        custConstructora.id(),
                        SaleCurrency.USD,
                        LocalDate.now().plusDays(10)),
                actor);

        // 6. Conversaciones WhatsApp demo + Notificaciones Admin (para vista /asistente)
        seedWhatsappAndNotifications(breaker, llavePaso);

        log.info("DemoDataSeeder: datos de demostración sembrados exitosamente (13 productos, 3 clientes, 2 proveedores, 2 compras, 3 ventas, 2 chats WA, 2 notificaciones).");
        return true;
    }

    private ProductResponse createProductWithStock(
            AuthenticatedUser actor,
            Category category,
            Unit unit,
            String code,
            String name,
            String costUsd,
            String markupPct,
            String salePriceUsd,
            String offerPriceUsd,
            String minStock,
            String initialStock) {
        ProductResponse product = productService.createProduct(
                new ProductRequest(
                        category.getId(),
                        unit.getId(),
                        code,
                        name,
                        new BigDecimal(costUsd),
                        new BigDecimal(markupPct),
                        new BigDecimal(salePriceUsd),
                        offerPriceUsd != null ? new BigDecimal(offerPriceUsd) : null,
                        new BigDecimal(minStock)),
                actor);

        inventoryService.recordManualMovement(
                new ManualMovementRequest(
                        product.id(),
                        MovementType.ENTRY,
                        null,
                        new BigDecimal(initialStock),
                        "Carga inicial de inventario demo",
                        "Sembrado automático APP_DEMO_MODE=true"),
                actor);
        return product;
    }

    private void seedWhatsappAndNotifications(ProductResponse breaker, ProductResponse llavePaso) {
        Instant now = Instant.now();

        WhatsappConversation conv1 = new WhatsappConversation();
        conv1.setRemoteJid("584145550101@s.whatsapp.net");
        conv1.setContactName("Constructora Andes C.A.");
        conv1.setStatus(ConversationStatus.NEEDS_HUMAN);
        conv1.setLastMessagePreview("Necesito cotizar 25 sacos de cemento y confirmar despacho hoy.");
        conv1.setLastMessageAt(now.minus(12, ChronoUnit.MINUTES));
        conv1.setUpdatedAt(now.minus(12, ChronoUnit.MINUTES));
        conv1 = conversationRepository.save(conv1);

        saveMessage(conv1, MessageSenderRole.USER, "Hola buenas tardes, ¿tienen cemento Portland disponible?", "demo-msg-1");
        saveMessage(conv1, MessageSenderRole.ASSISTANT, "¡Hola! Sí, contamos con Cemento gris Portland tipo I (42.5 kg) en stock. Su precio es $10.00 USD por saco.", "demo-msg-2");
        saveMessage(conv1, MessageSenderRole.USER, "Necesito cotizar 25 sacos de cemento y confirmar despacho hoy.", "demo-msg-3");

        WhatsappConversation conv2 = new WhatsappConversation();
        conv2.setRemoteJid("584125550202@s.whatsapp.net");
        conv2.setContactName("Carlos Mendoza");
        conv2.setStatus(ConversationStatus.BOT_ACTIVE);
        conv2.setLastMessagePreview("Gracias por la info, paso más tarde por el mostrador.");
        conv2.setLastMessageAt(now.minus(45, ChronoUnit.MINUTES));
        conv2.setUpdatedAt(now.minus(45, ChronoUnit.MINUTES));
        conv2 = conversationRepository.save(conv2);

        saveMessage(conv2, MessageSenderRole.USER, "¿Cuánto cuesta el galón de pintura blanca mate?", "demo-msg-4");
        saveMessage(conv2, MessageSenderRole.ASSISTANT, "La Pintura caucho blanco mate Galón está en oferta en divisas por $17.50 USD (precio regular $19.00 USD).", "demo-msg-5");
        saveMessage(conv2, MessageSenderRole.USER, "Gracias por la info, paso más tarde por el mostrador.", "demo-msg-6");

        AdminNotification n1 = new AdminNotification();
        n1.setType(NotificationType.WHATSAPP_ESCALATION);
        n1.setSeverity(NotificationSeverity.WARNING);
        n1.setTitle("Cliente requiere atención humana en WhatsApp");
        n1.setMessage("Constructora Andes C.A. solicita cotización por volumen y confirmación de despacho para 25 sacos de cemento.");
        n1.setDedupeKey("demo:wa:andes");
        n1.setReferenceId(conv1.getId());
        notificationRepository.save(n1);

        AdminNotification n2 = new AdminNotification();
        n2.setType(NotificationType.LOW_STOCK);
        n2.setSeverity(NotificationSeverity.CRITICAL);
        n2.setTitle("Stock bajo en productos críticos");
        n2.setMessage(String.format(
                "Los artículos %s (%s) y %s (%s) se encuentran por debajo del mínimo configurado.",
                breaker.name(), breaker.code(), llavePaso.name(), llavePaso.code()));
        n2.setDedupeKey("demo:low-stock:initial");
        n2.setReferenceId(breaker.id());
        notificationRepository.save(n2);
    }

    private void saveMessage(WhatsappConversation conv, MessageSenderRole role, String body, String externalId) {
        WhatsappMessage msg = new WhatsappMessage();
        msg.setConversation(conv);
        msg.setSenderRole(role);
        msg.setBody(body);
        msg.setExternalId(externalId);
        messageRepository.save(msg);
    }

    private Category findCategory(String name) {
        return categoryRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> categoryRepository.findAllByOrderByNameAsc().stream()
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException("No existen categorías base")));
    }

    private Unit findUnit(String name) {
        return unitRepository.findByNameIgnoreCase(name)
                .orElseGet(() -> unitRepository.findAllByOrderByNameAsc().stream()
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException("No existen unidades base")));
    }

    private PaymentMethod findPaymentMethod(List<PaymentMethod> methods, String preferredName, String currency) {
        return methods.stream()
                .filter(m -> m.getName().equalsIgnoreCase(preferredName))
                .findFirst()
                .orElseGet(() -> methods.stream()
                        .filter(m -> m.getCurrency().equalsIgnoreCase(currency))
                        .findFirst()
                        .orElseThrow(() -> new IllegalStateException("No existe método de pago activo para " + currency)));
    }
}
