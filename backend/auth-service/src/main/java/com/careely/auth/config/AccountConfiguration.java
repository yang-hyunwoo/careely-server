package com.careely.auth.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Auth 계정의 비밀번호 인코더와 동의·로그인 제한 설정을 등록한다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ConsentPolicy.class, LoginLimitProperties.class})
public class AccountConfiguration {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new Argon2PasswordEncoder(16, 32, 1, 19 * 1024, 2);
    }

    @Bean
    Clock authClock() {
        return Clock.systemUTC();
    }
}
