# dnbproxy pe common-api nou

Sursa: pozele din `~/Desktop/dnb_proxy_legacy` (legacy, Elasticsearch) și `~/Desktop/dnb_proxy_cloud_gresit` (prima migrare pe Postgres, cu greșeli). Transcrise în `reference/legacy/dnbproxy/` și `reference/cloud/dnbproxy/` (scripturile SQL în `sql/`); bug-urile din cloud sunt marcate `BUG` în `reference/cloud/dnbproxy/MappingService.java`.

Model: `scalproxy/` (apeluri REST). Fluxul din listener e identic cu scal / vis / rvdr / eva. **Logica de business e 1:1 cu legacy**, nu cu cloud.

**Stare: toate clasele și testele sunt scrise; nimic compilat.**

## Ce se face cu fiecare fișier

`src/main/java/com/bnpp/pf/transformation/dnbproxy/` (pachetul din cloud)

| Fișier | Ce se face |
|---|---|
| `DNBProxyApplication` | neschimbat |
| `client/DnbRestExternalClient` | **nou**: singurul loc care cheamă `WrapperControllerV2Api.executeRequestDnBUsingPOST`; excepțiile trec mai departe |
| `config/ApiClientConfig`, `ApplicationServiceConfig`, `CachingServiceConfig` | neschimbate |
| `config/CollectErrorConfig`, `GeneralNullOrEmptyCheckServiceConfig` | **șterse** |
| `config/GsonConfig` | **nou**: `Gson` ca bean (`GsonInstance.createGson()`) |
| `config/KafkaConfig` | **înlocuit**: `errorHandler` doar cu reîncercări + log |
| `config/ProxyObsBeansConfig` | **nou**: `ProxyContextValidator`, `KafkaPublisher`, `ProxyResultPublisher` din common |
| `config/MappingConfig` | neschimbat (`Organisation` → `RequestCompany` cu `DNB_CCDP`, entități → `GeneralProxyObsDto`) |
| `controller/ProxyListener` | **înlocuit**: fluxul nou; trimite comanda din semnal la `IntegrityCheckService` |
| `controller/DnbController` | **înlocuit**: `GET /companyCheck`, `GET /companyEvent` întorc `List<GeneralProxyObsDto>` |
| `entity/CompanyCheckEntity`, `CompanyEventEntity` | neschimbate |
| `kafka/KafkaPublisher` | **șters**, împreună cu pachetul `kafka` |
| `repository/CompanyCheckRepository`, `CompanyEventRepository` | **înlocuite**: `findAllByBusinessKeyAndFlowIdOrderByCreationDesc` (listă), ca `findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc` din vis; câmpul de dată la dnb e `creation` |
| `service/DnbNullOrEmptyCheckService` | **șters**; înlocuit de `IntegrityCheckService` |
| `service/IntegrityCheckService` | **nou**: comanda, loan, companii, ordinea DNB / Event Indicator (din `ProxyListener` legacy) |
| `service/MappingService` | **rescris** după legacy: `checkCompany`, `checkEventIndicator`, `fetchCompanyChecks`, `fetchCompanyEvents` |
| pachetul `main/test` (`OrchestrationMessageBuilder`, `ResponseRootBuilder`, `Runner`) | **șters** (cod de test în `main`) |

`src/main/resources/db/changelog/`: cele 6 scripturi rămân **neschimbate** (au rulat pe mediu); vezi „Baza de date”.

`src/test/java/com/bnpp/pf/transformation/dnbproxy/` (toate **noi**)

| Fișier | Teste |
|---|---|
| `builder/ContextBuilder` | - |
| `client/DnbRestExternalClientTest` | 5 |
| `config/KafkaConfigTest`, `ProxyObsBeansConfigTest` (copiate de la scal) | 4 |
| `config/MappingConfigTest` | 3 |
| `controller/ProxyListenerTest` | 9 |
| `controller/DnbControllerTest` | 4 |
| `service/IntegrityCheckServiceTest` | 14 + 1 parametrizat (3 cazuri) |
| `service/MappingServiceTest` | 13 |

## Logica (1:1 cu legacy, cu o singură adăugare)

`IntegrityCheckService.loanCheckProcess(ctx, command)`:

1. Comanda: `dnb`, `eventindicator`, `dnb_eventindicator`, `eventindicator_dnb`, fără diferență de litere (legacy: `equalsIgnoreCase`). Invalidă: `400`, `<comanda> is Not a valid command from CAMUNDA, valid commands are dnb, eventindicator, dnb_eventindicator, eventindicator_dnb`; nu se salvează nimic.
2. Salvează aplicația (`500` dacă eșuează).
3. Loan lipsă: `400`, `Application Loan is empty`.
4. Fără companii: `warn` și OK. Clienții (persoane) nu contează.
5. Comenzile:
   - `dnb`: `checkCompany`;
   - `eventindicator`: `checkEventIndicator`;
   - `dnb_eventindicator`: ambele; se publică erorile DNB, apoi cele Event Indicator. **Adăugat** (decis 04.12): legacy publica doar erorile Event Indicator și le pierdea pe cele DNB;
   - `eventindicator_dnb`: Event Indicator; DNB rulează doar dacă Event Indicator n-a avut nicio eroare.
6. Fiecare eroare a fiecărei companii ajunge pe topicul de error cu codul și mesajul ei (log-ul din legacy păstrat).

`MappingService`, pentru fiecare companie (un rând în `company_check` / `company_event`, și la răspuns din cache):

