package com.pfesaas.platform.shared.exception;

public class AccessDeniedDomainException extends RuntimeException {

    public AccessDeniedDomainException() {
        super("The actor is not authorized to perform this operation");
    }
}
