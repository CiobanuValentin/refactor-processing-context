# Legacy sedproxy (master): structură (poze din 14.12)

Pachet: `com.bnp.pf.transformation.sedproxy`

```
client/      DESConfigurableClient, DESSoapClient        (nevăzute) - apelul către DES este SOAP în legacy
config/      OAuthHeaderInterceptor, SoapClientConfig    (nevăzute)
controller/  SedProxyListener                            (transcris, complet)
dto/         CheckExpertiseDto                           (transcris)
repository/  BnpOutputMessageRepository, ExpertiseRepository   (nevăzute; Elasticsearch)
service/     SedMappingService                           (transcris parțial), SedProcessorService (transcris, complet)
util/        ProcessorResponseEnveloppe, Utils           (nevăzute)
SedProxyApplication
desservicev1, META-INF, org.w3._2001.xmlschema           (clase generate din WSDL)
```

`OrchestrationMessageService` și `ApplicationBuilder` vin din common-api legacy (`common-api-1.23.jar`).

## Ce se vede în legacy

1. **Aplicația nu vine niciodată pe mesaj.** `businessKey` și `flowId` se citesc din `Signal`; aplicația se ia din Elasticsearch:
   - flow Arval NL (`flowId` începe cu `arvl`): `applicationBuilder.buildApplication(businessKey, flowId)` (agregare), apoi `applicationRepository.save`;
   - restul: `applicationRepository.findById(businessKey)` - documentul comun, deja completat de celelalte proxy-uri (inclusiv rat).
2. **Validări în listener**: aplicație negăsită (`APP_NOT_FOUND`), loan `null` („Application Loan is empty"), fără clienți și fără companii („There are no customers or companies in the application").
3. **Status**: implicit `NOT_OK`; `OK` doar dacă există `bnpOutputMessage` și lista de erori e goală. Pe status pleacă doar `STATUS` (output-ul rămâne în Elasticsearch, `bnpOutputMessageRepository.save`). Error se publică doar la `NOT_OK`, după status.
4. **`SedProcessorService.processor`**:
   - parametri SED lipsă: eroare `400` „SED Parameters not received";
   - `expertiseReturn.isError()`: aruncă `Exception(errorMessage)`, prinsă mai jos ca eroare obișnuită (KO);
   - în `bnpOutputMessage.scoringResult` intră: rezultatul DES, **toate** risk assessment-urile de pe loan, `bkr` și `rat.compliance` de pe clienți, `rat.compliance` de pe companii;
   - `SOAPFaultException` / `Exception`: dacă mesajul e gol, eroare `503` cu text propriu; altfel `addError(e)`. La `Exception` cu mesaj gol se adaugă **ambele** (linia 116 e în afara `if`-ului);
   - rândul `CheckExpertiseDto` (cerere, răspuns, erori) se salvează mereu, și la eșec.
5. **`rat.compliance` e folosit în două locuri**: în cererea către DES (`addRATData`: `AMLScoreCote`, `AMLScoreLevel`, `AMLScoreResult`, pentru fiecare dintre Debt / DebtPartn / CoSign / CoSignPartn) și în output. Deci sed are nevoie de rezultatul rat pe clienți și companii.
6. Cererea către DES citește și rezultatele celorlalte surse de pe aplicație: `addBKRData`, `addEVAData`, `addVISData`, `addCreditCheckData` (din risk assessments), plus datele DNB / event indicator de pe compania holder (`addHolderCompanyData`).
7. Pe flow Arval, `OfferDate` / `OfferTime` / `OfferTimestamp` sunt ora curentă; altfel `applicationDate` (formatul orei diferă: `HHmmss` față de `HH:mm`).

## Nevăzut încă din legacy

- `SedMappingService`: liniile 304-334, 375-405 și tot ce urmează după 445 (`addRATData` restul, `addBKRData`, `addEVAData`, `addVISData`, `addCreditCheckData`, `addCustomerData`, `addEmploymentData`, `addExtraIncomeData`, `addFinancialData`, helperii).
- `areParametersProvided`: condiția e tăiată după `getOrganisation()`.
- `DESSoapClient`, `DESConfigurableClient`.
