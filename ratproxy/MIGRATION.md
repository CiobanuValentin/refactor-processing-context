# ratproxy pe common-api nou

Surse:
- cloud: proiectul `ratproxy-cloud`, branch `130 on arval` (pozele din `~/Desktop/RAT_PROXY_CLOUD_GRESIT`, 14.12);
- legacy: `proxyobs` master, ratproxy (pozele din `~/Desktop/RAT_PROXY_LEGACY`);
- pom-ul din cloud, `cloverleaf-swagger.json` și mesajele echipei despre Arval și deepClone (pozele din `~/Desktop/INDICATII_RAT_POM_SWAGGER`, 15.12).

Rat e **agregator**: înainte de pașii proprii adună rezultatele celorlalte proxy-uri (SCAL, DNB, RVDR, VIS, EVA, CKI, Event Indicator) în aplicație. Varianta din cloud avea bug-uri, așa că logica a fost readusă la legacy. Din cloud au rămas neschimbate: entitățile, repository-urile, structura bazei de date (scripturile Liquibase), partea OAuth2 și modelele CloverLeaf (`datasource/model`).

Codul are aceeași structură de pachete ca în cloud și se copiază fișier cu fișier. Nu a fost compilat.

## 1. Fișierele

`src/main/java/com/bnpp/pf/transformation/ratproxy/`

| Fișier | Ce se face |
|---|---|
| `RATProxyApplication` | neschimbat |
| `builder/ApplicantBuilder` | **schimbat**: fără `CollectError` / `Signal` / index / `ProcessingContext`; email null → null, ca în legacy |
| `builder/ApplicationBuilderPG` | **șters**: îl înlocuiesc `ApplicationAggregator` și `ProxyResultMapperConfig` din common |
| `config/oauth2/Oauth2Config` | neschimbat |
| `config/oauth2/RestClientConfig` | neschimbat |
| `config/proxy/BKRCKIMapperConfig` … `SCALMapperConfig` (7) | neschimbat (mapperele sunt cerute de `ProxyResultMapperConfig`) |
| `config/ApplicationServiceConfig` | neschimbat |
| `config/CollectErrorConfig` | **șters** |
| `config/GeneralNullOrEmptyCheckServiceConfig` | **șters** |
| `config/gson/GsonConfig`, `config/gson/LocalDateTypeAdapter` | **noi**, după modelul scal (`config/gson`, `InstantTypeAdapter`): `Gson` ca bean (înainte `GsonInstance.createGson()` în fiecare serviciu), plus adaptorul pentru `LocalDate`: fără el `toJson(loan)` pentru `request_loan_json` crapă pe Java 17 (`LocalDate#year` inaccesibil; găsit de build pe 17.12) |
| `config/KafkaConfig` | **înlocuit**: `errorHandler` doar cu reîncercări și log, ca la celelalte proxy-uri |
| `config/MappingConfig` | neschimbat (entități ↔ `GeneralProxyObsDto`) |
| `config/ObjectMapperConfig` | neschimbat (numele metodei bean presupus; nu se vedea în poze) |
| `config/PartialDataFetcherConfig` | **înlocuit**: `ProxySourceProperties`, `ProxyResultsFetcher`, `ApplicationAggregator` din common + `@Import(ProxyResultMapperConfig)`; același `createRestClient` fără OAuth2 |
| `config/ProxyDtoBuilderConfig` | neschimbat (cerut de `ProxyResultMapperConfig`) |
| `config/ProxyObsBeansConfig` | **nou**: `ProxyContextValidator`, `KafkaPublisher`, `ProxyResultPublisher` din common |
| `controller/RatController` | `GET /ping` neschimbat; **nou (16.12)**: `GET /application?businessKey=` întoarce JSON-ul aplicației salvate de rat (404 / 400), pentru sed, care nu mai agregă (decizia lui Victor) |
| `controller/RATProxyListener` | **înlocuit**: fluxul nou (secțiunea 2) |
| `datasource/BNPParibasCloverLeafAPI` | **schimbat**: metodele primesc doar `applicationId` și `Loan` |
| `datasource/BNPParibasCloverleafAPIImpl` | **schimbat**: fără `PartialDataFetcher` / `CollectError`; validările din legacy pe toate PUT-urile; erorile aruncă `ResponseStatusException` cu statusul primit; request/response la `debug` |
| `datasource/model/*` (10 clase) | câmpuri neschimbate; `validate()` fără parametri, aruncă `ValidationException` / `ResponseStatusException` ca în legacy |
| `entity/CheckLoanComplianceEntity`, `CheckLoanSanctionEntity` | neschimbat |
| `kafka/KafkaPublisher` | **șters** (se folosește cel din common) |
| `repository/CheckLoanComplianceRepository`, `CheckLoanSanctionRepository` | neschimbat |
| `service/RatNullOrEmptyCheckService` | **șters**, înlocuit de `IntegrityCheckService` |
| `service/IntegrityCheckService` | **nou**: pașii rat, fără stare pe bean |
| `service/ArvalApplicationLoader` | **nou**, aceeași clasă ca în sed: pe flow-urile Arval NL pune pe mesaj aplicația salvată în bkrckiproxy (`GET bkrcki.root-url + /application?businessKey=`), înainte de `ProxyContext.of` |
| `service/RatMappingService` | **schimbat**: `ProxyContext`; logica din legacy (secțiunea 3) |
| `utils/mapper/LoanMapping` | **schimbat**: fără `CollectError`; comportamentul din legacy (secțiunea 3) |
| `utils/StringPatternUtils` | neschimbat |
| `test/` din `src/main` (cloud) | **șters**: testele sunt în `src/test` |

