# dnbproxy (cloud), structura văzută în pozele din 04.12

Proiect `dnbproxy-cloud-project`, branch `133 on refactor`. Pachet `com.bnpp.pf.transformation.dnbproxy` (legacy: `com.bnp...`).

`src/main/java/com/bnpp/pf/transformation/dnbproxy/`

- `config/{ApiClientConfig, ApplicationServiceConfig, CachingServiceConfig, CollectErrorConfig, GeneralNullOrEmptyCheckServiceConfig, KafkaConfig, MappingConfig}`
- `controller/{DnbController, ProxyListener}`
- `entity/{CompanyCheckEntity, CompanyEventEntity}`
- `kafka/KafkaPublisher`
- `repository/{CompanyCheckRepository, CompanyEventRepository}`
- `service/{DnbNullOrEmptyCheckService, MappingService}`
- `test/{OrchestrationMessageBuilder, ResponseRootBuilder, Runner}` (în `src/main`; conținut nevăzut)
- `DNBProxyApplication`

`src/main/resources/`: `certs/{DEV-KEYSTORE, DEV-TRUSTSTORE}`, `db/changelog/migrations/*.sql` (6), `db.changelog-master.xml`, `swagger/DNB.json`, `application-local.yml`.

`src/test/java/.../dnbproxy/`: `builder`, `controller`, `kafka`, `service` (conținut nevăzut).

Transcrise aici: `MappingService`, `ProxyListener`, `DnbNullOrEmptyCheckService`. Restul, pe scurt:

- `ApiClientConfig`: `ApiClient` din `PfRestClientBuilderFactory.restClient("dnb-backend-endpoint")`, base path `${pfspring.rest.clients.dnb-backend-endpoint.root-uri}`; bean `WrapperControllerV2Api(apiClient)`. Copiat neschimbat în modulul nou.
- `ApplicationServiceConfig`, `CachingServiceConfig`: ca la scal.
- `KafkaConfig`: `DefaultErrorHandler` cu `ProcessingFailedException.findIn` + `KafkaErrorCollector` (ca la scal înainte).
- `MappingConfig`: maparea din legacy (`Organisation` -> `RequestCompany`, `DNB_CCDP`) + `CompanyCheckEntity` / `CompanyEventEntity` -> `GeneralProxyObsDto` (+ `skipFields` pentru câmpurile celorlalte proxy-uri). Copiat neschimbat.
- `DnbController`: `GET /companyCheck`, `GET /companyEvent`, câte un `GeneralProxyObsDto`.
- Entitățile: `COMPANY_CHECK` / `COMPANY_EVENT`: `id` (secvențele `company_check_seq` / `company_event_seq`), `FLOW_ID`, `CREATION` (`@CreatedDate`), `BUSINESS_KEY`, `REQUEST_COMPANY_JSON`, `RESPONSE_ROOT_JSON`, `ERROR_HANDLER_JSON` (100000). Copiate neschimbate.
- Repository-uri: `Optional<...> findTopByBusinessKeyAndFlowIdOrderByCreationDesc`.
- `KafkaPublisher`: identic cu cel din scal / vis (se șterge).

## Scripturile SQL (în ordine)

1. `20260319-001`: schema `dnbproxy` + `dnbproxy.application_request` (`business_key INT`), `dnbproxy.company_check`, `dnbproxy.company_event`, `dnbproxy.dnb_proxy_cache`.
2. `20260319-002`: secvențele `dnbproxy.company_check_seq` / `company_event_seq` (start 50, increment 50).
3. `20260414-003`: aceleași 4 tabele, fără schemă.
4. `20260414-004`: aceleași secvențe, fără schemă.
5. `20260424-005`: `DROP dnb_proxy_cache`, `CREATE general_proxy_obs_cache`.
6. `20260512-006`: `application_request.business_key` -> `BIGINT`.

Starea finală (fără schemă): `application_request`, `company_check`, `company_event`, `general_proxy_obs_cache` + cele două secvențe. Schema `dnbproxy` din 001/002 rămâne neutilizată.
