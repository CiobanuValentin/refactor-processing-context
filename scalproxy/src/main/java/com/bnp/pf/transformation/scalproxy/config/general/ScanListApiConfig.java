package com.bnp.pf.transformation.scalproxy.config.general;

import com.bnp.pf.scalproxy.client.api.ScanListApi;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

// Neschimbat.
@Configuration
public class ScanListApiConfig {
    @Bean
    public ScanListApi scanListApi() {
        return new ScanListApi();
    }
}
