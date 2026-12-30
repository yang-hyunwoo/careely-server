package com.careely.security.jwt;

import java.util.Collection;
import java.util.List;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;

/**
 * 검증된 Access JWT의 역할을 Spring Security 권한으로 변환한다.
 */
public final class AccessJwtAuthenticationConverter {

    private AccessJwtAuthenticationConverter() {
    }

    public static JwtAuthenticationConverter create() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roleAuthorities());
        return converter;
    }

    private static Converter<Jwt, Collection<GrantedAuthority>> roleAuthorities() {
        return jwt -> {
            Object role = jwt.getClaims().get("role");
            if (!"USER".equals(role) && !"ADMIN".equals(role)) {
                return List.of();
            }
            return List.of(new SimpleGrantedAuthority("ROLE_" + role));
        };
    }
}