- cererea DNB: `MappingConfig` (`DNB_CCDP`); cererea Event Indicator: `createRequest` (`DNB_GBKVK`, cocNumber, countryCode), neschimbat;
- cache ca la scal: hash = `requestJson.hashCode()`, verificat cu `requestText`; vechimea de 30 de zile e în `CachingService` din common;
- succes = `ccdpResponse` (DNB) / `eventTriggerResponse` (Event Indicator) prezent: răspunsul se salvează pe rând;
- altfel, erorile din `dunsresponse.errors` se pun pe rând și compania e marcată eșuată (răspunsul nu se salvează);
- excepție la apel: `ErrorHandler.addError(exception)` pe rând, se trece la următoarea companie;
- răspuns gol (fără `companyResponse` / `dunsresponse`): rând fără răspuns și fără erori, status OK (ca în legacy);
- în cache intră doar răspunsurile reușite fără erori pe root (legacy refăcea apelul când răspunsul din cache avea `errors`).

## Bug-uri din cloud reparate

1. Bucla era pe companie, cu `switch`-ul înăuntru; `eventindicator_dnb` se uita la toate erorile din context.
2. (păstrat din cloud, decis 04.12) `dnb_eventindicator` publică și erorile DNB, ca să nu se piardă.
3. Loan doar cu clienți: NPE (cloud verifica clienți **sau** companii).
4. Comanda nu era transformată în litere mici (cu `DNB` ajungea pe `default`).
5. Cheia de cache era `hashCode()` pe obiect, fără verificarea `requestText`.
6. Se puneau în cache răspunsuri fără ccdp / eventTrigger și cu erori.
7. Erorile de pe root erau tratate ca erori ale companiei.
8. Condițiile `populate...WithErrors` cereau ccdp / eventTrigger **și** erori, deci erorile DNB nu ajungeau niciodată.
9. `saveCompany` salva erorile tuturor companiilor (`removeDuplicateErrors` pe context), nu ale companiei.
10. Răspunsul se salva mereu; legacy îl salva doar la succes.
11. Excepția era aruncată mai departe și oprea toate companiile.
12. `fetch` folosea un câmp `AtomicReference` care păstra rezultatul anterior între cereri.
13. Mesajul pentru comandă invalidă avea ghilimele și „are:”.
14. SQL: 6 scripturi, cu tabele duplicate (cu și fără schema `dnbproxy`) și ALTER-uri.

## Baza de date

Cele 6 scripturi din cloud au rulat pe mediu, deci **nu se modifică și nu se adaugă altele** (Liquibase verifică checksum-urile). Transcrise în `reference/cloud/dnbproxy/sql/`.

Verificate față de entități:

| Tabel (starea după 006) | Entitate | Rezultat |
|---|---|---|
| `application_request` (`business_key BIGINT` după 006) | `ApplicationRequestEntity` din common (`Long businessKey`, `LocalDate` pe date) | corect |
| `company_check`, `company_event` | `CompanyCheckEntity`, `CompanyEventEntity` (`Integer id`, `String` pe rest, `LocalDateTime creation`) | corect |
| `company_check_seq`, `company_event_seq` (start 50, increment 50) | `@SequenceGenerator` cu `allocationSize` implicit 50 | corect: incrementul trebuie să fie egal cu `allocationSize` |
| `general_proxy_obs_cache` (005) | cache-ul din common (`int requestHash`, `LocalDate` pe date) | corect |

De știut:

1. 001/002 au creat schema `dnbproxy` cu aceleași tabele și secvențe; 003/004 le recreează fără schemă. Tabelele folosite sunt cele din `search_path`. Dacă userul de DB se numește `dnbproxy`, `search_path` implicit (`"$user", public`) găsește întâi schema `dnbproxy`; atunci 003/004 n-au creat nimic, iar aplicația folosește tabelele din schema `dnbproxy`. Funcționează în ambele cazuri, dar merită verificat pe mediu (`SHOW search_path;`, `\dt *.company_check`), ca să știm care tabele sunt cele bune și care sunt goale.
2. 005 șterge `dnb_proxy_cache` (cache-ul vechi se pierde; se reface la primele apeluri).
3. `creation` e `TIMESTAMP WITH TIME ZONE`, iar entitatea are `LocalDateTime`. Merge (Hibernate scrie ora în fusul JVM-ului); doar `ddl-auto: validate` s-ar plânge de tip.
4. `@CreatedDate` pe `creation`: la un răspuns din cache, `MappingService` pune data din cache pe rând, iar `@CreatedDate` o poate suprascrie la salvare. Exact ca la scal, vis, rvdr și eva (data din cache pe DTO / rând, entitatea cu `@CreatedDate`); entitatea rămâne neschimbată, pentru consecvență.

## Diferențe față de legacy (de știut)

1. Aplicația vine din mesaj (`ProxyContextValidator`), nu din Elasticsearch; „Application not found” nu mai există.
2. Validarea e fail-fast (prima eroare oprește), iar textul e `FlowId is empty` (legacy: `Flow ID is empty`); decis în common.
3. Dacă `dunsresponse.errors` există dar e o listă goală: legacy dădea KO fără mesaj, acum OK.
4. Rezultatele se citesc prin GET, ca listă (un rând pe companie), cel mai nou primul.

## Decis (04.12)

1. `dnb_eventindicator`: se publică și erorile DNB.
2. Răspuns gol de la DNB: OK fără eroare, ca în legacy.
3. SQL: scripturile vechi rămân; verificate mai sus.
4. Agregatorii (rat, sed) citesc liste: `DNBMapper.mapDNBData(List)` și `EventIndicatorMapper.mapEventIndicatorData(List)` din common, prin `ProxySource.DNB` (`dnb.check-endpoint`) și `EVENT_INDICATOR` (`dnb.event-endpoint`). Căile `/companyCheck` și `/companyEvent` nu se schimbă.

## De confirmat

1. `search_path` pe mediu (punctul 1 din „Baza de date”).
