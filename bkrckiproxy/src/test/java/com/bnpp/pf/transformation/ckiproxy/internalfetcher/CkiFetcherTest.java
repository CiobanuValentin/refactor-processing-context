package com.bnpp.pf.transformation.ckiproxy.internalfetcher;

import com.bnp.pf.transformation.commons.api.applicationbuilder.dto.CheckCkiPersonDto;
import com.bnp.pf.transformation.commons.api.generalproxyobs.builder.ProxyDtoBuilder;
import com.bnp.pf.transformation.commons.api.generalproxyobs.dto.GeneralProxyObsDto;
import com.bnpp.pf.transformation.ckiproxy.service.MappingService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Datele trimise catre Arval (scope bkr_cki_data, proprietatea "data"): cate un CheckCkiPersonDto pentru fiecare rand
 * salvat, in ordinea in care vin din baza (cel mai nou primul), serializate ca lista JSON.
 */
@ExtendWith(MockitoExtension.class)
class CkiFetcherTest {
    private static final String BUSINESS_KEY = "BK-001";
    private static final String FLOW_ID = "arvl-FLOW-1";

    @Mock
    private MappingService mappingService;
    @Mock
    private ProxyDtoBuilder proxyDtoBuilder;

    @InjectMocks
    private CkiFetcher ckiFetcher;

    @Test
    void getCkiData_shouldBuildOnePersonDtoForEachRow() {
        // mock-uri, ca sa fie distincte indiferent de equals-ul claselor
        GeneralProxyObsDto newest = mock(GeneralProxyObsDto.class);
        GeneralProxyObsDto oldest = mock(GeneralProxyObsDto.class);
        CheckCkiPersonDto newestPerson = mock(CheckCkiPersonDto.class);
        CheckCkiPersonDto oldestPerson = mock(CheckCkiPersonDto.class);
        when(mappingService.fetchCheckCkiRequestsAndResponses(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of(newest, oldest));
        when(proxyDtoBuilder.buildCheckCkiPersonDto(newest)).thenReturn(newestPerson);
        when(proxyDtoBuilder.buildCheckCkiPersonDto(oldest)).thenReturn(oldestPerson);

        List<CheckCkiPersonDto> actual = ckiFetcher.getCkiData(BUSINESS_KEY, FLOW_ID);

        assertThat(actual).hasSize(2);
        assertThat(actual.get(0)).isSameAs(newestPerson);
        assertThat(actual.get(1)).isSameAs(oldestPerson);
    }

    @Test
    void getCkiData_whenNothingSaved_shouldReturnEmptyList() {
        when(mappingService.fetchCheckCkiRequestsAndResponses(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of());

        assertThat(ckiFetcher.getCkiData(BUSINESS_KEY, FLOW_ID)).isEmpty();
        verifyNoInteractions(proxyDtoBuilder);
    }

    @Test
    void getCkiDataJson_shouldReturnJsonArrayWithOneElementForEachRow() throws Exception {
        when(mappingService.fetchCheckCkiRequestsAndResponses(BUSINESS_KEY, FLOW_ID))
                .thenReturn(List.of(new GeneralProxyObsDto(), new GeneralProxyObsDto()));
        when(proxyDtoBuilder.buildCheckCkiPersonDto(any(GeneralProxyObsDto.class))).thenAnswer(invocation -> new CheckCkiPersonDto());

        String json = ckiFetcher.getCkiDataJson(BUSINESS_KEY, FLOW_ID);

        JsonNode parsed = new ObjectMapper().readTree(json);
        assertThat(parsed.isArray()).isTrue();
        assertThat(parsed.size()).isEqualTo(2);
        // campurile null nu se scriu (ca JsonUtil din arvalnl)
        assertThat(json).doesNotContain("null");
    }

    @Test
    void getCkiDataJson_whenNothingSaved_shouldReturnEmptyJsonArray() {
        when(mappingService.fetchCheckCkiRequestsAndResponses(BUSINESS_KEY, FLOW_ID)).thenReturn(List.of());

        assertThat(ckiFetcher.getCkiDataJson(BUSINESS_KEY, FLOW_ID)).isEqualTo("[]");
    }

    @Test
    void getCkiDataJson_whenRowsCannotBeRead_shouldLetTheExceptionReachTheConsumer() {
        RuntimeException cause = new RuntimeException("db down");
        when(mappingService.fetchCheckCkiRequestsAndResponses(BUSINESS_KEY, FLOW_ID)).thenThrow(cause);

        assertThatThrownBy(() -> ckiFetcher.getCkiDataJson(BUSINESS_KEY, FLOW_ID)).isSameAs(cause);
    }
}
