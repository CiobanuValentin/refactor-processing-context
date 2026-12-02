package com.bnp.pf.transformation.evaproxy.service;

import static com.bnp.pf.transformation.commons.api.model.ApplicantType.COMPANY_PERSON;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import org.apache.commons.collections4.CollectionUtils;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;

import com.google.gson.Gson;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

// TODO: importurile pentru ApplicantType, Customer, Organisation, Error, ErrorHandler, CachingService,
// GeneralProxyObsCacheDto si clasele WSDL sunt presupuse - pastreaza-le pe cele din clasa actuala.
import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsCacheDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.model.Customer;
import com.bnp.pf.transformation.commons.api.model.Organisation;
import com.bnp.pf.transformation.commons.api.utils.LocalDateTimeUtils;
import com.bnp.pf.transformation.evaproxy.client.EvaSoapClient;
import com.bnp.pf.transformation.evaproxy.entity.CheckEvaCompanyEntity;
import com.bnp.pf.transformation.evaproxy.entity.CheckEvaEntity;
import com.bnp.pf.transformation.evaproxy.repository.CheckEvaCompanyRepository;
import com.bnp.pf.transformation.evaproxy.repository.CheckEvaRepository;
import com.bnp.pf.transformation.evaproxy.utils.BuildDTOsUtility;

import urn.bkr.wsdl.eva.ErrorsType;
import urn.bkr.wsdl.eva.EvaCompanyRequest;
import urn.bkr.wsdl.eva.EvaRequest;
import urn.bkr.wsdl.eva.EvaResponse;

