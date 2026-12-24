package com.ferreteriavm.api.agent;

import com.ferreteriavm.api.agent.dto.AgentAdminSummaryDto;
import com.ferreteriavm.api.agent.dto.AgentNotificationRequest;
import com.ferreteriavm.api.agent.dto.AgentNotificationResponse;
import com.ferreteriavm.api.agent.dto.AgentProductDto;
import com.ferreteriavm.api.agent.dto.AgentQuoteRequest;
import com.ferreteriavm.api.agent.dto.AgentQuoteResponse;
import com.ferreteriavm.api.agent.dto.AgentRateDto;
import com.ferreteriavm.api.agent.dto.AgentWhatsappMessageRequest;
import com.ferreteriavm.api.agent.dto.AgentWhatsappMessageResponse;
import com.ferreteriavm.api.aiadmin.AdminNotification;
import com.ferreteriavm.api.aiadmin.AdminNotificationRepository;
import com.ferreteriavm.api.aiadmin.ConversationStatus;
import com.ferreteriavm.api.aiadmin.NotificationSeverity;
import com.ferreteriavm.api.aiadmin.NotificationType;
import com.ferreteriavm.api.aiadmin.WhatsappConversation;
import com.ferreteriavm.api.aiadmin.WhatsappConversationRepository;
import com.ferreteriavm.api.aiadmin.WhatsappMessage;
import com.ferreteriavm.api.aiadmin.WhatsappMessageRepository;
import com.ferreteriavm.api.ap.AccountPayableRepository;
import com.ferreteriavm.api.ap.AccountPayableStatus;
import com.ferreteriavm.api.ar.AccountReceivableRepository;
import com.ferreteriavm.api.ar.AccountReceivableStatus;
import com.ferreteriavm.api.catalog.ProductService;
import com.ferreteriavm.api.catalog.dto.ProductResponse;
import com.ferreteriavm.api.exchangerate.ExchangeRateService;
import com.ferreteriavm.api.exchangerate.dto.ExchangeRateResponse;
import com.ferreteriavm.api.sales.CashSummaryService;
import com.ferreteriavm.api.sales.dto.CashDailySummaryResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Servicio para el agente IA (n8n).
 * Nunca expone costos ni modifica inventario o caja.
 */
@Service
@Transactional(readOnly = true)
public class AgentService {

    private final ProductService productService;
    private final ExchangeRateService exchangeRateService;
    private final CashSummaryService cashSummaryService;
    private final AccountReceivableRepository accountReceivableRepository;
    private final AccountPayableRepository accountPayableRepository;
    private final WhatsappConversationRepository conversationRepository;
    private final WhatsappMessageRepository messageRepository;
    private final AdminNotificationRepository notificationRepository;

