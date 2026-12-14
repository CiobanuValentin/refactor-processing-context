// REFERINTA - cod existent (legacy, sedproxy master), transcris din pozele din 14.12. PARTIAL.
// Vazute: liniile 27-67, 69-102, 104-167, 169-217, 219-261, 263-303, 335-374, 407-445. Restul: /* ...nevazut */.
// Nu se compileaza si poate contine erori de transcriere. Liniile taiate in poza: /* ...taiat */. Importurile nu erau vizibile.
package com.bnp.pf.transformation.sedproxy.service;

@Slf4j
public class SedMappingService {

    private static final String STANDARD_PATTERN = "yyyyMMdd";
    private static final String YYYYY_MM_DD_HH_SS = "yyyyMMddHHmmss";
    private static final String HOLDER = "Holder";
    private static final String EXTRA_INCOME = "ExtraIncome";
    private static final String ONE = "1";
    private static final String TWO = "2";
    private static final String ZERO = "0";
    private static final String EMPTY = "";
    private static final String RESULT = "Result";
    private static final String TOTAL_LOAN_AMOUNT = "TotalLoanAmount";

    private SedMappingService() { throw new IllegalStateException("Utility class"); }

    public static Expertise mapApplicationToExpertise(Application s, String flowId) {
        var evaResultFlag = false;
        var data = new ArrayList<MapItem>();
        addApplicationData(data, s, flowId);

        final var organisation = getOrganisation(s);

        var loan = s.getLoan();
        addLoanData(data, loan);
        addHolderCompanyData(data, loan);
        addCustomersData(data, loan, s, flowId);
        addBrokerData(data, loan);

        var expertiseInformation = getExpertiseInfo(s);
        var expertiseData = new ExpertiseData();
        expertiseData.setExpertiseInformation(expertiseInformation);
        data = (ArrayList<MapItem>) data.stream().sorted(Comparator.comparing(MapItem::getKey)).collect(Collectors.toList());
        expertiseData.getDataMap().addAll(data);

        var expertise = new Expertise();
        expertise.setExpertiseData(expertiseData);

        return expertise;
    }

    private static ExpertiseInformation getExpertiseInfo(Application s) {
        var expertiseInformation = new ExpertiseInformation();
        var sedParameters = s.getSedParameters();
        expertiseInformation.setCallId(s.getBusinessKey());
        expertiseInformation.setExpertiseName(sedParameters.getExpertiseName());
        expertiseInformation.setCountry(sedParameters.getCountry());
        expertiseInformation.setApplication(sedParameters.getApplication());
        expertiseInformation.setOrganisation(sedParameters.getOrganisation());
        expertiseInformation.setBusinessunit(sedParameters.getBusinessUnit());
        expertiseInformation.setCurrency("EUR");
        expertiseInformation.setTimeStamp(DateUtil.localDateTimeToString(LocalDateTime.now(), YYYYY_MM_DD_HH_SS));
        return expertiseInformation;
    }

    private static String getFormattedDate(LocalDateTime date) {
        return date != null ? date.format(ofPattern(STANDARD_PATTERN)) : EMPTY;
    }

