package com.fleetcare.messaging.events;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public final class DomainEventTypes {
    public static final String WORK_ORDER_CREATED = "WORK_ORDER_CREATED";
    public static final String WORK_ORDER_COMPLETED = "WORK_ORDER_COMPLETED";
    public static final String MAINTENANCE_DUE = "MAINTENANCE_DUE";
    public static final String DOCUMENT_UPLOADED = "DOCUMENT_UPLOADED";
    public static final String INSPECTION_SUBMITTED = "INSPECTION_SUBMITTED";

    private DomainEventTypes() {
    }
}
