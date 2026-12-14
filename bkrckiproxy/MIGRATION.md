# bkrckiproxy pe common-api nou

**Stare (09.12): clasele din `main` și testele sunt scrise; importurile sunt cele reale (poze 09.12).** Nimic compilat sau rulat aici. Legacy e în `reference/legacy/bkrckiproxy/`, cloud (branch `arval`) în `reference/cloud/bkrckiproxy/`.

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
| `internalfetcher/CkiFetcher` | **înlocuit**: listă de `CheckCkiPersonDto` + JSON pentru Arval |
| `config/proxy/*MapperConfig` (7 clase) | **șterse** |
| `config/PartialDataFetcherConfig` | **șters** |
| `config/ProxyDtoBuilderConfig` | neschimbat (îl folosește `CkiFetcher`) |
| `config/RestClientConfig` | **șters** dacă îl folosea doar fetcher-ul (de verificat) |
| `config/CollectErrorConfig`, `GeneralNullOrEmptyCheckServiceConfig` | **șterse** |
| `config/KafkaConfig` | **șters** (așa e deja în proiectul real, 09.12); vezi „Rămas deschis" |
| `config/ProxyObsBeansConfig` | **nou** |
| `config/ApplicationServiceConfig`, `CachingServiceConfig`, `MappingConfig`, `SoapClientConfig` | neschimbate (nevăzute) |
| `kafka/KafkaPublisher` | **șters** (cel din common are și `arvalPublishToKafka`) |
| `controller/ProxyConsumer` | **înlocuit**: ambele fluxuri pe `ProxyContext` |
| `controller/BkrCkiController` | **înlocuit**: `/checkCki` întoarce `List<GeneralProxyObsDto>` |
| `client/SoapClient` | **înlocuit**: fără `CollectError`, `index`, `errorMessage` |
| `service/CkiNullOrEmptyCheckService` | **șters**, înlocuit de `service/IntegrityCheckService` (nou) |
| `service/ArvalApplicationLoader` | **nou** (10.12): aplicația din DB pe flow Arval |
| `service/MappingService` | **înlocuit** |
| `repository/CheckCkiRequestAndResponseRepository` | **înlocuit**: `findAllBy...OrderByCreationDesc` |
| `dto/`, `entity/` | neschimbate (transcrise în `reference/cloud/bkrckiproxy/`) |

## Probleme găsite în cloud și cum sunt tratate

1. **Aplicația construită cu `ApplicationBuilderPG`**: cki chema celelalte 6 proxy-uri și mapa rezultatele lor (și pe ale lui, din rulări anterioare) pe aplicație înainte de a o salva. Scos; se salvează aplicația din mesaj.
2. **Stare partajată**: `CkiNullOrEmptyCheckService.application` era câmp pe un bean singleton, scris de fluxul granting și citit de `arvalSaveApplication`. Fluxul Arval salva deci ultima aplicație văzută de fluxul granting (sau `null`), nu pe cea din mesajul Arval; două mesaje simultane se puteau încurca. Acum aplicația se citește din context.
3. **Cache**: cheia este `ckiRequest.hashCode()`. `SingleBkrRequest` (pachet `urn.bkr.wsdl.cki`) implementează `Equals` / `HashCode` generate pe conținut (văzut 08.12), deci cheia funcționează și **rămâne neschimbată**, ca rândurile existente din cache să fie în continuare găsite. Singura adăugire: rândul se folosește doar dacă cererea salvată e identică cu cea curentă (cloud nu compara, deci la coliziune de hash se întorcea răspunsul altui client).
4. **Erorile salvate pe rând**: cloud punea în `errorHandlerJson` toate erorile adunate în context până atunci (și ale clienților anteriori). Legacy salva erorile clientului respectiv; așa e acum.
5. **Validările nu opreau procesarea**: după o verificare eșuată, consumer-ul mergea mai departe (`loanCheck` pe aplicație `null` dădea excepție și retry). Acum validatorul oprește, se publică KO + error.
6. **Endpoint**: întorcea un singur rând sau `null`; acum listă.

## Diferențe față de legacy care rămân (existau deja în cloud)

