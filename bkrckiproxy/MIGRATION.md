# bkrckiproxy pe common-api nou

**Stare (07.12): clasele din `main` sunt scrise, testele nu.** Nimic compilat. Legacy e în `reference/legacy/bkrckiproxy/`, cloud (branch `arval`) în `reference/cloud/bkrckiproxy/`.

## Ce are în plus față de celelalte proxy-uri

1. **Flow Arval** în cloud (înainte: `ArvalProcessingContext` + `ProcessingContext`). În common nou există deja `ProxyContext.of(ArvalOrchestrationMessage, ...)`, `isArvalNlFlow()`, `ProxyResultPublisher.publishArval(...)` și `publishArvalStatus(...)`. De văzut în cloud: al doilea listener / topic, ce diferă în procesare, ce se publică.
2. **Reguli de eligibilitate** în `MappingService.checkCki` (legacy), care trebuie păstrate 1:1:
   - parametrii CKI (`channel`, `company`, `label`) lipsă: eroare `400` „CKI Parameters not received";
   - `isEligibleCustomers(loan)`: creditType 1 sau 3 e eligibil doar cu o companie VOF / EENMANSZAAK / CV;
   - pe client: nu U0x și `isEligibleCustomersCoHolder` (la creditType 1 sau 3 cu companii: doar `CO_HOLDER`);
   - neeligibil: doar log, status OK.
3. **Salvare**: la răspuns cu erori, legacy salva rândul fără `response` (`if (ckiResponse.getErrors() == null) setResponse`).
4. **Cache**: răspunsurile din cache se folosesc doar dacă au răspuns și nu au erori, în perioada `request.validity`.
5. **SOAP**: `502` cu `API_GATEWAY_ERROR` la SOAP fault, `555` cu mesajul excepției în rest; apelul folosește `Holder` pentru rezultat și erori.
6. **OAuth**: `OAuthHeaderInterceptor` pune headerul `Authorization` pe apelul SOAP.

## Flow-ul Arval NL (diagrama `arval_nl_seq_diagram__cloud.svg` + clarificarea lui Valentin, 07.12)

Ce arată diagrama pentru cki:

**A. Topicul `ARVAL_APPLICATION`** (în afara Camunda):
1. cki consumă mesajul și verifică `sender == arvl`;
2. salvează inputForm-ul ca Application;
3. publică pe `ARVAL_APPLICATION_STATUS` inputForm-ul ca Application;
4. „update (bkrckiproxy saved successfully inputForm as ArvalRequestAndResponseDto)".

**B. Topicul `CUSTOMER_IDENTIFICATION_CKI`** (task-ul `bkr.cki` din Camunda), numerotat ca în mesajul lui Valentin:
1. cki consumă `CUSTOMER_IDENTIFICATION_CKI`;
2. verifică `sender == arvl`;
3. citește aplicația curentă, ia token OAuth, apelează SOAP `CKIService`, actualizează aplicația curentă;
4. publică pe `ARVAL_APPLICATION_STATUS` inputForm-ul actualizat, ca Application (nu e orchestrat de Camunda);
5. publică pe `CUSTOMER_CREDIT_HISTORY_CKI` (statusul către Camunda).

**Regula corectă (după discuția lui Valentin cu Marvin și Cristian), diferită de diagramă:** 1, 3 și 5 se întâmplă mereu, pentru orice flow; 2 se verifică mereu; **4 se întâmplă doar dacă 2 e adevărat**. Adică verificarea CKI e aceeași pentru toate flow-urile, iar Arval adaugă doar publicarea pe `ARVAL_APPLICATION_STATUS`.

## Decizii (Valentin, 07.12)

1. **cki nu e agregator.** Cloud construiește acum aplicația cu `ApplicationBuilder` (ca rat / sed); e greșit și se scoate. Aplicația se ia ca în legacy: aplicația curentă a proxy-ului, fără date de la alte proxy-uri.
2. **Multe metode din legacy `MappingService` sunt cod mort** (`createRiskAssessment(s)`, `createClassificationResult`, `isCkiExists`, `validApplicantName` și tot ce chemă ele: folosite doar în teste). Nu se migrează; maparea rezultatului CKI pe aplicație se face în common (`BKRCKIMapper`), la agregatoare.
3. Legacy rămâne referința pentru verificare (eligibilitate, cache, salvare, SOAP); flow-ul Arval se adaugă peste.

## Întrebări deschise pentru flow-ul Arval

1. „Update current application" (B3): ce se scrie pe aplicație dacă cki nu mai mapează rezultatul? De văzut în cloud ce face acum.
2. Ce conține mesajul de pe `ARVAL_APPLICATION_STATUS` (B4): aplicația întreagă în proprietăți, ce scope?
3. La KO pe flow Arval: se mai publică B4?
4. `sender == arvl`: câmpul din mesaj (în common: `flowId` care începe cu `arvl`, `isArvalNlFlow()`), de confirmat că e același lucru.
5. Partea A (`ARVAL_APPLICATION`): rămâne în cki, cu mesaj `ArvalOrchestrationMessage`?

## Ce se face cu fiecare fișier

`src/main/java/com/bnpp/pf/transformation/ckiproxy/`

