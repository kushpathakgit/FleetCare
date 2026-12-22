package com.fleetcare.maintenance;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Pure calculation component for preventive maintenance schedules.
 * Evaluates both time-based and mileage-based intervals ("whichever comes first").
 */
@Component
public class MaintenanceDueCalculator {

    public DueCalculationResult evaluate(LocalDate today,
                                         BigDecimal currentOdometerKm,
                                         LocalDate baseDate,
                                         BigDecimal baseOdometerKm,
                                         Integer intervalMonths,
                                         BigDecimal intervalKm,
                                         int upcomingDaysThreshold,
                                         BigDecimal upcomingKmThreshold) {
        LocalDate nextDueDate = (intervalMonths != null && baseDate != null)
                ? baseDate.plusMonths(intervalMonths)
                : null;
        BigDecimal nextDueKm = (intervalKm != null && baseOdometerKm != null)
                ? baseOdometerKm.add(intervalKm)
                : null;

        MaintenanceDueStatus timeStatus = evaluateDate(today, nextDueDate, upcomingDaysThreshold);
        MaintenanceDueStatus kmStatus = evaluateMileage(currentOdometerKm, nextDueKm, upcomingKmThreshold);

        // Whichever trigger is most urgent wins
        MaintenanceDueStatus combined = mostSevere(timeStatus, kmStatus);
        return new DueCalculationResult(nextDueDate, nextDueKm, combined);
    }

    public String buildOccurrenceKey(LocalDate nextDueDate, BigDecimal nextDueKm, MaintenanceDueStatus status) {
        String datePart = nextDueDate != null ? nextDueDate.toString() : "NA";
        String kmPart = nextDueKm != null ? nextDueKm.stripTrailingZeros().toPlainString() : "NA";
        return datePart + "|" + kmPart + "|" + (status == MaintenanceDueStatus.OVERDUE ? "OVERDUE" : "DUE");
    }

    private MaintenanceDueStatus evaluateDate(LocalDate today, LocalDate nextDueDate, int upcomingDays) {
        if (nextDueDate == null) {
            return MaintenanceDueStatus.OK;
        }
        if (today.isAfter(nextDueDate)) {
            return MaintenanceDueStatus.OVERDUE;
        }
        if (today.isEqual(nextDueDate)) {
            return MaintenanceDueStatus.DUE;
        }
        if (!today.plusDays(upcomingDays).isBefore(nextDueDate)) {
            return MaintenanceDueStatus.UPCOMING;
        }
        return MaintenanceDueStatus.OK;
    }

    private MaintenanceDueStatus evaluateMileage(BigDecimal currentKm, BigDecimal nextDueKm, BigDecimal upcomingKm) {
        if (nextDueKm == null || currentKm == null) {
            return MaintenanceDueStatus.OK;
        }
        if (currentKm.compareTo(nextDueKm) > 0) {
            return MaintenanceDueStatus.OVERDUE;
        }
        if (currentKm.compareTo(nextDueKm) == 0) {
            return MaintenanceDueStatus.DUE;
        }
        if (currentKm.add(upcomingKm).compareTo(nextDueKm) >= 0) {
            return MaintenanceDueStatus.UPCOMING;
        }
        return MaintenanceDueStatus.OK;
    }

    private MaintenanceDueStatus mostSevere(MaintenanceDueStatus a, MaintenanceDueStatus b) {
        return severity(a) >= severity(b) ? a : b;
    }

    private int severity(MaintenanceDueStatus status) {
        return switch (status) {
            case OK -> 0;
            case UPCOMING -> 1;
            case DUE -> 2;
            case OVERDUE -> 3;
        };
    }

    public record DueCalculationResult(LocalDate nextDueDate, BigDecimal nextDueKm, MaintenanceDueStatus status) {
    }
}
