// Cloud bkrckiproxy (branch arval), dto/CheckCkiRequestAndResponseDto - transcris din poza din 09.12.
package com.bnpp.pf.transformation.ckiproxy.dto;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class CheckCkiRequestAndResponseDto {
    private Integer id;
    private String flowId;
    private LocalDateTime creation;
    private String businessKey;
    private String singleBkrRequestJson;
    private String singleBkrResponseJson;
    private String errorHandlerJson;
}
