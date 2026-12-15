// REFERINTA - cod existent (cloud, ratproxy), transcris din poze. Nu se compileaza.
// Oauth2Config, RestClientConfig, config/proxy/*MapperConfig, StringPatternUtils, RATProxyApplication si
// GeneralNullOrEmptyCheckServiceConfig: copiate neschimbat (sau sterse) in ratproxy/; vezi ratproxy/MIGRATION.md.

// config/GeneralNullOrEmptyCheckServiceConfig (se sterge)
@Configuration
public class GeneralNullOrEmptyCheckServiceConfig {

    @Bean
    public GeneralNullOrEmptyCheckService createGeneralNullOrEmptyCheckService(CollectError collectError) {
        return new GeneralNullOrEmptyCheckService(collectError);
    }
}

// config/proxy/BKREVAMapperConfig (la fel pentru BKRCKI, BKRVIS, DNB, EventIndicator, RVDR, SCAL)
@Configuration
public class BKREVAMapperConfig {
    @Bean
    public BKREVAMapper createBKREVAMapper() { return new BKREVAMapper(); }
}

// RATProxyApplication
@EnableAspectJAutoProxy(proxyTargetClass = true)
@SpringBootApplication(scanBasePackages = {"org.springframework.util",
        "com.bnpp.pf.transformation.ratproxy"})
@EnableJpaAuditing
@EnableJpaRepositories({"com.bnpp.pf.transformation.ratproxy.repository",
        "com.bnp.pf.transformation.commons.api.generalproxyobs.repo"})
@EntityScan({"com.bnpp.pf.transformation.ratproxy.entity",
        "com.bnp.pf.transformation.commons.api.generalproxyobs.entity"})
public class RATProxyApplication {
    public static void main(String[] args) {
        SpringApplication.run(RATProxyApplication.class, args);
    }
}

// utils/StringPatternUtils
@UtilityClass
public class StringPatternUtils {
    public boolean patternMatches(String element, String regexPattern) {
        return Pattern.compile(regexPattern)
                .matcher(element)
                .matches();
    }
}