1. La răspuns cu erori, legacy salva rândul fără `response`; cloud salvează JSON-ul răspunsului. Pentru mapperul din common e echivalent (verifică `getResult() != null`).
2. Textele de pe topicul de error sunt cele din cloud: `CKI Returned error <cod>:<mesaj>`, `error when executing external soap call singleBkrRequest() <mesaj>`, `Parameters for CKI request not provided in the application request for business key <bk> and flowId <flow>` (legacy: „CKI Parameters not received").
3. Cache: legacy căuta după câmpurile persoanei și `request.validity`; cloud după hash, valabilitatea e în `CachingService` din common (nevăzut).

## Flow-ul Arval: ce așteaptă Arval (proiectul `arvalnl`, `ArvalApplicationStatusListener`, văzut 08.12)

Transcris în `reference/cloud/arvalnl/`. Pe `ARVAL_APPLICATION_STATUS` Arval citește doar `scope` și, după caz, `data`; **nu citește `STATUS`**, iar un mesaj fără `scope` e ignorat.

| `scope` | Ce face Arval | Ce trebuie să conțină mesajul |
|---|---|---|
| `application_data` | pornește flow-ul Camunda pentru businessKey + flowId | doar businessKey, flowId, scope |
| `bkr_cki_data` | `persistBkrCkiData(businessKey, flowId, List<CheckCkiPersonDto>)` | proprietatea **`data`** = JSON cu o listă de `CheckCkiPersonDto` |
| `sed_data` | `persistSedData(..., List<CheckSedExpertiseDto>)` | proprietatea **`data`** = JSON cu o listă de `CheckSedExpertiseDto` |

Eșecurile ajung la Arval prin Camunda (`CamundaResponseListener`, topicul de decizie), nu prin acest topic. `sender == arvl` înseamnă `flowId.startsWith(sender.prefix)`, la fel ca `ctx.isArvalNlFlow()`.

### Ce rezultă

1. **Diagrama e imprecisă**: pe `ARVAL_APPLICATION_STATUS` nu pleacă aplicația, ci rândurile CKI (cerere + răspuns) ca listă, în `data`.
2. **Cloud cki nu trimite `data`** (doar `STATUS=OK` + `scope`), deci la Arval `bkrCkiData` e `null`. La fel sed pentru `sed_data`. Adăugat în codul nou pentru cki (08.12).
3. **La KO nu se trimite nimic pe topicul Arval** pe fluxul granting: e corect așa (Arval nu citește `STATUS`; un mesaj cu `bkr_cki_data` fără `data` l-ar strica).
4. Pe `consumeArval`, la KO pleacă `STATUS=KO` fără `scope`: Arval îl ignoră, deci flow-ul Camunda nu pornește. Corect.

### Starea codului nou

- `consumeGranting`: pe flow Arval fără erori, după `publish(...)`, pleacă pe `kafka.producers[2]` `STATUS=OK`, `scope=bkr_cki_data` și **`data`** = JSON cu lista de `CheckCkiPersonDto` (toate rândurile pentru businessKey + flowId; listă goală dacă niciun client nu a fost verificat).
- Lista vine din `CkiFetcher.getCkiData` (acum listă): rândurile din DB trecute prin `ProxyDtoBuilder.buildCheckCkiPersonDto`. `ProxyDtoBuilderConfig` **rămâne**.
- JSON-ul se scrie cu Jackson, configurat ca `JsonUtil` din arvalnl. Nu cu Gson: la clasele generate din WSDL, Gson folosește numele câmpurilor, Jackson numele din getteri, și pot diferi.
- Dacă lista nu poate fi construită sau serializată, flow-ul iese KO + error (nu OK fără date la Arval).
- `consumeArval`: validare, salvarea aplicației, `publishArval` cu `scope=application_data` la OK.

**Netestat cap la cap**: de verificat pe un mediu că Arval deserializează `data` (în special `SingleBkrResponse` cu scoruri și credite) și că dimensiunea mesajului e acceptată de Kafka.

**sed**: aceeași lipsă (`scope=sed_data` fără `data` = listă de `CheckSedExpertiseDto`); nici cloud (branch `arval-process-context`), nici codul din `sedproxy/` de aici nu o trimit. De făcut la migrarea sed.

## Aplicația pe `consumeGranting` la flow Arval (Valentin, 10.12)

`consumeGranting` merge în două moduri:

- **fără Arval**: aplicația vine pe `OrchestrationMessage` (proprietatea `application`), ca până acum;
- **cu Arval** (`flowId` începe cu `arvl`): flow-ul e pornit de Camunda, mesajul nu are aplicația; se folosește cea salvată în DB de `consumeArval`.

Rezolvat **doar în cki, fără schimbări în common-api**: `service/ArvalApplicationLoader` (nou), chemat în `consumeGranting` înainte de `ProxyContext.of`. Pe flow Arval citește `APPLICATION_REQUEST` după `signal.businessKey` (`ApplicationRequestRepository.findByBusinessKey`) și pune `applicationJson` pe mesaj, în proprietatea `application`. De acolo fluxul e cel comun: validatorul parsează aplicația, `IntegrityCheckService` face verificarea.

- Dacă există un rând salvat, pe flow Arval câștigă el, chiar dacă mesajul are și o aplicație.
- Dacă nu există rând (sau citirea eșuează, sau lipsește `businessKey`): mesajul rămâne neatins; fără aplicație pe mesaj, validatorul răspunde KO `400` „application not found". Cauza e doar în log.
- Loader-ul nu aruncă excepții (e chemat înainte de `try`).

**Presupunere de confirmat**: pe flow Arval, Camunda completează `Signal.businessKey` pe mesajul de pe `CUSTOMER_IDENTIFICATION_CKI`. Se vede în logul de debug „Received orchestration message".

**De știut**: `saveApplicationRequest` nu rescrie JSON-ul dacă există deja un rând pentru business key (doar `modifiedDate`). Dacă Arval retrimite pe `ARVAL_APPLICATION` o aplicație modificată cu același business key, verificarea CKI folosește tot prima variantă. Tabela e cheiată doar pe business key, nu și pe flowId.

## Endpoint pentru sed: aplicația salvată (14.12)

`GET /application?businessKey=` în `BkrCkiController`: JSON-ul aplicației salvate în cki (`200`), `404` dacă nu există, `400` dacă business key-ul nu e numeric. Îl folosește sed pe flow-urile Arval NL (vezi `sedproxy/MIGRATION.md`). Citirea e în `ArvalApplicationLoader.findSavedApplicationJson`, folosită și de loader.

## Teste (`src/test/java/com/bnpp/pf/transformation/ckiproxy/`)

Scrise după modelul din scal. Testele vechi nu au fost văzute: cele pentru clasele șterse (`ApplicationBuilderPG`, `CkiNullOrEmptyCheckService`, `kafka/KafkaPublisher`, configurările de mapper, `CollectErrorConfig`, `KafkaConfig`) se șterg, restul se înlocuiesc cu acestea.

| Test | Ce acoperă |
|---|---|
| `builder/ContextBuilder` | mesaj granting, mesaj Arval, context cu aplicație; `ARVAL_FLOW_ID = "arvl-FLOW-1"` |
| `controller/ProxyConsumerTest` | `consumeGranting`: OK, KO, validări, excepții, publicare eșuată; flow Arval: `scope=bkr_cki_data` + `data` doar la OK. `consumeArval`: salvare, `scope=application_data`, KO, excepții |
| `controller/BkrCkiControllerTest` | `/checkCki` cu listă |
| `client/SoapClientTest` | fără erori, erori business, SOAP fault `502`, excepție `555` |
| `service/ArvalApplicationLoaderTest` | aplicația salvată pusă pe mesaj pe flow Arval; mesaj neatins în rest |
| `service/IntegrityCheckServiceTest` | ambele fluxuri; loan lipsă, fără clienți și companii, salvare eșuată |
| `service/MappingServiceTest` | eligibilitate, parametri lipsă, cererea SOAP, cache (salvare, folosire, cerere diferită), erori pe rândul clientului, zip / număr, listă |
| `internalfetcher/CkiFetcherTest` | lista de `CheckCkiPersonDto` și JSON-ul pentru Arval |
| `config/ProxyObsBeansConfigTest` | bean-urile din common |

Presupuneri în teste, de corectat din IDE dacă nu compilează: setteri Lombok pe `Customer`, `CkiParameters`, `Loan`, `Organisation` (`setLegalStructure(String)`); `CKIPort.singleBkrRequest` cu `Holder`-ele pe pozițiile 8 și 9; `Address` e mock, ca testul să nu depindă de tipul lui `getHouseNumber`.

## Rămas deschis

1. **Retry Kafka fără `KafkaConfig`**: fără un error handler propriu, Spring folosește `DefaultErrorHandler` implicit (9 reîncercări, fără pauză), dacă `kafkaListenerContainerFactory` din `kafkaautoconfigure` nu pune altul. Excepțiile din procesare sunt prinse în consumer, deci contează doar o publicare eșuată. De văzut clasa factory-ului sau de testat pe un mediu.
2. **Arval cap la cap**: deserializarea lui `data` și dimensiunea mesajului.
3. **`application*.yml`**: secțiunile cu URL-urile celorlalte proxy-uri și `RestClientConfig` nu mai sunt folosite (vezi `reference/cloud/bkrckiproxy/application-local.md`).
4. **sed**: `data` pentru `sed_data`, la migrarea sed.
