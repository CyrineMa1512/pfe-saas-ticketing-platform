package com.pfesaas.platform.shared.exception;

public class EntityNotFoundException extends RuntimeException {

    public EntityNotFoundException(String entityName) {
        super(entityName + " not found");
    }
}
