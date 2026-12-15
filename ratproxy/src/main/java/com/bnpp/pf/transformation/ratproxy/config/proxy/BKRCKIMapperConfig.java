package com.bnpp.pf.transformation.ratproxy.config.proxy;

import com.bnp.pf.transformation.commons.api.applicationbuilder.utils.BKRCKIMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BKRCKIMapperConfig {

    @Bean
    public BKRCKIMapper createBKRCKIMapper() {
        return new BKRCKIMapper();
    }
}
