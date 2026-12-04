package com.bnp.pf.transformation.scalproxy.service;

import com.bnp.pf.scalproxy.client.model.*;
import com.bnp.pf.transformation.commons.api.error.Error;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsCacheDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;
import com.bnp.pf.transformation.commons.api.generalproxyobs.util.LocalDateTimeUtils;
import com.bnp.pf.transformation.commons.api.message.input.Customer;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnp.pf.transformation.scalproxy.client.ScalRestExternalClient;
import com.bnp.pf.transformation.scalproxy.entity.CheckEntity;
import com.bnp.pf.transformation.scalproxy.entity.CheckPersonEntity;
import com.bnp.pf.transformation.scalproxy.entity.CheckPersonInitialEntity;
import com.bnp.pf.transformation.scalproxy.exception.ScalApiException;
import com.bnp.pf.transformation.scalproxy.repository.CheckEntityRepository;
import com.bnp.pf.transformation.scalproxy.repository.CheckPersonInitialRepository;
import com.bnp.pf.transformation.scalproxy.repository.CheckPersonRepository;
import com.bnp.pf.transformation.scalproxy.utils.BuildDTOsUtility;
import com.google.gson.Gson;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Supplier;

/**
 * Logica neschimbata fata de cloud, cu doua diferente:
 *  - ProxyContext in loc de ProcessingContext; o eroare de la SCAL se inregistreaza doar cu ctx.addError
 *    (inainte: collectError.addError + errorMap + collectError.addErrorSignal); semnalul de error se construieste
 *    la publicare, iar mesajele identice se trimit o singura data;
 *  - fetchCheckEntities / fetchCheckPersons / fetchCheckPersonInitials intorc toate randurile (inainte: doar ultimul).
 */
@Service
@Slf4j
@RequiredArgsConstructor
public class MappingService {
    private static final String CHECK_ENTITY = "checkEntity";
    private static final String CHECK_PERSON = "checkPerson";
    private static final String CHECK_PERSON_INITIAL = "checkPersonInitial";

    private static final String SCAL_ERROR_CODE = "502";
    private static final String TECHNICAL_ERROR_CODE = "555";
    private static final String EMPTY_RESPONSE_MESSAGE = "SCAL External API call returned an error or empty response";

    // Services
    private final ModelMapper modelMapper;
    private final CachingService cachingService;

    // REST Client
    private final ScalRestExternalClient scalRestExternalClient;
    // GSON parser
    private final Gson gson;

    // Repositories
    private final CheckPersonRepository checkPersonRepository;
    private final CheckPersonInitialRepository checkPersonInitialRepository;
    private final CheckEntityRepository checkEntityRepository;

    public void checkScalProcess(ProxyContext ctx, Loan loan) {
        for (Organisation organisation : nullSafe(loan.getCompanies())) {
            checkEntity(ctx, organisation);
        }
        for (Customer customer : nullSafe(loan.getCustomers())) {
            if (Objects.isNull(customer.getFirstName())) {
                checkPersonInitial(ctx, customer);
            } else {
                checkPerson(ctx, customer);
            }
        }
    }

    private void checkEntity(ProxyContext ctx, Organisation organisation) {
        EntityDto entity = modelMapper.map(organisation, EntityDto.class);
        CheckOutcome outcome = checkWithCache(ctx, CHECK_ENTITY, gson.toJson(entity),
                () -> scalRestExternalClient.checkEntity(entity));

        GeneralProxyObsDto checkEntityDto = BuildDTOsUtility.buildCheckEntityDto(ctx.getBusinessKey(),
                ctx.getFlowId(), entity, outcome.responseJson(), outcome.errorHandler(), gson,
                outcome.checkDate());
        checkEntityRepository.save(modelMapper.map(checkEntityDto, CheckEntity.class));
        logSaved("CHECK_ENTITY", ctx);
    }

