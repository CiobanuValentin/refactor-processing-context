// REFERINTA - cloud sedproxy (branch arval-process-context), transcris din pozele din 14.12. PARTIAL.
// Vazute: liniile 70-349, 372-410, 444-483. Restul: /* ...nevazut */. Poze mici: pot exista erori de transcriere.
// Nu se compileaza. Liniile taiate in poza: /* ...taiat */. Importurile nu erau vizibile.
// Fata de legacy: clasa e bean (metode de instanta), helperii sunt in Utils, iesirea e ExpertiseData / BnpOutputMessageDto.
package com.bnpp.pf.transformation.sedproxy.service;

@Service
@Slf4j
public class SedMappingService {

    private final Gson gson = GsonInstance.createGson();

    public ExpertiseData mapApplicationToExpertise(Application s, String flowId) {
        var data = new ArrayList<MapItem>();
        addApplicationData(data, s, flowId);

        var loan = s.getLoan();
        addLoanData(data, loan);
        addHolderCompanyData(data, loan);
        addCustomersData(data, loan, s, flowId);
        addBrokerData(data, loan);

        var expertiseInformation = getExpertiseInfo(s);
        var expertiseData = new ExpertiseData();
        expertiseData.setExpertiseInformation(expertiseInformation);
        data = new ArrayList<>(data.stream().sorted(Comparator.comparing(MapItem::getKey)).toList());
        expertiseData.getDataMap().addAll(data);

        //for safety don't use null for headerMap in the request body of the external call
        MapItem mapItem = MapItem.builder()
                .key("currency")
                .value(expertiseInformation.getCurrency()).build();
        expertiseData.getHeaderMap().add(mapItem);

        return expertiseData;
    }

    private ExpertiseInformation getExpertiseInfo(Application s) {
        SedParameters sedParameters = s.getSedParameters();

        return ExpertiseInformation.builder()
                .callId(s.getBusinessKey())
                .expertiseName(sedParameters.getExpertiseName() + "_REST")
                .country(sedParameters.getCountry() + "_REST")
                .application(sedParameters.getApplication())
                .organisation(sedParameters.getOrganisation())
                .businessunit(sedParameters.getBusinessUnit())
                .currency("EUR")
                .timeStamp(DateUtil.localDateTimeToString(LocalDateTime.now(), YYYYY_MM_DD_HH_SS))
                .build();
    }

    private String getFormattedDate(LocalDateTime date) {
        return date != null ? date.format(ofPattern(STANDARD_PATTERN)) : StringUtils.EMPTY;
    }

    private ScoringResult mapExpertiseReturnToScoringResult(String loanBusinessKey, ExpertiseReturn expertiseReturn) {
        var result = new ScoringResult();
        final var decision = expertiseReturn.getResponseMap().stream().filter(mapItemDto -> mapItemDto.getKey().equals("DECISION")).toList();
        result.setAssignedRiskProfileName(decision.isEmpty() ? null : decision.get(0).getValue());

        if (expertiseReturn.isError() && expertiseReturn.getErrorMessage() != null && expertiseReturn.getErrorMessage().startsWith("ValidationError")) {
            result.setApplicationStatus(ERROR);
            result.setErrorMessage(expertiseReturn.getErrorMessage());
            result.setHasError(true);
        } else {
            result.setApplicationStatus(ACCEPTED);
            result.setLoanBusinessKey(loanBusinessKey);
        }

        return result;
    }

    public BnpOutputMessageDto mapExpertiseReturnToBnpOutputMessage(ExpertiseReturn expertiseReturn, String loanBusinessKey, String classificationName) {
        var message = new BnpOutputMessageDto();
        final var scoringResult = mapExpertiseReturnToScoringResult(loanBusinessKey, expertiseReturn);

        //Add expert system results to customer assessments
        var ra = new RiskAssessment();
        ra.setLoanBusinessKey(scoringResult.getLoanBusinessKey());

        final var riskLevel = scoringResult.getRiskLevel();

        ra.setRiskLevel(Objects.requireNonNullElse(riskLevel, RiskLevel.LOW));

        ra.setClassificationInstrumentCode("des.full");
        ra.setClassificationInstrumentName(classificationName);
        ra.setDescription(classificationName);

        var ow = new ObjectMapper().writer().withDefaultPrettyPrinter();

        final var rawDesResults = mapRawDesResults(expertiseReturn);

        try {
            var json = ow.writeValueAsString(rawDesResults);
            json = json.replace("\n", "");
            json = json.replace("\"", "");
            json = json.replace(" ", "");
            json = json.replace(":", " : ");
            json = json.replace(",", ", ");
            ra.setRawResult(json);
        } catch (JsonProcessingException e) {
            ra.setRawResult("Error in the parsing");
        }

        ra.setClassificationResults(rawDesResults);

        //Set error messages
        if (scoringResult.getHasError() != null && scoringResult.getHasError()) {
            ra.setApplicationStatus(ERROR.getValue());
            ra.setErrorMessages(List.of(scoringResult.getErrorMessage()));
        } else {
            final var assignedRiskProfileName = scoringResult.getAssignedRiskProfileName();
            if (assignedRiskProfileName == null) {
                ra.setApplicationStatus(ERROR.getValue());
                ra.setErrorMessages(List.of("Missing result key in output"));
            } else {
                switch (assignedRiskProfileName) {
                    case "1": // ok
                        ra.setApplicationStatus(ACCEPTED.getValue());
                        break;
                    case "2": // refuse
                        ra.setApplicationStatus(REJECTED.getValue());
                        break;
                    // ok with condition
                    // ss after ok with condition
                    case "6", "7":
                        ra.setApplicationStatus(ON_HOLD.getValue());
                        break;
                    default: // probably to study/pending
                        ra.setApplicationStatus(UNKNOWN.getValue());
                        break;
                }
            }
        }
        scoringResult.setApplicationStatus(getApplicationStatus(ra.getApplicationStatus()));
        scoringResult.addRiskAssessment(ra);
        message.setScoringResultJson(gson.toJson(scoringResult));//Assign scoring result to output

        return message;
    }

