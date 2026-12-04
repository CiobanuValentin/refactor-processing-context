# scalproxy pe common-api nou

Sursa: proiectul `scalproxy-clean`, branch `feature/proxy-refactorization-2.0` (pozele din 04.12). Modelul este `bkrevaproxy/MIGRATION.md`; fluxul din listener este identic cu vis, rvdr și eva. Codul existent, transcris, e în `reference/cloud/scalproxy/`.

Spre deosebire de celelalte proxy-uri, apelurile externe sunt REST (`ScalRestExternalClient` + `ScanListApi`), nu SOAP. Clientul REST nu folosește `CollectError`, deci rămâne neschimbat. Partea de OAuth2 / REST client nu se atinge.

**Stare: toate clasele și testele sunt scrise; nimic compilat.** Legacy nevăzut pentru scal.

## Ce se face cu fiecare fișier

Modulul are **aceeași structură de pachete și clase ca în cloud** (ca la vis); se copiază peste proiect fișier cu fișier, după tabelul de mai jos. Fișierele marcate „neschimbat" sunt incluse ca să fie verificate împreună cu restul; nu trebuie recopiate.

`src/main/java/com/bnp/pf/transformation/scalproxy/`

| Fișier | Ce se face |
|---|---|
| `SCALProxyApplication` | neschimbat |
| `client/ScalRestExternalClient` | neschimbat (REST; nu folosea `CollectError`) |
| `config/general/ApplicationServiceConfig` | neschimbat (același constructor în common nou) |
| `config/general/CachingServiceConfig` | neschimbat |
| `config/general/CollectErrorConfig` | **șters** |
| `config/general/GeneralNullOrEmptyCheckServiceConfig` | **șters** |
| `config/general/KafkaConfig` | **înlocuit**: `errorHandler` doar cu reîncercări + log |
| `config/general/ProxyObsBeansConfig` | **nou**: bean-urile din common (`ProxyContextValidator`, `KafkaPublisher`, `ProxyResultPublisher`) |
| `config/general/ScanListApiConfig` | neschimbat |
| `config/gson/GsonConfig`, `config/gson/InstantTypeAdapter` | neschimbate |
| `config/oauth2/Oauth2Config` | neschimbat (OAuth2 nu se atinge) |
| `config/MappingConfig` | neschimbat (nu e în acest folder; conținutul nu era în poze) |
| `config/ScalRestClientConfig` | neschimbat (REST client + OAuth2 nu se ating) |
| `config/ScalServerSecurityConfig` | neschimbat (căile din controller rămân) |
| `controller/ProxyListener` | **înlocuit**: fluxul nou |
| `controller/ScalController` | **înlocuit**: cele trei endpoint-uri întorc `List<GeneralProxyObsDto>` |
| `entity/CheckEntity`, `CheckPersonEntity`, `CheckPersonInitialEntity` | neschimbate |
| `exception/ScalApiException` | neschimbat |
| `kafka/KafkaPublisher` | **șters** (se folosește cel din common); se șterge și pachetul `kafka` |
| `repository/CheckEntityRepository`, `CheckPersonRepository`, `CheckPersonInitialRepository` | **înlocuite**: `findAllBy...` (listă) în loc de `findTopBy...` (`Optional`) |
| `service/IntegrityCheckService` | **înlocuit**: aceleași verificări, pe `ProxyContext`; fără `Gson` |
| `service/MappingService` | **înlocuit**: `ProxyContext`; `registerError` doar cu `ctx.addError`; `fetch...` întorc toate rândurile |
| `utils/BuildDTOsUtility` | neschimbat |

`src/test/java/com/bnp/pf/transformation/scalproxy/`

| Fișier | Ce se face | Teste |
|---|---|---|
| `builder/ApplicationBuilder` | neschimbat (nu e în acest folder; nu era în poze) | - |
| `builder/ContextBuilder` | **nou**: construiește `ProxyContext` din mesaj | - |
| `config/MappingConfigTest` | neschimbat | 12 |
| `config/ProxyObsBeansConfigTest`, `config/KafkaConfigTest` | **noi** | 4 |
| `controller/ProxyListenerTest` | **rescris**: fluxul nou, după modelul vis / rvdr / eva | 8 |
| `controller/ScalControllerTest` | **rescris**: aceleași 3 cazuri, pe liste, + 3 fără rânduri | 6 |
| `service/IntegrityCheckServiceTest` | **rescris**: aceleași 5 scenarii, erorile citite din context | 5 |
| `service/MappingServiceTest` | **adaptat**: aceleași 6 teste `checkScalProcess`; `fetch` pe liste | 8 |

