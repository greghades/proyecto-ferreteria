package com.ferreteriavm.api.audit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;
    private final ObjectMapper objectMapper;

    public AuditService(AuditLogRepository auditLogRepository, ObjectMapper objectMapper) {
        this.auditLogRepository = auditLogRepository;
        this.objectMapper = objectMapper;
    }

    public AuditLog log(
            Long userId,
            String entityType,
            Long entityId,
            String action,
            Object oldValues,
            Object newValues,
            String reason) {
        AuditLog entry = new AuditLog(
                userId,
                entityType,
                entityId,
                action,
                serialize(oldValues),
                serialize(newValues),
                reason);
        return auditLogRepository.save(entry);
    }

    private String serialize(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String str) {
            return str;
        }
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return String.valueOf(value);
        }
    }
}
