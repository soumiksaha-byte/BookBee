package com.bookbee.payment.config;

import feign.RequestInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Attaches the shared internal key to every outgoing Feign call. */
@Configuration
public class FeignInternalConfig {

    @Bean
    public RequestInterceptor internalKeyInterceptor(@Value("${app.internal-key}") String internalKey) {
        return template -> template.header("X-Internal-Key", internalKey);
    }
}
