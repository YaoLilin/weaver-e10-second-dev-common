package com.weaver.seconddev.hnweaver.common.esb.action;

import com.weaver.common.base.entity.result.WeaResult;
import com.weaver.seconddev.hnweaver.common.esb.service.EbFormBatchSaveService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** 验证动作流参数反序列化、必填校验和批量操作结果返回。 */
class EbFormBatchSaveActionTest {
    @Test
    @DisplayName("动作流JSON字符串参数正确解析并返回成功状态")
    void shouldParseJsonParameters() {
        EbFormBatchSaveService service = mock(EbFormBatchSaveService.class);
        EbFormBatchSaveAction action = new EbFormBatchSaveAction(service);

        WeaResult<Map<String, Object>> result = action.execute(params());

        assertTrue(result.isStatus(), result.getMsg());
        assertEquals(true, result.getData().get("success"));
        ArgumentCaptor<EbFormBatchSaveParam> captured = ArgumentCaptor.forClass(EbFormBatchSaveParam.class);
        verify(service).save(captured.capture());
        assertEquals("eb_customer", captured.getValue().getFormName());
        assertEquals("9223372036854775806", captured.getValue().getUserId());
        assertEquals("name", captured.getValue().getFieldMap().get("sourceName"));
        assertEquals("name,id", captured.getValue().getCondition());
        assertEquals("客户甲", captured.getValue().getData().get(0).get("sourceName"));
        assertEquals(EbFormBatchSaveParam.class, action.getParamType());
    }

    @Test
    @DisplayName("平台批量操作失败时返回失败信息且success为false")
    void shouldReturnFailureMessage() {
        EbFormBatchSaveService service = mock(EbFormBatchSaveService.class);
        doThrow(new IllegalStateException("第2批失败，此前1000条输入已提交成功"))
                .when(service).save(any());

        WeaResult<Map<String, Object>> result = new EbFormBatchSaveAction(service).execute(params());

        assertFalse(result.isStatus());
        assertEquals(false, result.getData().get("success"));
        assertTrue(result.getMsg().contains("此前1000条"));
    }

    @Test
    @DisplayName("缺少必填参数或输入为空时不调用批量服务")
    void shouldRejectMissingRequiredInput() {
        EbFormBatchSaveService service = mock(EbFormBatchSaveService.class);
        EbFormBatchSaveAction action = new EbFormBatchSaveAction(service);
        for (String field : new String[]{"userId", "formName", "data", "fieldMap", "updateMode"}) {
            Map<String, Object> input = params();
            input.remove(field);
            assertFalse(action.execute(input).isStatus(), field);
        }
        assertFalse(action.execute(null).isStatus());
        verifyNoInteractions(service);
    }

    private Map<String, Object> params() {
        // key为Action参数名，value为动作流传入的参数值（集合支持JSON字符串）。
        Map<String, Object> params = new HashMap<>(6);
        params.put("userId", "9223372036854775806");
        params.put("formName", "eb_customer");
        params.put("data", "[{\"sourceName\":\"客户甲\"}]");
        params.put("fieldMap", "{\"sourceName\":\"name\"}");
        params.put("condition", "name,id");
        params.put("updateMode", "updateOrInsert");
        return params;
    }
}
