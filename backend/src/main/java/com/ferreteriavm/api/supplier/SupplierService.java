package com.ferreteriavm.api.supplier;

import com.ferreteriavm.api.audit.AuditService;
import com.ferreteriavm.api.common.ResourceNotFoundException;
import com.ferreteriavm.api.security.AuthenticatedUser;
import com.ferreteriavm.api.supplier.dto.SupplierRequest;
import com.ferreteriavm.api.supplier.dto.SupplierResponse;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupplierService {

    private final SupplierRepository supplierRepository;
    private final AuditService auditService;

    public SupplierService(SupplierRepository supplierRepository, AuditService auditService) {
        this.supplierRepository = supplierRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    public List<SupplierResponse> search(String q, boolean includeInactive) {
        String normalizedQ = q != null ? q.trim() : null;
        return supplierRepository.search(normalizedQ, includeInactive).stream()
                .map(SupplierResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public SupplierResponse getById(Long id) {
        Supplier supplier = supplierRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado: " + id));
        return SupplierResponse.from(supplier);
    }

    @Transactional
    public SupplierResponse create(SupplierRequest request, AuthenticatedUser actor) {
        Supplier saved = supplierRepository.save(new Supplier(
                request.name().trim(),
                trimToNull(request.documentId()),
                trimToNull(request.contactName()),
                trimToNull(request.phone()),
                trimToNull(request.email()),
                trimToNull(request.address()),
                trimToNull(request.notes())));

        auditService.log(
                actor.getId(),
                "SUPPLIER",
                saved.getId(),
                "CREATE_SUPPLIER",
                null,
                auditSnapshot(saved),
                "Creación de proveedor " + saved.getName());

        return SupplierResponse.from(saved);
    }

    @Transactional
    public SupplierResponse update(Long id, SupplierRequest request, AuthenticatedUser actor) {
        Supplier supplier = supplierRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado: " + id));

        Map<String, Object> oldValues = auditSnapshot(supplier);
        supplier.update(
                request.name().trim(),
                trimToNull(request.documentId()),
                trimToNull(request.contactName()),
                trimToNull(request.phone()),
                trimToNull(request.email()),
                trimToNull(request.address()),
                trimToNull(request.notes()));
        Supplier saved = supplierRepository.save(supplier);

        auditService.log(
                actor.getId(),
                "SUPPLIER",
                saved.getId(),
                "UPDATE_SUPPLIER",
                oldValues,
                auditSnapshot(saved),
                "Actualización de proveedor " + saved.getName());

        return SupplierResponse.from(saved);
    }

    @Transactional
    public SupplierResponse updateStatus(Long id, boolean active, AuthenticatedUser actor) {
        Supplier supplier = supplierRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Proveedor no encontrado: " + id));

        boolean previous = supplier.isActive();
        supplier.setActive(active);
        Supplier saved = supplierRepository.save(supplier);

        auditService.log(
                actor.getId(),
                "SUPPLIER",
                saved.getId(),
                active ? "ACTIVATE_SUPPLIER" : "DEACTIVATE_SUPPLIER",
                Map.of("active", previous),
                Map.of("active", active),
                (active ? "Activación" : "Desactivación") + " de proveedor " + saved.getName());

        return SupplierResponse.from(saved);
    }

    private String trimToNull(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private Map<String, Object> auditSnapshot(Supplier s) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("name", s.getName());
        map.put("documentId", s.getDocumentId());
        map.put("contactName", s.getContactName());
        map.put("phone", s.getPhone());
        map.put("email", s.getEmail());
        map.put("active", s.isActive());
        return map;
    }
}
