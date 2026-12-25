package com.pfesaas.platform.membership.api;

import com.pfesaas.platform.membership.DuplicateMembershipException;
import com.pfesaas.platform.membership.MembershipStateConflictException;
import com.pfesaas.platform.subscription.ActiveMemberQuotaExceededException;
import com.pfesaas.platform.subscription.ExpiredSubscriptionQuotaException;
import com.pfesaas.platform.subscription.InactivePlanQuotaException;
import com.pfesaas.platform.subscription.MissingActiveSubscriptionException;
import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.shared.exception.LastTenantAdminException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = TenantMembershipController.class)
public class MembershipExceptionHandler {

    @ExceptionHandler(EntityNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleNotFound() {
        return problem(HttpStatus.NOT_FOUND, "Resource not found");
    }

    @ExceptionHandler(DuplicateMembershipException.class)
    public ResponseEntity<ProblemDetail> handleDuplicateMembership() {
        return problem(HttpStatus.CONFLICT, "The user already has a membership in this tenant");
    }

    @ExceptionHandler(LastTenantAdminException.class)
    public ResponseEntity<ProblemDetail> handleLastTenantAdmin() {
        return problem(HttpStatus.CONFLICT, "The tenant must retain at least one active Tenant Admin");
    }

    @ExceptionHandler(MembershipStateConflictException.class)
    public ResponseEntity<ProblemDetail> handleMembershipStateConflict() {
        return problem(HttpStatus.CONFLICT, "A member who has left cannot be changed");
    }

    @ExceptionHandler(MissingActiveSubscriptionException.class)
    public ResponseEntity<ProblemDetail> handleMissingActiveSubscription() {
        return problem(HttpStatus.CONFLICT, "An active subscription is required for this operation");
    }

    @ExceptionHandler(ExpiredSubscriptionQuotaException.class)
    public ResponseEntity<ProblemDetail> handleExpiredSubscription() {
        return problem(HttpStatus.CONFLICT, "The tenant subscription has expired");
    }

    @ExceptionHandler(InactivePlanQuotaException.class)
    public ResponseEntity<ProblemDetail> handleInactivePlan() {
        return problem(HttpStatus.CONFLICT, "The tenant subscription plan is inactive");
    }

    @ExceptionHandler(ActiveMemberQuotaExceededException.class)
    public ResponseEntity<ProblemDetail> handleActiveMemberQuotaExceeded() {
        return problem(HttpStatus.CONFLICT, "The active member quota for this tenant has been reached");
    }

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        return ResponseEntity.status(status).body(problem);
    }
}
