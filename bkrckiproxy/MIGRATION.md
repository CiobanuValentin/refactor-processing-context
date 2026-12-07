# bkrckiproxy pe common-api nou

**Stare: în pregătire (07.12).** Legacy transcris în `reference/legacy/bkrckiproxy/`; din cloud există doar `MappingService` (parțial, din 25.11). Nicio clasă nouă scrisă încă.

## Ce are în plus față de celelalte proxy-uri

1. **Flow Arval** în cloud (înainte: `ArvalProcessingContext` + `ProcessingContext`). În common nou există deja `ProxyContext.of(ArvalOrchestrationMessage, ...)`, `isArvalNlFlow()`, `ProxyResultPublisher.publishArval(...)` și `publishArvalStatus(...)`. De văzut în cloud: al doilea listener / topic, ce diferă în procesare, ce se publică.
2. **Reguli de eligibilitate** în `MappingService.checkCki` (legacy), care trebuie păstrate 1:1:
   - parametrii CKI (`channel`, `company`, `label`) lipsă: eroare `400` „CKI Parameters not received";
   - `isEligibleCustomers(loan)`: creditType 1 sau 3 e eligibil doar cu o companie VOF / EENMANSZAAK / CV (lista e tăiată în poză);
   - pe client: nu U0x și `isEligibleCustomersCoHolder`;
   - neeligibil: doar log, status OK.
3. **Salvare**: la răspuns cu erori, legacy salva rândul fără `response` (`if (ckiResponse.getErrors() == null) setResponse`).
4. **Cache**: răspunsurile din cache se folosesc doar dacă au răspuns și nu au erori, în perioada `request.validity`.
5. **SOAP**: `502` cu `API_GATEWAY_ERROR` la SOAP fault, `555` cu mesajul excepției în rest; apelul folosește `Holder` pentru rezultat și erori.
6. **OAuth**: `OAuthHeaderInterceptor` pune headerul `Authorization` pe apelul SOAP.

## Ce mai lipsește (poze)

Legacy:
1. `MappingService.createSingleBrokerRequest` (cum se construiește cererea din client și parametri).
2. Capătul tăiat al condițiilor din `isEligibleCustomersCoHolder` și `getCompanies`.
3. Valoarea `API_GATEWAY_ERROR` din `CkiConstants`, dacă nu e deja în `reference/legacy/bkrckiproxy/CkiConstants.java`.

Cloud (branch-ul curent), tot proiectul:
1. Arborele de fișiere (`main` și `test`).
2. Listener-ele (normal și Arval), cu topicurile.
3. `IntegrityCheckService` (sau echivalentul), `MappingService` întreg, `SoapClient`, serviciul de cache.
4. Controllerul, repository-ul, entitatea.
5. `config/` (inclusiv `KafkaConfig`, `SoapClientConfig`, OAuth).
6. `application.yml`: `kafka.consumers`, `kafka.producers`, `proxy-name`.
7. Testele existente.
