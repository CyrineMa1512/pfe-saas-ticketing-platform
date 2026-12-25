package com.pfesaas.platform.subscription.api;

import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.subscription.InvalidPlanServicesException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = PlatformSubscriptionPlanController.class)
public class SubscriptionPlanExceptionHandler {

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound() {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, "Subscription plan not found");
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(problem);
    }

    @ExceptionHandler(InvalidPlanServicesException.class)
    public ResponseEntity<ProblemDetail> handleInvalidServices() {
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Plan services must be active catalog services");
        return ResponseEntity.badRequest().body(problem);
    }
}
