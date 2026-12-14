# sedproxy pe common-api nou

**Stare (14.12): schelet vechi (noiembrie), necomparat complet cu legacy, fără teste. Nu e de copiat încă.**
Legacy: `reference/legacy/sedproxy/` (poze 14.12, vezi `STRUCTURE.md`). Cloud: `reference/cloud/sedproxy/` (doar listener, `KafkaPublisher`, `KafkaConfig`).

## Aplicația pe flow Arval NL (Valentin, 14.12)

Pe flow-urile Arval NL Camunda nu trimite aplicația pe mesaj; aplicația e cea salvată de cki (`consumeArval`). Sed are DB-ul lui, deci o cere de la cki.

**Fără schimbări în common-api**, același tipar ca în cki:

1. **cki** (făcut 14.12): `GET /application?businessKey=` întoarce JSON-ul aplicației salvate (`200`), `404` dacă nu există, `400` dacă business key-ul nu e numeric.
2. **sed** (de făcut): un `ArvalApplicationLoader` propriu, chemat în listener **înainte de `ProxyContext.of`**. Dacă `flowId` începe cu `arvl`: ia `businessKey` din `Signal`, cheamă endpointul din cki și pune JSON-ul pe mesaj, în proprietatea `application`. De acolo `ProxyContextValidator` din common merge neschimbat (nu e nevoie de override). Nu aruncă excepții: dacă apelul eșuează sau întoarce 404, mesajul rămâne neatins și validatorul răspunde KO „application not found".
3. După validare, fluxul comun: agregare (`applicationAggregator.enrich`), salvare, verificări, DES.

Legacy confirmă forma: pe Arval aplicația era construită din `businessKey` + `flowId` (`applicationBuilder.buildApplication`), nu luată de pe mesaj, iar `businessKey` venea din `Signal`.

De confirmat: URL-ul cki în yml-ul sed (există deja `bkrcki.root-url` pentru `/checkCki`?) și ce `RestClient` folosește sed pentru sursele lui.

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

## Întrebări deschise

1. **`rat.compliance`**: legacy îl folosește în cererea către DES (`AMLScoreCote`, `AMLScoreLevel`, `AMLScoreResult`) și în output. În cloud nu mai ajunge la sed. Trebuie o sursă: GET în rat + mapper în sed (propunerea parcată în `pending/rat-compliance-for-sed/`) sau altă cale. De văzut în cloud ce face `SedMappingService` când lipsește.
2. **Agregarea pe Arval**: rulează proxy-urile sursă pe flow-urile Arval cu același `businessKey` + `flowId`? Legacy agrega tocmai pe Arval.
3. **`data` pentru Arval** (`scope=sed_data`): listă de `CheckSedExpertiseDto`; cloud nu o trimite. De văzut `CheckSedExpertiseDto` și `ProxyDtoBuilder.buildCheckSedExpertiseDto`.
4. `areParametersProvided`: condiția e tăiată după `getOrganisation()` și în legacy, și în cloud.
5. Ordinea de deploy: sed migrat citește liste de la toate sursele.

## Poze necesare

**Cloud sedproxy (toate lipsesc, în afară de listener):**
- structura proiectului (tree);
- `SedProcessingService` / echivalentul din `service/`, `SedProcessorService`, `SedMappingService` (întreg);
- `ApplicationBuilderPG` din sed, fetcher-ele și `config/` (mai ales `RestClientConfig`, `PartialDataFetcherConfig`);
- clientul REST către DES;
- entitățile, DTO-urile, repository-urile, controllerul (dacă are);
- testele existente;
- `application-local.yml` (topicuri, URL-urile surselor).

**Legacy, restul din `SedMappingService`:** liniile 304-334, 375-405 și de la 446 până la final; `areParametersProvided` cu linia întreagă.

**Common / arvalnl:** `CheckSedExpertiseDto`, `ProxyDtoBuilder.buildCheckSedExpertiseDto`.
