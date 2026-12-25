package com.pfesaas.platform.membership;

public class MembershipStateConflictException extends RuntimeException {

    public MembershipStateConflictException() {
        super("A member who has left the tenant cannot be changed through this operation");
    }
}