    private static ScoringResult mapExpertiseReturnToScoringResult(String loanBusinessKey, ExpertiseReturn expertiseReturn) {
        var result = new ScoringResult();
        final var decision = expertiseReturn.getResponseMap().stream().filter(mapItem -> mapItem.getKey().equals("DECISION")).collect(Collectors.toList());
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

    public static BnpOutputMessage mapExpertiseReturnToBnpOutputMessage(ExpertiseReturn expertiseReturn, String loanBusinessKey, String classificationName) {
        var message = new BnpOutputMessage();
        final var workerResult = mapExpertiseReturnToScoringResult(loanBusinessKey, expertiseReturn);
        message.setScoringResult(workerResult); //Assign scoring result to output

        final var scoringResult = message.getScoringResult();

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
            ra.setRawResult(json);
        } catch (JsonProcessingException e) {
            ra.setRawResult("Error in the parsing");
        }

        ra.setClassificationResults(rawDesResults);

        //Set error messages
        if (workerResult.getHasError() != null && workerResult.getHasError()) {
            ra.setApplicationStatus(ERROR.getValue());
            ra.setErrorMessages(List.of(workerResult.getErrorMessage()));
        } else {
            final var assignedRiskProfileName = message.getScoringResult().getAssignedRiskProfileName();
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
                    case "6": // ok with condition
                    case "7": // ss after ok with condition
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

        return message;
    }

    private static Map<String, Object> mapRawDesResults(ExpertiseReturn desResults) {
        var clasResults = new HashMap<String, Object>();
        if (desResults.getExpertiseInformation() != null) {
            clasResults.put("header_application", desResults.getExpertiseInformation().getApplication());
            clasResults.put("header_businessunit", desResults.getExpertiseInformation().getBusinessunit());
            clasResults.put("header_callId", desResults.getExpertiseInformation().getCallId());
            clasResults.put("header_country", desResults.getExpertiseInformation().getCountry());
            clasResults.put("header_currency", desResults.getExpertiseInformation().getCurrency());
            clasResults.put("header_expertiseName", desResults.getExpertiseInformation().getExpertiseName());
            clasResults.put("header_organisation", desResults.getExpertiseInformation().getOrganisation());
            clasResults.put("header_timeStamp", desResults.getExpertiseInformation().getTimeStamp());
        }
        if (desResults.getResponseMap() != null) {
            for (var item : desResults.getResponseMap()) {
                clasResults.put(item.getKey(), item.getValue());
            }
        }
        return clasResults;
    }

    private static Organisation getOrganisation(Application s) {
        final var holder = s.getLoan().getHolder();
        return holder instanceof Organisation ? (Organisation) holder : null;
    }

    private static Map<String, Object> getClassificationResults(List<RiskAssessment> riskAssessments, String classificationInstrumentCode) {
        if (riskAssessments != null) {
            final var riskAssessmentFilter = riskAssessments.stream()
                    .filter(riskAssessment -> riskAssessment != null
                            && riskAssessment.getClassificationInstrumentCode() != null
                            && riskAssessment.getClassificationInstrumentCode().equals(classificationInstrumentCode))
                    .reduce((first, second) -> second).orElse(null);

            return riskAssessmentFilter != null ? riskAssessmentFilter.getClassificationResults() : null;
        }
        return null;
    }

    private static void addOfferDateAndTime(List<MapItem> data, Application app, String flowId) {
        if (flowId.startsWith(ARVAL_NL_FLOW_ID_PREFIX)) {
            data.add(mapItemAdapter("OfferDate", DateUtil.localDateTimeToString(LocalDateTime.now(), STANDARD_PATTERN)));
            data.add(mapItemAdapter("OfferTime", DateUtil.localDateTimeToString(LocalDateTime.now(), "HHmmss")));
            data.add(mapItemAdapter("OfferTimestamp", DateUtil.localDateTimeToString(LocalDateTime.now(), YYYYY_MM_DD_HH_SS)));
        } else {
            data.add(mapItemAdapter("OfferDate", DateUtil.localDateTimeToString(app.getApplicationDate(), STANDARD_PATTERN)));
            data.add(mapItemAdapter("OfferTime", DateUtil.localDateTimeToString(app.getApplicationDate(), "HH:mm")));
            data.add(mapItemAdapter("OfferTimestamp", DateUtil.localDateTimeToString(app.getApplicationDate(), YYYYY_MM_DD_HH_SS)));
        }
    }

    private static String getOneOrZero(boolean value) { return value ? ONE : ZERO; }

    private static void addApplicationData(List<MapItem> data, Application s, String flowId) {
        data.add(mapItemAdapter("OfferNumber", s.getBusinessKey()));
        data.add(mapItemAdapter("CallName", valueOf(s.getSequenceNumber())));

        addOfferDateAndTime(data, s, flowId);

        data.add(mapItemAdapter("TestMode", getOneOrZero(s.isTest())));
        data.add(mapItemAdapter("Entity", s.getChannel()));
        data.add(mapItemAdapter("FlagCosign", getOneOrZero(TRUE.equals(s.hasCosigner()))));
        data.add(mapItemAdapter("SigCoup", TRUE.equals(s.hasPartner()) ? TWO : ONE));
        data.add(mapItemAdapter("ObjectGroup", s.getCollateralGroupCode()));
        data.add(mapItemAdapter("ObjectCode", s.getCollateralProductCode()));
        data.add(mapItemAdapter("Price", valueOf(s.getCollateralPrice())));
        data.add(mapItemAdapter("CarBrand", s.getCollateralProduct()));
        data.add(mapItemAdapter("CarVintage", s.getCollateralDate().format(ofPattern("yyyyMM"))));
        data.add(mapItemAdapter("TypeOfUse", getOneOrZero(TRUE.equals(s.getCollateralIsBusinessUse()))));
        data.add(mapItemAdapter("MAINDRIVER", getOneOrZero(TRUE.equals(s.getMainDriver()))));

        final var organisation = getOrganisation(s);
        if (TRUE.equals(s.getCollateralIsBusinessUse())) {
            data.add(mapItemAdapter("COMPANY_TYPE", organisation != null ? LegalStructureType.getLegalStructure(organisation.getLegalStructure()).getPartyType() : EM/* ...taiat: probabil EMPTY */));
        }

        data.add(mapItemAdapter("Code_Promo", s.getCampaignPromo()));
    }

    private static void addLoanData(List<MapItem> data, Loan loan) {
        data.add(mapItemAdapter("CreditType", loan.getCreditType()));
        data.add(mapItemAdapter("ProductType", BNP_AC_PRODUCT_TYPE));
        data.add(mapItemAdapter("TAEG", valueOf(loan.getInterestRate())));
        data.add(mapItemAdapter("CreditDuration", valueOf(loan.getDurationInMonths())));
        data.add(mapItemAdapter("CreditAmount", valueOf(loan.getAmount())));
        data.add(mapItemAdapter("AMTRADREF", loan.getRepayment()));
        data.add(mapItemAdapter("BallonAmount", loan.getRemainingInstallment()));
        data.add(mapItemAdapter("Code_Balloon", getOneOrZero(loan.isHasRemainingInstallment())));
        data.add(mapItemAdapter("InstalmentAmount", loan.getInstallmentAmount()));
        data.add(mapItemAdapter("DownPayment", loan.getDownPayment()));
        data.add(mapItemAdapter("RepayMethod", loan.getPaymentMethodType()));
        data.add(mapItemAdapter("AMTRADEIN", String.valueOf(loan.getTradeInValue())));
        /* ...linia 262 nevazuta */
        data.add(mapItemAdapter("ApplicationDate", getFormattedDate(loan.getApplicationDate())));
        data.add(mapItemAdapter("ApplicationOldLogic", getOneOrZero(loan.isApplicationOldLogic())));

        //outstanding loans
        data.add(mapItemAdapter("Debt_Tot_Out_AC", loan.getOutstandingLoans().get("ENCOURS") != null ? String.valueOf(getConvertedValue(loan.getOutstandingLoans().ge/* ...taiat */
        data.add(mapItemAdapter("Debt_Pend_Out_AC", loan.getOutstandingLoans().get("PENDING") != null ? String.valueOf(getConvertedValue(loan.getOutstandingLoans().ge/* ...taiat */

    }

    private static void addHolderCompanyData(List<MapItem> data, Loan loan) {
        var holderCompany = loan.getCompanies().stream()
                .filter(x -> ApplicantType.HOLDER.getApplicant().equals(x.getApplicantType()))
                .findFirst().orElse(null);

        //Dun & Brandstreet
        if (holderCompany != null) {
            data.add(mapItemAdapter("CompanyFound", getOneOrZero(holderCompany.isCompanyFound())));
            data.add(mapItemAdapter("AVG_AGE_DIR_ind", holderCompany.getDirectorAge() != 0 ? String.valueOf(holderCompany.getDirectorAge()) : ""));
            data.add(mapItemAdapter("CURR_PAYD_SCR_ind", getStringVal(holderCompany.getPaydexScore())));
            data.add(mapItemAdapter("DNB_100_SCR_ind", getStringVal(holderCompany.getDnbFailureScore())));
            data.add(mapItemAdapter("Nb_employ", String.valueOf(holderCompany.getNumberOfEmployees())));
            data.add(mapItemAdapter("Industry_code", String.valueOf(holderCompany.getIndustryCode())));
            data.add(mapItemAdapter("Chamb_of_comm_nb", trimStart(holderCompany.getLegalRegistrationNumber().trim())));
            data.add(mapItemAdapter("Legal_form", getStringVal(holderCompany.getCompanyLegalForm())));
            data.add(mapItemAdapter("BusinessFailureIndicator", getOneOrZero(holderCompany.isBusinessFailureIndicator())));
            data.add(mapItemAdapter("CeasedTradingIndicator", getOneOrZero(holderCompany.isCeasedTradingIndicator())));
            data.add(mapItemAdapter("LiquidationIndicator", getOneOrZero(holderCompany.isLiquidationIndicator())));
            data.add(mapItemAdapter("Company_age", getFormattedDate(holderCompany.getCompanyAge())));
            var dbEventIndicator = "DB_EVENT_INDICATOR_";
            data.add(mapItemAdapter(dbEventIndicator + "01", getOneOrZero(TRUE.equals(holderCompany.isOutput01()))));
            data.add(mapItemAdapter(dbEventIndicator + "02", getOneOrZero(TRUE.equals(holderCompany.isOutput02()))));
            // ... la fel pentru 03 - 12 (isOutput03() ... isOutput12()), liniile 294-303
            /* ...liniile 304-334 nevazute: restul metodei si ce urmeaza pana la addCustomersData */
        }
    }

    private static void addCustomersData(List<MapItem> data, Loan loan, Application s, String flowId) {
        var evaResultFlag = false;
        var customers = new HashMap<String, Party>();
        final var holder = loan.getHolder();
        customers.put("Debt", holder);
        customers.put("DebtPartn", loan.getHolderPartner());
        customers.put("CoSign", loan.getCoHolder());
        customers.put("CoSignPartn", loan.getCoHolderPartner());

        for (Map.Entry<String, Party> entry : customers.entrySet()) {
            var key = entry.getKey();
            var party = entry.getValue();
            if (party == null) {
                continue;
            }
            addPartyData(data, party, key);

            var riskAssessments = party.getRiskAssessments();
            // RAT
            addRATData(data, riskAssessments, key);
            // BKR
            addBKRData(data, riskAssessments, key);
            // EVA
            evaResultFlag = addEVAData(data, riskAssessments, key);
            // VIS
            addVISData(data, riskAssessments, key);
            // CreditCheck
            addCreditCheckData(data, riskAssessments, key);

            if (party instanceof Customer) {
                final var customer = (Customer) party;
                addCustomerData(data, customer, key);
                // Income
                addEmploymentData(data, customer, key);
                // Extra income
                addExtraIncomeData(data, customer, key);
                // Financial
                addFinancialData(data, customer, key);
            }
        }
        /* ...liniile 375-405 nevazute: restul metodei (foloseste s, flowId, evaResultFlag) */
    }

    private static void addBrokerData(List<MapItem> data, Loan loan) {
        var broker = loan.getBroker();
        data.add(mapItemAdapter("DealerNumber", getStringVal(broker.getAfmRegistrationNumber())));
        data.add(mapItemAdapter("DealerStatus", broker.getStatus()));
        data.add(mapItemAdapter("DealerRate", broker.getRating()));
        data.add(mapItemAdapter("DealerKYIComplete", getOneOrZero(broker.isDealerKYIComplete())));

        //Dealer putress
        var address = broker.getAddresses().stream().findFirst().orElse(null);
        if (address != null) {
            data.add(mapItemAdapter("DealerCountry", address.getIsoCountryCode()));
            data.add(mapItemAdapter("DealerPostCode", address.getZipCode()));
        }
    }

    private static void addPartyData(List<MapItem> data, Party party, String key) {
        var supplierData = party.getSupplierData();
        if (supplierData != null) {
            data.add(mapItemAdapter(key + "Flag", getStringVal(supplierData.get(key + "Flag"))));
        }
        data.add(mapItemAdapter(key + "Country", party.getCountryOfResidence()));
        data.add(mapItemAdapter(key + "Language", party.getLanguage()));
        party.getEmails().stream().findFirst().ifPresent(email -> data.add(mapItemAdapter(key + "Email", email.getAddress())));
        party.getTelecomDevices().stream().findFirst().ifPresent(telecomDevice -> data.add(mapItemAdapter(key + "Phone", telecomDevice.getDeviceNumber(/* ...taiat */))));
        // Address
        var address = party.getAddresses().stream().findFirst().orElse(null);
        if (address != null) {
            data.add(mapItemAdapter(key + "TimAtAdd", getFormattedDate(address.getStartDate())));
            data.add(mapItemAdapter(key + "PostCode", address.getZipCode()));
            data.add(mapItemAdapter(key + "NumberInStreet", address.getHouseNumber()));
        }
    }

    private static void addRATData(List<MapItem> data, List<RiskAssessment> riskAssessments, String key) {
        var ratClassificationResults = getClassificationResults(riskAssessments, "rat.compliance");
        if (ratClassificationResults != null) {
            data.add(mapItemAdapter(key + "AMLScoreCote", getClassResultVal(ratClassificationResults, "Score")));
            data.add(mapItemAdapter(key + "AMLScoreLevel", getClassResultVal(ratClassificationResults, "Risk")));
            var amlScoreResult = Boolean.parseBoolean((String) ratClassificationResults.get("MediumRiskOrAlertsOrOnHold"));
            data.add(mapItemAdapter(key + "AMLScoreResult", getOneOrZero(amlScoreResult)));
            /* ...de la linia 446 nevazut */
        }
    }

    /* ...nevazut: addBKRData, addEVAData, addVISData, addCreditCheckData, addCustomerData, addEmploymentData,
       addExtraIncomeData, addFinancialData, mapItemAdapter, getStringVal, getClassResultVal, getConvertedValue,
       trimStart, getApplicationStatus */
}
