# scalproxy (cloud), structura văzută în pozele din 04.12

Proiect `scalproxy-clean`, branch `feature/proxy-refactorization-2.0`.

`src/main/java/com/bnp/pf/transformation/scalproxy/`

- `client/ScalRestExternalClient` (REST, `ScanListApi`; nu folosește `CollectError`)
- `config/general/{ApplicationServiceConfig, CachingServiceConfig, CollectErrorConfig, GeneralNullOrEmptyCheckServiceConfig, KafkaConfig, ScanListApiConfig}`
- `config/gson/{GsonConfig, InstantTypeAdapter}`
- `config/oauth2/Oauth2Config`
- `config/{MappingConfig, ScalRestClientConfig, ScalServerSecurityConfig}`
- `controller/{ProxyListener, ScalController}`
- `entity/{CheckEntity, CheckPersonEntity, CheckPersonInitialEntity}`
- `exception/ScalApiException`
- `kafka/KafkaPublisher`
- `repository/{CheckEntityRepository, CheckPersonInitialRepository, CheckPersonRepository}`
- `service/{IntegrityCheckService, MappingService}`
- `utils/BuildDTOsUtility`
- `SCALProxyApplication`

`src/test/java/com/bnp/pf/transformation/scalproxy/`

- `builder/ApplicationBuilder` (nevăzut)
- `config/MappingConfigTest`
- `controller/{ProxyListenerTest, ScalControllerTest}`
- `service/{IntegrityCheckServiceTest, MappingServiceTest}`

Transcrise aici: clasele atinse de migrare și testele lor. Neatinse și netranscrise (văzute, fără legătură cu migrarea):
`Oauth2Config`, `ScalRestClientConfig`, `ScalServerSecurityConfig`, `ScanListApiConfig`, `GsonConfig`, `InstantTypeAdapter`,
`ApplicationServiceConfig`, `CachingServiceConfig`, entitățile, `ScalApiException`, `SCALProxyApplication`, `MappingConfigTest`.

Importuri confirmate din poze (diferite de ce era presupus în eva):

| Clasă | Pachet |
|---|---|
| `Customer`, `Organisation`, `Application`, `Loan` | `com.bnp.pf.transformation.commons.api.message.input` |
| `LocalDateTimeUtils` | `com.bnp.pf.transformation.commons.api.generalproxyobs.util` |
| `ProducerService` | `com.bnp.pf.transformation.kafkaautoconfigure.service` |
| `OrchestrationMetaDataHandler` | `com.bnp.pf.transformation.commons.api.utils` |
| `Metadata` (Avro) | `com.bnpp.pf.pfeventstreamsplatform` |
| `OrchestrationMessage`, `Signal` | `com.bnp.pf.transformation.orchestrator.avro` |
| `GsonInstance` | `com.bnp.pf.transformation.commons.api.generalproxyobs.builder.gson` |
