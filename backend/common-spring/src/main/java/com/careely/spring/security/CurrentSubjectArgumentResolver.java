package com.careely.spring.security;

import org.springframework.core.MethodParameter;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** 인증 컨텍스트의 검증된 JWT subject를 양수 Long ID로 변환한다. */
public final class CurrentSubjectArgumentResolver implements HandlerMethodArgumentResolver {

    @Override
    public boolean supportsParameter(MethodParameter parameter) {
        return parameter.hasParameterAnnotation(CurrentSubject.class);
    }

    @Override
    public Long resolveArgument(
        MethodParameter parameter,
        ModelAndViewContainer container,
        NativeWebRequest request,
        WebDataBinderFactory binderFactory
    ) {
        if (parameter.getParameterType() != Long.class) {
            throw new IllegalStateException("@CurrentSubject requires a Long parameter");
        }
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwtAuthentication
                && jwtAuthentication.isAuthenticated()
                && jwtAuthentication.getTokenAttributes().get("sub") instanceof String subject) {
            try {
                long subjectId = Long.parseLong(subject);
                if (subjectId > 0 && Long.toString(subjectId).equals(subject)) {
                    return subjectId;
                }
            } catch (NumberFormatException exception) {
                throw new AuthenticationCredentialsNotFoundException("Valid JWT subject required", exception);
            }
        }
        throw new AuthenticationCredentialsNotFoundException("Valid JWT subject required");
    }
}