    private static Map<String, Object> mapRawDesResults(ExpertiseReturn desResults) {
        // identic cu legacy: header_application, header_businessunit, header_callId, header_country, header_currency,
        // header_expertiseName, header_organisation, header_timeStamp, apoi fiecare item din responseMap
    }

    private Organisation getOrganisation(Application s) {
        final var holder = s.getLoan().getHolder();
        return holder instanceof Organisation o ? o : null;
    }

    private Map<String, Object> getClassificationResults(List<RiskAssessment> riskAssessments, String classificationInstrumentCode) {
        if (riskAssessments != null) {
            final var riskAssessmentFilter = riskAssessments.stream()
                    .filter(riskAssessment -> riskAssessment != null
                            && riskAssessment.getClassificationInstrumentCode() != null
                            && riskAssessment.getClassificationInstrumentCode().equals(classificationInstrumentCode))
                    .reduce((first, second) -> second).orElse(null);

            return riskAssessmentFilter != null ? riskAssessmentFilter.getClassificationResults() : null;
        }
        return new HashMap<>();   // legacy: return null
    }

    private void addOfferDateAndTime(List<MapItem> data, Application app, String flowId) {
        // identic cu legacy (Arval: ora curenta, "HHmmss"; altfel applicationDate, "HH:mm"), cu Utils.mapItemAdapter
    }

    private String getOneOrZero(boolean value) { return value ? ONE : ZERO; }

    private void addApplicationData(List<MapItem> data, Application s, String flowId) {
        // identic cu legacy (OfferNumber, CallName, addOfferDateAndTime, TestMode, Entity, FlagCosign, SigCoup, ObjectGroup,
        // ObjectCode, Price, CarBrand, CarVintage, TypeOfUse, MAINDRIVER, COMPANY_TYPE, Code_Promo), cu Utils.mapItemAdapter
    }

