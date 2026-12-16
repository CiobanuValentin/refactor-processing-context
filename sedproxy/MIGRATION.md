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

## Decizii (Victor, 16.12)

1. **Sed nu mai agregă.** Rat agregă cele 6 proxy-uri (fără deep clone), salvează aplicația și o expune printr-un endpoint; sed ia aplicația de acolo și lucrează cu ea. Așa ajunge și `rat.compliance` la sed (e pe aplicația salvată de rat).
2. **Flow Arval**: participă doar cki, arval și sed; sed ia aplicația din cki.
3. **`_REST`** la `expertiseName` și `country` rămâne (în non-prod e necesar pentru un răspuns valid de la DES).

Implementat (necompilat):

- `service/SavedApplicationLoader` (înlocuiește `ArvalApplicationLoader` din sed): înainte de `ProxyContext.of`, ia aplicația după `Signal.businessKey` din rat (`rat.root-url` + `/application`) sau, pe Arval, din cki (`bkrcki.root-url` + `/application`) și o pune pe mesaj. Dacă nu o poate lua, scoate aplicația de pe mesaj: validatorul răspunde KO „application not found", ca `APP_NOT_FOUND` din legacy.
- `SedProcessingService` fără `ApplicationAggregator`.
- **rat**: `GET /application?businessKey=` în `RatController` (JSON-ul salvat; 404 / 400), cu teste.
- De șters din sed la copiere: `builder/ApplicationBuilderPG`, `config/proxy/*MapperConfig`, `PartialDataFetcherConfig`, `ProxyDtoBuilderConfig`, `CollectErrorConfig`, `GeneralNullOrEmptyCheckServiceConfig`, `kafka/KafkaPublisher`, `SedNullOrEmptyCheckService`. `RestClientConfig.createRestClient()` rămâne (îl folosește loader-ul).
- yml sed: trebuie **`rat.root-url`** (nou); secțiunile `dnb`, `scal`, `rvdr`, `bkreva`, `bkrvis` și `bkrcki.endpoint` nu mai sunt citite.

## Întrebări deschise (16.12, după decizii)

1. **Rat salvează aplicația doar la succes și doar prima dată.** `IntegrityCheckService` din rat cheamă `saveApplicationRequest` la final, după sanction / compliance / score; la KO nu salvează (sed primește 404 → KO, corect). Dar `saveApplicationRequest` din common **nu rescrie JSON-ul dacă există deja un rând** pentru business key: la a doua rulare a aceluiași business key, sed primește aplicația veche. De confirmat că un business key trece o singură dată prin rat, altfel trebuie rescris JSON-ul (schimbare în common sau salvare proprie în rat).
2. **`Signal.businessKey`** pe mesajul de pe topicul sed: acum sed depinde de el pe **toate** flow-urile (legacy îl folosea la fel). De confirmat în log că vine completat.
3. **Corecțiile față de cloud** din `SedProcessorService` și `RestExternalService` (toate risk assessment-urile în output; o singură eroare la `isError()`; 5xx = eroare; cerere neserializabilă nu pleacă goală): de confirmat că rămân.
4. **Portul / URL-ul rat** pentru `rat.root-url` în profilele sed.
5. **Test cap la cap cu Arval** pentru `data` (`sed_data`) și ordinea de deploy: cki și rat cu `/application` înaintea sed.

Închise 16.12: `rat.compliance` (vine pe aplicația din rat), agregarea pe Arval (nu se face), diferențele de mapare (logica din cloud e cea din legacy, vezi `reference/legacy/sedproxy/SedMappingService-rest.md`), `addLoanBKRResultHouseholds` (identic în legacy, se păstrează), forma lui `data` (`desservicev1` confirmat), endpointurile cu listă (sed nu mai citește sursele).

## Poze necesare

Pentru cod nu mai e nevoie de nimic. Rămân doar:

1. **Testele existente din sed** (lista din `src/test` și clasele), ca să scriu testele noi în același stil.
2. Cloud `SedMappingService` e transcris pe bucăți; clasa nu se schimbă la migrare (doar apelanții), deci nu trebuie retrimisă.
