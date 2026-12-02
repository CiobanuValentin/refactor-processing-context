// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
// Neschimbat la migrare.
package com.bnp.pf.transformation.evaproxy.utils;

@Component
public class BuildDTOsUtility {
    private static final int DEFAULT_ZIP_CODE_DIGITS = 0;
    private static final String DEFAULT_ZIP_CODE_LETTERS = "XX";
    private static final Pattern ZIP_CODE = Pattern.compile("^(\\d{4})([A-Z]{2})?");
    private final String company;

    public BuildDTOsUtility(@Value("${bkreva.company}") String company) { this.company = company; }

    public GeneralProxyObsDto createCheckEvaDto(String businessKey, String flowId, EvaRequest evaRequest, String responseRootJson,
                                                ErrorHandler errorHandler, LocalDate localDate, Gson gson) {
        GeneralProxyObsDto checkEvaDto = new GeneralProxyObsDto();
        checkEvaDto.setBusinessKey(businessKey);
        checkEvaDto.setFlowId(flowId);
        checkEvaDto.setRequestCheckEvaJson(gson.toJson(evaRequest));
        checkEvaDto.setResponseCheckEvaJson(responseRootJson);
        checkEvaDto.setErrorHandlerJson(gson.toJson(errorHandler));
        checkEvaDto.setCreation(localDate.atTime(LocalTime.now()));

        return checkEvaDto;
    }

    public GeneralProxyObsDto createCheckEvaCompanyDto(String businessKey, String flowId, EvaCompanyRequest evaCompanyRequest,
                                                       String responseRootJson, ErrorHandler errorHandler, LocalDate localDate, Gson gson) {
        GeneralProxyObsDto checkEvaCompanyDto = new GeneralProxyObsDto();
        checkEvaCompanyDto.setRequestCheckEvaCompanyJson(gson.toJson(evaCompanyRequest));
        checkEvaCompanyDto.setResponseCheckEvaCompanyJson(responseRootJson);
        checkEvaCompanyDto.setBusinessKey(businessKey);
        checkEvaCompanyDto.setFlowId(flowId);
        checkEvaCompanyDto.setErrorHandlerJson(gson.toJson(errorHandler));
        checkEvaCompanyDto.setCreation(localDate.atTime(LocalTime.now()));

        return checkEvaCompanyDto;
    }

    public EvaRequest createEvaRequest(Customer customer) {
        EvaRequest evaRequest = new EvaRequest();
        evaRequest.setCallRequestData(createCallRequestData());

        EvaPersonRequestData personRequestData = new EvaPersonRequestData();
        personRequestData.setName(customer.getLastName());
        personRequestData.setDateOfBirth(getDateOfBirth(customer.getBirthDate()));

        evaRequest.setEvaPersonRequestData(personRequestData);
        return evaRequest;
    }

    public CallRequestDataType createCallRequestData() {
        CallRequestDataType callRequest = new CallRequestDataType();

        callRequest.setCompany(company);
        callRequest.setChannel(company);
        callRequest.setLabel(company);

        return callRequest;
    }

    public DateType getDateOfBirth(LocalDateTime birthDate) {
        DateType dateOfBirth = new DateType();
        dateOfBirth.setDay((short) birthDate.getDayOfMonth());
        dateOfBirth.setMonth((short) birthDate.getMonth().getValue());
        dateOfBirth.setYear((short) birthDate.getYear());
        return dateOfBirth;
    }

    public EvaCompanyRequest createEvaCompanyRequest(Organisation org) {
        EvaCompanyRequest evaCompanyRequest = new EvaCompanyRequest();
        evaCompanyRequest.setCallRequestData(createCallRequestData());

        Address address = CollectionUtils.isEmpty(org.getAddresses()) ? null : org.getAddresses().get(0);

        EvaCompanyRequestData evaCompanyRequestData = new EvaCompanyRequestData();
        evaCompanyRequestData.setName(org.getStatutoryName());
        evaCompanyRequestData.setCOCNumber(org.getLegalRegistrationNumber());
        evaCompanyRequestData.setZipCode(getZipCode(address));

        evaCompanyRequest.setEvaCompanyRequestData(evaCompanyRequestData);
        return evaCompanyRequest;
    }

    public ZipCodeType getZipCode(Address address) {
        ZipCodeType zipCode = new ZipCodeType();
        zipCode.setN(DEFAULT_ZIP_CODE_DIGITS);
        zipCode.setA(DEFAULT_ZIP_CODE_LETTERS);

        String rawZipCode = address == null ? null : address.getZipCode();
        if (Objects.isNull(rawZipCode)) {
            return zipCode;
        }

        Matcher matcher = ZIP_CODE.matcher(rawZipCode.replaceAll("\\s", "").toUpperCase(Locale.ROOT));
        if (matcher.find()) {
            zipCode.setN(Integer.parseInt(matcher.group(1)));
            if (!Objects.isNull(matcher.group(2))) {
                zipCode.setA(matcher.group(2));
            }
        }

        return zipCode;
    }
}