/**
 * Logica neschimbata fata de cloud, cu doua diferente:
 *  - ProxyContext in loc de ProcessingContext;
 *  - fetchCheckEvaPersons / fetchCheckEvaCompanies intorc toate randurile (inainte: doar ultimul).
 * Cererea si raspunsul SOAP se logheaza la debug (inainte: la info), ca in vis si rvdr: contin date personale.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MappingService {
    private final CheckEvaCompanyRepository checkEvaCompanyRepository;
    private final CheckEvaRepository checkEvaRepository;
    private final CachingService cachingService;
    private final ModelMapper modelMapper;
    private final BuildDTOsUtility buildDTOsUtility;
    private final EvaSoapClient evaSoapClient;
    private final Gson gson;

    public void checkEva(ProxyContext ctx, Loan loan) {
        List<Customer> customers = loan.getCustomers();
        if (CollectionUtils.isEmpty(customers)) {
            log.info("No Customers found for businessKey {}", ctx.getBusinessKey());
        } else {
            for (Customer customer : customers) {
                if (COMPANY_PERSON.getApplicant().equals(customer.getApplicantType())) {
                    log.info("Party Type is U0x, So not processing for CKI with Applicant Type {} business Key {}",
                            customer.getApplicantType(), ctx.getBusinessKey());
                } else if (Objects.isNull(customer.getBirthDate())) {
                    log.info("Birth date is missing. Not calling EVA for customer with businessKey {}", ctx.getBusinessKey());
                } else {
                    processEvaRequestAndResponse(ctx, customer);
                }
            }
        }

        List<Organisation> companies = loan.getCompanies();
        if (CollectionUtils.isEmpty(companies)) {
            log.info("No Companies found for businessKey {}", ctx.getBusinessKey());
        } else {
            for (Organisation company : companies) {
                processEvaCompanyRequestAndResponse(ctx, company);
            }
        }
    }

    private void processEvaRequestAndResponse(ProxyContext ctx, Customer customer) {
        log.info("Entering into processEvaRequestAndResponse step for businessKey {}", ctx.getBusinessKey());
        EvaRequest evaRequest = buildDTOsUtility.createEvaRequest(customer);
        String evaRequestJson = gson.toJson(evaRequest);

        Optional<GeneralProxyObsCacheDto> cached = findInCache(evaRequestJson, ctx.getProducer());
        if (cached.isPresent()) {
            log.info("Information found in cache for customer with businessKey {}, extracting response from cache",
                    ctx.getBusinessKey());
            saveCheckEva(ctx, evaRequest, cached.get().getResponseText(), List.of(), cached.get().getCreatedDate());

            return;
        }

        log.debug("Performing the SOAP external call for evaRequest with the request: {}", evaRequestJson.replaceAll("\\R", " "));

        EvaResponse response = evaSoapClient.evaRequest(ctx, evaRequest);
        String responseJson = gson.toJson(response);

        log.debug("Response received from external service after performing the evaRequest is: {}", responseJson.replaceAll("\\R", " "));

        List<Error> errors = errorsOf(response);
        if (errors.isEmpty()) {
            saveInCache(evaRequestJson, responseJson, ctx.getProducer());
        }

        saveCheckEva(ctx, evaRequest, responseJson, errors, LocalDateTimeUtils.parseLocalDateNow());
    }

    private void processEvaCompanyRequestAndResponse(ProxyContext ctx, Organisation company) {
        log.info("Entering into processEvaCompanyRequestAndResponse step for businessKey {}", ctx.getBusinessKey());
        EvaCompanyRequest evaCompanyRequest = buildDTOsUtility.createEvaCompanyRequest(company);
        String evaCompanyRequestJson = gson.toJson(evaCompanyRequest);

        Optional<GeneralProxyObsCacheDto> cached = findInCache(evaCompanyRequestJson, ctx.getProducer());

        if (cached.isPresent()) {
            log.info("Information found in cache for company with businessKey {}, extracting response from cache",
                    ctx.getBusinessKey());

            saveCheckEvaCompany(ctx, evaCompanyRequest, cached.get().getResponseText(),
                    List.of(), cached.get().getCreatedDate());

            return;
        }

        log.debug("Performing the SOAP external call for evaCompanyRequest with the request: {}", evaCompanyRequestJson.replaceAll("\\R", " "));

        EvaResponse response = evaSoapClient.evaCompanyRequest(ctx, evaCompanyRequest);
        String responseJson = gson.toJson(response);

        log.debug("Response received from external service after performing the evaCompanyRequest is: {}", responseJson.replaceAll("\\R", " "));

        List<Error> errors = errorsOf(response);
        if (errors.isEmpty()) {
            saveInCache(evaCompanyRequestJson, responseJson, ctx.getProducer());
        }

        saveCheckEvaCompany(ctx, evaCompanyRequest, responseJson, errors, LocalDateTimeUtils.parseLocalDateNow());
    }

    private Optional<GeneralProxyObsCacheDto> findInCache(String requestJson, String producer) {
        Optional<GeneralProxyObsCacheDto> hit = cachingService.searchInCache(requestJson.hashCode())
                .filter(cached -> requestJson.equals(cached.getRequestText()));

        hit.ifPresent(cached ->
                cachingService.updateModifiedDateAndModifiedBy(producer, cached.getRequestHash()));

        return hit;
    }

    private void saveInCache(String requestJson, String responseJson, String producer) {
        cachingService.saveProxyCache(producer, requestJson.hashCode(), requestJson, responseJson);
    }

    private void saveCheckEva(ProxyContext ctx, EvaRequest evaRequest,
                              String evaResponse, List<Error> errors, LocalDate localDate) {
        GeneralProxyObsDto checkEvaDto = buildDTOsUtility.createCheckEvaDto(ctx.getBusinessKey(),
                ctx.getFlowId(), evaRequest, evaResponse, errorHandlerOf(errors), localDate, gson);

        CheckEvaEntity checkEvaEntity = modelMapper.map(checkEvaDto, CheckEvaEntity.class);
        checkEvaRepository.save(checkEvaEntity);

        log.info("Saving CheckEvaEntity {} into CHECK_EVA_ENTITY table for businessKey {} and flowId {}",
                checkEvaEntity, ctx.getBusinessKey(), ctx.getFlowId());
    }

    private void saveCheckEvaCompany(ProxyContext ctx, EvaCompanyRequest evaCompanyRequest,
                                     String evaCompanyResponse, List<Error> errors, LocalDate localDate) {
        GeneralProxyObsDto checkEvaCompanyDto = buildDTOsUtility.createCheckEvaCompanyDto(ctx.getBusinessKey(),
                ctx.getFlowId(), evaCompanyRequest, evaCompanyResponse, errorHandlerOf(errors), localDate, gson);

        CheckEvaCompanyEntity checkEvaCompanyEntity = modelMapper.map(checkEvaCompanyDto, CheckEvaCompanyEntity.class);
        checkEvaCompanyRepository.save(checkEvaCompanyEntity);

        log.info("Saving CheckEvaCompanyEntity {} into CHECK_EVA_COMPANY_ENTITY table for businessKey {} and flowId {}",
                checkEvaCompanyEntity, ctx.getBusinessKey(), ctx.getFlowId());
    }

    /** Toate randurile pentru businessKey si flowId, cel mai nou primul; fara randuri, lista goala. */
    public List<GeneralProxyObsDto> fetchCheckEvaPersons(String businessKey, String flowId) {
        List<CheckEvaEntity> entities =
                checkEvaRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(businessKey, flowId);
        log.info("Found {} Check EVA Person entities with businessKey {} and flowId {}", entities.size(), businessKey, flowId);

        return entities.stream()
                .map(checkEvaEntity -> modelMapper.map(checkEvaEntity, GeneralProxyObsDto.class))
                .toList();
    }

    /** Toate randurile pentru businessKey si flowId, cel mai nou primul; fara randuri, lista goala. */
    public List<GeneralProxyObsDto> fetchCheckEvaCompanies(String businessKey, String flowId) {
        List<CheckEvaCompanyEntity> entities =
                checkEvaCompanyRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(businessKey, flowId);
        log.info("Found {} Check EVA Company entities with businessKey {} and flowId {}", entities.size(), businessKey, flowId);

        return entities.stream()
                .map(checkEvaCompanyEntity -> modelMapper.map(checkEvaCompanyEntity, GeneralProxyObsDto.class))
                .toList();
    }

    // ------------------------------------------------------------------------------------------------------------
    // TODO: errorsOf si errorHandlerOf NU erau in poze (MappingService a fost vazut pana la linia 178).
    // Pastreaza-le pe cele din clasa actuala; cele de mai jos sunt doar o presupunere, ca fisierul sa fie complet.
    // ------------------------------------------------------------------------------------------------------------
    private static List<Error> errorsOf(EvaResponse response) {
        ErrorsType errorsType = response.getErrors();
        if (Objects.isNull(errorsType) || CollectionUtils.isEmpty(errorsType.getError())) {
            return List.of();
        }

        return errorsType.getError().stream()
                .map(error -> new Error(error.getCode(), error.getMessage()))
                .toList();
    }

    private static ErrorHandler errorHandlerOf(List<Error> errors) {
        ErrorHandler errorHandler = new ErrorHandler();
        errorHandler.setErrors(new ArrayList<>(errors));

        return errorHandler;
    }
}
