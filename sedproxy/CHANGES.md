# sedproxy: ce s-a schimbat față de cloud, clasă cu clasă

Comparat cu branch-ul `arval-process-context` (transcris în `reference/cloud/sedproxy/`). Numerele de linii din cloud sunt cele din poze.

## De ce sunt mai puține linii

Logica de business nu s-a scurtat. S-a scurtat „instalația" din jurul ei:

1. **O eroare = o linie.** În cloud fiecare eroare cerea patru apeluri (`log.error`, `collectError.addError`, `processingContext.getErrorMap().put(ERROR_MESSAGE + index...)`, `collectError.addErrorSignal`). Acum e `ctx.addError(cod, mesaj)`; restul îl face common.
2. **Publicarea a ieșit din listener.** Cele ~30 de linii cu status OK / KO, iteratorul peste `errorSignalMap` și `mapSignalToArvalSignal` sunt acum `proxyResultPublisher.publish(...)` din common.
3. **Validările generale au ieșit din sed.** Correlation, application, businessKey, flowId sunt în `ProxyContextValidator` din common.
4. **Sed nu mai agregă pe flow obișnuit.** `ApplicationBuilderPG` (10 apeluri fetcher + mapper) a dispărut; aplicația vine agregată din rat.
5. **Cod duplicat sau de diagnostic scos**: `callArvalExpertise` era copia lui `expertise`; logurile de introspecție a `ObjectMapper`-ului; patru metode aproape identice pentru risk assessments.

`SedMappingService` (~750 de linii, cea mai mare clasă) **nu se schimbă deloc**.

## `controller/SedProxyListener` — rescris (cloud 120 de linii → 97)

| Cloud | Acum | De ce |
|---|---|---|
| `consume(...)`: `new ProcessingContext()`, 4 apeluri de verificare, apoi blocul OK / KO cu publicare | `consume(...)`: loader → `ProxyContext.of` → `validate` → `sedProcessingService.process` → `updateApplicationStatus` → `publish` | fluxul comun al tuturor proxy-urilor |
| `@Header(CORRELATION_HEADER)` obligatoriu | `required = false` | lipsa headerului ajunge la validator, nu aruncă Spring înainte de metodă |
| `catch (RuntimeException) → throw ProcessingFailedException` (retry Kafka) | `catch → ctx.addUnexpectedError(e)` (KO + error `500`, fără retry) | ca în legacy |
| publicarea pe Arval inline: `scope=sed_data`, **fără `data`** | `publishArvalStatus(ctx, arvalSedData)`: `scope=sed_data` + `data`, doar la OK | Arval citește `data`; fără ea dă eroare |
| `mapSignalToArvalSignal(Signal)` | **șters** | conversia e în `ProxyResultPublisher.publishArvalStatus` |
| câmpul `ckiNullOrEmptyCheckService` (același bean injectat de două ori) | **șters** | duplicat |

## `service/SedNullOrEmptyCheckService` — **șters**, înlocuit de `service/SedProcessingService` (72 → 66)

| Cloud | Acum | De ce |
|---|---|---|
| `businessKeyFlowIdEmptyCheck(message, context, proxyName)`: verificare generală + `applicationBuilderPG.buildApplication` (doar non-Arval) + `saveApplicationRequest` | împărțit: verificarea → `ProxyContextValidator`; agregarea → vezi mai jos; salvarea → `SedProcessingService.process` | fiecare pas la locul lui |
| agregare cu toate sursele, doar pe **non-Arval** | pe non-Arval **nimic** (aplicația vine agregată din rat); pe **Arval** `applicationAggregator.enrich(ctx, [CKI])` | decizia echipei (16.12) + legacy agrega pe Arval |
| `loanCheckProcessor(context)`: loan `null`, fără clienți și companii, altfel `processor(...)` | `process(ctx)`: aceleași două verificări, aceleași texte, apoi `sedProcessorService.process(ctx)` | logica identică; erorile cu `ctx.addError` |
| câmpuri nefolosite: `mappingService`, `modelMapper`, `gson` | **șterse** | nu erau folosite |

## `service/SedProcessorService` — același rol, rescris (177 → 152)

