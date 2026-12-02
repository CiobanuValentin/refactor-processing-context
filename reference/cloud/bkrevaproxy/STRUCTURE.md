# bkrevaproxy (cloud), structura văzută în pozele din 02.12

`src/main/java/com/bnp/pf/transformation/evaproxy/`

- `client/EvaSoapClient`
- `config/general/{ApplicationServiceConfig, CachingServiceConfig, CollectErrorConfig, GeneralNullOrEmptyCheckServiceConfig, GsonConfig, KafkaConfig}`
- `config/{MappingConfig, SoapClientConfig}`
- `controller/{BkrEvaController, ProxyListener}`
- `entity/{CheckEvaCompanyEntity, CheckEvaEntity}`
- `kafka/KafkaPublisher`
- `repository/{CheckEvaCompanyRepository, CheckEvaRepository}`
- `service/{IntegrityCheckService, MappingService}`
- `utils/` (BuildDTOsUtility, nevăzut)
- `EvaProxyApplication`

Transcrise: EvaSoapClient, BkrEvaController, ProxyListener, KafkaPublisher, cele două repository-uri, IntegrityCheckService, MappingService (liniile 1-178; restul lipsește).
