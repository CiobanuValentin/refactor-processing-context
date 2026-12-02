# bkrevaproxy pe common-api nou

Sursa: proiectul `bkrevaproxy`, branch `feature/proxy-refactorization-2.0` (pozele din 02.12). Modelul este `bkrvisproxy/MIGRATION.md`; fluxul din listener este identic cu vis și rvdr. Codul existent, transcris, e în `reference/cloud/bkrevaproxy/`.

**Stare: toate clasele și testele sunt scrise; nimic compilat.** Comparat cu legacy (consumer, mapping, cache).

## Ce se face cu fiecare fișier

`src/main/java/com/bnp/pf/transformation/evaproxy/`

| Fișier | Ce se face |
|---|---|
| `client/EvaSoapClient` | **înlocuit**: fără `CollectError`; erorile merg în `ProxyContext` |
| `config/general/ApplicationServiceConfig`, `CachingServiceConfig`, `GsonConfig` | neschimbate (nu sunt în acest folder) |
| `config/general/CollectErrorConfig` | **șters** |
| `config/general/GeneralNullOrEmptyCheckServiceConfig` | **șters** |
| `config/general/KafkaConfig` | **înlocuit** (doar reîncercări + log) sau șters, cum se decide și pentru rvdr / vis |
| `config/general/ProxyObsBeansConfig` | **nou**: bean-urile din common |
| `config/MappingConfig`, `config/SoapClientConfig` | neschimbate (nevăzute) |
| `controller/ProxyListener` | **înlocuit**: fluxul nou |
| `controller/BkrEvaController` | **înlocuit**: `/getEvaPerson` și `/getEvaCompany` întorc `List<GeneralProxyObsDto>` |
| `kafka/KafkaPublisher` | **șters** (se folosește cel din common) |
| `repository/CheckEvaRepository`, `CheckEvaCompanyRepository` | **înlocuite**: `findAllBy...` în loc de `findTopBy...` |
| `service/IntegrityCheckService` | **înlocuit**: aceleași verificări, pe `ProxyContext` |
| `service/MappingService` | **înlocuit**: `ProxyContext`; `fetchCheckEvaPersons` / `fetchCheckEvaCompanies` întorc toate rândurile; restul identic cu cloud |
| `utils/BuildDTOsUtility` | neschimbat |
| `entity/` | neschimbate (nevăzute) |

`src/test/java/com/bnp/pf/transformation/evaproxy/` (pachet confirmat din poze)

| Fișier | Stare | Teste |
|---|---|---|
| `builder/ContextBuilder` | nou | - |
| `builder/ApplicationBuilder` | neschimbat (nu e în acest folder) | - |
| `client/EvaSoapClientTest` | aceleași 5 scenarii ca în cel existent + 4 | 9 |
| `config/ProxyObsBeansConfigTest`, `config/KafkaConfigTest` | noi | 4 |
| `controller/ProxyListenerTest` | scris după modelul din vis / rvdr | 7 |
| `controller/BkrEvaControllerTest` | pe liste (aceleași 4 cazuri) | 4 |
| `service/IntegrityCheckServiceTest` | aceleași 7 scenarii ca în cel existent + 1 | 8 |
| `service/MappingServiceTest` | testele `checkEva` existente + 1; `fetch` pe liste | 8 |

## Texte pe topicul de error (aceleași ca în cloud)

- business: `<callType> returned error <cod>: <mesaj>`
- tehnic: `Error when executing the EVA external SOAP call <callType> <mesaj>` (coduri `502` / `555`)
- `Unable to process EVA data. Birth date is missing for a customer in Application with businessKey: <bk>` (`400`)
- `Error occurred when trying to save application to database. Business Key <bk>, flow ID <flow>: <mesaj>` (`500`)

`callType` este `evaCall` sau `evaCompanyCall`.

## Diferențe față de cloud

1. Endpoint-urile întorc listă; fără rânduri, listă goală.
2. Excepțiile neașteptate dau status KO + error, fără `ProcessingFailedException`.
3. Dacă `updateApplicationStatus` aruncă: KO + eroare `500` (în cloud: doar log). La fel ca în vis / rvdr, decis 27.11.
4. Mesajul primit, cererea și răspunsul SOAP se loghează la `debug` (în cloud: `info`).

## Comparație cu legacy (`MappingService`, `CachingService` din `reference/legacy/bkrevaproxy/`)

La fel ca în cloud:

- se sare peste U0x; fără clienți sau fără companii, doar log;
- un rând salvat pentru fiecare client și fiecare companie, și la răspuns din cache;
- un răspuns din cache se folosește doar dacă nu are erori (legacy: verifica la citire; cloud: nu pune în cache răspunsurile cu erori);
- erorile de business de la EVA duc la status KO.

Diferențe:

1. **Data de naștere.** Legacy `MappingService` nu verifică deloc `birthDate`: `createEvaRequest` apelează `getDateOfBirth(customer.getBirthDate())`, care aruncă `NullPointerException` pe `null`. Cloud respinge aplicația cu `400` în `IntegrityCheckService`. Dacă verificarea exista în legacy, era în `ProxyConsumer` (nevăzut).
2. **Cache.** Legacy căuta după câmpuri (nume, data nașterii / nume, COC, cod poștal) și o perioadă de valabilitate (`request.validity`). Cloud caută după hash-ul cererii în `CachingService` din common; valabilitatea de acolo nu a fost văzută.

## Legacy `ProxyConsumer` (văzut 02.12)

Nu verifică nimic între găsirea aplicației și `mappingService.checkEva`: nici loan `null`, nici clienți / companii, nici data de naștere. Deci în legacy un client fără dată de naștere (sau un loan `null`) dădea `NullPointerException`, fără status publicat. Cloud tratează cazurile: `400` pentru loan lipsă și pentru dată de naștere lipsă. **Rămâne ca în cloud** (decizie de confirmat de Valentin); ramura din `MappingService.checkEva` care sare peste clientul fără dată rămâne ca plasă de siguranță.

Alte diferențe față de legacy, existente deja în cloud:

1. **Textul de pe topicul de error**: legacy punea mesajul brut de la EVA (`error.getErrorMessage()`); cloud pune `<callType> returned error <cod>: <mesaj>`.
2. **Ordinea topicurilor**: legacy avea statusul pe `kafka.producers[1]` și error pe `kafka.producers[0]`; cloud are invers. De verificat `application.yml` din cloud eva, să corespundă ordinea.

## De confirmat

1. `FLOW_ID`: changelog-ul nu are constrângere unică (verificat de Valentin, 02.12), deci salvarea mai multor rânduri pe flow merge. `unique = true` din `CheckEvaEntity` e doar înșelător; se poate scoate.
2. Ordinea `kafka.producers` în `application.yml` (vezi mai sus).

## Ce mai lipsește (poze)

Opțional: secțiunea `kafka.producers` din `application.yml` (cloud eva).
