package com.homihq.db2rest.jdbc.rest.meta.schema;

import com.homihq.db2rest.BaseIntegrationTest;
import com.homihq.db2rest.core.exception.InvalidTableException;
import com.homihq.db2rest.jdbc.JdbcManager;
import com.homihq.db2rest.rest.meta.schema.SchemaController;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;

import static com.homihq.db2rest.rest.RdbmsRestApi.VERSION;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.restdocs.mockmvc.RestDocumentationRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "db2rest.schema.enabled=false")
class SchemaControllerDisabledIntegrationTest extends BaseIntegrationTest {

    @MockBean
    JdbcManager jdbcManager;

    @Test
    void testSchemaControllerNotRegisteredWhenDisabled() throws Exception {
        assertTrue(applicationContext.getBeansOfType(SchemaController.class).isEmpty());

        when(jdbcManager.getTable(eq("1"), isNull(), eq("$schemas")))
                .thenThrow(new InvalidTableException("$schemas"));

        mockMvc.perform(get(VERSION + "/1/$schemas")
                        .contentType(APPLICATION_JSON)
                        .accept(APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Failed to parse RQL - Missing table $schemas"));

        verify(jdbcManager, never()).getDbMetaByDbId(anyString());
    }
}

