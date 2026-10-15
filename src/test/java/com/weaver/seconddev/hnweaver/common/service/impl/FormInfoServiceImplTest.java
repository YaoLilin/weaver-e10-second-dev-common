package com.weaver.seconddev.hnweaver.common.service.impl;

import com.weaver.seconddev.hnweaver.common.SqlExecuteClient;
import com.weaver.seconddev.hnweaver.common.bean.SqlExecuteResult;
import com.weaver.seconddev.hnweaver.common.constants.DatasourceGroupType;
import com.weaver.seconddev.hnweaver.common.domain.entity.FormEntity;
import com.weaver.seconddev.hnweaver.common.exception.SqlExecuteException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 表单信息查询测试，区分 SQL 执行失败和正常查询无数据。 */
class FormInfoServiceImplTest {
    private static final DatasourceGroupType GROUP = DatasourceGroupType.WEAVER_EBUILDER_FORM_SERVICE;
    private SqlExecuteClient client;
    private FormInfoServiceImpl service;

    @BeforeEach
    void setUp() {
        client = mock(SqlExecuteClient.class);
        service = new FormInfoServiceImpl(client);
    }

    @Test
    @DisplayName("SQL执行失败时四种查询均抛出具体异常并保留错误信息")
    void shouldThrowWhenSqlFails() {
        SqlExecuteResult result = new SqlExecuteResult();
        result.setSuccess(false);
        result.setMessage("数据库连接失败");
        stubResult(result);

        SqlExecuteException error = assertThrows(SqlExecuteException.class,
                () -> service.getFormByTableName(GROUP, "ur_cghttz", "tenant"));
        assertEquals("查询表单信息失败：数据库连接失败", error.getMessage());
        assertThrows(SqlExecuteException.class, () -> service.getFormByFormId(GROUP, 100L, "tenant"));
        assertThrows(SqlExecuteException.class, () -> service.getSubFormId(GROUP, "detail", null));
        assertThrows(SqlExecuteException.class, () -> service.getFormIdBySubFormName(GROUP, "detail", null));
    }

    @Test
    @DisplayName("SQL成功且无记录时四种查询仍返回空Optional")
    void shouldReturnEmptyWhenQueryHasNoRecords() {
        SqlExecuteResult result = new SqlExecuteResult();
        result.setSuccess(true);
        result.setRecords(Collections.emptyList());
        stubResult(result);

        assertFalse(service.getFormByTableName(GROUP, "ur_cghttz", "tenant").isPresent());
        assertFalse(service.getFormByFormId(GROUP, 100L, "tenant").isPresent());
        assertFalse(service.getSubFormId(GROUP, "detail", null).isPresent());
        assertFalse(service.getFormIdBySubFormName(GROUP, "detail", null).isPresent());
    }

    @Test
    @DisplayName("SQL成功且存在记录时正常转换表单和明细ID")
    void shouldReturnExistingRecord() {
        // key 是查询列名，value 是对应列的数据库值。
        Map<String, Object> record = new HashMap<>(4);
        record.put("ID", 100L);
        record.put("TARGET_ID", 200L);
        record.put("TABLE_NAME", "ur_cghttz");
        record.put("FORM_ID", 300L);
        SqlExecuteResult result = new SqlExecuteResult();
        result.setSuccess(true);
        result.setRecords(Collections.singletonList(record));
        stubResult(result);

        Optional<FormEntity> form = service.getFormByTableName(GROUP, "ur_cghttz", "tenant");
        assertTrue(form.isPresent());
        assertEquals(Long.valueOf(100L), form.get().getId());
        assertEquals("ur_cghttz", form.get().getTableName());
        assertEquals(Long.valueOf(200L), service.getFormByFormId(GROUP, 100L, null).get().getTargetId());
        assertEquals(Long.valueOf(100L), service.getSubFormId(GROUP, "detail", null).get());
        assertEquals(Long.valueOf(300L), service.getFormIdBySubFormName(GROUP, "detail", null).get());
    }

    private void stubResult(SqlExecuteResult result) {
        when(client.executeSql(eq(GROUP), anyString(), any(Object[].class))).thenReturn(result);
    }
}
