package com.bnpp.pf.transformation.dnbproxy.service;

import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.Company;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.ErrorType;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.RequestCompany;
import com.bnp.pf.transformation.commons.api.applicationbuilder.swagger.model.ResponseRoot;
import com.bnp.pf.transformation.commons.api.error.ErrorHandler;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsCacheDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.ProxyContext;
import com.bnp.pf.transformation.commons.api.generalproxyobs.service.CachingService;
import com.bnp.pf.transformation.commons.api.message.input.Loan;
import com.bnp.pf.transformation.commons.api.message.input.Organisation;
import com.bnpp.pf.transformation.dnbproxy.client.DnbRestExternalClient;
import com.bnpp.pf.transformation.dnbproxy.entity.CompanyCheckEntity;
import com.bnpp.pf.transformation.dnbproxy.entity.CompanyEventEntity;
import com.bnpp.pf.transformation.dnbproxy.repository.CompanyCheckRepository;
import com.bnpp.pf.transformation.dnbproxy.repository.CompanyEventRepository;
import com.google.gson.Gson;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.collections4.CollectionUtils;
import org.modelmapper.ModelMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;

/**
 * Logica din MappingService legacy (checkCompany / checkEventIndicator), pe Postgres si pe cache-ul din common.
 *
 * Pentru fiecare companie: cerere -> cache -> apel DNB -> un rand salvat (si la raspuns din cache). Fiecare metoda intoarce,
 * ca in legacy, ErrorHandler-ele randurilor care au esuat; IntegrityCheckService decide cu ele ordinea comenzilor si
 * statusul, deci aici nu se scrie nimic in ProxyContext.
 *
 * Reguli pastrate din legacy (in cloud erau schimbate, vezi reference/cloud/dnbproxy/MappingService):
 *  - raspunsul se salveaza pe rand doar daca are ccdpResponse (DNB) / eventTriggerResponse (Event Indicator);
 *  - erorile din dunsresponse.errors raman pe randul companiei respective si o marcheaza ca esuata;
 *  - o exceptie la apel se pune pe rand (ErrorHandler.addError(exception)) si se trece la urmatoarea companie;
 *  - un raspuns fara companyResponse / dunsresponse se salveaza fara raspuns si fara erori;
 *  - in cache intra doar raspunsurile valide (cu ccdp / eventTrigger si fara erori pe root), adica exact cele
 *    pe care cache-ul legacy le folosea (ResponseIsNotNull si fara response.errors).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MappingService {
    static final String EVENT_INDICATOR_REGISTER = "DNB_GBKVK";

    private final ModelMapper modelMapper;
    private final CachingService cachingService;
    private final DnbRestExternalClient dnbRestExternalClient;
    private final CompanyCheckRepository companyCheckRepository;
    private final CompanyEventRepository companyEventRepository;
    private final Gson gson;

    /** Legacy checkCompany: DNB (registrul DNB_CCDP, din MappingConfig) pentru fiecare companie. */
    public List<ErrorHandler> checkCompany(ProxyContext ctx, Loan loan) {
        log.debug("Entering into DNB company check for businessKey {} ", ctx.getBusinessKey());
        List<ErrorHandler> checkCompanyErrors = new ArrayList<>();

        for (Organisation company : loan.getCompanies()) {
            RequestCompany request = modelMapper.map(company, RequestCompany.class);
            CheckRow row = check(ctx, request, company, CheckType.DNB, checkCompanyErrors);

            companyCheckRepository.save(CompanyCheckEntity.builder()
                    .businessKey(ctx.getBusinessKey())
                    .flowId(ctx.getFlowId())
                    .creation(row.creation())
                    .requestCompanyJson(row.requestJson())
                    .responseRootJson(row.responseJson())
                    .errorHandlerJson(row.errorHandlerJson())
                    .build());
            log.info("Saved company check for businessKey {} and flowId {} into COMPANY_CHECK table",
                    ctx.getBusinessKey(), ctx.getFlowId());
        }
        return checkCompanyErrors;
    }

    /** Legacy checkEventIndicator: aceeasi cerere, cu registrul DNB_GBKVK, pentru fiecare companie. */
    public List<ErrorHandler> checkEventIndicator(ProxyContext ctx, Loan loan) {
        log.debug("Entering into Event Indicator for businessKey {} ", ctx.getBusinessKey());
        List<ErrorHandler> checkCompanyErrors = new ArrayList<>();

        List<Organisation> companies = loan.getCompanies();
        if (CollectionUtils.isNotEmpty(companies)) {
            for (Organisation organisation : companies) {
                RequestCompany request = createRequest(organisation);
                CheckRow row = check(ctx, request, organisation, CheckType.EVENT_INDICATOR, checkCompanyErrors);

                companyEventRepository.save(CompanyEventEntity.builder()
                        .businessKey(ctx.getBusinessKey())
                        .flowId(ctx.getFlowId())
                        .creation(row.creation())
                        .requestCompanyJson(row.requestJson())
                        .responseRootJson(row.responseJson())
                        .errorHandlerJson(row.errorHandlerJson())
                        .build());
                log.info("Saved company event for businessKey {} and flowId {} into COMPANY_EVENT table",
                        ctx.getBusinessKey(), ctx.getFlowId());
            }
        }
        return checkCompanyErrors;
    }

    /** O companie: raspuns din cache sau apel DNB. Un rand esuat se adauga in failedChecks, ca in legacy. */
    private CheckRow check(ProxyContext ctx, RequestCompany request, Organisation organisation, CheckType type,
                           List<ErrorHandler> failedChecks) {
        String requestJson = gson.toJson(request);

        Optional<GeneralProxyObsCacheDto> cached = findInCache(requestJson, ctx.getProducer());
        if (cached.isPresent()) {
            // Legacy: "audit copy" cu raspunsul, erorile (niciuna) si data verificarii din cache.
            log.info("Information found in cache for {} with businessKey {}, extracting response from cache",
                    type, ctx.getBusinessKey());
            GeneralProxyObsCacheDto cacheDto = cached.get();
            LocalDate checkDate = Objects.requireNonNullElseGet(cacheDto.getCreatedDate(), LocalDate::now);
            return new CheckRow(requestJson, cacheDto.getResponseText(), gson.toJson(emptyErrorHandler()),
                    checkDate.atTime(LocalTime.now()));
        }

        ErrorHandler errors = emptyErrorHandler();
        ResponseRoot savedResponse = null;
        try {
            log.debug("Request for {} with businessKey {} is {}", type, ctx.getBusinessKey(), requestJson);
            ResponseRoot responseRoot = dnbRestExternalClient.executeRequestDnB(request);
            log.debug("Response received for {} with businessKey {} is {}",
                    type, ctx.getBusinessKey(), gson.toJson(responseRoot));

            if (Objects.nonNull(responseRoot) && Objects.nonNull(responseRoot.getCompanyResponse())
                    && Objects.nonNull(responseRoot.getCompanyResponse().getDunsresponse())) {
                if (type.hasResult(responseRoot)) {
                    savedResponse = responseRoot;
                } else if (Objects.nonNull(responseRoot.getCompanyResponse().getDunsresponse().getErrors())) {
                    for (ErrorType error : responseRoot.getCompanyResponse().getDunsresponse().getErrors().getError()) {
                        log.error(type.errorLog, organisation.getStatutoryName(), error.getCode(), error.getMessage());
                        errors.addError(error.getCode(), error.getMessage());
                    }
                    failedChecks.add(errors);
                }
            }
        } catch (Exception exception) {
            // Legacy: RestClientException si orice alta exceptie, tratate la fel.
            errors.addError(exception);
            failedChecks.add(errors);
            log.error("Check company request failed for {}, error message {}",
                    organisation.getStatutoryName(), exception.getLocalizedMessage());
        }

        String responseJson = Objects.isNull(savedResponse) ? null : gson.toJson(savedResponse);
        if (Objects.nonNull(savedResponse) && hasNoErrors(savedResponse)) {
            cachingService.saveProxyCache(ctx.getProducer(), requestJson.hashCode(), requestJson, responseJson);
        }
        return new CheckRow(requestJson, responseJson, gson.toJson(errors), LocalDateTime.now());
    }

    /** Legacy refacea apelul cand raspunsul din cache avea response.errors; aici, asa ceva nu intra in cache. */
    private static boolean hasNoErrors(ResponseRoot responseRoot) {
        return Objects.isNull(responseRoot.getErrors()) || CollectionUtils.isEmpty(responseRoot.getErrors().getError());
    }

    private Optional<GeneralProxyObsCacheDto> findInCache(String requestJson, String producer) {
        Optional<GeneralProxyObsCacheDto> hit = cachingService.searchInCache(requestJson.hashCode())
                .filter(cached -> requestJson.equals(cached.getRequestText()));

        hit.ifPresent(cached -> cachingService.updateModifiedDateAndModifiedBy(producer, cached.getRequestHash()));
        return hit;
    }

    /** Neschimbat din legacy. */
    private RequestCompany createRequest(Organisation org) {
        RequestCompany request = new RequestCompany();
        Company company = new Company();
        company.setCountryCode(org.getCountryOfResidence());
        company.setCocNumber(org.getLegalRegistrationNumber());
        request.setCompany(company);
        request.addRegistersItem(EVENT_INDICATOR_REGISTER);
        return request;
    }

    private static ErrorHandler emptyErrorHandler() {
        ErrorHandler errorHandler = new ErrorHandler();
        errorHandler.setErrors(new ArrayList<>());
        return errorHandler;
    }

    /** Toate randurile pentru businessKey si flowId, cel mai nou primul; fara randuri, lista goala. */
    public List<GeneralProxyObsDto> fetchCompanyChecks(String businessKey, String flowId) {
        List<CompanyCheckEntity> entities =
                companyCheckRepository.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(businessKey, flowId);
        log.info("Found {} company check rows with businessKey {} and flowId {}", entities.size(), businessKey, flowId);

        return entities.stream()
                .map(entity -> modelMapper.map(entity, GeneralProxyObsDto.class))
                .toList();
    }

    /** Toate randurile pentru businessKey si flowId, cel mai nou primul; fara randuri, lista goala. */
    public List<GeneralProxyObsDto> fetchCompanyEvents(String businessKey, String flowId) {
        List<CompanyEventEntity> entities =
                companyEventRepository.findAllByBusinessKeyAndFlowIdOrderByCreationDesc(businessKey, flowId);
        log.info("Found {} company event rows with businessKey {} and flowId {}", entities.size(), businessKey, flowId);

        return entities.stream()
                .map(entity -> modelMapper.map(entity, GeneralProxyObsDto.class))
                .toList();
    }

    private record CheckRow(String requestJson, String responseJson, String errorHandlerJson, LocalDateTime creation) {
    }

    private enum CheckType {
        DNB("DNB External API for company: {} -> Error code: {}, message: {}",
                root -> Objects.nonNull(root.getCompanyResponse().getDunsresponse().getCcdpResponse())),
        EVENT_INDICATOR("DNB External API for Event Indicator for company: {} -> Error code: {}, message: {}",
                root -> Objects.nonNull(root.getCompanyResponse().getDunsresponse().getEventTriggerResponse()));

        private final String errorLog;
        private final Predicate<ResponseRoot> result;

        CheckType(String errorLog, Predicate<ResponseRoot> result) {
            this.errorLog = errorLog;
            this.result = result;
        }

        boolean hasResult(ResponseRoot responseRoot) {
            return result.test(responseRoot);
        }
    }
}
