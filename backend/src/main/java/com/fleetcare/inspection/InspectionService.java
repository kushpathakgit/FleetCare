package com.fleetcare.inspection;

import com.fleetcare.common.audit.AuditService;
import com.fleetcare.common.exception.ConflictException;
import com.fleetcare.common.exception.ResourceNotFoundException;
import com.fleetcare.common.security.TenantContext;
import com.fleetcare.common.util.PageResponse;
import com.fleetcare.document.DocumentRepository;
import com.fleetcare.fleet.Vehicle;
import com.fleetcare.fleet.VehicleRepository;
import com.fleetcare.messaging.events.DomainEventTypes;
import com.fleetcare.messaging.outbox.OutboxService;
import com.fleetcare.workorder.WorkOrderPriority;
import com.fleetcare.workorder.WorkOrderService;
import com.fleetcare.workorder.WorkOrderSourceType;
import com.fleetcare.workorder.dto.WorkOrderDtos.CreateWorkOrderRequest;
import com.fleetcare.workorder.dto.WorkOrderDtos.WorkOrderResponse;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class InspectionService {

    private final InspectionReportRepository inspectionRepository;
    private final VehicleRepository vehicleRepository;
    private final DocumentRepository documentRepository;
    private final WorkOrderService workOrderService;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final String maintenanceTopic;

    public InspectionService(InspectionReportRepository inspectionRepository,
                             VehicleRepository vehicleRepository,
                             DocumentRepository documentRepository,
                             WorkOrderService workOrderService,
                             OutboxService outboxService,
                             AuditService auditService,
                             @Value("${fleetcare.kafka.topics.maintenance:fleetcare.maintenance}") String maintenanceTopic) {
        this.inspectionRepository = inspectionRepository;
        this.vehicleRepository = vehicleRepository;
        this.documentRepository = documentRepository;
        this.workOrderService = workOrderService;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.maintenanceTopic = maintenanceTopic;
    }

    @Transactional
    public InspectionResponse create(CreateInspectionRequest request) {
        UUID orgId = TenantContext.currentOrgId();
        UUID userId = TenantContext.currentUserId();

        Vehicle vehicle = vehicleRepository.findByIdAndOrganizationId(request.vehicleId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found in your organization"));

        if (request.attachmentDocumentId() != null
                && documentRepository.findByIdAndOrganizationIdAndActiveTrue(request.attachmentDocumentId(), orgId).isEmpty()) {
            throw new ResourceNotFoundException("Attachment document not found in your organization");
        }

        InspectionReport report = new InspectionReport(
                orgId, vehicle.getId(), userId, request.overallCondition(),
                request.observations(), request.odometerKm(), request.attachmentDocumentId()
        );
        if (request.defects() != null) {
            for (DefectRequest d : request.defects()) {
                report.addDefect(new InspectionDefect(d.component(), d.severity(), d.description()));
            }
        }
        InspectionReport saved = inspectionRepository.save(report);
        auditService.record(orgId, userId, "INSPECTION_CREATED", "INSPECTION", saved.getId(),
                Map.of("vehicleId", vehicle.getId().toString(), "condition", saved.getOverallCondition().name()));
        return toResponse(saved, vehicle);
    }

    @Transactional
    public InspectionResponse submit(UUID inspectionId, boolean createFollowUpWorkOrder) {
        UUID orgId = TenantContext.currentOrgId();
        UUID userId = TenantContext.currentUserId();

        InspectionReport report = inspectionRepository.findByIdAndOrganizationId(inspectionId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Inspection report not found"));
        if (report.getStatus() == InspectionReport.Status.SUBMITTED) {
            throw new ConflictException("Inspection report is already submitted");
        }

        Vehicle vehicle = vehicleRepository.findByIdAndOrganizationId(report.getVehicleId(), orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Vehicle not found"));

        report.setStatus(InspectionReport.Status.SUBMITTED);
        report.setSubmittedAt(Instant.now());

        boolean shouldGenerateWo = createFollowUpWorkOrder
                && report.getOverallCondition() != InspectionReport.Condition.GOOD;
        if (shouldGenerateWo) {
            WorkOrderPriority priority = report.getOverallCondition() == InspectionReport.Condition.CRITICAL
                    ? WorkOrderPriority.CRITICAL : WorkOrderPriority.HIGH;
            WorkOrderResponse wo = workOrderService.createInternal(orgId, userId, new CreateWorkOrderRequest(
                    vehicle.getId(), null,
                    "Inspection Follow-up: " + vehicle.getRegistrationNumber(),
                    "Generated from submitted inspection. Observations: " + report.getObservations(),
                    priority, WorkOrderSourceType.INSPECTION, null, null,
                    LocalDate.now().plusDays(priority == WorkOrderPriority.CRITICAL ? 1 : 5)
            ));
            report.setFollowUpWorkOrderId(wo.id());
        }

        InspectionReport saved = inspectionRepository.save(report);

        outboxService.enqueue(orgId, "INSPECTION", saved.getId(),
                DomainEventTypes.INSPECTION_SUBMITTED, maintenanceTopic,
                Map.of(
                        "inspectionId", saved.getId().toString(),
                        "vehicleId", vehicle.getId().toString(),
                        "vehicleRegistration", vehicle.getRegistrationNumber(),
                        "overallCondition", saved.getOverallCondition().name(),
                        "defectCount", saved.getDefects().size(),
                        "followUpWorkOrderId", saved.getFollowUpWorkOrderId() == null ? "" : saved.getFollowUpWorkOrderId().toString()
                ));

        return toResponse(saved, vehicle);
    }

    @Transactional(readOnly = true)
    public PageResponse<InspectionResponse> list(UUID vehicleId, int page, int size) {
        UUID orgId = TenantContext.currentOrgId();
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100));
        Page<InspectionReport> reports = vehicleId == null
                ? inspectionRepository.findByOrganizationIdOrderByCreatedAtDesc(orgId, pageable)
                : inspectionRepository.findByOrganizationIdAndVehicleIdOrderByCreatedAtDesc(orgId, vehicleId, pageable);
        return PageResponse.from(reports, r -> {
            Vehicle v = vehicleRepository.findByIdAndOrganizationId(r.getVehicleId(), orgId).orElse(null);
            return toResponse(r, v);
        });
    }

    @Transactional(readOnly = true)
    public InspectionResponse getById(UUID id) {
        UUID orgId = TenantContext.currentOrgId();
        InspectionReport report = inspectionRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Inspection report not found"));
        Vehicle v = vehicleRepository.findByIdAndOrganizationId(report.getVehicleId(), orgId).orElse(null);
        return toResponse(report, v);
    }

    @Transactional
    public void attachAiSummary(UUID inspectionId, String summaryJson, UUID reviewerUserId) {
        UUID orgId = TenantContext.currentOrgId();
        InspectionReport report = inspectionRepository.findByIdAndOrganizationId(inspectionId, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Inspection report not found"));
        report.setAiSummaryJson(summaryJson);
        report.setAiReviewedByUserId(reviewerUserId);
        inspectionRepository.save(report);
    }

    private InspectionResponse toResponse(InspectionReport r, Vehicle v) {
        List<DefectResponse> defects = r.getDefects().stream()
                .map(d -> new DefectResponse(d.getId(), d.getComponent(), d.getSeverity(), d.getDescription()))
                .toList();
        return new InspectionResponse(
                r.getId(), r.getVehicleId(),
                v == null ? "" : v.getRegistrationNumber(),
                v == null ? "" : (v.getMake() + " " + v.getModel()),
                r.getAttachmentDocumentId(), r.getFollowUpWorkOrderId(),
                r.getOverallCondition(), r.getStatus(), r.getObservations(),
                r.getOdometerKm(), r.getAiSummaryJson(), r.getSubmittedAt(),
                defects, r.getCreatedAt()
        );
    }

    public record DefectRequest(
            @NotBlank @Size(max = 100) String component,
            @NotNull InspectionDefect.Severity severity,
            @NotBlank @Size(max = 1000) String description
    ) {
    }

    public record CreateInspectionRequest(
            @NotNull UUID vehicleId,
            @NotNull InspectionReport.Condition overallCondition,
            @NotBlank @Size(max = 5000) String observations,
            @DecimalMin("0.0") BigDecimal odometerKm,
            UUID attachmentDocumentId,
            @Valid List<DefectRequest> defects
    ) {
    }

    public record SubmitInspectionRequest(boolean createFollowUpWorkOrder) {
    }

    public record DefectResponse(UUID id, String component, InspectionDefect.Severity severity, String description) {
    }

    public record InspectionResponse(
            UUID id, UUID vehicleId, String vehicleRegistration, String vehicleLabel,
            UUID attachmentDocumentId, UUID followUpWorkOrderId,
            InspectionReport.Condition overallCondition, InspectionReport.Status status,
            String observations, BigDecimal odometerKm, String aiSummaryJson,
            Instant submittedAt, List<DefectResponse> defects, Instant createdAt
    ) {
    }
}

@RestController
@RequestMapping("/api/v1/inspections")
class InspectionController {

    private final InspectionService inspectionService;

    InspectionController(InspectionService inspectionService) {
        this.inspectionService = inspectionService;
    }

    @GetMapping
    public ResponseEntity<PageResponse<InspectionService.InspectionResponse>> list(
            @RequestParam(required = false) UUID vehicleId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ResponseEntity.ok(inspectionService.list(vehicleId, page, size));
    }

    @GetMapping("/{id}")
    public ResponseEntity<InspectionService.InspectionResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(inspectionService.getById(id));
    }

    @PostMapping
    public ResponseEntity<InspectionService.InspectionResponse> create(
            @Valid @RequestBody InspectionService.CreateInspectionRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(inspectionService.create(request));
    }

    @PostMapping("/{id}/submit")
    public ResponseEntity<InspectionService.InspectionResponse> submit(
            @PathVariable UUID id,
            @RequestBody(required = false) InspectionService.SubmitInspectionRequest request) {
        boolean createWo = request != null && request.createFollowUpWorkOrder();
        return ResponseEntity.ok(inspectionService.submit(id, createWo));
    }
}
