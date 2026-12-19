# common-api: modificări de aplicat

Clasele noi din `common-api/src` se copiază ca fișiere întregi, inclusiv mapperele.

## 1. Mapperele: fișiere întregi, cu listă

În `common-api/src/main/java/com/bnp/pf/transformation/commons/api/applicationbuilder/utils/` sunt cele 7 mappere, regenerate din pozele din 26.11 (codul din cloud) și comparate cu legacy (`reference/legacy/common-api/`):

`BKRCKIMapper`, `BKREVAMapper`, `BKRVISMapper`, `DNBMapper`, `EventIndicatorMapper`, `RVDRMapper`, `SCALMapper`.

Se copiază peste cele existente din `applicationbuilder.utils`. `BKRCommons` e inclus, identic cu cel din cloud.

Ce s-a schimbat față de cloud:

- Toate metodele publice `map...Data` primesc `List<Check...Dto>`, ca în legacy. Corpul din cloud pentru un rând e păstrat într-o metodă privată, apelată în buclă. Rândurile `null` sunt sărite.
- **CKI**: rezultatele de pe loan se adaugă o singură dată, după buclă (ca în legacy). Fără rânduri: cele două rezultate goale pe loan.
- **CKI `collectAllResponses`**: în ramura `else if (singlePerson.getAliases() != null)`, argumentele sunt ca în legacy (`existing, singlePerson`); în cloud erau inversate și se pierdeau creditele și scorurile.
- **VIS**: fără rânduri, rezultatele implicite pe clienți și pe loan (ramura din legacy).
- **EVA person**: rezultatele de pe loan se adaugă la fiecare rând fără erori (ca în legacy; la fel ca EVA company).
- Logurile „started" / „success" apar o dată pe sursă, ca în legacy.

Păstrat din cloud (fără echivalent în legacy): null-check-urile (SCAL `person1NullCheck` / `foundNullCheck`, RVDR `verifyResponse`, DNB `getPersonalDetails`), DNB `setDnbLatestAccount`.

### Ce trebuie verificat în IDE

1. **Importurile**: în fișierele generate sunt doar cele sigure. Păstrează blocul de importuri din fișierul existent (inclusiv importurile statice pentru `isSameDateOfBirth`, `RESULT`, `HOLDER`, `LOW` ...) și înlocuiește doar corpul clasei.
2. **Rândurile din primele poze** au fost verificate pe pozele clare; nu mai sunt `TODO`-uri.
3. **Celelalte apeluri** ale metodelor `map...Data` (teste, alte clase): `mapXData(dto, application)` devine `mapXData(List.of(dto), application)`. `mapXData(null, application)` compilează în continuare.

Neschimbate, deși arată a bug (identice în legacy): în `createRiskAssessments` din EVA și VIS, rezultatul co-holder e pus pe `riskAssmntHolder`; `SCALMapper.addOrCreate` folosește `List.of(...)` (listă imuabilă); restul listei din `docs/LOGIC.md`, secțiunea CKI.

## 2. `ProxyDtoBuilder.buildCheckEvaPersonDto`: răspunsul se citește din câmpul EVA

Clasa: `com.bnp.pf.transformation.commons.api.generalproxyobs.builder.ProxyDtoBuilder`. Restul clasei rămâne neschimbat.

**Bug-ul** (găsit pe rat, 18.12, flow `pf-nl-09e0598f-e9e0-4eb3-8381-9013cc679688`): bkrevaproxy salvează răspunsul EVA person în `responseCheckEvaJson` (`BuildDTOsUtility.createCheckEvaDto`, coloana `RESPONSE_CHECK_EVA_JSON`) și îl întoarce în același câmp prin `/getEvaPerson`. `buildCheckEvaPersonDto` îl citea din `getResponsePersonJson()`, câmpul SCAL person, care la EVA e mereu `null`. În log apărea `checkEvaPersonDto response is: null` pentru fiecare rând. Dto-ul primea un `EvaResponse` gol, iar `BKREVAMapper` punea pe fiecare client `RESULT = null`, cu `hasError = false`. Un hit EVA (`result == "1"`) nu ajungea niciodată în aplicație. Bug-ul exista deja în cloud. În legacy nu exista, pentru că fetcher-ul citea direct din repository-ul EVA.

**Modificarea** (după codul real, poza din 18.12): în `buildCheckEvaPersonDto`, toate cele 4 apariții ale lui `getResponsePersonJson()` devin `getResponseCheckEvaJson()`: în `log.debug` și în cele trei verificări din `if`. Linia din `else` (`gson.fromJson(generalProxyObsDto.getResponseCheckEvaJson(), EvaResponse.class)`) e deja corectă. Bug-ul era că `if`-ul verifica alt câmp, deci execuția nu ajungea niciodată pe `else`.

```java
log.debug("checkEvaPersonDto response is: {}", generalProxyObsDto.getResponseCheckEvaJson());
if (Objects.isNull(generalProxyObsDto.getResponseCheckEvaJson()) || generalProxyObsDto.getResponseCheckEvaJson().equals("{}")
        || generalProxyObsDto.getResponseCheckEvaJson().equals(CURLY_BRACES)) {
    checkEvaPersonDto.setResponse(new EvaResponse());
} else {
    checkEvaPersonDto.setResponse(gson.fromJson(generalProxyObsDto.getResponseCheckEvaJson(), EvaResponse.class));
}
```

Înlocuirea se face doar în metoda `buildCheckEvaPersonDto`, nu în tot fișierul: `buildCheckScalPersonDto` rămâne pe `getResponsePersonJson()`.

**Verificare**: pe un flow cu EVA person, logul `checkEvaPersonDto response is:` arată JSON-ul `EvaResponse`, nu `null`. Pe aplicație, riscul `bkr.eva` al clientului are `result` `true` / `false`, nu `null`.

**Ce nu se schimbă**: SCAL person citește în continuare din `getResponsePersonJson()`. EVA company citea deja corect din `getResponseCheckEvaCompanyJson()`.

## 3. De șters din common-api

- `ProcessingContext`, `ProcessingContextBase`, `ArvalProcessingContext`
- `CollectError`, `KafkaErrorCollector`
- `GeneralNullOrEmptyCheckService`
- `ProcessingFailedException`
- `PartialDataFetcher`, `PartialDataFetcherPG`
- testele lor

Vezi [COMMON-API.md](COMMON-API.md) pentru echivalențe.
