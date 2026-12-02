# bkrevaproxy pe common-api nou

Sursa: proiectul `bkrevaproxy`, branch `feature/proxy-refactorization-2.0` (pozele din 02.12). Modelul este `bkrvisproxy/MIGRATION.md`; fluxul din listener este identic cu vis și rvdr. Codul existent, transcris, e în `reference/cloud/bkrevaproxy/`.

**Stare: în lucru.** Nimic compilat. `MappingService` a fost văzut doar până la linia 178; testele existente nu au fost văzute.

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
| `service/MappingService` | **înlocuit**: `ProxyContext`; `fetchCheckEvaPersons` / `fetchCheckEvaCompanies` întorc toate rândurile. **`errorsOf` și `errorHandlerOf` sunt presupuse** (nu erau în poze): păstrează-le pe cele actuale |
| `entity/`, `utils/BuildDTOsUtility` | neschimbate (nevăzute) |

`src/test/java/com/bnp/pf/transformation/evaproxy/` (pachet presupus, ca la rvdr)

| Fișier | Stare | Teste |
|---|---|---|
| `builder/ContextBuilder` | nou | - |
| `client/EvaSoapClientTest` | scris, înainte de a vedea testul existent | 8 |
| `config/ProxyObsBeansConfigTest`, `config/KafkaConfigTest` | noi | 4 |
| `controller/ProxyListenerTest` | scris după modelul din vis / rvdr | 7 |
| `controller/BkrEvaControllerTest` | scris | 4 |
| `service/IntegrityCheckServiceTest` | scris, înainte de a vedea testul existent | 8 |
| `service/MappingServiceTest` | **nescris**: aștept restul clasei și testul existent | - |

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

## De confirmat cu legacy (lipsesc pozele din legacy pentru eva)

1. **Fără clienți și fără companii**: cloud iese cu OK, fără eroare (vis dă eroare `400` în același caz).
2. **Client fără dată de naștere**: cloud respinge toată aplicația cu `400` și nu apelează EVA pentru nimeni, nici pentru companii. Ramura din `MappingService.checkEva` care doar sare peste acel client nu mai e atinsă niciodată.
3. **Ce se salvează** când EVA răspunde cu erori și condiția de folosire a cache-ului.
4. `CheckEvaEntity` / `CheckEvaCompanyEntity`: dacă `flowId` are `unique = true`, al doilea rând de pe același flow nu se poate salva.

## Ce mai lipsește (poze)

Cloud:
1. `MappingService` de la linia 175 până la sfârșit.
2. Testele existente: `MappingServiceTest`, `IntegrityCheckServiceTest`, `EvaSoapClientTest`, plus lista din `src/test`.
3. `EvaSoapClient` cu importurile desfăcute (pachetul WSDL).
4. `CheckEvaEntity` (câmpul `flowId`).

Legacy (`proxyobs` master, bkrevaproxy): `ProxyConsumer` / `ProxyListener` și `MappingService` (metodele de check pentru persoană și companie).
