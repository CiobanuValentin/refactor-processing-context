// Transcris din poze (04.12) - cloud scalproxy, doar referinta. config/general, cate un fisier in proiect.
package com.bnp.pf.transformation.scalproxy.config.general;

// --- CollectErrorConfig.java (se sterge)
@Configuration
public class CollectErrorConfig {
    @Bean
    public CollectError createCollectError() { return new CollectError(); }
}

// --- GeneralNullOrEmptyCheckServiceConfig.java (se sterge)
import com.bnp.pf.transformation.commons.api.error.CollectError;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.GeneralNullOrEmptyCheckService;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GeneralNullOrEmptyCheckServiceConfig {
    @Bean
    public GeneralNullOrEmptyCheckService createGeneralNullOrEmptyCheckService(CollectError collectError) {
        return new GeneralNullOrEmptyCheckService(collectError);
    }
}

// --- ApplicationServiceConfig.java (neschimbat)
import com.bnp.pf.transformation.commons.api.generalproxyobs.repo.ApplicationRequestRepository;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.ApplicationService;
import org.modelmapper.ModelMapper;

@Configuration
public class ApplicationServiceConfig {
    @Bean
    public ApplicationService createApplicationService(ModelMapper modelMapper, ApplicationRequestRepository applicationRequestRepository) {
        return new ApplicationService(modelMapper, applicationRequestRepository);
    }
}

// --- CachingServiceConfig.java (neschimbat)
@Configuration
public class CachingServiceConfig {
    @Bean
    public CachingService createCachingService(ModelMapper modelMapper, GeneralProxyObsCacheRepository generalProxyObsCacheRepository) {
        return new CachingService(modelMapper, generalProxyObsCacheRepository);
    }
}

// --- KafkaConfig.java (se simplifica)
@Configuration
@Slf4j
public class KafkaConfig {
    @Value("${kafka.retries.max.attempts}")
    private int maxAttempts;

    @Value("${kafka.retries.interval}")
    private int interval;

    @Value("${kafka.producers[1].topic}")
    private String errorTopic;

    @Value("${app.version:unknown}")
    private String version;

    @Bean
    public DefaultErrorHandler errorHandler(@Autowired KafkaPublisher kafkaPublisher, @Autowired KafkaErrorCollector kafkaErrorCollector) {
        return new DefaultErrorHandler((ConsumerRecord<?, ?> rec, Exception ex) -> {
            log.error("Recovery triggered for Kafka message. Topic = {}, partition = {}, offset = {}",
                    rec.topic(), rec.partition(), rec.offset(), ex);

            ProcessingContext pc = ProcessingFailedException.findIn(ex).orElse(null);

            if (Objects.isNull(pc)) {
                log.warn("No ProcessingContext for offset {}", rec.offset());
                return;
            }

            String correlation = new String(rec.headers().headers(CORRELATION_HEADER).iterator().next().value(), StandardCharsets.UTF_8);

            Iterator<Map.Entry<String, Signal>> errorSignalIterator = kafkaErrorCollector.getAllErrorSignalMap(pc).entrySet().iterator();

            while (errorSignalIterator.hasNext()) {
                Map.Entry<String, Signal> next = errorSignalIterator.next();
                kafkaPublisher.publishToKafka(errorTopic, correlation, next.getValue(), LocalDateTime.now(), version);
                errorSignalIterator.remove();
            }
        }, new FixedBackOff(interval, maxAttempts));
    }
}
