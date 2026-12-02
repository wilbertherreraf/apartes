package com.importadora.repuestos.config;

import com.importadora.repuestos.exception.BusinessRuleException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

/** Usuario autenticado del request actual (claim "uid"). */
@Component
public class CurrentUser {

    public Long id() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof Jwt jwt) {
            Number uid = jwt.getClaim("uid");
            if (uid != null) {
                return uid.longValue();
            }
        }
        throw new BusinessRuleException("Token sin usuario asociado");
    }
}
