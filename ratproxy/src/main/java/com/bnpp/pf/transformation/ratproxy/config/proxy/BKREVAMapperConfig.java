package com.bnpp.pf.transformation.ratproxy.config.proxy;

import com.bnp.pf.transformation.commons.api.applicationbuilder.utils.BKREVAMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BKREVAMapperConfig {

    @Bean
    public BKREVAMapper createBKREVAMapper() {
        return new BKREVAMapper();
    }
}
