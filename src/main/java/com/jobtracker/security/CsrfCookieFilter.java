package com.jobtracker.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

/** Forces the (deferred) CSRF token to be resolved so the XSRF-TOKEN cookie is written for the JS client. */
public class CsrfCookieFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        CsrfToken token = (CsrfToken) req.getAttribute("_csrf");
        if (token != null) token.getToken();
        chain.doFilter(req, res);
    }
}
