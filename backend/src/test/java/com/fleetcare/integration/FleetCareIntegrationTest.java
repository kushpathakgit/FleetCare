package com.fleetcare.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fleetcare.ai.ingestion.DocumentIngestionService;
import com.fleetcare.common.security.JwtService;
import com.fleetcare.common.security.Role;
import com.fleetcare.document.Document;
import com.fleetcare.document.DocumentCategory;
import com.fleetcare.document.DocumentRepository;
import com.fleetcare.document.DocumentStorageProvider;
import com.fleetcare.document.IngestionStatus;
import com.fleetcare.messaging.idempotency.IdempotentEventExecutor;
import com.fleetcare.messaging.outbox.OutboxEventRepository;
import com.fleetcare.messaging.outbox.OutboxPublisher;
import com.fleetcare.messaging.outbox.OutboxStatus;
import com.fleetcare.notification.Notification;
import com.fleetcare.notification.NotificationRepository;
import com.fleetcare.workorder.MaintenanceRecordRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.utility.DockerImageName;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End-to-end integration tests running against real PostgreSQL+pgvector, Redis, and Kafka containers.
 */
@SpringBootTest(properties = {
        "fleetcare.maintenance.scheduler-enabled=false",
        "fleetcare.kafka.outbox.enabled=false",
        "fleetcare.ai.enabled=false",
        "spring.ai.model.chat=google-genai",
        "spring.ai.google.genai.api-key=not-configured",
        "spring.ai.model.embedding=none",
        "spring.ai.model.embedding.text=google-genai",
        "spring.ai.google.genai.embedding.api-key=not-configured",
        "fleetcare.storage.provider=local",
        "fleetcare.storage.local-dir=./target/test-uploads"
})
@AutoConfigureMockMvc
@Testcontainers
class FleetCareIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>(
            DockerImageName.parse("pgvector/pgvector:pg16").asCompatibleSubstituteFor("postgres"))
            .withDatabaseName("fleetcare_test")
            .withUsername("fleetcare")
            .withPassword("fleetcare");

    @Container
    static GenericContainer<?> redis = new GenericContainer<>(DockerImageName.parse("redis:7.4-alpine"))
            .withExposedPorts(6379);

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("apache/kafka:3.9.0"))
            .withEnv("KAFKA_LISTENERS", "PLAINTEXT://:9092,BROKER://:9093,CONTROLLER://:9094");

    @DynamicPropertySource
    static void registerProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.data.redis.host", redis::getHost);
        registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired OutboxEventRepository outboxEventRepository;
    @Autowired MaintenanceRecordRepository maintenanceRecordRepository;
    @Autowired NotificationRepository notificationRepository;
    @Autowired IdempotentEventExecutor idempotentEventExecutor;
    @Autowired DocumentRepository documentRepository;
    @Autowired DocumentStorageProvider storageProvider;
    @Autowired DocumentIngestionService ingestionService;
    @Autowired com.fleetcare.ai.ingestion.DocumentChunkRepository chunkRepository;
    @Autowired JwtService jwtService;
    @Autowired org.springframework.kafka.core.KafkaTemplate<String, String> kafkaTemplate;
    @Autowired org.springframework.transaction.support.TransactionTemplate txTemplate;
    @Autowired io.micrometer.core.instrument.MeterRegistry meterRegistry;

    private JsonNode registerOrg(String email, String orgName) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of(
                "email", email,
                "password", "StrongPass123!",
                "fullName", "Admin " + orgName,
                "organizationName", orgName,
                "industry", "Logistics"
        ));
        MvcResult res = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString());
    }

    private String login(String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(Map.of("email", email, "password", password));
        MvcResult res = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void enforcesCrossTenantIsolationAndRoleBasedAccess() throws Exception {
        JsonNode orgA = registerOrg("admin-a@fleet.test", "Alpha Logistics");
        String tokenA = orgA.get("accessToken").asText();

        JsonNode orgB = registerOrg("admin-b@fleet.test", "Beta Transport");
        String tokenB = orgB.get("accessToken").asText();

        // Org A creates a vehicle
        MvcResult vehRes = mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "vin": "ALPHAVIN000000001",
                                  "registrationNumber": "MH-01-AA-1001",
                                  "make": "Tata",
                                  "model": "Prima",
                                  "category": "TRUCK",
                                  "manufacturingYear": 2024,
                                  "fuelType": "DIESEL",
                                  "currentOdometerKm": 15000
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn();
        String vehicleIdA = objectMapper.readTree(vehRes.getResponse().getContentAsString()).get("id").asText();

        // Org B MUST NOT read or delete Org A's vehicle
        mockMvc.perform(get("/api/v1/vehicles/" + vehicleIdA)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/v1/vehicles/" + vehicleIdA)
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Org A invites a TECHNICIAN
        mockMvc.perform(post("/api/v1/organization/members")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "tech-a@fleet.test",
                                  "fullName": "Tech One",
                                  "temporaryPassword": "TechPassword1!",
                                  "role": "TECHNICIAN"
                                }
                                """))
                .andExpect(status().isCreated());

        String techToken = login("tech-a@fleet.test", "TechPassword1!");

        // TECHNICIAN cannot create or delete vehicles -> 403 Forbidden
        mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + techToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "vin": "TECHVIN0000000002",
                                  "registrationNumber": "MH-01-AA-9999",
                                  "make": "Ashok",
                                  "model": "Dost",
                                  "manufacturingYear": 2024,
                                  "fuelType": "DIESEL",
                                  "currentOdometerKm": 100
                                }
                                """))
                .andExpect(status().isForbidden());

        // Expired JWT -> 401 Unauthorized
        JwtService expiredIssuer = new JwtService(
                "ZmxlZXRjYXJlLWRldi1vbmx5LWNoYW5nZS1pbi1wcm9kdWN0aW9uLXNlY3JldC1rZXktMjU2Yml0cy1taW5pbXVt", -5000, 60_000
        );
        String expired = expiredIssuer.generateAccessToken(UUID.randomUUID(), "x@y.com", "X", UUID.randomUUID(), Role.FLEET_ADMIN);
        mockMvc.perform(get("/api/v1/vehicles").header("Authorization", "Bearer " + expired))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fullWorkOrderLifecycleOptimisticLockingOutboxAndDashboardCache() throws Exception {
        JsonNode org = registerOrg("ops@fleet.test", "Gamma Freight");
        String token = org.get("accessToken").asText();
        UUID orgId = UUID.fromString(org.get("user").get("organizationId").asText());

        // Dashboard miss then hit via Redis
        mockMvc.perform(get("/api/v1/analytics/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cacheHit").value(false));
        mockMvc.perform(get("/api/v1/analytics/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cacheHit").value(true));

        // Create vehicle & technician
        String vehicleId = objectMapper.readTree(mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "vin": "GAMMAVIN000000001",
                                  "registrationNumber": "KA-01-GM-1001",
                                  "make": "Volvo",
                                  "model": "FH16",
                                  "category": "TRUCK",
                                  "manufacturingYear": 2023,
                                  "fuelType": "DIESEL",
                                  "currentOdometerKm": 50000
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        String techId = objectMapper.readTree(mockMvc.perform(post("/api/v1/technicians")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "employeeCode": "TECH-101",
                                  "fullName": "Ravi Kumar",
                                  "email": "ravi@gamma.test",
                                  "specialization": "BRAKES"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // Create work order -> evicts cache
        JsonNode woCreated = objectMapper.readTree(mockMvc.perform(post("/api/v1/work-orders")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vehicleId", vehicleId,
                                "title", "Brake Pad Replacement",
                                "priority", "HIGH"
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String woId = woCreated.get("id").asText();
        long v0 = woCreated.get("version").asLong();

        // Invalid transition CREATED -> COMPLETED returns 409 Conflict
        mockMvc.perform(post("/api/v1/work-orders/" + woId + "/transition")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"targetStatus": "IN_PROGRESS"}
                                """))
                .andExpect(status().isConflict());

        // Move CREATED -> TRIAGED
        JsonNode triaged = objectMapper.readTree(mockMvc.perform(post("/api/v1/work-orders/" + woId + "/transition")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("targetStatus", "TRIAGED", "version", v0))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        // Concurrent update using stale version v0 MUST fail with 409 Conflict
        mockMvc.perform(put("/api/v1/work-orders/" + woId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "title", "Stale edit",
                                "priority", "LOW",
                                "version", v0
                        ))))
                .andExpect(status().isConflict());

        // Assign technician (TRIAGED -> ASSIGNED)
        long v1 = triaged.get("version").asLong();
        JsonNode assigned = objectMapper.readTree(mockMvc.perform(post("/api/v1/work-orders/" + woId + "/assign")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("technicianId", techId, "version", v1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andReturn().getResponse().getContentAsString());

        // ASSIGNED -> IN_PROGRESS
        JsonNode inProgress = objectMapper.readTree(mockMvc.perform(post("/api/v1/work-orders/" + woId + "/transition")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "targetStatus", "IN_PROGRESS",
                                "version", assigned.get("version").asLong()
                        ))))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());

        // Complete work order atomically
        mockMvc.perform(post("/api/v1/work-orders/" + woId + "/complete")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "repairNotes", "Replaced front brake pads",
                                "odometerKm", 50120,
                                "actualCost", 450.50,
                                "version", inProgress.get("version").asLong()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        // Verify MaintenanceRecord created & outbox events pending
        assertTrue(maintenanceRecordRepository.findAll().stream()
                .anyMatch(r -> r.getWorkOrderId().toString().equals(woId)));
        assertTrue(outboxEventRepository.countByStatus(OutboxStatus.PENDING) >= 2);

        // Publish outbox batch to REAL Kafka container
        OutboxPublisher publisher = new OutboxPublisher(outboxEventRepository, kafkaTemplate, txTemplate, meterRegistry, 50, 3);
        int published = txTemplate.execute(s -> publisher.publishBatch());
        assertTrue(published >= 2);
        assertEquals(0, outboxEventRepository.countByStatus(OutboxStatus.PENDING));

        // Verify consumer idempotency: running same eventId twice produces only ONE notification
        UUID eventId = UUID.randomUUID();
        String uniqueTitle = "IdempotencyCheck-" + eventId;
        boolean first = idempotentEventExecutor.executeOnce(eventId, "test-consumer", "WORK_ORDER_COMPLETED", () ->
                notificationRepository.save(new Notification(orgId, null, "WORK_ORDER_COMPLETED", uniqueTitle, "Msg", "WORK_ORDER", UUID.fromString(woId))));
        boolean second = idempotentEventExecutor.executeOnce(eventId, "test-consumer", "WORK_ORDER_COMPLETED", () ->
                notificationRepository.save(new Notification(orgId, null, "WORK_ORDER_COMPLETED", uniqueTitle, "Msg", "WORK_ORDER", UUID.fromString(woId))));
        assertTrue(first);
        assertFalse(second);
        long matching = notificationRepository.findAll().stream()
                .filter(n -> uniqueTitle.equals(n.getTitle())).count();
        assertEquals(1, matching);
    }

    @Test
    void preventsDuplicatePreventiveWorkOrdersAndHandlesConcurrentOdometerUpdates() throws Exception {
        JsonNode org = registerOrg("maint@fleet.test", "Delta Fleet");
        String token = org.get("accessToken").asText();

        String vehicleId = objectMapper.readTree(mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "vin": "DELTAVIN000000001",
                                  "registrationNumber": "DL-01-DF-1001",
                                  "make": "BharatBenz",
                                  "model": "2823",
                                  "category": "TRUCK",
                                  "manufacturingYear": 2024,
                                  "fuelType": "DIESEL",
                                  "currentOdometerKm": 12000
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // Create plan due every 10,000 km -> already overdue at 12,000 km!
        mockMvc.perform(post("/api/v1/maintenance/plans")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "10k km Service",
                                  "category": "TRUCK",
                                  "intervalKm": 10000,
                                  "intervalMonths": 6,
                                  "priority": "HIGH"
                                }
                                """))
                .andExpect(status().isCreated());

        // First run creates 1 work order
        mockMvc.perform(post("/api/v1/maintenance/check").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workOrdersCreated").value(1))
                .andExpect(jsonPath("$.duplicateWorkOrdersSkipped").value(0));

        // Second run skips duplicate work order
        mockMvc.perform(post("/api/v1/maintenance/check").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.workOrdersCreated").value(0))
                .andExpect(jsonPath("$.duplicateWorkOrdersSkipped").value(1));

        // Concurrent odometer updates: race 5 ascending/conflicting readings under PESSIMISTIC_WRITE
        ExecutorService pool = Executors.newFixedThreadPool(5);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<Integer>> futures = new ArrayList<>();
        int[] readings = {12500, 13000, 14000, 12100, 13500};
        for (int reading : readings) {
            futures.add(pool.submit(() -> {
                start.await();
                return mockMvc.perform(post("/api/v1/vehicles/" + vehicleId + "/odometer")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"readingKm\": " + reading + ", \"source\": \"GPS\"}"))
                        .andReturn().getResponse().getStatus();
            }));
        }
        start.countDown();
        int maxAllowed = 0;
        for (Future<Integer> f : futures) {
            int code = f.get(10, TimeUnit.SECONDS);
            assertTrue(code == 201 || code == 400, "Expected 201 or 400, got " + code);
            if (code == 201) maxAllowed++;
        }
        pool.shutdown();
        assertTrue(maxAllowed >= 1);

        // Final odometer must equal the highest reading submitted (14000), never corrupted downward
        double finalOdo = objectMapper.readTree(mockMvc.perform(get("/api/v1/vehicles/" + vehicleId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("currentOdometerKm").asDouble();
        assertEquals(14000.0, finalOdo, 0.01);
    }

    @Test
    void handlesInvalidPdfIngestionGracefullyAndRefreshesTokens() throws Exception {
        JsonNode org = registerOrg("docs@fleet.test", "Epsilon Cargo");
        String token = org.get("accessToken").asText();
        String refreshToken = org.get("refreshToken").asText();
        UUID orgId = UUID.fromString(org.get("user").get("organizationId").asText());

        // Upload corrupt PDF bytes
        MockMultipartFile corruptPdf = new MockMultipartFile(
                "file", "broken.pdf", "application/pdf",
                "NOT-A-VALID-PDF-CONTENT".getBytes(StandardCharsets.UTF_8)
        );
        String docId = objectMapper.readTree(mockMvc.perform(multipart("/api/v1/documents")
                        .file(corruptPdf)
                        .param("title", "Corrupt Manual")
                        .param("category", "MANUAL")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ingestionStatus").value("PENDING"))
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // Trigger ingestion directly -> must mark FAILED without throwing
        ingestionService.ingestDocument(orgId, UUID.fromString(docId));
        Document doc = documentRepository.findById(UUID.fromString(docId)).orElseThrow();
        assertEquals(IngestionStatus.FAILED, doc.getIngestionStatus());
        assertNotNull(doc.getIngestionError());

        // Refresh token rotation: first refresh succeeds, replaying old refresh token returns 401
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        mockMvc.perform(post("/api/v1/auth/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", refreshToken))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void exercisesInspectionsTechniciansNotificationsDocumentsOrgAndPgVectorTenantIsolation() throws Exception {
        JsonNode org = registerOrg("workflow@fleet.test", "Omega Fleet");
        String token = org.get("accessToken").asText();
        UUID orgId = UUID.fromString(org.get("user").get("organizationId").asText());

        // Organization & profile endpoints
        mockMvc.perform(get("/api/v1/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("workflow@fleet.test"));
        mockMvc.perform(get("/api/v1/organization").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/organization")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Omega Fleet Updated", "industry": "Cold Chain"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Omega Fleet Updated"));
        mockMvc.perform(get("/api/v1/organization/members").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Vehicle create, list (with filters/pagination), update, odometer history
        JsonNode vCreated = objectMapper.readTree(mockMvc.perform(post("/api/v1/vehicles")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "vin": "OMEGAVIN000000001",
                                  "registrationNumber": "TN-01-OM-2002",
                                  "make": "Eicher",
                                  "model": "Pro 3015",
                                  "category": "VAN",
                                  "manufacturingYear": 2024,
                                  "fuelType": "CNG",
                                  "currentOdometerKm": 5000
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String vehicleId = vCreated.get("id").asText();

        mockMvc.perform(get("/api/v1/vehicles?query=Eicher&status=ACTIVE&fuelType=CNG&category=VAN&sortBy=make&sortDir=asc&page=0&size=10")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));

        mockMvc.perform(put("/api/v1/vehicles/" + vehicleId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "registrationNumber", "TN-01-OM-2002",
                                "make", "Eicher",
                                "model", "Pro 3015 XP",
                                "category", "VAN",
                                "manufacturingYear", 2024,
                                "fuelType", "CNG",
                                "status", "ACTIVE",
                                "version", vCreated.get("version").asLong()
                        ))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.model").value("Pro 3015 XP"));

        mockMvc.perform(get("/api/v1/vehicles/" + vehicleId + "/odometer").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Technician create, update, list, assignments, assigned WOs
        String techId = objectMapper.readTree(mockMvc.perform(post("/api/v1/technicians")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeCode": "OM-T1", "fullName": "Priya Nair", "email": "priya@omega.test", "specialization": "ENGINE"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(put("/api/v1/technicians/" + techId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName": "Priya Nair", "email": "priya@omega.test", "specialization": "EV", "active": true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.specialization").value("EV"));
        mockMvc.perform(get("/api/v1/technicians/" + techId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/technicians/" + techId + "/assignments").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/technicians/" + techId + "/work-orders").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Inspection create, list, get, submit with auto follow-up work order
        String inspId = objectMapper.readTree(mockMvc.perform(post("/api/v1/inspections")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "vehicleId", vehicleId,
                                "overallCondition", "CRITICAL",
                                "observations", "Brake pads worn badly and steering vibration.",
                                "odometerKm", 5200,
                                "defects", List.of(Map.of("component", "Brakes", "severity", "CRITICAL", "description", "Pads below 2mm"))
                        ))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(get("/api/v1/inspections").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(get("/api/v1/inspections/" + inspId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
        JsonNode submitted = objectMapper.readTree(mockMvc.perform(post("/api/v1/inspections/" + inspId + "/submit")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"createFollowUpWorkOrder\": true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andReturn().getResponse().getContentAsString());
        assertFalse(submitted.get("followUpWorkOrderId").asText().isBlank());
        String woId = submitted.get("followUpWorkOrderId").asText();

        // Work order search, detail, add part, maintenance history
        mockMvc.perform(get("/api/v1/work-orders?query=Follow-up&priority=CRITICAL").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
        mockMvc.perform(post("/api/v1/work-orders/" + woId + "/parts")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"partName": "Brake Pad Kit", "partNumber": "BP-42", "quantity": 2, "unitCost": 75.00}
                                """))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/work-orders/" + woId).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parts[0].lineTotal").value(150.0));
        mockMvc.perform(get("/api/v1/work-orders/maintenance-history").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());

        // Document list, download, download-url, delete
        MockMultipartFile txtFile = new MockMultipartFile("file", "notes.txt", "text/plain", "Inspection notes".getBytes(StandardCharsets.UTF_8));
        String docId = objectMapper.readTree(mockMvc.perform(multipart("/api/v1/documents")
                        .file(txtFile).param("title", "Notes").param("category", "OTHER")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();
        mockMvc.perform(get("/api/v1/documents").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/documents/" + docId + "/download").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/documents/" + docId + "/download-url").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/documents/" + docId).header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());

        // Notifications list, unread-count, mark-all-read
        mockMvc.perform(get("/api/v1/notifications").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/notifications/unread-count").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/notifications/mark-all-read").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        // Maintenance plans list & schedules list
        mockMvc.perform(get("/api/v1/maintenance/plans").header("Authorization", "Bearer " + token)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/maintenance/schedules").header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        // AI status endpoint works cleanly when disabled; summarize/ask return 503
        mockMvc.perform(get("/api/v1/ai/status").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));
        mockMvc.perform(post("/api/v1/ai/inspections/summarize")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"observations\": \"Brake pads squealing badly\"}"))
                .andExpect(status().isServiceUnavailable());
        mockMvc.perform(post("/api/v1/ai/assistant/ask")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"question\": \"What is the brake interval?\"}"))
                .andExpect(status().isServiceUnavailable());

        // Verify real pgvector tenant isolation in SQL
        MockMultipartFile manualPdf = new MockMultipartFile("file", "manual.pdf", "application/pdf", "stub".getBytes(StandardCharsets.UTF_8));
        String manualDocId = objectMapper.readTree(mockMvc.perform(multipart("/api/v1/documents")
                        .file(manualPdf).param("title", "Brake Manual").param("category", "MANUAL")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        float[] emb = new float[1536];
        emb[0] = 1.0f;
        chunkRepository.insertChunk(orgId, UUID.fromString(manualDocId), 4, 0,
                "Inspect brake pads every 10,000 km.", emb);

        var orgAResults = chunkRepository.findSimilarChunks(orgId, emb, 5, 0.5);
        assertEquals(1, orgAResults.size());
        assertEquals(4, orgAResults.get(0).pageNumber());
        assertTrue(orgAResults.get(0).similarity() > 0.99);

        var otherOrgResults = chunkRepository.findSimilarChunks(UUID.randomUUID(), emb, 5, 0.0);
        assertTrue(otherOrgResults.isEmpty(), "Cross-tenant pgvector search MUST return zero chunks");

        // Logout revokes refresh token
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("refreshToken", org.get("refreshToken").asText()))))
                .andExpect(status().isNoContent());
    }
}
