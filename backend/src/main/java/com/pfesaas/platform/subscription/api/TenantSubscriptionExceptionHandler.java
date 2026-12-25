package com.pfesaas.platform.subscription.api;

import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.subscription.ActiveSubscriptionConflictException;
import com.pfesaas.platform.subscription.InactiveSubscriptionPlanException;
import com.pfesaas.platform.subscription.InvalidSubscriptionPeriodException;
import com.pfesaas.platform.subscription.SubscriptionStateConflictException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = {
    PlatformTenantSubscriptionController.class,
    TenantSubscriptionController.class
})
public class TenantSubscriptionExceptionHandler {

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound() {
        return problem(HttpStatus.NOT_FOUND, "Subscription resource not found");
    }

    @ExceptionHandler(InvalidSubscriptionPeriodException.class)
    public ResponseEntity<ProblemDetail> handleInvalidPeriod() {
        return problem(
                HttpStatus.BAD_REQUEST,
                "startAt cannot be in the future and endAt must be after startAt and the current time");
    }

    @ExceptionHandler({
        ActiveSubscriptionConflictException.class,
        InactiveSubscriptionPlanException.class,
        SubscriptionStateConflictException.class
    })
    public ResponseEntity<ProblemDetail> handleConflict() {
        return problem(HttpStatus.CONFLICT, "The subscription request conflicts with current state");
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        return ResponseEntity.status(status).body(problem);
    }
}
