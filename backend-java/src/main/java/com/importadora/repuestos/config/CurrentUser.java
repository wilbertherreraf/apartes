package com.importadora.repuestos.config;

import com.importadora.repuestos.exception.BusinessRuleException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Usuario autenticado del request actual (claims "uid" y "role"). */
@Component
public class CurrentUser {

    public Long id() {
        Jwt jwt = jwt();
        Number uid = jwt.getClaim("uid");
        if (uid != null) {
            return uid.longValue();
        }
        throw new BusinessRuleException("Token sin usuario asociado");
    }

    /** ADMIN | APPROVER | DISTRIBUTOR | CUSTOMER (claim sin prefijo ROLE_). */
    public String role() {
        String role = jwt().getClaimAsString("role");
        if (role != null && !role.isBlank()) {
            return role;
        }
        throw new BusinessRuleException("Token sin rol asociado");
    }

    public boolean isAdmin() {
        return "ADMIN".equals(role());
    }

    private static Jwt jwt() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            return jwt;
        }
        throw new BusinessRuleException("Token sin usuario asociado");
    }
}
