# sedproxy pe common-api nou

**Stare (14.12): schelet vechi (noiembrie), necomparat complet cu legacy, fără teste. Nu e de copiat încă.**
Legacy: `reference/legacy/sedproxy/` (poze 14.12, vezi `STRUCTURE.md`). Cloud: `reference/cloud/sedproxy/` (doar listener, `KafkaPublisher`, `KafkaConfig`).

## Aplicația pe flow Arval NL (Valentin, 14.12)

Pe flow-urile Arval NL Camunda nu trimite aplicația pe mesaj; aplicația e cea salvată de cki (`consumeArval`). Sed are DB-ul lui, deci o cere de la cki.

**Fără schimbări în common-api**, același tipar ca în cki:

1. **cki** (făcut 14.12): `GET /application?businessKey=` întoarce JSON-ul aplicației salvate (`200`), `404` dacă nu există, `400` dacă business key-ul nu e numeric.
2. **sed** (scris 14.12, cu test; necompilat): `service/ArvalApplicationLoader`, chemat în listener **înainte de `ProxyContext.of`**. Folosește clientul simplu `createRestClient` (cel al fetcher-ului) și `bkrcki.root-url` din yml; calea e `bkrcki.application-endpoint`, implicit `/application`, deci yml-ul nu trebuie schimbat. Dacă `flowId` începe cu `arvl`: ia `businessKey` din `Signal`, cheamă endpointul din cki și pune JSON-ul pe mesaj, în proprietatea `application`. De acolo `ProxyContextValidator` din common merge neschimbat (nu e nevoie de override). Nu aruncă excepții: dacă apelul eșuează sau întoarce 404, mesajul rămâne neatins și validatorul răspunde KO „application not found".
3. După validare, fluxul comun: agregare (`applicationAggregator.enrich`), salvare, verificări, DES.

Legacy confirmă forma: pe Arval aplicația era construită din `businessKey` + `flowId` (`applicationBuilder.buildApplication`), nu luată de pe mesaj, iar `businessKey` venea din `Signal`.

Confirmat din cloud (14.12): `bkrcki.root-url` există în yml, iar `RestClientConfig.createRestClient()` e clientul fără OAuth2 pentru apelurile între proxy-uri (`reference/cloud/sedproxy/config.md`).

## Ce spune legacy față de schelet

| | Legacy | Scheletul din `sedproxy/` |
|---|---|---|
| Aplicația, flow obișnuit | din Elasticsearch (`findById`), deja completată de celelalte proxy-uri | de pe mesaj + agregare prin GET |
| Aplicația, flow Arval | `applicationBuilder.buildApplication` + salvare | de pus loader-ul de mai sus + agregare |
| Risk assessments în output | toate de pe loan; `bkr` + `rat.compliance` de pe clienți; `rat.compliance` de pe companii | la fel (`addRiskAssessments`) |
| `expertiseReturn.isError()` | excepție → eroare, KO | eroare `400`, KO |
| Parametri SED lipsă | `400` „SED Parameters not received" | la fel |
| Rândul cerere / răspuns / erori | salvat mereu | la fel |
| Status OK | doar cu `bnpOutputMessage` și fără erori | la fel |
| Apel DES | SOAP (`DESSoapClient`) | REST (`RestExternalService`, ca în cloud) |

## Ce arată cloud (poze 14.12, `reference/cloud/sedproxy/STRUCTURE.md`)

1. **Agregarea e inversă față de legacy**: cloud agregă doar când flow-ul **nu** e Arval NL; legacy agrega tocmai pe Arval (pe restul lua documentul din Elasticsearch, deja completat). Scheletul agregă pe toate flow-urile, adică rezultatul din legacy. De confirmat pentru Arval (întrebarea 2).
2. **Aplicația**: cloud o ia de pe mesaj pe orice flow. Pe Arval, dacă mesajul nu o are, iese cu „application not found". Rezolvarea e loader-ul de mai sus.
3. **`rat.compliance`**: `ApplicationBuilderPG` din sed nu cere nimic de la rat, deci câmpurile AML din cererea DES și risk assessment-urile `rat.compliance` din output lipsesc în cloud.
4. **Diferențe de mapare cloud față de legacy**, de păstrat ca în cloud (sunt adaptări la REST) dacă nu se decide altfel: sufixul `"_REST"` la `expertiseName` și `country`; `headerMap` cu `currency`; `rawResult` curățat; `AMDOWPCASH`; `HousingStatus` = `"07"` pentru holder companie; `SBI_INDUSTRY_CODE`; event indicator până la 21.
5. `RestExternalService`: scheletul are aceeași formă (doi clienți, `sed-backend.path`), plus cele două corecții (5xx nu mai e parsat ca răspuns; cererea neserializabilă nu mai pleacă goală).
6. Pe Arval pleacă `scope=sed_data` fără `data`.