    private void addLoanData(List<MapItem> data, Loan loan) {
        data.add(Utils.mapItemAdapter("CreditType", loan.getCreditType()));
        data.add(Utils.mapItemAdapter("ProductType", BNP_AC_PRODUCT_TYPE));
        data.add(Utils.mapItemAdapter("TAEG", valueOf(loan.getInterestRate())));
        data.add(Utils.mapItemAdapter("CreditDuration", valueOf(loan.getDurationInMonths())));
        data.add(Utils.mapItemAdapter("CreditAmount", valueOf(loan.getAmount())));
        data.add(Utils.mapItemAdapter("AMTRADREF", loan.getRepayment()));
        data.add(Utils.mapItemAdapter("BallonAmount", loan.getRemainingInstallment()));
        data.add(Utils.mapItemAdapter("Code_Balloon", getOneOrZero(loan.isHasRemainingInstallment())));
        data.add(Utils.mapItemAdapter("InstalmentAmount", loan.getInstallmentAmount()));
        data.add(Utils.mapItemAdapter("DownPayment", loan.getDownPayment()));
        data.add(Utils.mapItemAdapter("RepayMethod", loan.getPaymentMethodType()));
        data.add(Utils.mapItemAdapter("AMTRADEIN", valueOf(loan.getTradeInValue())));
        data.add(Utils.mapItemAdapter("AMDOWPCASH", valueOf(loan.getDownPaymentCash())));
        data.add(Utils.mapItemAdapter("ApplicationDate", getFormattedDate(loan.getApplicationDate())));
        data.add(Utils.mapItemAdapter("ApplicationOldLogic", getOneOrZero(loan.isApplicationOldLogic())));

        //outstanding loans
        data.add(Utils.mapItemAdapter("Debt_Tot_Out_AC", loan.getOutstandingLoans().get("ENCOURS") != null ? valueOf(Utils.getConvertedValue(loan.getOuts/* ...taiat */
        data.add(Utils.mapItemAdapter("Debt_Pend_Out_AC", loan.getOutstandingLoans().get("PENDING") != null ? valueOf(Utils.getConvertedValue(loan.getOut/* ...taiat */

    }

    private void addHolderCompanyData(List<MapItem> data, Loan loan) {
        var holderCompany = loan.getCompanies().stream()
                .filter(x -> ApplicantType.HOLDER.getApplicant().equals(x.getApplicantType()))
                .findFirst().orElse(null);

        //Dun & Brandstreet
        if (holderCompany != null) {
            // identic cu legacy pana la Company_age (CompanyFound, AVG_AGE_DIR_ind, CURR_PAYD_SCR_ind, DNB_100_SCR_ind,
            // Nb_employ, Industry_code, Chamb_of_comm_nb, Legal_form, BusinessFailureIndicator, CeasedTradingIndicator,
            // LiquidationIndicator, Company_age), cu Utils.getStringVal / Utils.trimStart
            var dbEventIndicator = "DB_EVENT_INDICATOR_";
            data.add(Utils.mapItemAdapter(dbEventIndicator + "01", getOneOrZero(holderCompany.isOutput01())));
            // ... la fel pentru 02 - 21 (vazute pana la linia 349); in cloud fara TRUE.equals(...)
            /* ...liniile 350-371 nevazute */
        }
    }

    private void addCustomersData(List<MapItem> data, Loan loan, Application s, String flowId) {
        var customers = new HashMap<String, Party>();
        final var holder = loan.getHolder();
        customers.put("Debt", holder);
        customers.put("DebtPartn", loan.getHolderPartner());
        customers.put("CoSign", loan.getCoHolder());
        customers.put("CoSignPartn", loan.getCoHolderPartner());

        boolean evaResultFlag = addProxyData(customers, data);

        // Holder specefic fields
        final var customer = loan.getCustomers().stream().findFirst();
        data.add(Utils.mapItemAdapter("BankAccountNumber", holder != null ? holder.getIban() : StringUtils.EMPTY));
        final var isCustomer = holder instanceof Customer;
        addDataToMapItemList(isCustomer, customer, data);
        //Based on the Discussion with Sjir and Patrick, if the Holder is company then Default the Housing status to "07".
        if (loan.getCompanies() != null && !loan.getCompanies().isEmpty()) {
            var org = loan.getCompanies().stream().findFirst();
            final var isCompany = holder instanceof Organisation;
            if (org.isPresent()) {
                if (isCompany) {
                    data.add(Utils.mapItemAdapter("HousingStatus", "07"));
                }
                if (org.get().getSbiCode() != null && !org.get().getSbiCode().isBlank()) {
                    data.add(Utils.mapItemAdapter("SBI_INDUSTRY_CODE", org.get().getSbiCode()));
                }
            }

        }
        data.add(Utils.mapItemAdapter("OtherIncome", loan.getCumulativeOtherIncome()));

        // Loan BKR result households
        Organisation organisation = getOrganisation(s);
        addLoanBKRResultHouseholds(data, isCustomer, organisation, loan, evaResultFlag, flowId);
    }

    private boolean addProxyData(HashMap<String, Party> customers, List<MapItem> data) {
        var evaResultFlag = false;
        for (Map.Entry<String, Party> entry : customers.entrySet()) {
            /* ...liniile 411-443 nevazute (probabil bucla din legacy: addPartyData, addRATData, addBKRData, addEVAData,
               addVISData, addCreditCheckData, apoi datele de Customer) */
        }
    }

    private void addDataToMapItemList(boolean isCustomer, Optional<Customer> customer, List<MapItem> data) {

        if (isCustomer && customer.isPresent()) {
            final var financials = customer.get().getFinancials();
            if (!financials.isEmpty()) {
                data.add(Utils.mapItemAdapter("HousingStatus", ResidenceType.getResidenceStatus(financials.get(0).getResidenceType()).getHousingStatus()));
            }
        }
    }

    private void addBrokerData(List<MapItem> data, Loan loan) {
        // identic cu legacy (DealerNumber, DealerStatus, DealerRate, DealerKYIComplete, DealerCountry, DealerPostCode)
    }

    private void addPartyData(List<MapItem> data, Party party, String key) {
        // identic cu legacy (Flag, Country, Language, Email, Phone, TimAtAdd, PostCode, NumberInStreet)
        /* ...de la linia 484 nevazut */
    }

    /* ...nevazut: addRATData, addBKRData, addEVAData, addVISData, addCreditCheckData, addCustomerData, addEmploymentData,
       addExtraIncomeData, addFinancialData, addLoanBKRResultHouseholds, getApplicationStatus */
}
