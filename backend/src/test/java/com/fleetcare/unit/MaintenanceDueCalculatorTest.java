package com.fleetcare.unit;

import com.fleetcare.maintenance.MaintenanceDueCalculator;
import com.fleetcare.maintenance.MaintenanceDueStatus;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class MaintenanceDueCalculatorTest {

    private final MaintenanceDueCalculator calc = new MaintenanceDueCalculator();
    private final LocalDate today = LocalDate.of(2026, 6, 15);

    @Test
    void returnsOkWhenBothTimeAndMileageAreFarAway() {
        var res = calc.evaluate(
                today, new BigDecimal("2000"),
                LocalDate.of(2026, 5, 1), BigDecimal.ZERO,
                6, new BigDecimal("10000"),
                14, new BigDecimal("1000")
        );
        assertEquals(MaintenanceDueStatus.OK, res.status());
        assertEquals(LocalDate.of(2026, 11, 1), res.nextDueDate());
        assertEquals(new BigDecimal("10000"), res.nextDueKm());
    }

    @Test
    void triggersOverdueWhenMileageExceedsIntervalEvenIfTimeIsOk() {
        var res = calc.evaluate(
                today, new BigDecimal("10500"),
                LocalDate.of(2026, 5, 1), BigDecimal.ZERO,
                6, new BigDecimal("10000"),
                14, new BigDecimal("1000")
        );
        assertEquals(MaintenanceDueStatus.OVERDUE, res.status());
    }

    @Test
    void triggersDueOnExactTargetDate() {
        var res = calc.evaluate(
                today, new BigDecimal("3000"),
                LocalDate.of(2025, 12, 15), BigDecimal.ZERO,
                6, new BigDecimal("10000"),
                14, new BigDecimal("1000")
        );
        assertEquals(MaintenanceDueStatus.DUE, res.status());
    }

    @Test
    void triggersUpcomingWhenWithinMileageThreshold() {
        var res = calc.evaluate(
                today, new BigDecimal("9200"),
                LocalDate.of(2026, 5, 1), BigDecimal.ZERO,
                6, new BigDecimal("10000"),
                14, new BigDecimal("1000")
        );
        assertEquals(MaintenanceDueStatus.UPCOMING, res.status());
    }

    @Test
    void handlesTimeOnlyPlan() {
        var res = calc.evaluate(
                today, new BigDecimal("99999"),
                LocalDate.of(2026, 6, 10), BigDecimal.ZERO,
                6, null,
                14, new BigDecimal("1000")
        );
        assertEquals(MaintenanceDueStatus.OK, res.status());
        assertNull(res.nextDueKm());
    }

    @Test
    void generatesStableOccurrenceKeyForDeduplication() {
        String k1 = calc.buildOccurrenceKey(LocalDate.of(2026, 6, 15), new BigDecimal("10000.00"), MaintenanceDueStatus.OVERDUE);
        String k2 = calc.buildOccurrenceKey(LocalDate.of(2026, 6, 15), new BigDecimal("10000"), MaintenanceDueStatus.OVERDUE);
        assertEquals(k1, k2);
        assertEquals("2026-06-15|10000|OVERDUE", k1);
    }
}
