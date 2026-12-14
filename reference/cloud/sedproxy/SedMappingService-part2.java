// REFERINTA - cloud sedproxy (branch arval-process-context), SedMappingService, continuare (poze din 14.12, al doilea set):
// liniile 337-370, 408-442, 487-619, plus util/Utils. Completeaza SedMappingService.java. Nu se compileaza.
// Ramas nevazut: de la linia 620 pana la final (addExtraIncomeData, addFinancialData, addLoanBKRResultHouseholds,
// getApplicationStatus).

    // addHolderCompanyData, continuare (dupa DB_EVENT_INDICATOR_01 ... _25, toate cu getOneOrZero(holderCompany.isOutputNN())):
            data.add(Utils.mapItemAdapter("DB_AverageCount", Utils.getConvertedValue(holderCompany.getAverageCount())));
            data.add(Utils.mapItemAdapter("DB_StandardDeviation", Utils.getConvertedValue(holderCompany.getStandardDeviation())));
            data.add(Utils.mapItemAdapter("DB_MinCount", Utils.getConvertedValue(holderCompany.getMinCount())));
            data.add(Utils.mapItemAdapter("DB_MaxCount", Utils.getConvertedValue(holderCompany.getMaxCount())));
            data.add(Utils.mapItemAdapter("DB_NumberRows", Utils.getConvertedValue(holderCompany.getNumberRows())));
            data.add(Utils.mapItemAdapter("DB_IsActive", holderCompany.isActive()));
            data.add(Utils.mapItemAdapter("DB_FINANCIAL_STRENGTH", Utils.getStringVal(holderCompany.getDnbFinancialStrength())));
            data.add(Utils.mapItemAdapter("DB_RISK_INDICATOR", Utils.getStringVal(holderCompany.getDnbriskIndicator())));
            data.add(Utils.mapItemAdapter("DB_RISK_INDICATOR_OVERRIDE", getOneOrZero(TRUE.equals(holderCompany.getScoreOverrideIndicator()))));
            data.add(Utils.mapItemAdapter("DB_LATESTACCOUNTSFILEDDATE", Utils.getConvertedValue(holderCompany.getDnbLatestAccountFiledDate())));
            data.add(Utils.mapItemAdapter("DB_LATESTACCOUNTSFILEDPERIOD", Utils.getConvertedValue(holderCompany.getDnbLatestAccountFiledPeriod())));
            if (holderCompany.getAddDate() != null) {
                data.add(Utils.mapItemAdapter("DB_AddDate", DateUtil.localDateTimeToString(holderCompany.getAddDate(), YYYYY_MM_DD_HH_SS)));
            }
            data.add(Utils.mapItemAdapter("DB_ResultStatus", holderCompany.getResultStatus()));
        }
    }

    private boolean addProxyData(HashMap<String, Party> customers, List<MapItem> data) {
        var evaResultFlag = false;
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

            if (party instanceof Customer customer) {
                addCustomerData(data, customer, key);
                // Income
                addEmploymentData(data, customer, key);
                // Extra income
                addExtraIncomeData(data, customer, key);
                // Financial
                addFinancialData(data, customer, key);
            }
        }

        return evaResultFlag;
    }

    private void addRATData(List<MapItem> data, List<RiskAssessment> riskAssessments, String key) {
        var ratClassificationResults = getClassificationResults(riskAssessments, "rat.compliance");
        if (ratClassificationResults != null) {
            data.add(Utils.mapItemAdapter(key + "AMLScoreCote", Utils.getClassResultVal(ratClassificationResults, "Score")));
            data.add(Utils.mapItemAdapter(key + "AMLScoreLevel", Utils.getClassResultVal(ratClassificationResults, "Risk")));
            var amlScoreResult = Boolean.parseBoolean((String) ratClassificationResults.get("MediumRiskOrAlertsOrOnHold"));
            data.add(Utils.mapItemAdapter(key + "AMLScoreResult", getOneOrZero(amlScoreResult)));
        }
    }

    private void addBKRData(List<MapItem> data, List<RiskAssessment> riskAssessments, String key) {
        var bkrCkiClassResults = getClassificationResults(riskAssessments, "bkr");
        if (bkrCkiClassResults != null) {
            final var bkrStatus = (String) bkrCkiClassResults.get("BkrStatus");
            data.add(Utils.mapItemAdapter(key + "BkrRepStatus", bkrStatus != null ? bkrStatus : 0));
            // Toate cu Utils.getClassResultVal(bkrCkiClassResults, "<cheia din dreapta>"):
            //   BkrNumLoanCodeNotH <- NumberOfLoansWithCode          BkrNumLoanCodeH <- NumberOfLoansWithHersteldCode
            //   Pentru fiecare tip: BkrNumLoanType<X> <- NumberOfActiveLoansType<T>, BkrLoanAmountType<X> <- AmountOfActiveLoansType<T>,
            //   BkrInstallmentAmountType<X> <- InstallmentActiveLoansType<T>, cu X/T:
            //     Ro/Other, Hy/Mortgage, Sh/DebtCounseling, Sk/DebtRestructuring, Rk/RevolvingLoan, Ak/PersonalLoan,
            //     Oa/OperationalLease, Rn/HouseDebtWithNhg, Rh/HouseDebtWithoutNhg, Ho/Ho
            //   BkrNumLoanTypeZk <- NumberOfActiveLoansTypeBusinessCredit   BkrNumLoanTypeZo <- NumberOfActiveLoansTypeBusinessOverrun
            //   BkrTotalLoanAmount <- TOTAL_LOAN_AMOUNT ("TotalLoanAmount")  BkrTotalInstallmentAmount <- "TotalMonthlyInstallm/* ...taiat */"
            //   BkrSatisfLoan <- NumberOfLoansLowRisk   BkrMinorPblem <- NumberOfLoansMediumRisk   BkrMajorPblem <- NumberOfLoansHighRisk
            //   BkrScoreLetter <- CardRiskClass0        BkrScoreCotation <- CardScoreValue0
            data.add(Utils.mapItemAdapter(key + "BkrManualCheck", getOneOrZero(bkrCkiClassResults.get("NeedsManualCheck") != null && Boolean.parseBoolean((String) bkrCkiClassResults.get("NeedsM/* ...taiat */
        } else {
            // Default Manual Check is required from Old Cloverleaf
            data.add(Utils.mapItemAdapter(key + "BkrManualCheck", ZERO));
        }
    }

    private boolean addEVAData(List<MapItem> data, List<RiskAssessment> riskAssessments, String key) {
        var evaResultFlag = false;
        var bkrEvaClassResults = getClassificationResults(riskAssessments, "bkr.eva");
        if (bkrEvaClassResults != null) {
            var evaResult = Boolean.parseBoolean((String) bkrEvaClassResults.get(RESULT));
            if (evaResult) evaResultFlag = true;
            data.add(Utils.mapItemAdapter(key + "FlagEVASuspicion", getOneOrZero(evaResult)));
            data.add(Utils.mapItemAdapter(key + "BkrEvaResult", getOneOrZero(evaResult)));
        }
        return evaResultFlag;
    }

    private void addVISData(List<MapItem> data, List<RiskAssessment> riskAssessments, String key) {
        final var bkrVisClassResults = getClassificationResults(riskAssessments, "bkr.vis");
        if (bkrVisClassResults != null && !bkrVisClassResults.isEmpty()) {
            var visResult = Boolean.parseBoolean((String) bkrVisClassResults.get(RESULT));
            data.add(Utils.mapItemAdapter(key + "BkrVisResult", getOneOrZero(visResult)));
        }
    }

    private void addCreditCheckData(List<MapItem> data, List<RiskAssessment> riskAssessments, String key) {
        var bkrCreditClassResults = getClassificationResults(riskAssessments, "bkr.circcbr");
        if (bkrCreditClassResults != null) {
            var cirResult = Boolean.parseBoolean((String) bkrCreditClassResults.get("CirCheck"));
            data.add(Utils.mapItemAdapter(key + "BkrCirCheck", cirResult ? ZERO : ONE));
            var ccbrResult = Boolean.parseBoolean((String) bkrCreditClassResults.get("CcbrCheck"));
            data.add(Utils.mapItemAdapter(key + "BkrLrsCheck", ccbrResult ? ZERO : ONE));
        }
    }

    private void addCustomerData(List<MapItem> data, Customer customer, String key) {
        data.add(Utils.mapItemAdapter(key + "Sex", GenderType.getGender(customer.getGenderType()).getGender()));
        data.add(Utils.mapItemAdapter(key + "BirthDate", getFormattedDate(customer.getBirthDate())));
        data.add(Utils.mapItemAdapter(key + "Nation", customer.getIsoNationalityCode()));
        final var civilStatusType = customer.getCivilStatusType();
        if (!StringUtils.isEmpty(civilStatusType)) {
            data.add(Utils.mapItemAdapter(key + "Status", CivilStatusType.getCivilStatus(civilStatusType).getPartyStatus()));
        }
        data.add(Utils.mapItemAdapter(key + "NbChild", customer.getChildrenNumber()));
        data.add(Utils.mapItemAdapter(key + "FlagSCALSuspicion", getOneOrZero((customer.getHasSanction() != null && customer.getHasSanction().equals(true)))));
        data.add(Utils.mapItemAdapter(key + "IDNumber", customer.getIdentification().getCode()));
        data.add(Utils.mapItemAdapter(key + "IDDOV", getFormattedDate(customer.getIdentification().getEndDate())));
        final var identificationType = customer.getIdentification().getIdentificationType();
        if (!StringUtils.isEmpty(identificationType)) {
            data.add(Utils.mapItemAdapter(key + "IDType", IdentificationType.getIdentification(identificationType).getPartyIdType()));
        }
    }

    private void addEmploymentData(List<MapItem> data, Customer customer, String key) {
        var employment = customer.getEmployments().stream().findFirst().orElse(null);
        if (employment != null) {
            data.add(Utils.mapItemAdapter(key + "ProfIncome", employment.getNetIncomeAmount()));
            data.add(Utils.mapItemAdapter(key + "ActvSect", employment.getSectorOfActivity()));
            data.add(Utils.mapItemAdapter(key + "TypeContract", ContractType.getContractTypeName(employment.getContractType()).getName()));
            final var professionType = employment.getProfessionType();
            if (!StringUtils.isEmpty(professionType)) {
                data.add(Utils.mapItemAdapter(key + "CSP", ProfessionType.getProfession(professionType).getCsp()));
            }
            data.add(Utils.mapItemAdapter(key + "ProfPostCod", Utils.getStringVal(employment.getEmployerZipCode())));
            data.add(Utils.mapItemAdapter(key + "ProfPostCountry", employment.getIsoEmployerCountryCode()));
            data.add(Utils.mapItemAdapter(key + "ProfSenior", getFormattedDate(employment.getEmploymentStartDate())));
            data.add(Utils.mapItemAdapter(key + "EndFixTerm", getFormattedDate(employment.getEmploymentEndDate())));
            data.add(Utils.mapItemAdapter(key + "DoleType", Utils.getStringVal(employment.getDoleType())));
            data.add(Utils.mapItemAdapter(key + "PensionID", getOneOrZero(employment.isHasPremiumPension())));
            data.add(Utils.mapItemAdapter(key + "13MnthID", getOneOrZero(employment.isHas13Month())));
        }
    }

// ---------------------------------------------------------------------------------------------------------------------
// util/Utils (complet)
// ---------------------------------------------------------------------------------------------------------------------
@UtilityClass
public class Utils {

    public MapItem mapItemAdapter(String s1, Object s2) {
        return MapItem.builder()
                .key(s1)
                .value(String.valueOf(s2))
                .build();
    }

    public Object getClassResultVal(Map<String, Object> classResult, String eachResult) {
        return classResult.get(eachResult) != null ? getConvertedValue(classResult.get(eachResult)) : 0;
    }

    public Object getConvertedValue(Object result) {
        if (result instanceof BigDecimal decimal) {
            return decimal.intValue();
        } else if (result instanceof Double double1) {
            return double1.intValue();
        } else if (result instanceof Float float1) {
            return float1.intValue();
        }
        return result;
    }

    public String getStringVal(String stringVal) { return stringVal != null && !stringVal.isEmpty() ? stringVal : ""; }

    // remove leading zeros in strings (0001234 will become 1234)
    public String trimStart(String value) { return value.replaceFirst("^0+(?!$)", ""); }
}
