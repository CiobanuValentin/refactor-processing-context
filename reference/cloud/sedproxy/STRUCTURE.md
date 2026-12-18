# Cloud sedproxy (branch `arval-process-context`): structură (poze din 14.12)

Pachet: `com.bnpp.pf.transformation.sedproxy`

```
builder/      ApplicationBuilderPG                         (transcris)
client/       RestExternalService                          (transcris, complet)
config/oauth2 Oauth2Config, RestClientConfig               (nevăzute)
config/proxy  BKRCKI / BKREVA / BKRVIS / DNB / EventIndicator / RVDR / SCAL MapperConfig   (nevăzute)
config/       ApplicationServiceConfig, CollectErrorConfig, GeneralNullOrEmptyCheckServiceConfig, KafkaConfig (transcris 20.11),
              MappingConfig, ObjectMapperConfig, PartialDataFetcherConfig, ProxyDtoBuilderConfig   (nevăzute)
controller/   SedController (transcris), SedProxyListener (transcris, complet)
dto/restdto/request   ExpertiseData, ExpertiseInformation, MapItem   (nevăzute)
dto/restdto/response  ExpertiseReturn                                (nevăzut)
dto/          BnpOutputMessageDto                          (nevăzut)
entity/       BnpOutputMessageEntity, CheckExpertiseEntity (nevăzute)
kafka/        KafkaPublisher                               (transcris 20.11)
repository/   BnpOutputMessageRepository, CheckExpertiseRepository   (nevăzute)
service/      SedMappingService (parțial), SedNullOrEmptyCheckService (transcris), SedProcessorService (parțial)
util/         Utils, probabil și altele                    (nevăzute)
test/
```

Scripturi SQL văzute ca taburi: `20260513-003-sed-change_businessKey_data_type.sql`, `20260515-004-sed-change_hasError_data_type.sql`. Există și `ExpertiseReturnDtoBuilder.java` (probabil în teste).

## Ce se vede în cloud

1. **Agregarea e inversă față de legacy**: `SedNullOrEmptyCheckService.businessKeyFlowIdEmptyCheck` cheamă `ApplicationBuilderPG` doar când flow-ul **nu** e Arval NL. Legacy agrega tocmai pe Arval (pe restul lua documentul din Elasticsearch, deja completat). Pe Arval, cloud folosește aplicația de pe mesaj, neatinsă.
2. **Aplicația vine de pe mesaj** (`applicationEmptyCheck`), pe orice flow. Dacă pe Arval Camunda nu o trimite, cloud iese cu „application not found".
3. **`rat.compliance` nu are nicio sursă**: `ApplicationBuilderPG` cere scal ×3, dnb, cki, rvdr, vis, eva company, eva person, event indicator. Nimic de la rat. `addProxyData` / `addRATData` (nevăzute încă) citesc probabil tot din risk assessments, deci câmpurile AML pleacă goale către DES.
4. **DES prin REST**, cu doi clienți: `createRestClientWithOauth2` și `createArvalRestClientWithOauth2` (pe flow Arval). La 4xx: `ExpertiseReturn` cu `error = true`, fără mesaj. La 5xx: corpul e parsat ca răspuns valid.
5. `getExpertiseInfo` adaugă sufixul `"_REST"` la `expertiseName` și la `country` (legacy: fără sufix).
6. `mapApplicationToExpertise` întoarce `ExpertiseData` (legacy: `Expertise`) și adaugă în `headerMap` un `MapItem` `currency`.
7. `rawResult` e curățat în cloud: se scot `\n`, ghilimelele și spațiile, apoi `:` devine ` : ` și `,` devine `, `.
8. `getClassificationResults` întoarce `new HashMap<>()` când lista de risk assessments e `null` (legacy: `null`).
9. `addLoanData` are `AMDOWPCASH` = `valueOf(loan.getDownPaymentCash())` (probabil linia 262 nevăzută din legacy).
10. `addCustomersData` e reorganizată față de legacy (`addProxyData`, `addDataToMapItemList`, `addLoanBKRResultHouseholds`) și are în plus `HousingStatus` = `"07"` când holder-ul e companie și `SBI_INDUSTRY_CODE`. De comparat cu liniile 375-405 din legacy (nevăzute).
11. La `isError()`, `SedProcessorService` înregistrează eroarea `400` și aruncă `RestClientException`.
12. În listener, pe Arval pleacă `STATUS=OK` + `scope=sed_data`, **fără `data`**.

13. **Confirmat în `SedProcessorService` (complet acum)**: `scoringResult` e recitit din JSON la fiecare risk assessment de pe loan (rămâne doar ultimul) și nu mai e scris înapoi în `scoringResultJson`, deci `bkr` / `rat.compliance` de pe clienți și companii nu ajung în output. La `isError()` se înregistrează două erori pentru același eșec.
14. Apelurile către celelalte proxy-uri folosesc `createRestClient()` (fără OAuth2); DES folosește cei doi clienți cu OAuth2. Vezi `config.md`.

## Nevăzut încă din cloud

- `SedMappingService` de la linia 620 până la final; `areParametersProvided` cu linia întreagă.
- DTO-urile, entitățile, repository-urile, `config/proxy/*MapperConfig`, `MappingConfig`, testele.

Transcrise în al doilea set (14.12): `config.md` (RestClientConfig, Oauth2Config, PartialDataFetcherConfig, ObjectMapperConfig, yml), `SedProcessorService.java` (complet), `SedMappingService-part2.java` (+ `Utils`).

## Starea proiectului real după integrarea refactorului (poze 18.12)

Changes (17 fișiere): șterse `ApplicationBuilderPG`, `CollectErrorConfig`, `GeneralNullOrEmptyCheckServiceConfig`, `KafkaConfig`, `KafkaPublisher`, `SedNullOrEmptyCheckService`; noi `ArvalSedDataService`, `ProxyObsBeansConfig`, `SavedApplicationLoader`, `SedProcessingService`; modificate `CheckExpertiseRepository`, `PartialDataFetcherConfig`, `pom.xml`, `RestExternalService`, `SedProcessorService`, `SedProxyListener`, `SedProxyListenerTest`. Niciun `application*.yml` în listă.

`src/main` are și pachetul `test/`: `ExpertiseReturnDtoBuilder`, `OrchestrationMessageBuilder`, `Runner` (nevăzute).

`src/test/java/com/bnpp/pf/transformation/sedproxy`:

```
aop/         KafkaListenerInterceptor
builder/     ApplicationBuilderPGTest, BnpOutputMessageDtoBuilder, BnpOutputMessageEntityBuilder, CheckExpertiseEntityBuilder,
             ExpertiseDataDtoBuilder, ExpertiseDtoBuilder, ExpertiseInformationDtoBuilder, GeneralProxyObsDtoBuilder, MapItemDtoListBuilder
controller/  SedProxyListenerTest
kafka/       service/ProducerServiceTest, KafkaPublisherTest
service/     SedMappingServiceTest, SedNullOrEmptyCheckServiceTest, SedProcessorServiceTest
util/        Util, UtilsTest
```