| Cloud | Acum | De ce |
|---|---|---|
| `processor(application, flowId, index, errorMessage, processingContext)` | `process(ctx)` | tot ce era parametru e în `ProxyContext` |
| corpul try-ului din `processor` | mutat în `callExpertSystem(ctx, application, checkExpertise)` | lizibilitate; aceiași pași, aceeași ordine |
| la `isError()`: înregistra eroarea `400` **și** arunca `RestClientException`, prinsă mai jos ca a doua eroare | o singură eroare `400`, `return` | o eroare pentru un eșec |
| `scoringResult` recitit din JSON la fiecare risk assessment de pe loan și niciodată scris înapoi | `scoringResultOf(output)` o dată, `addRiskAssessments`, apoi `output.setScoringResultJson(...)` | în cloud rămânea doar ultimul de pe loan, iar `bkr` / `rat.compliance` se pierdeau; legacy le trimitea pe toate |
| `addCustomerForBkr`, `addCustomerForRat`, `verifyRatCompliance`, `verifyBkrAndRatCompliance` | **contopite** în `addRiskAssessments(scoringResult, application)` + `add(scoringResult, list, onlyCodes)` | aceleași reguli: tot de pe loan; `bkr` + `rat.compliance` de pe clienți; `rat.compliance` de pe companii |
| `populateCollectError(e, ...)`: `503` cu text propriu dacă mesajul e gol, altfel `addError(e)` | `catch (RuntimeException)` în `process`: `503` + „SED request failed for business key … and flow ID …: <mesaj>" | un singur loc; prinde orice excepție, nu doar `RestClientException` |
| `areParametersProvided(application)` | **neschimbat** (5 parametri) | |
| „SED Parameters not received" `400` | **neschimbat** | |
| `statusMessage.getProperties().put("bnpOutputMessage", ...)` | `ctx.putResultProperty(BNP_OUTPUT_MESSAGE, ...)` | publisher-ul pune proprietățile doar la OK |
| rândul `CHECK_EXPERTISE` salvat mereu, cu cerere, răspuns, erori | **neschimbat** | |
| salvarea în `BNP_OUTPUT_MESSAGE` | **neschimbată** | |

## `client/RestExternalService` — același rol (≈115 → 96)

| Cloud | Acum | De ce |
|---|---|---|
| `expertise(expertiseData, flowId)` | același nume și semnătură; alege clientul (`arvalRestClient` pe `arvl`, altfel `restClient`) și face apelul | |
| `callArvalExpertise(requestBody)` | **șters** | era copia lui `expertise` cu alt client |
| logurile cu naming strategy, proprietăți și mix-in-uri | **șterse** | diagnostic rămas de la AER_M2CBE-939 |
| serializare eșuată → cererea pleca goală | `toJson(...)` aruncă, apelul nu se mai face | să nu plece cerere goală la DES |
| 4xx → `ExpertiseReturn` cu `error = true` | **neschimbat** | |
| 5xx → corpul parsat ca răspuns valid | 5xx → excepție (KO `503`) | un 5xx nu e o decizie |
| `ping()` | **neschimbat** | |

## Clase noi

| Clasă | Ce face | De ce |
|---|---|---|
| `service/SavedApplicationLoader` — `addSavedApplication(message)`, `fetch(...)`, `setApplication(...)`, `applicationUri(...)` | ia aplicația după `Signal.businessKey` din rat (`/application`) sau, pe Arval, din cki, și o pune pe mesaj înainte de `ProxyContext.of`; dacă nu o găsește, KO „application not found" | sed nu mai lucrează cu aplicația de pe mesaj (ca în legacy) |
| `service/ArvalSedDataService` — `getSedDataJson(businessKey, flowId)`, `toCheckSedExpertise(row)`, `parse(json)` | construiește `data` pentru Arval din rândurile `CHECK_EXPERTISE` | cloud nu trimitea `data` |
| `repository/CheckExpertiseRepository.findAllByBusinessKeyAndFlowIdOrderByCreationDesc` | metodă nouă | pentru `ArvalSedDataService` |
| `config/ProxyObsBeansConfig` | bean-urile din common: validator, `KafkaPublisher`, `ProxyResultPublisher` | ca la celelalte proxy-uri |

## Șterse, cu înlocuitorul

| Clasă din cloud | Înlocuită de |
|---|---|
| `builder/ApplicationBuilderPG` | non-Arval: aplicația din rat; Arval: `ApplicationAggregator.enrich(ctx, [CKI])` din common |
| `service/SedNullOrEmptyCheckService` | `service/SedProcessingService` |
| `kafka/KafkaPublisher` | `KafkaPublisher` + `ProxyResultPublisher` din common |
| `config/KafkaConfig` | nimic (fără retry, ca în legacy) |
| `config/CollectErrorConfig`, `GeneralNullOrEmptyCheckServiceConfig`, `ApplicationServiceConfig` | `ProxyContext` / `ProxyContextValidator` din common (`ApplicationServiceConfig`: de păstrat doar dacă `ApplicationService` nu e deja bean prin common) |

## Înlocuite

- `config/PartialDataFetcherConfig`: acum declară `ProxySourceProperties`, `ProxyResultsFetcher`, `ApplicationAggregator` (ca în rat).

## Neschimbate (nu se ating)

`service/SedMappingService`, `util/Utils`, `dto/*`, `entity/*`, `repository/BnpOutputMessageRepository`, `config/MappingConfig`, `config/ObjectMapperConfig`, `config/ProxyDtoBuilderConfig`, `config/proxy/*MapperConfig`, `config/oauth2/*`, `controller/SedController`, scripturile Liquibase.
