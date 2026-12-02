// REFERINTA - cod existent (legacy, proxyobs master, bkrevaproxy), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza sunt marcate cu /* ...taiat */.
package com.bnp.pf.transformation.evaproxy.service;

@Service
public class CachingService {

    private final CheckEvaRequestAndResponseRepository evaRequestRepo;
    private final CheckEvaCompanyRequestAndResponseRepository evaCompanyRequestRepo;
    @Setter
    private Period validityPeriod;

    public CachingService(CheckEvaRequestAndResponseRepository evaRequestRepo, CheckEvaCompanyRequestAndResponseRepository evaCompanyRequestRepo, @Value("${request.validity}") /* ...taiat */) {
        this.evaRequestRepo = evaRequestRepo;
        this.evaCompanyRequestRepo = evaCompanyRequestRepo;
        this.validityPeriod = validityPeriod;
    }

    public CheckEvaRequestAndResponse checkEvaRequest(EvaRequest evaRequest) {
        final var evaPersonRequestData = evaRequest.getEvaPersonRequestData();
        final var dateOfBirth = evaPersonRequestData.getDateOfBirth();
        return evaRequestRepo.findByRequest_EvaPersonRequestData_InitialsAndRequest_EvaPersonRequestData_NameAndRequest_EvaPersonRequestData_DateOfBirth_DayAndRequest_EvaPerso/* ...taiat */;
    }

    public CheckEvaCompanyRequestAndResponse checkEvaCompanyRequest(EvaCompanyRequest evaCompanyRequest) {
        var requestData = evaCompanyRequest.getEvaCompanyRequestData();
        return evaCompanyRequestRepo.findByRequest_EvaCompanyRequestData_NameAndRequest_EvaCompanyRequestData_CocNumberAndRequest_EvaCompanyRequestData_ZipCode_AAndRequest_Eva/* ...taiat */;
    }

    private long localDateTimeToEpochLong(LocalDateTime date) {
        return date != null ? date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() : -1;
    }
}
