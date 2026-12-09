// Cloud bkrckiproxy (branch arval), entity/CheckCkiRequestAndResponseEntity - transcris din poza din 09.12.
// Adnotarile Lombok de pe clasa nu se vedeau. FLOW_ID nu are unique (spre deosebire de entitatile din eva).
package com.bnpp.pf.transformation.ckiproxy.entity;

@Entity
@EntityListeners(AuditingEntityListener.class)
@Table(name = "CHECK_CKI_REQUEST_AND_RESPONSE")
public class CheckCkiRequestAndResponseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "check_cki_request_and_response_gen")
    @SequenceGenerator(name = "check_cki_request_and_response_gen", sequenceName = "check_cki_request_and_response_seq")
    private Integer id;

    @Column(name = "FLOW_ID")
    private String flowId;

    @CreatedDate
    @Column(name = "CREATION")
    private LocalDateTime creation;

    @Column(name = "BUSINESS_KEY")
    private String businessKey;

    @Column(name = "SINGLE_BKR_REQUEST_JSON", length = 100000)
    private String singleBkrRequestJson;

    @Column(name = "SINGLE_BKR_RESPONSE_JSON", length = 100000)
    private String singleBkrResponseJson;

    @Column(name = "ERROR_HANDLER_JSON", length = 100000)
    private String errorHandlerJson;
}