`src/main/resources`: `certs`, `db.changelog` (create schema, secvențe, `business_key` BIGINT; transcrise în `reference/cloud/ratproxy/schema.sql`), `application-local.yml`, `cloverleaf-swagger.json` — **neschimbate**, nu sunt copiate aici. Root: `Dockerfile`, `Dockerfile.liquibase`, `GitVersion.yml` — neschimbate; `pom.xml` — **schimbat** (secțiunea 6). În `application*.yml` trebuie să existe `proxy-name` și proprietățile surselor (`scal.root-url`, `scal.person-endpoint`, `dnb.check-endpoint` …), aceleași ca pentru `PartialDataFetcherPG`.

`src/test/java/com/bnpp/pf/transformation/ratproxy/` (toate noi)

| Fișier | Ce testează |
|---|---|
| `builder/ContextBuilder` | `ProxyContext` din mesaj și o aplicație minimă mapabilă |
| `controller/RATProxyListenerTest` | fluxul listenerului: loader Arval, validare, KO/OK, excepții, publish |
| `controller/RatControllerTest` | `/ping` |
| `config/KafkaConfigTest`, `ProxyObsBeansConfigTest`, `MappingConfigTest` | bean-urile și maparea entitate ↔ dto |
| `datasource/BNPParibasCloverleafAPIImplTest` | URL-uri, trim, validări, erori 4xx/5xx (`MockRestServiceServer`) |
| `service/IntegrityCheckServiceTest` | ordinea pașilor și oprirea la primul pas eșuat |
| `service/ArvalApplicationLoaderTest` | aplicația din cki pusă pe mesaj doar pe Arval NL; 404 / cki căzut / fără business key lasă mesajul neatins |
| `service/RatMappingServiceTest` | sanction, compliance, score, rândurile salvate, erorile |
| `utils/mapper/LoanMappingTest` | maparea, cu comportamentul din legacy |

## 2. Fluxul

```
Kafka ──► RATProxyListener.consume(message, correlation)
  0. ArvalApplicationLoader.addSavedApplication(message)   (doar Arval NL; nu aruncă)
  1. ctx = ProxyContext.of(message, correlation, proxyName)
  2. ProxyContextValidator.validate(ctx)                          ── false ─┐
  3. IntegrityCheckService.loanCheckProcess(ctx)                            │
       ApplicationAggregator.enrich(ctx, SOURCES) ── GET eșuat: 500, stop  │
       loan null → 400 "Application Loan is empty"                         │
       fără clienți și fără companii → 400 "There are no customers..."     │
       RatMappingService.processRatSanctionData   ── eroare: stop          │
         LoanMapping.map pe aplicația din context → PUT /sanction         │
         un rând în CHECK_LOAN_SANCTION (response=false la eroare)         │
       dacă skipCommand nu conține "rat.compliance":                       │
         processRatComplianceData → PUT /compliance[/company]              │
           un rând în CHECK_LOAN_COMPLIANCE                                │
         getScoreResult → GET /score → scoringResult + risk assessments    │
       ApplicationService.saveApplicationRequest(ctx) ── eroare: 500       │
  4. ApplicationService.updateApplicationStatus(bk, OK / KO)               │
  ── orice RuntimeException din 2-4: ctx.addUnexpectedError(e) ────────────┤
  5. ProxyResultPublisher.publish(ctx, statusTopic, errorTopic, version) ◄─┘
```

