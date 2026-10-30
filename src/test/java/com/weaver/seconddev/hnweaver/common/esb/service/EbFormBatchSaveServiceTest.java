package com.weaver.seconddev.hnweaver.common.esb.service;

import com.weaver.common.form.dto.enums.DataUpdatePolicy;
import com.weaver.ebuilder.form.client.entity.data.EBDataReqOperation;
import com.weaver.ebuilder.form.client.entity.data.EBDataUpdateType;
import com.weaver.seconddev.hnweaver.common.EbFormDataChangeClient;
import com.weaver.seconddev.hnweaver.common.bean.FormData;
import com.weaver.seconddev.hnweaver.common.bean.ResultAndMsg;
import com.weaver.seconddev.hnweaver.common.constants.DatasourceGroupType;
import com.weaver.seconddev.hnweaver.common.constants.DetailUpdateType;
import com.weaver.seconddev.hnweaver.common.domain.entity.FormEntity;
import com.weaver.seconddev.hnweaver.common.domain.entity.FormFieldEntity;
import com.weaver.seconddev.hnweaver.common.esb.action.EbFormBatchSaveParam;
import com.weaver.seconddev.hnweaver.common.service.FieldInfoService;
import com.weaver.seconddev.hnweaver.common.service.FormInfoService;
import com.weaver.teams.domain.user.SimpleEmployee;
import com.weaver.workflow.common.cfg.org.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** 隔离平台接口，验证租户范围、分批策略、模式差异和失败停止行为。 */
class EbFormBatchSaveServiceTest {
    private final FormInfoService formInfo = mock(FormInfoService.class);
    private final FieldInfoService fieldInfo = mock(FieldInfoService.class);
    private final EbFormDataChangeClient client = mock(EbFormDataChangeClient.class);
    private final UserService users = mock(UserService.class);
    private final SimpleEmployee user = mock(SimpleEmployee.class);
    private final EbFormBatchSaveService service = new EbFormBatchSaveService(formInfo, fieldInfo, client,
            users, new EbFormBatchDataMapper());

    @BeforeEach
    void setUp() {
        when(users.getSimpleEmployeeById(123L)).thenReturn(user);
        when(user.getTenantKey()).thenReturn("tenant-test");
        FormEntity form = new FormEntity();
        form.setId(100L);
        when(formInfo.getFormByTableName(DatasourceGroupType.WEAVER_EBUILDER_FORM_SERVICE,
                "eb_customer", "tenant-test")).thenReturn(Optional.of(form));
        FormFieldEntity field = new FormFieldEntity();
        field.setId(501L);
        field.setDataKey("name");
        when(fieldInfo.getFieldsByFormId(DatasourceGroupType.WEAVER_EBUILDER_FORM_SERVICE, 100L))
                .thenReturn(Collections.singletonList(field));
        when(client.batchInsert(anyList(), eq(100L), same(user))).thenReturn(new ResultAndMsg(true, "成功"));
        when(client.batchUpdate(anyList(), eq(100L), any(), eq(DetailUpdateType.UPDATE), same(user)))
                .thenReturn(new ResultAndMsg(true, "成功"));
    }

    @Test
    @DisplayName("纯插入将超过1000条数据分批提交且不调用更新接口")
    void shouldSplitInsertIntoBatches() {
        List<Integer> sizes = new ArrayList<>();
        when(client.batchInsert(anyList(), eq(100L), same(user))).thenAnswer(call -> {
            sizes.add(((List<FormData>) call.getArgument(0)).size());
            return new ResultAndMsg(true, "成功");
        });

        service.save(params("insert", 2001));

        assertEquals(Arrays.asList(1000, 1000, 1), sizes);
        verify(client, never()).batchUpdate(anyList(), anyLong(), any(), any(), any());
        verify(formInfo).getFormByTableName(DatasourceGroupType.WEAVER_EBUILDER_FORM_SERVICE,
                "eb_customer", "tenant-test");
        verify(users).getSimpleEmployeeById(123L);
    }

    @Test
    @DisplayName("纯更新按多个字段匹配且不允许未匹配时新增")
    void shouldUpdateWithoutInsertingMissingRows() {
        service.save(params("update", 2));

        EBDataReqOperation operation = capturedOperation();
        assertFalse(operation.getMainData().getNeedAdd());
        assertEquals(Arrays.asList("501", "id"), operation.getMainData().getUpdateFieldIds());
        assertEquals(EBDataUpdateType.updatePolicy, operation.getUpdateType());
        assertEquals(DataUpdatePolicy.ALL, operation.getMainData().getUpdatePolicy());
        assertFalse(operation.getAsyncPostProcess());
        verify(client, never()).batchInsert(anyList(), anyLong(), any());
    }

    @Test
    @DisplayName("更新或插入模式使用平台未匹配新增策略")
    void shouldEnableInsertForMissingRows() {
        service.save(params("updateOrInsert", 1));

        assertTrue(capturedOperation().getMainData().getNeedAdd());
        verify(client, never()).batchInsert(anyList(), anyLong(), any());
    }

    @Test
    @DisplayName("更新数据超过1000条时同样按批量接口上限分批")
    void shouldSplitUpdateIntoBatches() {
        List<Integer> sizes = new ArrayList<>();
        when(client.batchUpdate(anyList(), eq(100L), any(), eq(DetailUpdateType.UPDATE), same(user)))
                .thenAnswer(call -> {
                    sizes.add(((List<FormData>) call.getArgument(0)).size());
                    return new ResultAndMsg(true, "成功");
                });
        service.save(params("update", 1001));
        assertEquals(Arrays.asList(1000, 1), sizes);
    }

