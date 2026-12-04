package com.bnp.pf.transformation.scalproxy.config;

// TODO: randurile 3-4 (importurile pentru ApiClient si ScanListApi) nu se vedeau in poza - pastreaza-le pe cele actuale.
import com.bnp.pf.scalproxy.client.ApiClient;
import com.bnp.pf.scalproxy.client.api.ScanListApi;
import com.bnp.pf.scalproxy.client.model.PersonDto;
import com.bnp.pf.scalproxy.client.model.PersonInitialDto;
import com.bnpp.pf.pfspring.core.http.AuthorizationHeaderHelper;
import com.bnpp.pf.pfspring.rest.client.restclient.PfRestClientBuilderFactory;
import com.bnpp.pf.pfspring.rest.client.restclient.interceptor.OrderAwareRequestInterceptorInserter;
import com.bnpp.pf.pfspring.rest.client.restclient.interceptor.RestClientAuthorizationHeaderInterceptor;
import com.bnpp.pf.pfspring.security.oauth2.client.utils.Oauth2ClientAuthenticationUtils;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.security.oauth2.client.OAuth2AuthorizeRequest;
import org.springframework.security.oauth2.client.OAuth2AuthorizedClientManager;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;

// Neschimbat (REST client + OAuth2: nu se atinge).
@Configuration
@Slf4j
@Data
public class ScalRestClientConfig {
    @Value("${pfspring.rest.clients.scal-apigee-endpoint.root-uri}")
    private String baseUrl;

    @Bean
    public RestClient scalRestClient(final PfRestClientBuilderFactory restClientBuilderFactory,
                                     final OrderAwareRequestInterceptorInserter interceptorInserter,
                                     final OAuth2AuthorizedClientManager oauth2AuthorizedClientManager) {

        final RestClient.Builder restClientBuilder = restClientBuilderFactory.restClientBuilder("scal-apigee-endpoint");

        restClientBuilder.requestInterceptors(interceptorInserter
                .insertWithDefaultOrder(new RestClientAuthorizationHeaderInterceptor((request, body) -> {
                    OAuth2AuthorizeRequest oauth2AuthorizeRequest = OAuth2AuthorizeRequest
                            .withClientRegistrationId("apigee-scalproxy-client-registration")
                            .principal(Oauth2ClientAuthenticationUtils.ANONYMOUS_AUTHENTICATION)
                            .build();
                    final String tokenForThisCall = oauth2AuthorizedClientManager.authorize(oauth2AuthorizeRequest).getAccessToken().getTokenValue();
                    return AuthorizationHeaderHelper.bearerHeaderValueFromToken(tokenForThisCall);
                })));

        restClientBuilder.requestInterceptor((request, body, execution) -> {
            log.info("SCAL request: {} | SCAL URI: {} | SCAL Body: {}",
                    request.getMethod(),
                    request.getURI(),
                    new String(body, StandardCharsets.UTF_8).replaceAll("\\R", " "));
            return execution.execute(request, body);
        });

        restClientBuilder.messageConverters(converters -> {
            for (var converter : converters) {
                if (converter instanceof MappingJackson2HttpMessageConverter jackson) {
                    var mapper = jackson.getObjectMapper().copy();
                    mapper.addMixIn(PersonDto.class, PersonDtoMixin.class);
                    mapper.addMixIn(PersonInitialDto.class, PersonDtoMixin.class);
                    jackson.setObjectMapper(mapper);
                }
            }
        });

        return restClientBuilder.build();
    }

    @Bean
    @Primary
    public ApiClient scalApiClient(final RestClient scalRestClient) {
        ApiClient apiClient = new ApiClient(scalRestClient);
        apiClient.setBasePath(baseUrl);
        apiClient.setServerIndex(null);
        log.info("SCAL ApiClient: basePath='{}', serverIndex='{}'", apiClient.getBasePath(), apiClient.getServerIndex());
        return apiClient;
    }

    @Bean
    @Primary
    public ScanListApi scalScanListApi(final ApiClient scalApiClient) {
        return new ScanListApi(scalApiClient);
    }

    abstract static class PersonDtoMixin {
        @JsonInclude(JsonInclude.Include.ALWAYS)
        public abstract String getMaidenName();
    }
}
