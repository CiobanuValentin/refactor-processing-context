// REFERINTA - cod existent (legacy, proxyobs master, bkrckiproxy), transcris din pozele din 07.12.
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza sunt marcate cu /* ...taiat */.
// Structura proiectului: client/SoapClient; config/{OAuthHeaderInterceptor, SoapClientConfig}; consumer/ProxyConsumer;
// dto/CheckCkiRequestAndResponse; model/{BkrCkiResult, BkrCreditCheckResult, BkrPerson, BkrPersonResult,
// BkrPersonScore, CreditLoan}; repository/; service/{CachingService, MappingService}; util/CkiConstants.
package com.bnp.pf.transformation.ckiproxy.dto;

@Getter
@Setter
@Document(indexName = "cki_data_checkcki")
public class CheckCkiRequestAndResponse {
    @Id
    private String requestId;
    private String flowId;
    @CreatedDate
    private LocalDateTime creation;
    private String businessKey;
    private SingleBkrRequest request;
    private SingleBkrResponse response;
    private ErrorHandler errors;
    private LocalDateTime time;
}