    private void checkPerson(ProxyContext ctx, Customer customer) {
        PersonDto person = modelMapper.map(customer, PersonDto.class);
        CheckPersonQueryDto checkPersonQueryDto = new CheckPersonQueryDto();
        checkPersonQueryDto.setPerson1(person);
        CheckOutcome outcome = checkWithCache(ctx, CHECK_PERSON, gson.toJson(person),
                () -> scalRestExternalClient.checkPerson(checkPersonQueryDto));

        GeneralProxyObsDto checkPersonDto = BuildDTOsUtility.buildCheckPersonDto(ctx.getBusinessKey(),
                ctx.getFlowId(), person, outcome.responseJson(), outcome.errorHandler(), gson,
                outcome.checkDate());
        checkPersonRepository.save(modelMapper.map(checkPersonDto, CheckPersonEntity.class));
        logSaved("CHECK_PERSON", ctx);
    }

    private void checkPersonInitial(ProxyContext ctx, Customer customer) {
        PersonInitialDto personInitial = modelMapper.map(customer, PersonInitialDto.class);
        CheckPersonInitialQueryDto checkPersonInitialQueryDto = new CheckPersonInitialQueryDto();
        checkPersonInitialQueryDto.setPerson1(personInitial);
        CheckOutcome outcome = checkWithCache(ctx, CHECK_PERSON_INITIAL, gson.toJson(personInitial),
                () -> scalRestExternalClient.checkPersonInitial(checkPersonInitialQueryDto));

        GeneralProxyObsDto checkPersonInitialDto = BuildDTOsUtility.buildCheckPersonInitialDto(
                ctx.getBusinessKey(), ctx.getFlowId(), personInitial,
                outcome.responseJson(), outcome.errorHandler(), gson, outcome.checkDate());
        checkPersonInitialRepository.save(modelMapper.map(checkPersonInitialDto, CheckPersonInitialEntity.class));
        logSaved("CHECK_PERSON_INITIAL", ctx);
    }

    private CheckOutcome checkWithCache(ProxyContext ctx, String checkName, String requestJson,
                                        Supplier<CheckResultDto> scalCall) {
        String businessKey = ctx.getBusinessKey();
        log.info("Entering into {} step for businessKey {}", checkName, businessKey);
        log.info("Request for {} with businessKey {} is {}", checkName, businessKey, requestJson.replaceAll("\\R", " "));

        Optional<GeneralProxyObsCacheDto> cached = findInCache(requestJson, ctx.getProducer());
        if (cached.isPresent()) {
            log.info("Information found in cache for {} with businessKey {}, extracting response from cache",
                    checkName, businessKey);
            GeneralProxyObsCacheDto cacheDto = cached.get();
            LocalDate checkDate = Objects.requireNonNullElseGet(cacheDto.getCreatedDate(), LocalDateTimeUtils::parseLocalDateNow);
            return new CheckOutcome(cacheDto.getResponseText(), List.of(), checkDate);
        }

        CheckOutcome outcome = callScal(ctx, checkName, scalCall);
        if (outcome.errors().isEmpty()) {
            saveInCache(requestJson, outcome.responseJson(), ctx.getProducer());
        }
        return outcome;
    }

    private CheckOutcome callScal(ProxyContext ctx, String checkName, Supplier<CheckResultDto> scalCall) {
        String businessKey = ctx.getBusinessKey();
        try {
            CheckResultDto response = scalCall.get();
            if (Objects.isNull(response)) {
                log.error("{} REST call returned an empty response for businessKey {}", checkName, businessKey);
                return registerError(ctx, SCAL_ERROR_CODE, EMPTY_RESPONSE_MESSAGE);
            }

            String responseJson = gson.toJson(response);
            log.info("Response received for {} step for businessKey {}: {}", checkName, businessKey, responseJson.replaceAll("\\R", " "));
            return new CheckOutcome(responseJson, List.of(), LocalDateTimeUtils.parseLocalDateNow());
        } catch (ScalApiException e) {
            log.error("{} REST call failed for businessKey {}, status {}, error message: {}",
                    checkName, businessKey, e.getStatusCode(), e.getMessage(), e);
            return registerError(ctx, SCAL_ERROR_CODE, messageOf(e));
        } catch (Exception e) {
            log.error("Error when executing {} external REST call for businessKey {}, error message: {}",
                    checkName, businessKey, e.getMessage(), e);
            return registerError(ctx, TECHNICAL_ERROR_CODE, messageOf(e));
        }
    }

