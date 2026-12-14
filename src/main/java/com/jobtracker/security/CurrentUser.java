package com.jobtracker.security;

import com.jobtracker.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/** The ONLY source of the acting user's id. Never read a user id from a request body or parameter. */
public final class CurrentUser {
    private CurrentUser() {}
    public static Long id() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !(a.getPrincipal() instanceof Long id)) throw new ApiException(HttpStatus.UNAUTHORIZED, "Not authenticated");
        return id;
    }
}
