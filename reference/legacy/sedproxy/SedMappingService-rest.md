# Legacy sedproxy `SedMappingService`: restul clasei (poze din 16.12, liniile 299-333, 373-405, 440-703)

Comparat cu cloud (`reference/cloud/sedproxy/SedMappingService*.java`). **Logica e aceeași**; diferențele sunt de formă.

## Identic în legacy și cloud

- `addHolderCompanyData`: event indicator `01`-`25`, apoi `DB_AverageCount`, `DB_StandardDeviation`, `DB_MinCount`, `DB_MaxCount`, `DB_NumberRows`, `DB_IsActive`, `DB_FINANCIAL_STRENGTH`, `DB_RISK_INDICATOR`, `DB_RISK_INDICATOR_OVERRIDE`, `DB_LATESTACCOUNTSFILEDDATE`, `DB_LATESTACCOUNTSFILEDPERIOD`, `DB_AddDate` (dacă există), `DB_ResultStatus`.
- `addCustomersData`, partea de după buclă: `BankAccountNumber`, `HousingStatus` din `ResidenceType` (holder client), `HousingStatus` = `"07"` (holder companie), `SBI_INDUSTRY_CODE`, `OtherIncome`, apoi `addLoanBKRResultHouseholds`.
- `addRATData`, `addBKRData` (toate cheile, inclusiv `TotalMonthlyInstallments`, `CardRiskClass0`, `CardScoreValue0`, `NeedsManualCheck`; `BkrManualCheck` = `ZERO` când lipsește rezultatul), `addEVAData`, `addVISData`, `addCreditCheckData`, `addCustomerData`, `addEmploymentData`, `addExtraIncomeData`, `addFinancialData`.
- `addLoanBKRResultHouseholds`: **identic**, inclusiv cast-ul `(Integer)` pe `TotalLoanAmount`, lipsa verificărilor de `null` pe `getResultType()` / `getClassificationInstrumentCode()`, `break` când `household == null`, `NumLoanTypeZo` din `NumberOfActiveLoansTypeOtherFinancials`, `WorstCardRiskClass` / `WorstCardScoreValue`. Deci acestea sunt comportament legacy, nu erori de migrare: se păstrează.

## Diferențe de formă (fără efect)

| | Legacy | Cloud |
|---|---|---|
| Event indicator, `PensionID`, `13MnthID` | `getOneOrZero(TRUE.equals(x.isOutputNN()))` | `getOneOrZero(x.isOutputNN())` |
| `DB_IsActive` | `TRUE.equals(holderCompany.isActive())` | `holderCompany.isActive()` |
| `BkrCirCheck` / `BkrLrsCheck` | `TRUE.equals(cirResult) ? ZERO : ONE` | `cirResult ? ZERO : ONE` |
| Nume de metode din common | `ExtraIncomeType.getExtraIncomeType`, `PaymentArrangementCode.getPaymentArrangementCode` | `getExtraType`, `getPaymentArrangementCd` |
| Helperi | metode statice în clasă | `Utils` |

`TRUE.equals(...)` contează doar dacă getterul întoarce `Boolean` `null` (legacy: `0`; cloud: NPE la unboxing). În cloud getterii par primitivi; de verificat doar dacă apare un NPE acolo.

## Diferențe reale cloud față de legacy (toate din `SedMappingService`)

1. `expertiseName` și `country` cu sufixul `"_REST"` (confirmat de echipă 16.12: rămâne).
2. `headerMap` cu `currency`.
3. `rawResult` curățat (fără `\n`, ghilimele, spații).
4. `getClassificationResults` întoarce hartă goală în loc de `null` când lista e `null`.
5. `AMDOWPCASH` (linia 262 din legacy nu a fost văzută; probabil există și acolo).

## common-api, `desservicev1` (generate din WSDL)

- `ExpertiseData`: `ExpertiseInformation expertiseInformation; List<MapItem> headerMap; List<MapItem> dataMap;`
- `ExpertiseInformation`: `callId, expertiseName, country, application, organisation, businessunit, currency, timeStamp` (toate `String`).
- `MapItem`: `String key; String value;`

Aceleași nume ca DTO-urile REST din sed, deci forma lui `data` din `ArvalSedDataService` e confirmată.

## Cloud sedproxy `pom.xml`

Parent `pf-spring-parent 17.4.9`; `java.version 17`; `common.version 1.28`; `proxy-obs-common.version 0.11.0-arval-refactor-last.1`; `proxy-obs-kafka-autoconfigure.version 0.3.0`; `autoconfigure.version 0.9`; `modelmapper 3.1.0`; `cxf 3.6.1`; `jacoco 0.8.11`.

`sonar.coverage.exclusions`: `config`, `client`, `builder`, `error`, `dto`, `constant`, `entity`, `gson`, `kafka/config`, `kafka/properties`, `repository`, `test`, `**/util/**`, `controller/SedController.java`, `SedProxyApplication.java`. Rămân de acoperit: `controller/SedProxyListener` și `service/*`.
