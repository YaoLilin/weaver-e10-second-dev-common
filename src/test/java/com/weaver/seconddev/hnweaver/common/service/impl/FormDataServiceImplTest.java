package com.weaver.seconddev.hnweaver.common.service.impl;

import com.weaver.seconddev.hnweaver.common.SqlExecuteClient;
import com.weaver.seconddev.hnweaver.common.bean.SqlExecuteResult;
import com.weaver.seconddev.hnweaver.common.constants.DatasourceGroupType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 验证动态 SQL 标识符在访问数据库前被校验，数据值继续参数化。 */
class FormDataServiceImplTest {
    private static final DatasourceGroupType GROUP = DatasourceGroupType.WEAVER_EBUILDER_FORM_SERVICE;

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"name FROM other_table", "name;DELETE", "name--", "name/*x*/", "a.b", "a,b",
            "name = ?", "1name", " name", "name\n", "name\u0000", "`name`", "名称"})
    @DisplayName("三个入口均拒绝非法表名与字段名且不执行SQL")
    void shouldRejectInvalidIdentifiers(String identifier) {
        SqlExecuteClient client = mock(SqlExecuteClient.class);
        FormDataServiceImpl service = new FormDataServiceImpl(client);
        assertThrows(IllegalArgumentException.class, () -> service.getFieldValue(GROUP, identifier, "field", 1L));
        assertThrows(IllegalArgumentException.class, () -> service.getFieldValue(GROUP, "form", identifier, 1L));
        assertThrows(IllegalArgumentException.class, () -> service.updateFieldValue(GROUP, identifier, "field", "v", 1L));
        assertThrows(IllegalArgumentException.class, () -> service.updateFieldValue(GROUP, "form", identifier, "v", 1L));
        assertThrows(IllegalArgumentException.class, () -> service.checkFieldValueExists(GROUP, identifier, "field", "v"));
        assertThrows(IllegalArgumentException.class, () -> service.checkFieldValueExists(GROUP, "form", identifier, "v"));
        verifyNoInteractions(client);
    }

    @Test
    @DisplayName("合法标识符保持原有SQL且特殊字符值作为绑定参数")
    void shouldBindValues() {
        SqlExecuteClient client = mock(SqlExecuteClient.class);
        FormDataServiceImpl service = new FormDataServiceImpl(client);
        SqlExecuteResult result = new SqlExecuteResult();
        result.setSuccess(true);
        result.setRecords(Collections.singletonList(Collections.singletonMap("Field_1", "value")));
        when(client.executeSql(GROUP, "SELECT Field_1 FROM Form_1 WHERE id = ?", 1L)).thenReturn(result);
        assertEquals("value", service.getFieldValue(GROUP, "Form_1", "Field_1", 1L));
        String value = "a'b;--";
        when(client.executeSql(GROUP, "UPDATE Form_1 SET Field_1 = ? WHERE id = ?", value, 1L)).thenReturn(result);
        assertTrue(service.updateFieldValue(GROUP, "Form_1", "Field_1", value, 1L));
        result.setRecords(Collections.singletonList(Collections.singletonMap("cnt", "1")));
        when(client.executeSql(GROUP, "SELECT COUNT(*) as cnt FROM Form_1 WHERE Field_1 = ?", value)).thenReturn(result);
        assertTrue(service.checkFieldValueExists(GROUP, "Form_1", "Field_1", value));
        verify(client).executeSql(GROUP, "UPDATE Form_1 SET Field_1 = ? WHERE id = ?", value, 1L);
        verify(client).executeSql(GROUP, "SELECT COUNT(*) as cnt FROM Form_1 WHERE Field_1 = ?", value);
    }
}
