package com.fleetcare.notification;

import com.fleetcare.common.exception.ResourceNotFoundException;
import com.fleetcare.common.security.TenantContext;
import com.fleetcare.common.util.PageResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Service
class NotificationService {

    private final NotificationRepository notificationRepository;

    NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional(readOnly = true)
    PageResponse<NotificationResponse> list(int page, int size) {
        UUID orgId = TenantContext.currentOrgId();
        return PageResponse.from(
                notificationRepository.findByOrganizationIdOrderByCreatedAtDesc(
                        orgId, PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100))),
                NotificationResponse::from
        );
    }

    @Transactional(readOnly = true)
    long unreadCount() {
        return notificationRepository.countByOrganizationIdAndReadFlagFalse(TenantContext.currentOrgId());
    }

    @Transactional
    NotificationResponse markRead(UUID id) {
        UUID orgId = TenantContext.currentOrgId();
        Notification n = notificationRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        n.markRead();
        return NotificationResponse.from(notificationRepository.save(n));
    }

    @Transactional
    int markAllRead() {
        return notificationRepository.markAllReadForOrganization(TenantContext.currentOrgId());
    }

    public record NotificationResponse(
            UUID id, String type, String title, String message,
            String referenceType, UUID referenceId, boolean read, Instant createdAt
    ) {
        static NotificationResponse from(Notification n) {
            return new NotificationResponse(n.getId(), n.getType(), n.getTitle(), n.getMessage(),
                    n.getReferenceType(), n.getReferenceId(), n.isReadFlag(), n.getCreatedAt());
        }
    }
}

@RestController
@RequestMapping("/api/v1/notifications")
class NotificationController {

    private final NotificationService notificationService;

    NotificationController(NotificationService notificationService) {
        this.notificationService = notificationService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<NotificationService.NotificationResponse>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(notificationService.list(page, size));
    }

    @GetMapping("/unread-count")
    public ResponseEntity<Map<String, Long>> unreadCount() {
        return ResponseEntity.ok(Map.of("unreadCount", notificationService.unreadCount()));
    }

    @PatchMapping("/{id}/read")
    public ResponseEntity<NotificationService.NotificationResponse> markRead(@PathVariable UUID id) {
        return ResponseEntity.ok(notificationService.markRead(id));
    }

    @PostMapping("/mark-all-read")
    public ResponseEntity<Map<String, Integer>> markAllRead() {
        return ResponseEntity.ok(Map.of("updated", notificationService.markAllRead()));
    }
}