## Întrebări deschise (16.12)

1. **`data` pentru Arval (`scope=sed_data`)**. Arval așteaptă `List<CheckSedExpertiseDto>`. În common, `CheckSedExpertiseDto` are `Expertise request` + `ExpertiseReturn response`, nu e folosit nicăieri și nu există `buildCheckSedExpertiseDto`. Sed (cloud) salvează în `expertiseRequestJson` un `ExpertiseData` (DTO-ul REST), nu un `Expertise`. Deci forma JSON-ului nu e garantat aceeași. Fără schimbări în common, sed își construiește singur lista din rândurile `CHECK_EXPERTISE` (trebuie `findAllByBusinessKeyAndFlowIdOrderByCreationDesc` în `CheckExpertiseRepository`), dar trebuie văzut exact ce deserializează Arval.
2. **`rat.compliance`**. Legacy îl folosește în cererea DES (`AMLScoreCote`, `AMLScoreLevel`, `AMLScoreResult` pentru Debt / DebtPartn / CoSign / CoSignPartn) și în output (`scoringResult`). În cloud nu are sursă: `ApplicationBuilderPG` nu cere nimic de la rat, yml-ul sed nu are secțiune rat, rat (și cel migrat) nu are niciun GET. Variante: (a) GET în rat cu rândurile `CHECK_LOAN_COMPLIANCE` + mapper în sed; (b) rămâne ca în cloud (AML gol); (c) altă cale stabilită de echipă.
3. **Agregarea pe flow Arval**. Legacy agrega doar pe Arval; cloud doar pe non-Arval; scheletul pe toate. Depinde dacă proxy-urile sursă rulează pe flow-urile Arval cu același `businessKey` + `flowId`.
4. **`Signal.businessKey` pe mesajul de la Camunda** pe flow Arval: loader-ul îl folosește ca să ceară aplicația de la cki. Presupunere neconfirmată (aceeași ca la cki).
5. **Diferențele de mapare cloud față de legacy** (`_REST`, `headerMap`, `rawResult` curățat, `AMDOWPCASH`, `HousingStatus` 07, `SBI_INDUSTRY_CODE`, event indicator până la 25, câmpurile `DB_*`): se păstrează ca în cloud? Nu pot compara complet fără restul din legacy.
6. **Cele două corecții față de cloud** din `SedProcessorService` (toate risk assessment-urile ajung în output; o singură eroare la `isError()`) și cele din `RestExternalService` (5xx = eroare; cerere neserializabilă nu pleacă goală): schimbă ce pleacă pe status și pe error față de cloud-ul de azi. De confirmat că sunt dorite.
7. **`bkrvis.credit-endpoint`** e `/getVisEntity`; vis migrat expune `/getVisEntities`. De schimbat în toate profilele la migrare; la fel, toate sursele trebuie să fie pe endpointurile cu listă înainte de sed.
8. **Cod suspect în cloud `addLoanBKRResultHouseholds`** (de păstrat sau reparat?): cast `(Integer)` pe `TotalLoanAmount` (excepție dacă vine alt tip numeric), `NullPointerException` pe `getResultType()` / `getClassificationInstrumentCode()` `null`, `break` în loc de `continue` când lipsește household-ul pentru Holder.

## Poze necesare (fără teste)

1. **arvalnl**: `CheckSedExpertiseDto` din Arval (cu importuri) și clasele `Expertise` / `ExpertiseData` / `ExpertiseReturn` pe care le folosește; `persistSedData`.
2. **common-api**: `CheckSedExpertiseDto` cu importurile desfăcute, `RequestAndResponseBase`, și `Expertise` + `ExpertiseReturn` din common.
3. **cloud sedproxy**: `SedMappingService` liniile 1-75 (importuri și constante) și `getApplicationStatus`; `MapItem` și `ExpertiseReturn` cu importurile desfăcute; `pom.xml`; `db.changelog-master.xml` + cele două scripturi de creare (pentru repository-ul nou).
4. **legacy `SedMappingService`**: liniile 304-334, 375-405 și de la 446 până la final.
5. **cloud ratproxy** (doar dacă se alege varianta cu GET în rat): `CheckLoanComplianceEntity` și unde se salvează rezultatul compliance.

Transcrise 16.12: `reference/cloud/sedproxy/model.md`, `SedMappingService-part3.java`.