| Fișier | Ce se face |
|---|---|
| `builder/ApplicationBuilderPG` | **șters**: cki nu e agregator |
| `internalfetcher/CkiFetcher` | **șters** (îl folosea doar builder-ul; de verificat usages) |
| `config/proxy/*MapperConfig` (7 clase) | **șterse** |
| `config/PartialDataFetcherConfig`, `ProxyDtoBuilderConfig` | **șterse** |
| `config/RestClientConfig` | **șters** dacă îl folosea doar fetcher-ul (de verificat) |
| `config/CollectErrorConfig`, `GeneralNullOrEmptyCheckServiceConfig` | **șterse** |
| `config/KafkaConfig` | **înlocuit** sau șters, ca la celelalte proxy-uri; nu mai există `ProcessingFailedException` / `ArvalProcessingFailedException` |
| `config/ProxyObsBeansConfig` | **nou** |
| `config/ApplicationServiceConfig`, `CachingServiceConfig`, `MappingConfig`, `SoapClientConfig` | neschimbate (nevăzute) |
| `kafka/KafkaPublisher` | **șters** (cel din common are și `arvalPublishToKafka`) |
| `controller/ProxyConsumer` | **înlocuit**: ambele fluxuri pe `ProxyContext` |
| `controller/BkrCkiController` | **înlocuit**: `/checkCki` întoarce `List<GeneralProxyObsDto>` |
| `client/SoapClient` | **înlocuit**: fără `CollectError`, `index`, `errorMessage` |
| `service/CkiNullOrEmptyCheckService` | **șters**, înlocuit de `service/IntegrityCheckService` (nou) |
| `service/MappingService` | **înlocuit** |
| `repository/CheckCkiRequestAndResponseRepository` | **înlocuit**: `findAllBy...OrderByCreationDesc` |
| `dto/`, `entity/` | neschimbate (nevăzute) |

## Probleme găsite în cloud și cum sunt tratate

1. **Aplicația construită cu `ApplicationBuilderPG`**: cki chema celelalte 6 proxy-uri și mapa rezultatele lor (și pe ale lui, din rulări anterioare) pe aplicație înainte de a o salva. Scos; se salvează aplicația din mesaj.
2. **Stare partajată**: `CkiNullOrEmptyCheckService.application` era câmp pe un bean singleton, scris de fluxul granting și citit de `arvalSaveApplication`. Fluxul Arval salva deci ultima aplicație văzută de fluxul granting (sau `null`), nu pe cea din mesajul Arval; două mesaje simultane se puteau încurca. Acum aplicația se citește din context.
3. **Cache**: cheia era `ckiRequest.hashCode()` pe obiectul generat din WSDL, fără compararea cererii. Dacă clasa nu suprascrie `hashCode`, cache-ul nu nimerește niciodată; dacă o suprascrie, două cereri diferite cu același hash ar primi același răspuns. Acum: hash-ul JSON-ului cererii + compararea textului, ca în vis / rvdr / eva. **De confirmat.**
4. **Erorile salvate pe rând**: cloud punea în `errorHandlerJson` toate erorile adunate în context până atunci (și ale clienților anteriori). Legacy salva erorile clientului respectiv; așa e acum.
5. **Validările nu opreau procesarea**: după o verificare eșuată, consumer-ul mergea mai departe (`loanCheck` pe aplicație `null` dădea excepție și retry). Acum validatorul oprește, se publică KO + error.
6. **Endpoint**: întorcea un singur rând sau `null`; acum listă.

## Diferențe față de legacy care rămân (existau deja în cloud)

1. La răspuns cu erori, legacy salva rândul fără `response`; cloud salvează JSON-ul răspunsului. Pentru mapperul din common e echivalent (verifică `getResult() != null`).
2. Textele de pe topicul de error sunt cele din cloud: `CKI Returned error <cod>:<mesaj>`, `error when executing external soap call singleBkrRequest() <mesaj>`, `Parameters for CKI request not provided in the application request for business key <bk> and flowId <flow>` (legacy: „CKI Parameters not received").
3. Cache: legacy căuta după câmpurile persoanei și `request.validity`; cloud după hash, valabilitatea e în `CachingService` din common (nevăzut).

## Flow-ul Arval în codul nou

- `consumeGranting`: după `publish(...)`, dacă `ctx.isArvalNlFlow()` și nu sunt erori, `publishArvalStatus` pe `kafka.producers[2]` cu `scope=bkr_cki_data`. Mesajul conține `STATUS=OK` + `scope`, **nu aplicația** (așa era și în cloud, deși diagrama spune „passing updated inputForm as Application").
- `consumeArval` (`kafka.consumers[1]`): validare, salvarea aplicației, apoi `publishArval`: la OK `STATUS=OK` + `scope=application_data` pe topicul Arval; la KO `STATUS=KO` pe topicul Arval și erorile pe topicul de error, ca mesaje Arval.

Întrebări rămase pentru Arval:
1. Pe flow Arval cu KO la verificarea CKI nu pleacă nimic pe topicul Arval (ca în cloud). E corect?
2. Diagrama spune că mesajul de pe `ARVAL_APPLICATION_STATUS` duce aplicația actualizată; codul din cloud nu o trimite. Cine are dreptate?
3. `consumeArval` nu verifică `sender == arvl` (nici în cloud).

## Ce mai lipsește (poze)

Cloud:
1. Testele existente (`src/test`): lista și clasele pentru `ProxyConsumer`, `MappingService`, `SoapClient`, `CkiNullOrEmptyCheckService`, controller.
2. `SoapClient` și `MappingService` cu importurile desfăcute (pachetul WSDL, `CkiParameters`, `StringUtil`, constantele `VOF` / `EENMANSZAAK` / `CV`, `COMPANY_PERSON` / `CO_HOLDER`).
3. `dto/CheckCkiRequestAndResponseDto` și `entity/CheckCkiRequestAndResponseEntity`.
4. `application.yml`: `kafka.consumers`, `kafka.producers` (3 topicuri), `proxy-name`.
5. `KafkaConfig` și `RestClientConfig`; usages pentru `CkiFetcher`; ce e în pachetul `test` de sub `main`.
6. Dacă `SingleBkrRequest` (generat din WSDL) are `hashCode()` / `equals()`.
