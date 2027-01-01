package com.careely.spring.config;

import com.careely.spring.exception.ApiExceptionHandler;
import com.careely.spring.exception.DomainExceptionMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;

/**
 * MVC 애플리케이션에 공통 예외 처리를 등록한다.
 */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
public class ApiExceptionAutoConfiguration {

    @Bean
    public ApiExceptionHandler apiExceptionHandler(ObjectProvider<DomainExceptionMapper> domainExceptionMappers) {
        return new ApiExceptionHandler(domainExceptionMappers.orderedStream().toList());
    }
}
