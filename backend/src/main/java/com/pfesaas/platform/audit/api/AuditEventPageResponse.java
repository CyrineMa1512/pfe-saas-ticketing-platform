package com.pfesaas.platform.audit.api;

import com.pfesaas.platform.audit.AuditEvent;
import java.util.List;
import org.springframework.data.domain.Page;

public record AuditEventPageResponse(
        List<AuditEventResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {

    public static AuditEventPageResponse from(Page<AuditEvent> events) {
        return new AuditEventPageResponse(
                events.getContent().stream().map(AuditEventResponse::from).toList(),
                events.getNumber(),
                events.getSize(),
                events.getTotalElements(),
                events.getTotalPages(),
                events.isLast());
    }
}
