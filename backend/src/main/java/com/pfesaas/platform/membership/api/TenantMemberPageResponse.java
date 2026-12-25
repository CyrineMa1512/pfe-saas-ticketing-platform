package com.pfesaas.platform.membership.api;

import com.pfesaas.platform.membership.persistence.TenantMemberProjection;
import java.util.List;
import org.springframework.data.domain.Page;

public record TenantMemberPageResponse(
        List<TenantMemberResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {

    public static TenantMemberPageResponse from(Page<TenantMemberProjection> members) {
        return new TenantMemberPageResponse(
                members.getContent().stream().map(TenantMemberResponse::from).toList(),
                members.getNumber(),
                members.getSize(),
                members.getTotalElements(),
                members.getTotalPages(),
                members.isLast());
    }
}
