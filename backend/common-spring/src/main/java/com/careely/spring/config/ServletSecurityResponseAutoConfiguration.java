package com.careely.spring.config;

import com.careely.spring.security.CurrentSubjectArgumentResolver;
import com.careely.spring.security.ServletSecurityErrorHandler;
import com.careely.spring.security.MethodAccessDeniedAdvice;
import java.util.List;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tools.jackson.databind.ObjectMapper;

/**
 * Spring Security가 설치된 MVC 서비스에 보안 오류 처리기를 제공한다.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass({AuthenticationEntryPoint.class, BearerTokenAuthenticationEntryPoint.class})
public class ServletSecurityResponseAutoConfiguration implements WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentSubjectArgumentResolver());
    }

    @Bean
    @ConditionalOnMissingBean
    public ServletSecurityErrorHandler servletSecurityErrorHandler(ObjectMapper objectMapper) {
        return new ServletSecurityErrorHandler(objectMapper);
    }

    @Bean
    @ConditionalOnMissingBean
    public MethodAccessDeniedAdvice methodAccessDeniedAdvice(ServletSecurityErrorHandler errorHandler) {
        return new MethodAccessDeniedAdvice(errorHandler);
    }
}
