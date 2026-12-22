package com.fleetcare.workorder;

import com.fleetcare.common.exception.ConflictException;
import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Enforces the explicit Work Order lifecycle state machine.
 * Invalid transitions always raise ConflictException (HTTP 409).
 */
@Service
public class WorkOrderStateMachine {

    private static final Map<WorkOrderStatus, Set<WorkOrderStatus>> ALLOWED_TRANSITIONS;

    static {
        ALLOWED_TRANSITIONS = new EnumMap<>(WorkOrderStatus.class);
        ALLOWED_TRANSITIONS.put(WorkOrderStatus.CREATED, EnumSet.of(WorkOrderStatus.TRIAGED, WorkOrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(WorkOrderStatus.TRIAGED, EnumSet.of(WorkOrderStatus.ASSIGNED, WorkOrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(WorkOrderStatus.ASSIGNED, EnumSet.of(WorkOrderStatus.IN_PROGRESS, WorkOrderStatus.CANCELLED));
        ALLOWED_TRANSITIONS.put(WorkOrderStatus.IN_PROGRESS, EnumSet.of(WorkOrderStatus.WAITING_FOR_PARTS, WorkOrderStatus.COMPLETED));
        ALLOWED_TRANSITIONS.put(WorkOrderStatus.WAITING_FOR_PARTS, EnumSet.of(WorkOrderStatus.IN_PROGRESS));
        ALLOWED_TRANSITIONS.put(WorkOrderStatus.COMPLETED, EnumSet.noneOf(WorkOrderStatus.class));
        ALLOWED_TRANSITIONS.put(WorkOrderStatus.CANCELLED, EnumSet.noneOf(WorkOrderStatus.class));
    }

    public boolean canTransition(WorkOrderStatus from, WorkOrderStatus to) {
        if (from == null || to == null) {
            return false;
        }
        return ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()).contains(to);
    }

    public void validateTransition(WorkOrderStatus from, WorkOrderStatus to) {
        if (!canTransition(from, to)) {
            throw new ConflictException(
                    "Invalid work order status transition from " + from + " to " + to
            );
        }
    }

    public Set<WorkOrderStatus> allowedNextStates(WorkOrderStatus from) {
        return Set.copyOf(ALLOWED_TRANSITIONS.getOrDefault(from, Set.of()));
    }
}
