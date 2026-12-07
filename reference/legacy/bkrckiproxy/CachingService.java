// REFERINTA - cod existent (legacy, proxyobs master, bkrckiproxy), transcris din pozele din 07.12.
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza sunt marcate cu /* ...taiat */.
package com.bnp.pf.transformation.ckiproxy.service;

@Service
public class CachingService {

    private final CheckCkiSingleBrokerRequestAndResponseRepository ckiRequestRepo;

    @Setter
    private Period validityPeriod;

    public CachingService(CheckCkiSingleBrokerRequestAndResponseRepository ckiRequestRepo, @Value("${request.validity}") Period validityPeriod) {
        this.ckiRequestRepo = ckiRequestRepo;
        this.validityPeriod = validityPeriod;
    }

    // Cheia de cache: initiale, nume, data nasterii (zi, luna, an), cod postal (N), numar casa (N); doar randuri mai
    // noi decat perioada de valabilitate, cu raspuns si FARA erori.
    public CheckCkiRequestAndResponse checkCkiRequest(SingleBkrRequest ckiRequest) {
        SinglePersonRequestData singlePerson = ckiRequest.getPerson();
        return ckiRequestRepo.findByRequest_Person_InitialsAndRequest_Person_NameAndRequest_Person_DateOfBirth_DayAndRequest_Person_DateOfBirth_MonthAndRequest_Person_DateOfBirth_YearAndRequest_Person_Address_ZipCode_NAndRequest_Person_Address_HouseNumber_NAndTimeGreaterThanAndResponseIsNotNullAndErrorsIsNull(escape(singleP/* ...taiat */);
    }

    private long localDateTimeToEpochLong(LocalDateTime date) {
        return date != null ? date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() : -1;
    }
}

// repository/CheckCkiSingleBrokerRequestAndResponseRepository:
// @Primary @Repository
// public interface CheckCkiSingleBrokerRequestAndResponseRepository extends ElasticsearchRepository<CheckCkiRequestAndResponse, String> {
//     CheckCkiRequestAndResponse findByRequest_Person_Initials...AndTimeGreaterThanAndResponseIsNotNullAndErrorsIsNull(...);
// }
