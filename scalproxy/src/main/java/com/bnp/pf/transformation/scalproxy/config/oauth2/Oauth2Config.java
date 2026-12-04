package com.bnp.pf.transformation.scalproxy.config.oauth2;

import com.bnpp.pf.pfspring.security.oauth2.client.resttemplate.dispatching.Oauth2ClientRestOperationDispatchEntryPredicateBuilder;
import com.bnpp.pf.pfspring.security.oauth2.common.resttemplate.dispatching.Oauth2RestOperationDispatchEntry;
import com.bnpp.pf.pfspring.web.client.PfRestTemplateBuildHelper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

// Neschimbat (OAuth2: nu se atinge).
@Configuration
@Slf4j
public class Oauth2Config {

    @Bean
    public Oauth2RestOperationDispatchEntry apiManagerOauth2ServiceRestOperationDispatchEntry(
            final PfRestTemplateBuildHelper restTemplateBuildHelper,
            final Oauth2ClientRestOperationDispatchEntryPredicateBuilder clientDispatchEntryPredicateBuilder) {

        final RestTemplate oauthServiceRestTemplate = restTemplateBuildHelper
                .buildAndRegister("oauth-apigee-endpoint");

        return new Oauth2RestOperationDispatchEntry(
                clientDispatchEntryPredicateBuilder.clientProviderIdPredicate("api-manager"), oauthServiceRestTemplate);
    }
}
