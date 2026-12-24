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
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/agent")
public class AgentController {

    private final AgentService agentService;

    public AgentController(AgentService agentService) {
        this.agentService = agentService;
    }

    @GetMapping("/products")
    public List<AgentProductDto> searchProducts(
            @RequestParam(name = "q", required = false) String q) {
        return agentService.searchProducts(q);
    }

    @GetMapping("/rate")
    public AgentRateDto getCurrentRate() {
        return agentService.getCurrentRate();
    }

    @PostMapping("/quote")
    public AgentQuoteResponse calculateQuote(@Valid @RequestBody AgentQuoteRequest request) {
        return agentService.calculateQuote(request);
    }

    @GetMapping("/admin-summary")
    public AgentAdminSummaryDto getAdminSummary() {
        return agentService.getAdminSummary();
    }

    @PostMapping("/whatsapp/messages")
    public AgentWhatsappMessageResponse recordWhatsappMessage(
            @Valid @RequestBody AgentWhatsappMessageRequest request) {
        return agentService.recordWhatsappMessage(request);
    }

    @PostMapping("/notifications")
    public AgentNotificationResponse createNotification(
            @Valid @RequestBody AgentNotificationRequest request) {
        return agentService.createNotification(request);
    }
}
