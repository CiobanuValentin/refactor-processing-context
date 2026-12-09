package com.bnpp.pf.transformation.ckiproxy.service;

import static com.bnp.pf.transformation.commons.api.message.input.ApplicantType.COMPANY_PERSON;
import static com.bnp.pf.transformation.commons.api.message.input.ApplicantType.CO_HOLDER;
import static com.bnp.pf.transformation.commons.api.message.input.LegalStructureType.CV;
import static com.bnp.pf.transformation.commons.api.message.input.LegalStructureType.EENMANSZAAK;
import static com.bnp.pf.transformation.commons.api.message.input.LegalStructureType.VOF;

import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.gson.GsonInstance;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsCacheDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;
import com.bnp.pf.transformation.commons.api.message.input.Address;
import com.bnp.pf.transformation.commons.api.message.input.Application;
import com.bnp.pf.transformation.commons.api.message.input.CkiParameters;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.utils.StringUtil;
import com.bnpp.pf.transformation.ckiproxy.client.SoapClient;
import com.bnpp.pf.transformation.ckiproxy.dto.CheckCkiRequestAndResponseDto;
import com.bnpp.pf.transformation.ckiproxy.entity.CheckCkiRequestAndResponseEntity;
import com.bnpp.pf.transformation.ckiproxy.repository.CheckCkiRequestAndResponseRepository;
import com.google.gson.Gson;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;
import urn.bkr.wsdl.bkr.CallRequestDataType;
import urn.bkr.wsdl.bkr.DateType;
import urn.bkr.wsdl.bkr.HouseNumberType;
import urn.bkr.wsdl.bkr.ZipCodeType;
import urn.bkr.wsdl.cki.BaseAddressType;
import urn.bkr.wsdl.cki.SingleBkrRequest;
import urn.bkr.wsdl.cki.SingleBkrResponse;
import urn.bkr.wsdl.cki.SinglePersonRequestData;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Regulile de eligibilitate si construirea cererii sunt cele din legacy, neschimbate (identice si in cloud).
 * Diferente fata de cloud:
 *  - ProxyContext in loc de ProcessingContext / CollectError / index / errorMessage;
 *  - cheia de cache ramane ckiRequest.hashCode() (SingleBkrRequest are hashCode generat pe continut, deci randurile
 *    deja existente in cache raman valabile), dar un rand se foloseste doar daca cererea salvata e identica;
 *    cloud nu compara cererea, deci doua cereri diferite cu acelasi hash primeau acelasi raspuns;
 *  - pe fiecare rand se salveaza erorile acelui client (ca in legacy), nu toate erorile adunate in context pana atunci;
 *  - fetchCheckCkiRequestsAndResponses intoarce toate randurile (inainte: doar ultimul, sau null).
 * Cererea si raspunsul SOAP se logheaza la debug (inainte: la info): contin date personale.
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MappingService {
    private static final String BAD_REQUEST = "400";

    private final CachingService cachingService;
    private final SoapClient soapClient;
    private final CheckCkiRequestAndResponseRepository ckiRequestRepo;
    private final ModelMapper modelMapper;

    private final Gson gson = GsonInstance.createGson();

    public void checkCki(ProxyContext ctx, Application application, Loan loan) {
        log.info("Checking the Cki for business key {} ", ctx.getBusinessKey());

        if (Objects.nonNull(loan) && CollectionUtils.isNotEmpty(loan.getCustomers())) {
            var parameters = application.getCkiParameters();
            var parametersProvided = areParametersProvided(parameters);
            if (isEligibleCustomers(loan) && parametersProvided) {
                for (Customer customer : loan.getCustomers()) {
                    if (!COMPANY_PERSON.getApplicant().equals(customer.getApplicantType()) && isEligibleCustomersCoHolder(loan, customer)) {
                        checkCustomer(ctx, customer, parameters);
                    } else {
                        log.info("Party Type is U0x, So not processing for CKI with Applicant Type {} business Key {}", customer.getApplicantType(), loan.getBusinessKey());
                    }
                }
            } else {
                if (!parametersProvided) {
                    log.error("Parameters for CKI request not provided in the application request for business key {} and flowId {}", ctx.getBusinessKey(), ctx.getFlowId());
                    ctx.addError(BAD_REQUEST, "Parameters for CKI request not provided in the application request for business key "
                            + ctx.getBusinessKey() + " and flowId " + ctx.getFlowId());
                }
                log.info("Not the Eligible customer with credit id {} for business Key {}", loan.getCreditType(), loan.getBusinessKey());
            }
        }

        log.info("updating the Cki for business key {} ", ctx.getBusinessKey());
    }

    private void checkCustomer(ProxyContext ctx, Customer customer, CkiParameters parameters) {
        SingleBkrRequest ckiRequest = createSingleBrokerRequest(customer, parameters);
        String ckiRequestJson = gson.toJson(ckiRequest);

        int ckiRequestHashCode = ckiRequest.hashCode();

        Optional<GeneralProxyObsCacheDto> cached = findInCache(ckiRequestHashCode, ckiRequestJson, ctx.getProducer());
        if (cached.isPresent()) {
            log.info("Found response in cache for Customer {} and for business key {}. No need to call SingleBkr ", customer.getFirstName(), ctx.getBusinessKey());
            createAndSaveCki(ctx, ckiRequestJson, cached.get().getResponseText(), List.of());
            return;
        }

        log.info("Invoking the SingleBkrRequest for Customer {} and for business key {} ", customer.getLastName(), ctx.getBusinessKey());
        log.debug("calling external service with the request: {}", ckiRequestJson.replaceAll("\\R", " "));

        SingleBkrResponse singleBkrResponse = soapClient.checkCkiRequest(ctx, ckiRequest);
        String singleBkrResponseJson = gson.toJson(singleBkrResponse);
        log.debug("response after calling external service is: {}", singleBkrResponseJson.replaceAll("\\R", " "));

        List<Error> errors = errorsOf(singleBkrResponse);
        if (errors.isEmpty()) {
            cachingService.saveProxyCache(ctx.getProducer(), ckiRequestHashCode, ckiRequestJson, singleBkrResponseJson);
        } else {
            log.info("we have errors in response from the external service, so we will not save in the cache");
        }

        createAndSaveCki(ctx, ckiRequestJson, singleBkrResponseJson, errors);
    }

    private Optional<GeneralProxyObsCacheDto> findInCache(int requestHashCode, String requestJson, String producer) {
        Optional<GeneralProxyObsCacheDto> hit = cachingService.searchInCache(requestHashCode)
                .filter(cached -> requestJson.equals(cached.getRequestText()));

        hit.ifPresent(cached -> cachingService.updateModifiedDateAndModifiedBy(producer, requestHashCode));

        return hit;
    }

    private void createAndSaveCki(ProxyContext ctx, String ckiRequestJson, String singleBkrResponseJson, List<Error> errors) {
        CheckCkiRequestAndResponseDto ckiRequestAndResponseDto = new CheckCkiRequestAndResponseDto();
        ckiRequestAndResponseDto.setBusinessKey(ctx.getBusinessKey());
        ckiRequestAndResponseDto.setSingleBkrRequestJson(ckiRequestJson);
        ckiRequestAndResponseDto.setSingleBkrResponseJson(singleBkrResponseJson);
        ckiRequestAndResponseDto.setErrorHandlerJson(gson.toJson(errorHandlerOf(errors)));
        ckiRequestAndResponseDto.setFlowId(ctx.getFlowId());

        CheckCkiRequestAndResponseEntity checkCkiRequestAndResponseEntity = modelMapper.map(ckiRequestAndResponseDto, CheckCkiRequestAndResponseEntity.class);
        log.info("Saving CheckCkiRequestAndResponseEntity in table check_cki_request_and_response for businessKey {} and flowId {}",
                ctx.getBusinessKey(), ctx.getFlowId());
        ckiRequestRepo.save(checkCkiRequestAndResponseEntity);
    }

    private static List<Error> errorsOf(SingleBkrResponse response) {
        if (response == null || response.getErrors() == null || CollectionUtils.isEmpty(response.getErrors().getError())) {
            return List.of();
        }
        return response.getErrors().getError().stream()
                .map(error -> new Error(error.getCode(), error.getMessage()))
                .toList();
    }

    private static ErrorHandler errorHandlerOf(List<Error> errors) {
        ErrorHandler errorHandler = new ErrorHandler();
        errorHandler.setErrors(new ArrayList<>(errors));
        return errorHandler;
    }

    private boolean areParametersProvided(CkiParameters parameters) {
        return parameters != null && !(StringUtil.isNullOrEmpty(parameters.getChannel()) || StringUtil.isNullOrEmpty(parameters.getCompany()) || StringUtil.isNullOrEmpty(parameters.getLabel()));
    }

    public boolean isEligibleCustomers(Loan loan) {
        if (("1".equals(loan.getCreditType()) || "3".equals(loan.getCreditType())) && loan.getCompanies() != null && !loan.getCompanies().isEmpty() && getCompanies(loan)) {
            return true;
        } else {
            return !("1".equals(loan.getCreditType()) || "3".equals(loan.getCreditType()));
        }
    }

    public boolean isEligibleCustomersCoHolder(Loan loan, Customer customer) {
        if (("1".equals(loan.getCreditType()) || "3".equals(loan.getCreditType())) && loan.getCompanies() != null && !loan.getCompanies().isEmpty() && CO_HOLDER.getApplicant().equals(customer.getApplicantType())) {
            return true;
        } else {
            return !("1".equals(loan.getCreditType()) || "3".equals(loan.getCreditType()));
        }
    }

    private boolean getCompanies(Loan loan) {
        return loan.getCompanies().stream().anyMatch(company -> VOF.getValue().equals(company.getLegalStructure()) || EENMANSZAAK.getValue().equals(company.getLegalStructure()) || CV.getValue().equals(company.getLegalStructure()));
    }

    private SingleBkrRequest createSingleBrokerRequest(Customer customer, CkiParameters parameters) {
        var singleBkrRequest = new SingleBkrRequest();
        singleBkrRequest.setCallRequestData(createCallRequestData(parameters));
        singleBkrRequest.setPerson(createCallPerson(customer));
        singleBkrRequest.setEvaRequest(false);
        return singleBkrRequest;
    }

    private CallRequestDataType createCallRequestData(CkiParameters parameters) {
        var callRequest = new CallRequestDataType();
        callRequest.setCompany(parameters.getCompany());
        callRequest.setChannel(parameters.getChannel());
        callRequest.setLabel(parameters.getLabel());
        return callRequest;
    }

    private SinglePersonRequestData createCallPerson(Customer customer) {
        var callPerson = new SinglePersonRequestData();
        callPerson.setName(customer.getLastName());
        callPerson.setDateOfBirth(getDateType(customer.getBirthDate()));
        callPerson.setInitials((customer.getInitialsName() != null && !customer.getInitialsName().trim().isEmpty()) ? customer.getInitialsName().replace(".", "") : "");
        callPerson.setAddress(getAddressType(customer));
        return callPerson;
    }

    private DateType getDateType(LocalDateTime birthDate) {
        var dateOfBirth = new DateType();
        dateOfBirth.setDay((short) birthDate.getDayOfMonth());
        dateOfBirth.setMonth((short) birthDate.getMonth().getValue());
        dateOfBirth.setYear((short) birthDate.getYear());
        return dateOfBirth;
    }

    private BaseAddressType getAddressType(Customer customer) {
        var addressType = new BaseAddressType();
        addressType.setZipCode(getZipCode(customer.getAddresses().get(0)));
        addressType.setHouseNumber(getHouseNumberType(customer.getAddresses().get(0)));
        return addressType;
    }

    public ZipCodeType getZipCode(Address address) {
        var zipCode = new ZipCodeType();
        if (address.getZipCode() != null && address.getZipCode().length() >= 4) {
            zipCode.setN(Integer.parseInt(address.getZipCode().substring(0, 4)));
        } else {
            zipCode.setN(0);
        }
        if (address.getZipCode() != null && address.getZipCode().length() >= 6) {
            zipCode.setA(address.getZipCode().substring(4));
        } else {
            zipCode.setA("");
        }
        return zipCode;
    }

    public HouseNumberType getHouseNumberType(Address address) {
        var houseNumber = new HouseNumberType();
        houseNumber.setN(address.getHouseNumber());
        if (address.getHouseNumberSuffixCode() != null && !address.getHouseNumberSuffixCode().isEmpty()) {
            houseNumber.setA(address.getHouseNumberSuffixCode());
        }
        return houseNumber;
    }

    /** Folosita de agregatoare (rat, sed): toate randurile pentru businessKey si flowId, cel mai nou primul. */
    public List<GeneralProxyObsDto> fetchCheckCkiRequestsAndResponses(String businessKey, String flowId) {
        List<CheckCkiRequestAndResponseEntity> entities =
                ckiRequestRepo.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(businessKey, flowId);
        log.debug("Found {} CheckCkiRequestAndResponseEntity rows for businessKey {} and flowId {}", entities.size(), businessKey, flowId);

        return entities.stream()
                .map(entity -> modelMapper.map(entity, GeneralProxyObsDto.class))
                .toList();
    }
}
