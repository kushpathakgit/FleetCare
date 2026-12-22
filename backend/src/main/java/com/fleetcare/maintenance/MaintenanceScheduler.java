package com.fleetcare.maintenance;

import com.fleetcare.organization.Organization;
import com.fleetcare.organization.OrganizationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

@Component
@ConditionalOnProperty(name = "fleetcare.maintenance.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class MaintenanceScheduler {

    private static final Logger log = LoggerFactory.getLogger(MaintenanceScheduler.class);

    private final OrganizationRepository organizationRepository;
    private final MaintenanceEngineService maintenanceEngineService;

    public MaintenanceScheduler(OrganizationRepository organizationRepository,
                                MaintenanceEngineService maintenanceEngineService) {
        this.organizationRepository = organizationRepository;
        this.maintenanceEngineService = maintenanceEngineService;
    }

    @Scheduled(cron = "${fleetcare.maintenance.cron:0 0 * * * *}")
    public void runScheduledChecks() {
        LocalDate today = LocalDate.now();
        for (Organization org : organizationRepository.findAll()) {
            if (!org.isActive()) {
                continue;
            }
            try {
                var summary = maintenanceEngineService.runCheckForOrganization(org.getId(), null, today);
                log.info("Scheduled maintenance check for org={}: evaluated={}, due={}, overdue={}, created={}, skipped={}",
                        org.getId(), summary.evaluatedPairs(), summary.dueCount(), summary.overdueCount(),
                        summary.workOrdersCreated(), summary.duplicateWorkOrdersSkipped());
            } catch (Exception ex) {
                log.error("Scheduled maintenance check failed for org={}", org.getId(), ex);
            }
        }
    }
}
