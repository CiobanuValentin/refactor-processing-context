# bkrckiproxy (cloud, branch `arval`), structura văzută în pozele din 07.12

`src/main/java/com/bnpp/pf/transformation/ckiproxy/`

- `builder/ApplicationBuilderPG`
- `client/SoapClient`
- `config/proxy/{BKRCKIMapperConfig, BKREVAMapperConfig, BKRVISMapperConfig, DNBMapperConfig, EventIndicatorMapperConfig, RVDRMapperConfig, SCALMapperConfig}`
- `config/{ApplicationServiceConfig, CachingServiceConfig, CollectErrorConfig, GeneralNullOrEmptyCheckServiceConfig, KafkaConfig, MappingConfig, PartialDataFetcherConfig, ProxyDtoBuilderConfig, RestClientConfig, SoapClientConfig}`
- `controller/{BkrCkiController, ProxyConsumer}`
- `dto/CheckCkiRequestAndResponseDto`
- `entity/CheckCkiRequestAndResponseEntity`
- `internalfetcher/CkiFetcher`
- `kafka/KafkaPublisher`
- `repository/CheckCkiRequestAndResponseRepository`
- `service/{CkiNullOrEmptyCheckService, MappingService}`
- `test/` (un pachet `test` sub `main`, nevăzut)
- `CkiProxyApplication`

Transcrise: ApplicationBuilderPG, SoapClient, BkrCkiController, ProxyConsumer, KafkaPublisher, repository, CkiNullOrEmptyCheckService, MappingService (complet, liniile 49-262).
Nevăzute: `config/*`, dto, entity, `CkiFetcher`, pachetul `test`, testele, `application.yml`.
