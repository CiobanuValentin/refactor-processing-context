package com.bnpp.pf.transformation.ratproxy.config.proxy;

import com.bnp.pf.transformation.commons.api.applicationbuilder.utils.EventIndicatorMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Neschimbat. Mapperul e folosit de ProxyResultMapperConfig (importat in PartialDataFetcherConfig).
@Configuration
public class EventIndicatorMapperConfig {

    @Bean
    public EventIndicatorMapper createEventIndicatorMapper() {
        return new EventIndicatorMapper();
    }
}
