// REFERINTA - cod existent (cloud, bkrevaproxy, branch feature/proxy-refactorization-2.0), transcris din pozele din 02.12.
// Nu se compileaza si poate contine erori de transcriere. Importurile nu erau vizibile.
package com.bnp.pf.transformation.evaproxy.controller;

@ExtendWith(MockitoExtension.class)
class BkrEvaControllerTest {
    @Mock
    private MappingService mappingService;
    @InjectMocks
    private BkrEvaController bkrEvaController;

    @Test
    void getCheckEva_shouldReturnDto_whenCalledWithValidParams() {
        String businessKey = "BK-123";
        String flowId = "FL-456";
        GeneralProxyObsDto checkEvaDto = new GeneralProxyObsDto();

        when(mappingService.fetchCheckEvaPerson(businessKey, flowId)).thenReturn(checkEvaDto);

        GeneralProxyObsDto result = bkrEvaController.getEvaPerson(businessKey, flowId);

        assertNotNull(result);
        assertEquals(checkEvaDto, result);
        verify(mappingService, times(1)).fetchCheckEvaPerson(businessKey, flowId);
    }

    @Test
    void getCheckEva_shouldReturnNull_whenServiceReturnsNull() {
        when(mappingService.fetchCheckEvaPerson(any(), any())).thenReturn(null);

        GeneralProxyObsDto result = bkrEvaController.getEvaPerson(any(), any());
        assertNull(result);
        verify(mappingService, times(1)).fetchCheckEvaPerson(any(), any());
    }

    // getCheckEvaCompany_shouldReturnDto_whenCalledWithValidParams si
    // getCheckEvaCompany_shouldReturnNull_whenServiceReturnsNull: identice, cu fetchCheckEvaCompany / getEvaCompany.
}
