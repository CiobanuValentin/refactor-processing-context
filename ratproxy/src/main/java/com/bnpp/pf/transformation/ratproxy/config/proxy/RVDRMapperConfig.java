package com.bnpp.pf.transformation.ratproxy.config.proxy;

import com.bnp.pf.transformation.commons.api.applicationbuilder.utils.RVDRMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RVDRMapperConfig {

    @Bean
    public RVDRMapper createRVDRMapper() {
        return new RVDRMapper();
    }
}
