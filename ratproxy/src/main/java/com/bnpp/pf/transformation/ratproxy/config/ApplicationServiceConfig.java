package com.bnpp.pf.transformation.ratproxy.config;

import com.bnp.pf.transformation.commons.api.generalproxyobs.repo.ApplicationRequestRepository;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import org.modelmapper.ModelMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ApplicationServiceConfig {

    @Bean
    public ApplicationService createApplicationService(ModelMapper modelMapper, ApplicationRequestRepository applicationRequestRepo) {
        return new ApplicationService(modelMapper, applicationRequestRepo);
    }
}
