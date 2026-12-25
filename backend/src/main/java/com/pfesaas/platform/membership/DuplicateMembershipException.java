package com.pfesaas.platform.membership;

public class DuplicateMembershipException extends RuntimeException {

    public DuplicateMembershipException() {
        super("The user already has a membership in this tenant");
    }
}
