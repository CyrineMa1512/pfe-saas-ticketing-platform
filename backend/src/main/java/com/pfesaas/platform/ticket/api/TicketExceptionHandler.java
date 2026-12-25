package com.pfesaas.platform.ticket.api;

import com.pfesaas.platform.shared.exception.EntityNotFoundException;
import com.pfesaas.platform.subscription.ExpiredSubscriptionQuotaException;
import com.pfesaas.platform.subscription.InactivePlanQuotaException;
import com.pfesaas.platform.subscription.MissingActiveSubscriptionException;
import com.pfesaas.platform.subscription.OpenTicketQuotaExceededException;
import com.pfesaas.platform.ticket.InvalidTicketRequestException;
import com.pfesaas.platform.ticket.TicketNotFoundException;
import com.pfesaas.platform.ticket.TicketAssignmentConflictException;
import com.pfesaas.platform.ticket.TicketClosedException;
import com.pfesaas.platform.ticket.TicketStateConflictException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice(assignableTypes = TicketController.class)
public class TicketExceptionHandler {

    @ExceptionHandler({EntityNotFoundException.class, TicketNotFoundException.class})
    public ResponseEntity<ProblemDetail> handleNotFound() {
        return problem(HttpStatus.NOT_FOUND, "Resource not found");
    }

    @ExceptionHandler(InvalidTicketRequestException.class)
    public ResponseEntity<ProblemDetail> handleInvalidRequest() {
        return problem(HttpStatus.BAD_REQUEST, "Invalid ticket request");
    }

    @ExceptionHandler(TicketStateConflictException.class)
    public ResponseEntity<ProblemDetail> handleInvalidTransition() {
        return problem(HttpStatus.CONFLICT, "The requested ticket status transition is not allowed");
    }

    @ExceptionHandler(TicketClosedException.class)
    public ResponseEntity<ProblemDetail> handleClosedTicket() {
        return problem(HttpStatus.CONFLICT, "Closed tickets cannot be changed");
    }

    @ExceptionHandler(TicketAssignmentConflictException.class)
    public ResponseEntity<ProblemDetail> handleAssignmentConflict() {
        return problem(HttpStatus.CONFLICT, "The ticket assignment could not be changed");
    }

    @ExceptionHandler(OpenTicketQuotaExceededException.class)
    public ResponseEntity<ProblemDetail> handleQuotaExceeded() {
        return problem(HttpStatus.CONFLICT, "The open ticket quota for this tenant has been reached");
    }

    @ExceptionHandler(MissingActiveSubscriptionException.class)
    public ResponseEntity<ProblemDetail> handleMissingSubscription() {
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

    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String detail) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        return ResponseEntity.status(status).body(problem);
    }
}
