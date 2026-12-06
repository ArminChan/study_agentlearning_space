package com.cym.study.tool;

import java.util.List;
import java.util.Optional;

import com.cym.study.CaseMaterialQuery;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class DemoCaseToolsTest {
    private CaseMaterialQuery query;
    private DemoCaseTools tools;

    @BeforeEach
    void setUp() {
        query = mock(CaseMaterialQuery.class);
        tools = new DemoCaseTools(query);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "abc", "CASE-1"})
    void rejectsInvalidCaseIdWithoutQueryingDatabase(String caseId) {
        assertThat(tools.lookupDemoCase(caseId)).startsWith("INVALID_ARGUMENT：");
        verifyNoInteractions(query);
    }

    @Test
    void returnsMaterialsFromQueryInsteadOfFixedDemoData() {
        when(query.findProvidedMaterials("CASE-005"))
                .thenReturn(Optional.of(List.of("MAT_A", "MAT_C")));

        String result = tools.lookupDemoCase("CASE-005");

        assertThat(result).startsWith("FOUND：").contains("CASE-005", "[MAT_A, MAT_C]");
        verify(query).findProvidedMaterials("CASE-005");
    }

    @Test
    void returnsFoundWithEmptyMaterialsForAccessibleCase() {
        when(query.findProvidedMaterials("CASE-006")).thenReturn(Optional.of(List.of()));

        assertThat(tools.lookupDemoCase("CASE-006"))
                .startsWith("FOUND：").contains("CASE-006", "[]", "暂无登记材料");
    }

    @ParameterizedTest
    @ValueSource(strings = {"CASE-007", "CASE-999"})
    void doesNotDiscloseMaterialsForInaccessibleOrMissingCase(String caseId) {
        when(query.findProvidedMaterials(caseId)).thenReturn(Optional.empty());

        assertThat(tools.lookupDemoCase(caseId))
                .startsWith("NOT_FOUND：").doesNotContain("MAT_A", "MAT_C");
    }

    @Test
    void doesNotConvertDatabaseFailureIntoMissingCase() {
        var failure = new IllegalStateException("模拟数据库不可用");
        when(query.findProvidedMaterials("CASE-001")).thenThrow(failure);

        assertThatThrownBy(() -> tools.lookupDemoCase("CASE-001")).isSameAs(failure);
    }
}
