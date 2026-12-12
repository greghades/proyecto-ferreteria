package com.ferreteriavm.api.customer;

import com.ferreteriavm.api.audit.AuditService;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import com.ferreteriavm.api.customer.dto.CustomerRequest;
import com.ferreteriavm.api.customer.dto.CustomerResponse;
import com.ferreteriavm.api.security.AuthenticatedUser;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final AuditService auditService;

    public CustomerService(CustomerRepository customerRepository, AuditService auditService) {
        this.customerRepository = customerRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> search(String q, boolean includeInactive) {
        String normalizedQ = q != null ? q.trim() : null;
        return customerRepository.search(normalizedQ, includeInactive).stream()
                .map(CustomerResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public CustomerResponse getById(Long id) {
        Customer customer = customerRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado: " + id));
        return CustomerResponse.from(customer);
    }

    @Transactional
    public CustomerResponse create(CustomerRequest request, AuthenticatedUser actor) {
        Customer saved = customerRepository.save(new Customer(
                request.name().trim(),
                trimToNull(request.documentId()),
                trimToNull(request.phone()),
                trimToNull(request.email()),
                trimToNull(request.address()),
                trimToNull(request.notes())));

        auditService.log(
                actor.getId(),
                "CUSTOMER",
                saved.getId(),
                "CREATE_CUSTOMER",
                null,
                auditSnapshot(saved),
                "Creación de cliente " + saved.getName());

        return CustomerResponse.from(saved);
    }

    @Transactional
    public CustomerResponse update(Long id, CustomerRequest request, AuthenticatedUser actor) {
        Customer customer = customerRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado: " + id));

        Map<String, Object> oldValues = auditSnapshot(customer);
        customer.update(
                request.name().trim(),
                trimToNull(request.documentId()),
                trimToNull(request.phone()),
                trimToNull(request.email()),
                trimToNull(request.address()),
                trimToNull(request.notes()));
        Customer saved = customerRepository.save(customer);

        auditService.log(
                actor.getId(),
                "CUSTOMER",
                saved.getId(),
                "UPDATE_CUSTOMER",
                oldValues,
                auditSnapshot(saved),
                "Actualización de cliente " + saved.getName());

        return CustomerResponse.from(saved);
    }

    @Transactional
    public CustomerResponse updateStatus(Long id, boolean active, AuthenticatedUser actor) {
        Customer customer = customerRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Cliente no encontrado: " + id));

        boolean previous = customer.isActive();
        customer.setActive(active);
        Customer saved = customerRepository.save(customer);

        auditService.log(
                actor.getId(),
                "CUSTOMER",
                saved.getId(),
                active ? "ACTIVATE_CUSTOMER" : "DEACTIVATE_CUSTOMER",
                Map.of("active", previous),
                Map.of("active", active),
                (active ? "Activación" : "Desactivación") + " de cliente " + saved.getName());

        return CustomerResponse.from(saved);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Map<String, Object> auditSnapshot(Customer c) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", c.getName());
        map.put("documentId", c.getDocumentId());
        map.put("phone", c.getPhone());
        map.put("email", c.getEmail());
        map.put("active", c.isActive());
        return map;
    }
}
