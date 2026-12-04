package com.bnp.pf.transformation.scalproxy.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.configuration.WebSecurityCustomizer;

// Neschimbat: caile din ScalController raman aceleasi.
@Configuration
public class ScalServerSecurityConfig {
    @Bean
    public WebSecurityCustomizer scalPublicEndpointsCustomizer() {
        return web -> web.ignoring().requestMatchers(
                "/checkEntity", "/**/checkEntity", "/checkPerson", "/**/checkPerson",
                "/checkPersonInitial", "/**/checkPersonInitial",
                "/publish"
        );
    }
}
