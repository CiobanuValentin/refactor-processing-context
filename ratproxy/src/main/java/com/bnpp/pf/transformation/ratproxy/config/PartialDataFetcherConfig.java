package com.bnpp.pf.transformation.ratproxy.config;

import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ApplicationAggregator;
import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ProxyResultMapper;
import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ProxyResultMapperConfig;
import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ProxyResultsFetcher;
import com.bnp.pf.transformation.commons.api.generalproxyobs.aggregation.ProxySourceProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;
import org.springframework.web.client.RestClient;

import java.util.List;

/**
 * Schimbat. Inainte: PartialDataFetcherPG(collectError, proxyDtoBuilder, objectMapper, createRestClient), folosit de
 * ApplicationBuilderPG. Acum: fetcher-ul si agregatorul din common (pachetul aggregation), cu acelasi RestClient fara
 * oauth2 si aceleasi proprietati (scal.root-url, dnb.check-endpoint ...). Clasele din common nu sunt scanate, deci
 * bean-urile se declara aici.
 */
@Configuration
@Import(ProxyResultMapperConfig.class)
public class PartialDataFetcherConfig {

    @Bean
    public ProxySourceProperties proxySourceProperties(Environment environment) {
        return new ProxySourceProperties(environment);
    }

    @Bean
    public ProxyResultsFetcher proxyResultsFetcher(@Qualifier("createRestClient") RestClient restClient,
                                                   ProxySourceProperties proxySourceProperties,
                                                   ObjectMapper objectMapper) {
        return new ProxyResultsFetcher(restClient, proxySourceProperties, objectMapper);
    }

    @Bean
    public ApplicationAggregator applicationAggregator(ProxyResultsFetcher proxyResultsFetcher,
                                                       List<ProxyResultMapper> proxyResultMappers) {
        return new ApplicationAggregator(proxyResultsFetcher, proxyResultMappers);
    }
}