    public AgentService(
            ProductService productService,
            ExchangeRateService exchangeRateService,
            CashSummaryService cashSummaryService,
            AccountReceivableRepository accountReceivableRepository,
            AccountPayableRepository accountPayableRepository,
            WhatsappConversationRepository conversationRepository,
            WhatsappMessageRepository messageRepository,
            AdminNotificationRepository notificationRepository) {
        this.productService = productService;
        this.exchangeRateService = exchangeRateService;
        this.cashSummaryService = cashSummaryService;
        this.accountReceivableRepository = accountReceivableRepository;
        this.accountPayableRepository = accountPayableRepository;
        this.conversationRepository = conversationRepository;
        this.messageRepository = messageRepository;
        this.notificationRepository = notificationRepository;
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

    public AgentAdminSummaryDto getAdminSummary() {
        LocalDate today = LocalDate.now();
        BigDecimal rate = exchangeRateService.getCurrentRate().rateVesPerUsd();
        CashDailySummaryResponse daily = cashSummaryService.getDailySummary(today);

        List<ProductResponse> lowStockAll =
                productService.listProducts(null, null, true, null, false, false);
        List<AgentAdminSummaryDto.LowStockItem> lowStockTop = lowStockAll.stream()
                .limit(10)
                .map(
                        p -> new AgentAdminSummaryDto.LowStockItem(
                                p.id(),
                                p.code(),
                                p.name(),
                                p.currentStock(),
                                p.minimumStock(),
                                p.baseUnitName()))
                .toList();

        int overdueAr =
                accountReceivableRepository.search(null, null, null, null, true, today).size();
        int unpaidAr =
                accountReceivableRepository
                        .search(null, null, AccountReceivableStatus.UNPAID, null, false, today)
                        .size();
        int partialAr =
                accountReceivableRepository
                        .search(
                                null,
                                null,
                                AccountReceivableStatus.PARTIALLY_PAID,
                                null,
                                false,
                                today)
                        .size();

        LocalDate dueSoonLimit = today.plusDays(7);
        int overdueAp =
                accountPayableRepository
                        .search(null, null, null, null, true, false, today, dueSoonLimit)
                        .size();
        int dueSoonAp =
                accountPayableRepository
                        .search(null, null, null, null, false, true, today, dueSoonLimit)
                        .size();

        return new AgentAdminSummaryDto(
                today,
                rate,
                daily.confirmedSalesCount(),
                daily.totalSalesUsd(),
                daily.totalSalesVes(),
                lowStockAll.size(),
                lowStockTop,
                overdueAr,
                unpaidAr + partialAr,
                overdueAp,
                dueSoonAp);
    }

    @Transactional
    public AgentWhatsappMessageResponse recordWhatsappMessage(AgentWhatsappMessageRequest request) {
        String jid = request.remoteJid().trim();
        WhatsappConversation conv =
                conversationRepository
                        .findByRemoteJid(jid)
                        .orElseGet(
                                () -> {
                                    WhatsappConversation c = new WhatsappConversation();
                                    c.setRemoteJid(jid);
                                    return c;
                                });

        if (request.contactName() != null && !request.contactName().isBlank()) {
            conv.setContactName(request.contactName().trim());
        }
        if (request.instanceName() != null && !request.instanceName().isBlank()) {
            conv.setInstanceName(request.instanceName().trim());
        }

        if (request.escalateToHuman() && conv.getStatus() != ConversationStatus.HUMAN_HANDLING) {
            conv.setStatus(ConversationStatus.NEEDS_HUMAN);
        } else if (conv.getStatus() == ConversationStatus.CLOSED) {
            conv.setStatus(ConversationStatus.BOT_ACTIVE);
        }

        Instant now = Instant.now();
        String body = request.body().trim();
        conv.setLastMessagePreview(body.length() > 160 ? body.substring(0, 160) : body);
        conv.setLastMessageAt(now);
        conv.setUpdatedAt(now);
        conv = conversationRepository.save(conv);

        WhatsappMessage msg = new WhatsappMessage();
        msg.setConversation(conv);
        msg.setSenderRole(request.senderRole());
        msg.setBody(body);
        msg.setExternalId(request.externalId());
        msg = messageRepository.save(msg);

        if (request.escalateToHuman()) {
            String contactLabel =
                    conv.getContactName() != null ? conv.getContactName() : conv.getRemoteJid();
            createNotificationInternal(
                    NotificationType.WHATSAPP_ESCALATION,
                    NotificationSeverity.WARNING,
                    "Escalamiento WhatsApp: " + contactLabel,
                    "Cliente solicita atención humana: " + conv.getLastMessagePreview(),
                    "WA_ESCALATION:" + conv.getId(),
                    conv.getId());
        }

        return new AgentWhatsappMessageResponse(
                conv.getId(),
                msg.getId(),
                conv.getStatus(),
                conv.getStatus() == ConversationStatus.HUMAN_HANDLING);
    }

    @Transactional
    public AgentNotificationResponse createNotification(AgentNotificationRequest request) {
        return createNotificationInternal(
                request.type(),
                request.severity() != null ? request.severity() : NotificationSeverity.INFO,
                request.title().trim(),
                request.message().trim(),
                request.dedupeKey(),
                request.referenceId());
    }

    private AgentNotificationResponse createNotificationInternal(
            NotificationType type,
            NotificationSeverity severity,
            String title,
            String message,
            String dedupeKey,
            Long referenceId) {
        if (dedupeKey != null
                && !dedupeKey.isBlank()
                && notificationRepository.existsByDedupeKeyAndReadFalse(dedupeKey.trim())) {
            return new AgentNotificationResponse(null, false);
        }

        AdminNotification notification = new AdminNotification();
        notification.setType(type);
        notification.setSeverity(severity);
        notification.setTitle(title);
        notification.setMessage(message);
        notification.setDedupeKey(
                dedupeKey != null && !dedupeKey.isBlank() ? dedupeKey.trim() : null);
        notification.setReferenceId(referenceId);
        notification = notificationRepository.save(notification);
        return new AgentNotificationResponse(notification.getId(), true);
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
