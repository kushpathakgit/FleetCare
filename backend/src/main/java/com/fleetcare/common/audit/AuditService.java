package com.fleetcare.common.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public AuditService(AuditLogRepository auditLogRepository) {
        this.auditLogRepository = auditLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRED)
    public void record(UUID organizationId, UUID actorUserId, String action,
                       String entityType, UUID entityId, Map<String, Object> details) {
        auditLogRepository.save(new AuditLog(organizationId, actorUserId, action, entityType, entityId, details, null));
    }
}
