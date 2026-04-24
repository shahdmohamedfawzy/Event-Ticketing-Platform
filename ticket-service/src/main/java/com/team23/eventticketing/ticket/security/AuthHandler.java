package com.team23.eventticketing.ticket.security;

public abstract class AuthHandler {
    protected AuthHandler next;

    public AuthHandler setNext(AuthHandler next) {
        this.next = next;
        return next;
    }

    public abstract boolean handle(AuthContext ctx);

    protected boolean passToNext(AuthContext ctx) {
        if (next != null) return next.handle(ctx);
        return true;
    }
}