    /** Inainte: collectError.addError + errorMap.put(ERROR_MESSAGE + index) + collectError.addErrorSignal. */
    private CheckOutcome registerError(ProxyContext ctx, String code, String message) {
        ctx.addError(code, message);
        return new CheckOutcome(errorJson(code, message), List.of(new Error(code, message)),
                LocalDateTimeUtils.parseLocalDateNow());
    }

    private Optional<GeneralProxyObsCacheDto> findInCache(String requestJson, String producer) {
        Optional<GeneralProxyObsCacheDto> hit = cachingService.searchInCache(requestJson.hashCode())
                .filter(cached -> requestJson.equals(cached.getRequestText()));

        hit.ifPresent(cached -> cachingService.updateModifiedDateAndModifiedBy(producer, cached.getRequestHash()));
        return hit;
    }

    private void saveInCache(String requestJson, String responseJson, String producer) {
        cachingService.saveProxyCache(producer, requestJson.hashCode(), requestJson, responseJson);
    }

    /** Toate randurile pentru businessKey si flowId, cel mai nou primul; fara randuri, lista goala. */
    public List<GeneralProxyObsDto> fetchCheckEntities(String businessKey, String flowId) {
        List<CheckEntity> entities =
                checkEntityRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(businessKey, flowId);
        log.info("Found {} check entity rows with businessKey {} and flowId {}", entities.size(), businessKey, flowId);

        return entities.stream()
                .map(checkEntity -> modelMapper.map(checkEntity, GeneralProxyObsDto.class))
                .toList();
    }

    /** Toate randurile pentru businessKey si flowId, cel mai nou primul; fara randuri, lista goala. */
    public List<GeneralProxyObsDto> fetchCheckPersons(String businessKey, String flowId) {
        List<CheckPersonEntity> entities =
                checkPersonRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(businessKey, flowId);
        log.info("Found {} check person rows with businessKey {} and flowId {}", entities.size(), businessKey, flowId);

        return entities.stream()
                .map(checkPersonEntity -> modelMapper.map(checkPersonEntity, GeneralProxyObsDto.class))
                .toList();
    }

    /** Toate randurile pentru businessKey si flowId, cel mai nou primul; fara randuri, lista goala. */
    public List<GeneralProxyObsDto> fetchCheckPersonInitials(String businessKey, String flowId) {
        List<CheckPersonInitialEntity> entities =
                checkPersonInitialRepository.findAllByBusinessKeyAndFlowIdOrderByCreatedDateDesc(businessKey, flowId);
        log.info("Found {} check person initial rows with businessKey {} and flowId {}", entities.size(), businessKey, flowId);

        return entities.stream()
                .map(checkPersonInitialEntity -> modelMapper.map(checkPersonInitialEntity, GeneralProxyObsDto.class))
                .toList();
    }

    private void logSaved(String table, ProxyContext ctx) {
        log.info("Saved check for businessKey {} and flowId {} into {} table",
                ctx.getBusinessKey(), ctx.getFlowId(), table);
    }

    private String errorJson(String code, String message) {
        return gson.toJson(Map.of("errors", Map.of("error", List.of(Map.of("code", code, "message", message)))));
    }

    private static String messageOf(Exception e) {
        return Objects.requireNonNullElse(e.getMessage(), e.getClass().getSimpleName());
    }

    private static <T> List<T> nullSafe(List<T> items) {
        return Objects.requireNonNullElse(items, List.of());
    }

    private record CheckOutcome(String responseJson, List<Error> errors, LocalDate checkDate) {
        ErrorHandler errorHandler() {
            ErrorHandler errorHandler = new ErrorHandler();
            errorHandler.setErrors(new ArrayList<>(errors));
            return errorHandler;
        }
    }
}
