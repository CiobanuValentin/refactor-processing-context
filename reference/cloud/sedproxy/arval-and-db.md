# Poze din 16.12 (al doilea set): ce așteaptă Arval pentru `sed_data`, importurile din `SedMappingService`, baza de date

## arvalnl (master), `common-api-1.0.4-beta.1.jar` al Arval

```java
package com.bnpp.pf.be.acgroup.arvalnl.common.applicationbuilder.dto;

import desservicev1.Expertise;
import desservicev1.ExpertiseReturn;

public class CheckSedExpertiseDto extends RequestAndResponseBase {
    private Expertise request;
    private ExpertiseReturn response;
    // constructor fara argumente, getteri / setteri generati
}
```

`desservicev1.Expertise` (JAXB): `protected ExpertiseData expertiseData;` + getter / setter.

`desservicev1.ExpertiseReturn` (JAXB): `ExpertiseInformation expertiseInformation; boolean error; String errorMessage; List<MapItem> responseMap;` (`getResponseMap()` creează lista dacă e `null`; nu are setter).

`ApplicationManagementService.persistSedData(businessKey, flowId, List<CheckSedExpertiseDto>)`: caută aplicația după businessKey + flowId; dacă pasul `CODE90` există deja, îl sare; altfel `createApplicationStep(CODE90, application, list)`, care salvează `JsonUtil.serialize(data)`. Dacă aplicația nu e găsită: doar log „91 - error while saving".

## common-api (branch `arval-refactor-last`)

`CheckSedExpertiseDto` importă tot `desservicev1.Expertise` și `desservicev1.ExpertiseReturn` (`@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor`, „no usages").

```java
@Getter @Setter
public abstract class RequestAndResponseBase {
    private String requestId;
    private String flowId;
    private LocalDateTime creation;
    private String businessKey;
    private ErrorHandler errors;      // com.bnp.pf.transformation.commons.api.error.ErrorHandler
    private LocalDateTime time;
}
```

## Forma JSON-ului pentru `data` (scope `sed_data`)

```json
[ { "requestId": "7", "flowId": "arvl-...", "creation": "2026-12-16T10:30:15", "businessKey": "123456",
    "errors":   { "errors": [ ... ] },
    "request":  { "expertiseData": { "expertiseInformation": { ... }, "headerMap": [ ... ], "dataMap": [ ... ] } },
    "response": { "expertiseInformation": { ... }, "error": false, "errorMessage": null, "responseMap": [ ... ] } } ]
```

Sed salvează în `EXPERTISE_REQUEST_JSON` un `ExpertiseData` (DTO-ul REST), fără învelișul `expertiseData`: se adaugă la construirea listei (`ArvalSedDataService`). `JsonUtil` din Arval ignoră proprietățile necunoscute.

De confirmat (nevăzute): numele câmpurilor din `desservicev1.ExpertiseData`, `desservicev1.ExpertiseInformation` și `desservicev1.MapItem` (presupuse identice cu DTO-urile REST din sed: `expertiseInformation`, `headerMap`, `dataMap`; `callId` ... `timeStamp`; `key`, `value`).

## Cloud sedproxy: `SedMappingService`, importuri (liniile 1-75)

- `commons.api.message.{RiskAssessment, RiskLevel}`;
- `commons.api.message.input.{ApplicantType, Application, CivilStatusType, ContractType, Customer, DuoLoanStatus, ExtraIncomeFreqType, ExtraIncomeType, GenderType, IdentificationType, LegalStructureType, Loan, Organisation, Party, PaymentArrangementCode, ProfessionType, ResidenceType, SedParameters}`;
- `commons.api.message.output.ScoringResult`; `commons.api.utils.DateUtil`;
- `sedproxy.dto.BnpOutputMessageDto`, `sedproxy.dto.restdto.request.{ExpertiseData, ExpertiseInformation, MapItem}`, `sedproxy.dto.restdto.response.ExpertiseReturn`, `sedproxy.util.Utils`;
- static din `ProxyObsConstant`: `ARVAL_NL_FLOW_ID_PREFIX, EXTRA_INCOME, HOLDER, ONE, RESULT, STANDARD_PATTERN, TOTAL_LOAN_AMOUNT, TWO, YYYYY_MM_DD_HH_SS, ZERO`;
- static din `commons.api.message.ApplicationStatus`: `ACCEPTED, ERROR, ON_HOLD, REJECTED, UNKNOWN, getApplicationStatus`;
- static `commons.api.utils.AlphaCreditTransform.BNP_AC_PRODUCT_TYPE`, `Boolean.TRUE`, `String.valueOf`, `DateTimeFormatter.ofPattern`.

`ApplicationStatus` (common): `UNKNOWN(0,"Unknown"), ACCEPTED(1,"Accepted"), ON_HOLD(2,"OnHold"), REJECTED(3,"Rejected"), ERROR(4,"Error")`; `getApplicationStatus(String value)` și `getApplicationStatus(int code)` întorc `UNKNOWN` dacă nu găsesc.

`MapItem` și `ExpertiseReturn` din sed nu au adnotări Jackson (doar Lombok: `@Getter @Setter @Builder @ToString`).

## Baza de date (Liquibase)

`db.changelog-master.xml` include, în ordine: `20260507-001-sed-create_schema_and_tables.sql`, `20260507-002-sed-create_sequences.sql`, `20260513-003-sed-change_businessKey_data_type.sql`, `20260515-004-sed-change_hasError_data_type.sql`.

- `application_request`: `business_key INT PRIMARY KEY` (apoi `BIGINT`, scriptul 003), `application_json VARCHAR(100000)`, `status`, `created_by`, `created_date DATE`, `modified_by`, `modified_date DATE`.
- `bnp_output_message`: `id INT PRIMARY KEY`, `business_key`, `channel`, `scoring_result_json VARCHAR(100000)`, `send_error_as_response BOOLEAN`, `has_error` (`VARCHAR(255)`, apoi `BOOLEAN`, scriptul 004), `error_message`, `error_code`, `error_data`.
- `check_expertise`: `id INT PRIMARY KEY`, `flow_id VARCHAR(255)`, `creation TIMESTAMP WITH TIME ZONE`, `business_key VARCHAR(255)`, `expertise_request_json`, `expertise_return_json`, `error_handler_json` (toate `VARCHAR(100000)`).
- Secvențe: `bnp_output_message_seq`, `check_expertise_seq` (`START WITH 50 INCREMENT BY 50`).

Căutarea nouă după `business_key` + `flow_id` în `check_expertise` nu are nevoie de script (nu există index; tabela e mică pe aplicație).
