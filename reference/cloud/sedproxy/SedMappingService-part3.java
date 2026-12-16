// REFERINTA - cloud sedproxy (branch arval-process-context), SedMappingService, ultima parte (poze din 16.12):
// liniile 620-749 (finalul clasei). Completeaza SedMappingService.java si SedMappingService-part2.java. Nu se compileaza.
// Ramas nevazut din clasa: getApplicationStatus (probabil intre 485-486 sau in alta clasa) si constantele de sus.

    private void addExtraIncomeData(List<MapItem> data, Customer customer, String key) {
        var extraIncomeList = customer.getExtraIncomes();
        if (extraIncomeList != null && !extraIncomeList.isEmpty()) {
            var i = 1;
            for (var income : extraIncomeList) {
                data.add(Utils.mapItemAdapter(key + EXTRA_INCOME + i + "Amt", income.getExtraIncomeAmount()));
                data.add(Utils.mapItemAdapter(key + EXTRA_INCOME + i + "Source", ExtraIncomeType.getExtraType(income.getExtraIncomeType()).getCode()));
                data.add(Utils.mapItemAdapter(key + EXTRA_INCOME + i + "Frq", ExtraIncomeFreqType.getExtraIncomeFreq(income.getExtraIncomeFrequency()).getCode()));
                data.add(Utils.mapItemAdapter(key + EXTRA_INCOME + i + "Enddate", getFormattedDate(income.getExtraIncomeEndDate())));
                i++;
            }
        }
    }

    private void addFinancialData(List<MapItem> data, Customer customer, String key) {
        var financial = customer.getFinancials().stream().findFirst().orElse(null);
        if (financial != null) {
            data.add(Utils.mapItemAdapter(key + "Mortgage", financial.getHouseMortgageAmount()));
            data.add(Utils.mapItemAdapter(key + "HouseRent", financial.getHouseRentalAmount()));
            data.add(Utils.mapItemAdapter(key + "Loans", financial.getLoanExpense()));
            data.add(Utils.mapItemAdapter(key + "Rev", financial.getRevolvingLoanExpense()));
            data.add(Utils.mapItemAdapter(key + "OthExp", financial.getOtherExpenseAmount()));
            data.add(Utils.mapItemAdapter(key + "Alimony", financial.getAlimonyExpenseAmount()));
            data.add(Utils.mapItemAdapter(key + "AlimonyChild", financial.getAlimonyChildAmount()));
            data.add(Utils.mapItemAdapter(key + "DuoLoanStart", getFormattedDate(financial.getDuoLoanStartDate())));
            data.add(Utils.mapItemAdapter(key + "DuoLoanStatus", DuoLoanStatus.getDuoLoanStatusType(financial.getDuoLoanStatus()).getValue()));
            data.add(Utils.mapItemAdapter(key + "DuoLoanNet", financial.getDuoLoanAmount()));
            data.add(Utils.mapItemAdapter(key + "DuoLoanInst", financial.getDuoLoanInstallment()));
            data.add(Utils.mapItemAdapter(key + "_Tot_Exp_AC", financial.getExposureBroker()));
            data.add(Utils.mapItemAdapter(key + "_Tot_Month_AC", financial.getMonthlyInstallmentBroker()));
            data.add(Utils.mapItemAdapter(key + "_Pend_Exp_AC", financial.getPendingExposureBroker()));
            data.add(Utils.mapItemAdapter(key + "_Pend_Month_AC", financial.getPendingMonthlyInstallmentBroker()));
            if (key.equals("Debt") || key.equals("CoSign")) {
                data.add(Utils.mapItemAdapter(key + "HouseRentAllow", financial.getHouseRentalAllowanceAmount()));
                data.add(Utils.mapItemAdapter(key + "BoardFee", financial.getHouseRentWageAmount()));
                data.add(Utils.mapItemAdapter(key + "CarUse", getOneOrZero(financial.isPrivateCarUse())));
                data.add(Utils.mapItemAdapter(key + "ChildCare", financial.getChildCareAmount()));
                data.add(Utils.mapItemAdapter(key + "ChildCareAllow", financial.getChildCareAllowAmount()));
                data.add(Utils.mapItemAdapter(key + "PrivArrang", financial.getPrivateArrangementAmount()));
                data.add(Utils.mapItemAdapter(key + "PrivArrangCode", PaymentArrangementCode.getPaymentArrangementCd(financial.getPrivateArrangementCode()).getCode()));
            }
            if (key.equals("Debt")) {
                data.add(Utils.mapItemAdapter("HouseholdRedLoanInstUw", financial.getBkrMin()));
                data.add(Utils.mapItemAdapter("HouseholdPrivLeaseNotBkr", financial.getBkrPlus()));
            }
        }
    }

    private void addLoanBKRResultHouseholds(List<MapItem> data, boolean isCustomer, Organisation organisation, Loan loan, boolean evaResultFlag, String flowId) {
        if (!isCustomer && (organisation == null || !Arrays.asList(LegalStructureType.VOF, LegalStructureType.EENMANSZAAK).contains(LegalStructureType.getLegalStructure(organisation.getLegalStructure())/* ...taiat */)) {
            return;
        }
        var riskAssessments = loan.getRiskAssessments();
        if (riskAssessments == null) {
            return;
        }

        // for arval NL we never have CoHolder
        var strings = flowId.startsWith(ARVAL_NL_FLOW_ID_PREFIX) ? new String[]{HOLDER} : new String[]{HOLDER, "CoHolder"};
        for (var keyApplicantType : strings) {
            var household = riskAssessments.stream()
                    .filter(riskAssessment -> riskAssessment.getClassificationInstrumentCode().equals("bkr")
                            && riskAssessment.getResultType().equals(keyApplicantType))
                    .max(Comparator.comparing(riskAssesmnt -> (Integer) riskAssesmnt.getClassificationResults().get(TOTAL_LOAN_AMOUNT)))
                    .orElse(new RiskAssessment())
                    .getClassificationResults();
            if (household == null) break;
            if (keyApplicantType.equals(HOLDER)) {
                data.add(Utils.mapItemAdapter("HouseholdBkrNumLoanEc", Utils.getClassResultVal(household, "NumberOfActiveOwnedContracts")));
            }
            var key = keyApplicantType.equals(HOLDER) ? "HouseholdBkr" : "CoSignHouseHoldBkr";
            // Toate cu Utils.getClassResultVal(household, "<cheia din dreapta>"):
            //   NumOpen12m <- NumOpen12m           NumS15Open12m <- NumS15Open12m
            //   NumLoanCodeNotH <- NumberOfLoansWithCode      NumLoanCodeH <- NumberOfLoansWithHersteldCode
            //   Pentru fiecare tip: NumLoanType<X> <- NumberOfActiveLoansType<T>, LoanAmountType<X> <- AmountOfActiveLoansType<T>,
            //   InstallmentAmountType<X> <- InstallmentActiveLoansType<T>, cu X/T:
            //     Ro/Other, Hy/Mortgage, Sh/DebtCounseling, Sk/DebtRestructuring, Rk/RevolvingLoan, Ak/PersonalLoan,
            //     Oa/OperationalLease, Rn/HouseDebtWithNhg, Rh/HouseDebtWithoutNhg, Ho/Ho
            //   NumLoanTypeZk <- NumberOfActiveLoansTypeBusinessCredit   NumLoanTypeZo <- NumberOfActiveLoansTypeOtherFinancials
            //     (in addBKRData, pe persoana, Zo vine din NumberOfActiveLoansTypeBusinessOverrun)
            data.add(Utils.mapItemAdapter(key + TOTAL_LOAN_AMOUNT, Utils.getClassResultVal(household, TOTAL_LOAN_AMOUNT)));
            data.add(Utils.mapItemAdapter(key + "TotalInstallmentAmount", Utils.getClassResultVal(household, "TotalMonthlyInstallments")));

            data.add(Utils.mapItemAdapter(key + "SatisfLoan", Utils.getClassResultVal(household, "NumberOfLoansLowRisk")));
            data.add(Utils.mapItemAdapter(key + "MinorPblem", Utils.getClassResultVal(household, "NumberOfLoansMediumRisk")));
            data.add(Utils.mapItemAdapter(key + "MajorPblem", Utils.getClassResultVal(household, "NumberOfLoansHighRisk")));

            data.add(Utils.mapItemAdapter(key + "EvaResult", getOneOrZero(evaResultFlag)));

            var visResult = Boolean.parseBoolean((String) riskAssessments.stream()
                    .filter(riskAssessment -> riskAssessment.getClassificationInstrumentCode().equals("bkr.vis")
                            && riskAssessment.getResultType().equals(keyApplicantType)).reduce((first, second) -> second)
                    .orElse(new RiskAssessment())
                    .getClassificationResults().get(RESULT));
            data.add(Utils.mapItemAdapter(key + "VisResult", getOneOrZero(visResult)));

            data.add(Utils.mapItemAdapter(key + "ScoreLetter", Utils.getClassResultVal(household, "WorstCardRiskClass")));
            data.add(Utils.mapItemAdapter(key + "ScoreCotation", Utils.getClassResultVal(household, "WorstCardScoreValue")));
        }
    }
}

// SedProcessorService.areParametersProvided, linia intreaga (16.12):
//   return sedParameters != null && !(StringUtils.isEmpty(sedParameters.getApplication()) || StringUtils.isEmpty(sedParameters.getCountry())
//       || StringUtils.isEmpty(sedParameters.getOrganisation()) || StringUtils.isEmpty(sedParameters.getExpertiseName())
//       || StringUtils.isEmpty(sedParameters.getBusinessUnit()));