Importuri restrânse în poze, luate din vis (marcate `TODO`): `CachingServiceConfig`, `GsonConfig` (`LocalDateTimeTypeAdapter`), rândurile 3-4 din `ScalRestClientConfig`.

## Unde erau `CollectError` și `GeneralNullOrEmptyCheckService` și ce le înlocuiește

| Clasă | Înainte | Acum |
|---|---|---|
| `ProxyListener` | `correlationEmptyCheck` / `applicationEmptyCheck` / `businessKeyFlowIdEmptyCheck`, `publishStatus` / `publishErrors`, `collectError.addErrorSignal` | `proxyContextValidator.validate(ctx)` + `proxyResultPublisher.publish(...)` |
| `IntegrityCheckService.loanCheckProcess` | `generalNullOrEmptyCheckService.loanNotPresent(pc)` | `ctx.addError("400", LOAN_EMPTY)` |
| `IntegrityCheckService.saveApplication` | `collectError.addError(pc, e)` + `errorMap.put` + `addErrorSignal` | `ctx.addError("500", message)` (același text) |
| `MappingService.registerError` | `collectError.addError(pc, code, message)` + `errorMap.put` + `addErrorSignal` | `ctx.addError(code, message)` |
| `KafkaConfig.errorHandler` | `ProcessingFailedException.findIn` + `KafkaErrorCollector` | doar log |

Codurile și textele erorilor nu se schimbă: `502` (răspuns gol: `SCAL External API call returned an error or empty response`; `ScalApiException`: mesajul ei), `555` (orice altă excepție: mesajul ei), `400` loan lipsă, `500` salvare aplicație eșuată.

O eroare SCAL pe un client nu oprește verificarea celorlalți; rândul se salvează cu eroarea în `ERROR_HANDLER_JSON`, iar statusul final e KO. La fel ca în cloud.

## Diferențe față de cloud

1. Endpoint-urile întorc listă; fără rânduri, listă goală (înainte: dto gol).
2. Excepțiile neașteptate dau status KO + error, fără `ProcessingFailedException`.
3. Dacă `updateApplicationStatus` aruncă: KO + eroare `500` (în cloud: doar log). La fel ca în vis / rvdr / eva, decis 27.11.
4. Mesajul primit se loghează la `debug` (în cloud: `info`).
5. Metodele din controller și `MappingService` au nume la plural (`getCheckEntities`, `fetchCheckEntities`, ...); căile HTTP rămân.

## Importuri văzute în poze, diferite de ce s-a presupus în eva / common

De verificat în celelalte proxy-uri și în common când apar erori de compilare:

| Clasă | În pozele scal | Presupus în eva / common |
|---|---|---|
| `ProducerService` | `com.bnp.pf.transformation.kafkaautoconfigure.service` | `com.bnp.pf.transformation.commons.api.kafka` |
| `Customer`, `Organisation` | `com.bnp.pf.transformation.commons.api.message.input` | `com.bnp.pf.transformation.commons.api.model` |
| `LocalDateTimeUtils` | `com.bnp.pf.transformation.commons.api.generalproxyobs.util` | `com.bnp.pf.transformation.commons.api.utils` |
| `Metadata` (Avro) | `com.bnpp.pf.pfeventstreamsplatform` | `com.bnp.pf.transformation.orchestrator.avro` |

## De confirmat

1. `FLOW_ID` în cele trei tabele: entitățile nu au `unique = true`; de verificat changelog-ul, ca pentru eva (mai multe rânduri pe același flow).
2. Agregatorul (rat) citește acum liste de la `/checkEntity`, `/checkPerson`, `/checkPersonInitial`; vezi nota de compatibilitate din `docs/HANDOFF.md`.
