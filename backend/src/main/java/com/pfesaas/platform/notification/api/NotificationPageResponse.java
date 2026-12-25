package com.pfesaas.platform.notification.api;

import com.pfesaas.platform.notification.InAppNotification;
import java.util.List;
import org.springframework.data.domain.Page;

public record NotificationPageResponse(
        List<NotificationResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean last) {

    public static NotificationPageResponse from(Page<InAppNotification> notifications) {
        return new NotificationPageResponse(
                notifications.getContent().stream().map(NotificationResponse::from).toList(),
                notifications.getNumber(),
                notifications.getSize(),
                notifications.getTotalElements(),
                notifications.getTotalPages(),
                notifications.isLast());
    }
}