    @Test
    @DisplayName("中间批次失败立即停止并报告已成功提交的输入行数")
    void shouldStopAfterFailedBatch() {
        when(client.batchInsert(anyList(), eq(100L), same(user)))
                .thenReturn(new ResultAndMsg(true, "成功"), new ResultAndMsg(false, "字段校验失败"));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.save(params("insert", 2001)));

        assertTrue(error.getMessage().contains("第2批失败，此前1000条输入已提交成功"));
        assertTrue(error.getMessage().contains("字段校验失败"));
        verify(client, times(2)).batchInsert(anyList(), eq(100L), same(user));
    }

    @Test
    @DisplayName("RPC异常和空结果均视为失败且不自动重试")
    void shouldRejectRpcFailures() {
        when(client.batchInsert(anyList(), eq(100L), same(user)))
                .thenThrow(new IllegalStateException("RPC失败")).thenReturn(null);
        IllegalStateException exception = assertThrows(IllegalStateException.class,
                () -> service.save(params("insert", 1)));
        assertNotNull(exception.getCause());
        assertTrue(exception.getMessage().contains("RPC失败"));
        assertThrows(IllegalStateException.class, () -> service.save(params("insert", 1)));
        verify(client, times(2)).batchInsert(anyList(), eq(100L), same(user));
    }

    @Test
    @DisplayName("最后一行缺少条件时首批数据也不写入")
    void shouldValidateAllRowsBeforeWriting() {
        EbFormBatchSaveParam params = params("update", 1001);
        params.getData().set(1000, Collections.singletonMap("sourceName", "缺少主键"));

        assertThrows(IllegalArgumentException.class, () -> service.save(params));

        verifyNoInteractions(client);
    }

    @Test
    @DisplayName("空数组不访问表单或用户接口")
    void shouldSkipEmptyData() {
        service.save(params("insert", 0));
        verifyNoInteractions(client, formInfo, fieldInfo, users);
    }

    @Test
    @DisplayName("操作用户或租户信息缺失时拒绝写入")
    void shouldRequireUserAndTenant() {
        when(users.getSimpleEmployeeById(123L)).thenReturn(null);
        assertThrows(IllegalArgumentException.class, () -> service.save(params("insert", 1)));
        when(users.getSimpleEmployeeById(123L)).thenReturn(user);
        when(user.getTenantKey()).thenReturn("");
        assertThrows(IllegalStateException.class, () -> service.save(params("insert", 1)));
        verifyNoInteractions(formInfo, fieldInfo, client);
    }

    @Test
    @DisplayName("传入不同操作用户时使用该员工及其租户执行批量写入")
    void shouldUseSpecifiedOperatorAndTenant() {
        SimpleEmployee selectedUser = mock(SimpleEmployee.class);
        when(selectedUser.getTenantKey()).thenReturn("selected-tenant");
        when(users.getSimpleEmployeeById(456L)).thenReturn(selectedUser);
        FormEntity form = new FormEntity();
        form.setId(100L);
        when(formInfo.getFormByTableName(DatasourceGroupType.WEAVER_EBUILDER_FORM_SERVICE,
                "eb_customer", "selected-tenant")).thenReturn(Optional.of(form));
        when(client.batchInsert(anyList(), eq(100L), same(selectedUser))).thenReturn(new ResultAndMsg(true, "成功"));
        EbFormBatchSaveParam params = params("insert", 1);
        params.setUserId("456");

        service.save(params);

        verify(users).getSimpleEmployeeById(456L);
        verify(users, never()).getSimpleEmployeeById(123L);
        verify(client).batchInsert(anyList(), eq(100L), same(selectedUser));
    }

    @Test
    @DisplayName("当前租户找不到表单或映射到明细字段时拒绝写入")
    void shouldRejectMissingFormAndDetailField() {
        when(formInfo.getFormByTableName(any(), anyString(), anyString())).thenReturn(Optional.empty());
        assertThrows(IllegalArgumentException.class, () -> service.save(params("insert", 1)));
        verifyNoInteractions(client);
        FormEntity form = new FormEntity();
        form.setId(100L);
        when(formInfo.getFormByTableName(any(), anyString(), anyString())).thenReturn(Optional.of(form));
        FormFieldEntity detail = new FormFieldEntity();
        detail.setId(501L);
        detail.setDataKey("name");
        detail.setSubFormId(200L);
        when(fieldInfo.getFieldsByFormId(any(), eq(100L))).thenReturn(Collections.singletonList(detail));
        assertThrows(IllegalArgumentException.class, () -> service.save(params("insert", 1)));
        verifyNoInteractions(client);
    }

    private EBDataReqOperation capturedOperation() {
        ArgumentCaptor<EBDataReqOperation> captured = ArgumentCaptor.forClass(EBDataReqOperation.class);
        verify(client).batchUpdate(anyList(), eq(100L), captured.capture(), eq(DetailUpdateType.UPDATE), same(user));
        return captured.getValue();
    }

    private EbFormBatchSaveParam params(String mode, int count) {
        EbFormBatchSaveParam params = new EbFormBatchSaveParam();
        params.setUserId("123");
        params.setFormName("eb_customer");
        params.setUpdateMode(mode);
        // key为输入字段名，value为目标dataKey；行数据Map的value为对应输入值。
        Map<String, String> mapping = new java.util.LinkedHashMap<>(2);
        mapping.put("sourceName", "name");
        mapping.put("sourceId", "id");
        params.setFieldMap(mapping);
        params.setCondition("name,id");
        List<Map<String, Object>> data = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            Map<String, Object> row = new java.util.LinkedHashMap<>(2);
            row.put("sourceName", "客户" + index);
            row.put("sourceId", String.valueOf(index + 1));
            data.add(row);
        }
        params.setData(data);
        return params;
    }
}