Sursele, în ordinea din legacy: SCAL person, SCAL person initial, SCAL entity, DNB, RVDR, VIS, EVA person, EVA company, CKI, Event Indicator (cloud: DNB, CKI, RVDR, VIS, EVA company, EVA person).

## 3. Legacy vs cloud vs acum

| Subiect | Legacy | Cloud | Acum |
|---|---|---|---|
| Stare | fără | `Application` ca și câmp pe singleton (`RatNullOrEmptyCheckService`) | fără, totul în `ProxyContext` |
| Rezultat de scor pentru un client care nu e în aplicație | ignorat | adăugat, pe un `Customer` gol, și poate pune aplicația ON_HOLD | ignorat (legacy) |
| Maparea `Loan` schimbă `applicantType` / `isDirector` | pe aplicație, dar se salva o clonă (`deepClone`) | pe aplicația salvată | pe aplicația salvată, ca în cloud — fără deepClone, decizia echipei (11.12) |
| Gen lipsă | log, `gender` null | eroare în context, `""` → KO | log, null (legacy) |
| Client fără email | `email` null | `""` (Email cu adresă goală) | null (legacy) |
| Loc de muncă fără dată de final | `endDate` null | `0001-01-01` | null doar dacă data e null explicit; `Employment` din common are implicit `0001-01-01`, deci o dată lipsă din JSON pleacă `0001-01-01` și în legacy, și în cloud, și acum (văzut în build pe 17.12) |
| `setRelatedPersons` | regulile pentru orice prima companie HOLDER; NPE fără companii | doar dacă HOLDER-ul are `legalStructure` nevid | legacy, fără NPE la companii lipsă |
| Validarea loan-ului înainte de PUT | sanction și compliance (`firstValidation`) | doar compliance | sanction, compliance, compliance company |
| Eroare CloverLeaf | KO cu error; rând sanction cu `response=false` | error, rând sanction salvat a doua oară (și la erori din compliance/score), apoi `RestClientException` | KO cu error (cod = statusul primit, altfel 500); un singur rând, `response=false` |
| Eroare la serializarea `Risk` | doar log | eroare în context → KO | doar log (legacy) |
| `toJson(loan)` eșuat | body null | body `""` | excepție → KO |
| Lista de risk assessment-uri imutabilă (de la SCAL) | - | `UnsupportedOperationException` | copie (`FIX`) |
| Compliance | **nu era apelat** | apelat dacă `skipCommand` nu conține `rat.compliance` | ca în cloud (`PUT /compliance/{application_id}` e în swagger) — **de confirmat** |
| Flow Arval NL | - | aplicația nu vine pe mesaj → KO „application not found” | aplicația salvată în cki, ca la sed; fără status către Arval (nu există scope pentru rat) |
| `rat.compliance` în `skipCommand` | - | sare compliance, score și salvarea aplicației | sare compliance și score; salvează (`FIX`) |
| Request/response CloverLeaf în log | info | info | debug |

## 4. Neschimbat, deși arată a bug (identic în legacy și cloud)

- Fără listă de clienți (`customers` null) dar cu companii: `LoanMapping.map` dă NPE → eroare de mapare, KO. Cu listă goală merge.
- `isCollateralIsPrivateUse()` → endpointul de company (`TODO`).
- „On hold" verificat diferit: la aplicanți cu `ApplicationStatus.ON_HOLD.getValue()`, la companii cu `"OnHold"`.
- `getHasAlerts().toString()` fără null-check (NPE dacă CloverLeaf nu trimite `has_alerts`).
- `identification.getIssuedDate()` / `getEndDate()` fără null-check.
- Rezultatele companiilor se adaugă mereu, chiar dacă nu există compania în aplicație.

## 5. De confirmat

