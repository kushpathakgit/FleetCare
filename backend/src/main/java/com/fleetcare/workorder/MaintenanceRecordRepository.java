package com.fleetcare.workorder;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface MaintenanceRecordRepository extends JpaRepository<MaintenanceRecord, UUID> {
    Page<MaintenanceRecord> findByOrganizationIdAndVehicleIdOrderByServiceDateDesc(
            UUID organizationId, UUID vehicleId, Pageable pageable
    );

    Page<MaintenanceRecord> findByOrganizationIdOrderByServiceDateDesc(UUID organizationId, Pageable pageable);

    @Query("""
            SELECT FUNCTION('to_char', m.serviceDate, 'YYYY-MM'), COUNT(m), COALESCE(SUM(m.totalCost), 0)
            FROM MaintenanceRecord m
            WHERE m.organizationId = :orgId AND m.serviceDate >= :sinceDate
            GROUP BY FUNCTION('to_char', m.serviceDate, 'YYYY-MM')
            ORDER BY FUNCTION('to_char', m.serviceDate, 'YYYY-MM') ASC
            """)
    List<Object[]> getMonthlyActivity(UUID orgId, LocalDate sinceDate);
}
