package com.careely.auth.config;

import java.time.Clock;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.crypto.password.Pbkdf2PasswordEncoder;

/**
 * Auth 계정의 비밀번호 인코더와 동의·로그인 제한 설정을 등록한다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({ConsentPolicy.class, LoginLimitProperties.class})
public class AccountConfiguration {

    @Bean
    PasswordEncoder passwordEncoder() {
        return Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    Clock authClock() {
        return Clock.systemUTC();
    }
}
