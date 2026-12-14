// REFERINTA - legacy sedproxy master, transcris din poza din 14.12. Importurile nu erau vizibile.
package com.bnp.pf.transformation.sedproxy.dto;

@Getter
@Setter
@Document(indexName = "sed_data_checkexpertise")
public class CheckExpertiseDto {
    @Id
    private String requestId;
    private String flowId;
    private String businessKey;
    private Expertise request;
    private ExpertiseReturn response;
    private ErrorHandler errors;
    private LocalDateTime time;
}
