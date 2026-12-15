package com.bnpp.pf.transformation.ratproxy.config.proxy;

import com.bnp.pf.transformation.commons.api.applicationbuilder.utils.DNBMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Neschimbat. Mapperul e folosit de ProxyResultMapperConfig (importat in PartialDataFetcherConfig).
@Configuration
public class DNBMapperConfig {

    @Bean
    public DNBMapper createDNBMapper() {
        return new DNBMapper();
    }
}
