package com.pfesaas.platform.identity.auth.security;

import jakarta.servlet.http.HttpServletResponse;

public final class SessionCookieSupport {

    private SessionCookieSupport() {
    }

    public static void clearSessionCookie(HttpServletResponse response, boolean secure) {
        String cookie = "SESSION=; Path=/; Max-Age=0; HttpOnly; SameSite=Lax";
        response.addHeader("Set-Cookie", secure ? cookie + "; Secure" : cookie);
    }
}
