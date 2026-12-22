package com.fleetcare.unit;

import com.fleetcare.common.exception.ConflictException;
import com.fleetcare.workorder.WorkOrderStateMachine;
import com.fleetcare.workorder.WorkOrderStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class WorkOrderStateMachineTest {

    private final WorkOrderStateMachine machine = new WorkOrderStateMachine();

    @ParameterizedTest
    @CsvSource({
            "CREATED,TRIAGED",
            "CREATED,CANCELLED",
            "TRIAGED,ASSIGNED",
            "TRIAGED,CANCELLED",
            "ASSIGNED,IN_PROGRESS",
            "ASSIGNED,CANCELLED",
            "IN_PROGRESS,WAITING_FOR_PARTS",
            "IN_PROGRESS,COMPLETED",
            "WAITING_FOR_PARTS,IN_PROGRESS"
    })
    void allowsValidTransitions(WorkOrderStatus from, WorkOrderStatus to) {
        assertTrue(machine.canTransition(from, to));
        assertDoesNotThrow(() -> machine.validateTransition(from, to));
    }

    @ParameterizedTest
    @CsvSource({
            "CREATED,ASSIGNED",
            "CREATED,IN_PROGRESS",
            "CREATED,COMPLETED",
            "TRIAGED,IN_PROGRESS",
            "TRIAGED,COMPLETED",
            "ASSIGNED,COMPLETED",
            "ASSIGNED,WAITING_FOR_PARTS",
            "IN_PROGRESS,CANCELLED",
            "WAITING_FOR_PARTS,COMPLETED",
            "COMPLETED,IN_PROGRESS",
            "COMPLETED,CANCELLED",
            "CANCELLED,TRIAGED"
    })
    void rejectsInvalidTransitionsWithConflict(WorkOrderStatus from, WorkOrderStatus to) {
        assertFalse(machine.canTransition(from, to));
        assertThrows(ConflictException.class, () -> machine.validateTransition(from, to));
    }

    @Test
    void terminalStatesHaveNoOutgoingTransitions() {
        assertTrue(machine.allowedNextStates(WorkOrderStatus.COMPLETED).isEmpty());
        assertTrue(machine.allowedNextStates(WorkOrderStatus.CANCELLED).isEmpty());
    }
}
