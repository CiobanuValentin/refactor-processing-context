# Cloud sedproxy (branch `arval-process-context`): DTO-uri, entități, repository-uri, mapări (poze din 16.12)

## `dto/restdto/request`

```java
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor @ToString
public class ExpertiseData {
    private ExpertiseInformation expertiseInformation;
    private List<MapItem> headerMap;
    private List<MapItem> dataMap;

    public List<MapItem> getDataMap()   { if (dataMap == null)   { dataMap = new ArrayList<>(); }   return this.dataMap; }
    public List<MapItem> getHeaderMap() { if (headerMap == null) { headerMap = new ArrayList<>(); } return this.headerMap; }
}

@Getter @Setter @Builder @ToString
public class ExpertiseInformation {
    private String callId;
    private String expertiseName;
    private String country;
    private String application;
    private String organisation;
    private String businessunit;
    private String currency;
    private String timeStamp;
}

@Getter @Setter @Builder @ToString
public class MapItem {
    private String key;
    private String value;
}
```

`ExpertiseInformation` și `MapItem` au doar `@Builder`, fără `@NoArgsConstructor` vizibil (importurile lui `MapItem` și `ExpertiseReturn` erau pliate; pot avea adnotări Jackson).

## `dto/restdto/response`

```java
@Getter @Setter @Builder @ToString
public class ExpertiseReturn {
    private ExpertiseInformation expertiseInformation;
    private boolean error;
    private String errorMessage;
    private List<MapItem> responseMap;

    public List<MapItem> getResponseMap() { if (responseMap == null) { responseMap = new ArrayList<>(); } return this.responseMap; }
}
```

## `dto/BnpOutputMessageDto`

```java
@Getter @Setter @Builder @ToString @NoArgsConstructor @AllArgsConstructor
public class BnpOutputMessageDto {
    private Integer id;
    private String businessKey;
    private String channel;
    private String scoringResultJson;
    private boolean sendErrorAsResponse;
    private boolean hasError;
    private String errorMessage;
    private String errorCode;
    private String errorData;
}
```

## `entity`

```java
@Getter @Setter @ToString @Builder @NoArgsConstructor @AllArgsConstructor
@Entity
@Table(name = "BNP_OUTPUT_MESSAGE")
public class BnpOutputMessageEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "bnp_output_message_gen")
    @SequenceGenerator(name = "bnp_output_message_gen", sequenceName = "bnp_output_message_seq")
    private Integer id;
    @Column(name = "BUSINESS_KEY")                                              private String businessKey;
    @Column(name = "CHANNEL")                                                   private String channel;
    @Column(name = "SCORING_RESULT_JSON", length = 100000)                      private String scoringResultJson;
    @Column(name = "SEND_ERROR_AS_RESPONSE", columnDefinition = "boolean default false") private Boolean sendErrorAsResponse;
    @Column(name = "HAS_ERROR", columnDefinition = "boolean default false")     private Boolean hasError;
    @Column(name = "ERROR_MESSAGE")                                             private String errorMessage;
    @Column(name = "ERROR_CODE")                                                private String errorCode;
    @Column(name = "ERROR_DATA")                                                private String errorData;
}

@Getter @Setter @ToString @Builder @NoArgsConstructor @AllArgsConstructor
@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "CHECK_EXPERTISE")
public class CheckExpertiseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "check_expertise_gen")
    @SequenceGenerator(name = "check_expertise_gen", sequenceName = "check_expertise_seq")
    private Integer id;
    @Column(name = "FLOW_ID")                                   private String flowId;
    @CreatedDate @Column(name = "CREATION")                     private LocalDateTime creation;
    @Column(name = "BUSINESS_KEY")                              private String businessKey;
    @Column(name = "EXPERTISE_REQUEST_JSON", length = 100000)   private String expertiseRequestJson;
    @Column(name = "EXPERTISE_RETURN_JSON", length = 100000)    private String expertiseReturnJson;
    @Column(name = "ERROR_HANDLER_JSON", length = 100000)       private String errorHandlerJson;
}
```

## `repository`

```java
@Repository public interface BnpOutputMessageRepository extends JpaRepository<BnpOutputMessageEntity, Integer> { }
@Repository public interface CheckExpertiseRepository extends JpaRepository<CheckExpertiseEntity, Integer> { }
```

Fără metode proprii: nu există nicio căutare după `businessKey` + `flowId` (de adăugat pentru `data` către Arval).

## `config/proxy/BKREVAMapperConfig` (celelalte 6 sunt la fel)

```java
@Configuration
public class BKREVAMapperConfig {
    @Bean
    public BKREVAMapper createBKREVAMapper() { return new BKREVAMapper(); }
}
```

## `config/MappingConfig`

```java
@Bean
public ModelMapper createModelMapper() {
    ModelMapper modelMapper = new ModelMapper();

    modelMapper.getConfiguration().setMatchingStrategy(MatchingStrategies.LOOSE);
    modelMapper.getConfiguration().setSkipNullEnabled(true);

    modelMapper.emptyTypeMap(CheckExpertiseEntity.class, GeneralProxyObsDto.class).addMappings(MappingConfig::mapCheckExpertise);
    modelMapper.emptyTypeMap(BnpOutputMessageDto.class, BnpOutputMessageEntity.class).addMappings(MappingConfig::mapBnpOutputMessage);

    modelMapper.validate();

    return modelMapper;
}
```

- `mapCheckExpertise` (entitate → `GeneralProxyObsDto`): `id`, `flowId`, `creation`, `businessKey`, `errorHandlerJson`, `expertiseRequestJson`, `expertiseReturnJson`; restul câmpurilor din `GeneralProxyObsDto` sunt `skip` (dnb, cki, rat, scal, rvdr, eva, vis).
- `mapBnpOutputMessage` (dto → entitate): `id`, `businessKey`, `channel`, `scoringResultJson`, `sendErrorAsResponse`, `hasError`, `errorMessage`, `errorCode`, `errorData`.
- Sensul `GeneralProxyObsDto` → `CheckExpertiseEntity` (folosit la salvare) nu are type map explicit; merge pe maparea implicită.

## Common: `applicationbuilder/dto/CheckSedExpertiseDto` (branch `arval-refactor-last`)

```java
@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class CheckSedExpertiseDto extends RequestAndResponseBase {   // "no usages" in common
    private Expertise request;
    private ExpertiseReturn response;
}
```

`ProxyDtoBuilder.buildCheckSedExpertiseDto` **nu există** în common (confirmat de Valentin, 16.12). Importurile erau pliate: nu se vede din ce pachet vin `Expertise` și `ExpertiseReturn` (cel mai probabil clasele generate din WSDL-ul DES, `desservicev1`, nu DTO-urile REST din sed).
