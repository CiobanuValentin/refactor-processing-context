# bkrckiproxy pe common-api nou

**Stare: în pregătire (07.12).** Legacy transcris complet în `reference/legacy/bkrckiproxy/`; din cloud există doar `MappingService` (parțial, din 25.11). Nicio clasă nouă scrisă încă.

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

## Ce mai lipsește (poze)

Legacy: nimic (complet pentru ce se migrează).

Cloud (branch-ul curent), tot proiectul:
1. Arborele de fișiere (`main` și `test`).
2. Listener-ele (normal și Arval), cu topicurile.
3. `IntegrityCheckService` (sau echivalentul), `MappingService` întreg, `SoapClient`, serviciul de cache.
4. Controllerul, repository-ul, entitatea.
5. `config/` (inclusiv `KafkaConfig`, `SoapClientConfig`, OAuth).
6. `application.yml`: `kafka.consumers`, `kafka.producers`, `proxy-name`.
7. Testele existente.