1. Compliance: în legacy nu era apelat. Rămâne ca în cloud (cu `skipCommand`) sau se scoate?
2. Arval: aplicația se ia prin REST din bkrckiproxy, ca la sed (rat are propriul tabel `application_request`, unde aplicația Arval nu ajunge). Dacă echipa vrea altă sursă, se schimbă doar `ArvalApplicationLoader`.
3. Swagger-ul din `resources` (`cloverleaf-swagger.json`, v1.0.0) descrie doar `PUT /sanction`, `PUT /compliance` și `GET /score`. Codul (ca în cloud) apelează și `PUT /compliance/company/{application_id}` și `GET /ping` — ambele **rămân**; swagger-ul pare mai vechi decât API-ul. Diferențe față de swagger, neschimbate (identice în legacy și cloud):
   - `gender` are enum `m` / `v`, codul trimite `M` / `V`;
   - `loan_status` are `OnHold`, aplicanții se compară cu `ApplicationStatus.ON_HOLD.getValue()`;
   - nimic nu e `required`, deci câmpurile null (gen, email, `end_date`) sunt valide pentru schemă;
   - câmpuri din swagger care nu sunt în modele (opționale, fără sursă în aplicație): `Loan.correlationId`, `purpose`; `Company.company_type`, `organisation_type`, `status`, `rating`, `website`; `Profession.profession_id`, `sbi_code`, `employer_name`, `employer_city`, `created_by`, `created_at`. Invers, `Applicant.nationality_secondary` e în model, dar nu în swagger.
4. Cum ajunge rezultatul rat la sed (vezi `pending/rat-compliance-for-sed/`).
5. Importuri: build-ul din 17.12 a confirmat toate importurile din `src/main` și din teste, în afară de `Broker`, care nu e în `commons.api.message.input`. În `ContextBuilder` broker-ul se creează acum din JSON, pe tipul din `Loan.getBroker()`, fără import.

## 6. pom.xml

După modelul din dnb: toate versiunile în `properties`, dependențele grupate. Față de pom-ul din cloud:

| Ce | De ce |
|---|---|
| `proxy-obs-kafka-autoconfigure` `0.2.0` scris direct → `${proxy-obs-kafka-autoconfigure.version}` (0.3.0) | proprietatea exista deja, dar nu era folosită; aceeași versiune ca la dnb |
| `jackson-datatype-jsr310` fără versiune (cloud: `2.13.3`) | versiunea vine din BOM, aceeași cu `jackson-databind` (2.13 cu Boot 3 nu merge împreună) |
| `spring-boot-starter-webflux` (fără `reactor-netty-http`) → `pf-spring-starter-web`, ca la dnb | codul nu folosește nimic reactiv; `RatController` are nevoie de serverul MVC |
| șterse: `mockito-inline` 4.5.1, `spring-cloud-starter-contract-stub-runner` 3.1.0, `spring-boot-starter-test` | Mockito 5 din `pf-spring-starter-test` e deja inline; contract 3.1.0 e pentru Boot 2 și nu e folosit |
| șterse: `org.json`, `guava`, `aspectjweaver`, `slf4j-api` 2.1.0-alpha1 | nefolosite în cod; slf4j alpha suprascria versiunea din BOM |
| șterse proprietățile `resource.delimiter`, `cxf.version`, `common.version`, `jackson.version`, `autoconfigure.version`, `slf4j.version`, `maven-toolchain-plugin.version` | nefolosite; `jackson.version` 2.15.3 ar fi suprascris Jackson-ul din Boot |
| șters pluginul `rewrite-maven-plugin` (javax → jakarta) | migrarea e făcută; nu e nici în dnb |
| `maven-compiler-plugin` cu `<release>` | ca la dnb |
| `sonar.coverage.exclusions`: doar pachetele care există | `dto`, `exception`, `gson`, `kafka/error`, `test`, `utils/LocalDateTimeUtils` nu mai există |

Păstrate ca în cloud: părintele `pf-spring-parent` 17.4.9, `env` = `qa`, URL-urile Nexus (`nexus-devops.pf.echonet`; la dnb sunt altele, `devpico-pfc.dev.echonet`), `pf-spring-starter-security-oauth2-client` (OAuth2 către CloverLeaf), `commons-collections4` 4.4, excluderile din vault, proxy-obs și kafka.
