// REFERINTA - cod existent (legacy, dnbproxy-legacy master), transcris din poze (04.12). Nu se compileaza.
// Mai multe fisiere puse impreuna: CachingService, CompanyCheckDto, CompanyEventDto, CompanyCheckRepository,
// CompanyEventRepository, MappingConfig, DNBProxyApplication.

// ===================== service/CachingService =====================
@Service
public class CachingService {

    private final CompanyCheckRepository companyCheckRepo;
    private final CompanyEventRepository companyEventRepo;

    @Setter
    private Period validityPeriod;

    public CachingService(CompanyCheckRepository companyCheckRepo, CompanyEventRepository companyEventRepo,
                          @Value("${request.validity}") Period validityPeriod) {
        this.companyCheckRepo = companyCheckRepo;
        this.validityPeriod = validityPeriod;
        this.companyEventRepo = companyEventRepo;
    }

    public CompanyCheckDto companyRequestCheck(RequestCompany companyRequest) {
        var company = companyRequest.getCompany();
        return companyCheckRepo.findByRequest_Company_CocNumberAndRequest_Company_CountryCodeAndTimeGreaterThanAndResponseIsNotNull
                (company.getCocNumber(), company.getCountryCode(), localDateTimeToEpochLong(LocalDateTime.now().minus(validityPeriod)));
    }

    private long localDateTimeToEpochLong(LocalDateTime date) {
        return date != null ? date.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() : -1;
    }

    public CompanyEventDto companyEventCheck(RequestCompany request) {
        var company = request.getCompany();
        return companyEventRepo.findByRequest_Company_CocNumberAndRequest_Company_CountryCodeAndTimeGreaterThanAndResponseIsNotNull
                (company.getCocNumber(), company.getCountryCode(), localDateTimeToEpochLong(LocalDateTime.now().minus(validityPeriod)));
    }
}

// ===================== dto/CompanyCheckDto (CompanyEventDto identic, indexName = "dnb_data_event_check") =====================
@Getter
@Setter
@Document(indexName = "dnb_data_companycheck")
public class CompanyCheckDto {
    @Id
    private String requestId;
    private String flowId;
    @CreatedDate
    private LocalDateTime creation;
    private String businessKey;
    private RequestCompany request;
    private ResponseRoot response;
    private ErrorHandler errors;
    private LocalDateTime time;
}

// ===================== repository/CompanyCheckRepository (CompanyEventRepository identic, cu CompanyEventDto) =====================
@Repository
public interface CompanyCheckRepository extends ElasticsearchRepository<CompanyCheckDto, String> {
    CompanyCheckDto findByRequest_Company_CocNumberAndRequest_Company_CountryCodeAndTimeGreaterThanAndResponseIsNotNull(String companyName, String cocNumber, long validityThreshold);
}

// ===================== config/MappingConfig =====================
@Configuration
public class MappingConfig {

    @Bean
    public ModelMapper modelMapper() {
        var modelMapper = new ModelMapper();

        modelMapper.getConfiguration().setMatchingStrategy(MatchingStrategies.LOOSE);
        modelMapper.getConfiguration().setSkipNullEnabled(true);

        modelMapper.emptyTypeMap(Organisation.class, RequestCompany.class).addMappings(mapper -> {
            mapper.map(src -> "DNB_CCDP", RequestCompany::addRegistersItem);
            mapper.<String>map(Organisation::getLegalRegistrationNumber, (dest, v) -> dest.getCompany().setCocNumber(v));
            mapper.<String>map(Organisation::getCountryOfResidence, (dest, v) -> dest.getCompany().setCountryCode(v));

            //Skipped fields
            mapper.skip(RequestCompany::setCallReference);
            mapper.skip(RequestCompany::setRegisters);
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setCustomerReference((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setGraydonCompanyId((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setYearOfFinancialStatement((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setCity((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setDecisionModelId((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setDunsNumber((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setStreet((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setOrderValue((Integer) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setDunsnumber((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setPostalCode((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setHouseNumber((Integer) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setRsinNumber((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setTradeName((String) o));
            mapper.skip((requestCompany, o) -> requestCompany.getCompany().setAccessCode((String) o));
        });

        modelMapper.validate();

        return modelMapper;
    }
}

// ===================== DNBProxyApplication =====================
@SpringBootApplication
@EnableElasticsearchRepositories(basePackages = {"com.bnp.pf.transformation.dnbproxy.repository", "com.bnp.pf.transformation.commons.api.applicationbuilder.repository"})
@ComponentScan({"com.bnp.pf.transformation.commons.api.config", "com.bnp.pf.transformation.dnbproxy"})
public class DNBProxyApplication {
    public static void main(String[] args) { SpringApplication.run(DNBProxyApplication.class, args); }
}
