package com.weaver.seconddev.hnweaver.common.esb.action;

import com.weaver.common.base.entity.result.WeaResult;
import com.weaver.file.ud.api.FileDownloadService;
import com.weaver.seconddev.hnweaver.common.esb.service.SaveAttachmentService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 验证动作流参数转换、返回数据和失败反馈。 */
class SaveAttachmentActionTest {
    @Test
    @DisplayName("Action收到空数组或全部为空的ID时返回成功及空路径集合")
    void shouldSucceedForEmptyFileIds() {
        FileDownloadService download = mock(FileDownloadService.class);
        SaveAttachmentAction action = new SaveAttachmentAction(new SaveAttachmentService(download));
        for (java.util.List<String> ids : Arrays.asList(Collections.<String>emptyList(),
                Arrays.asList(null, "", " ", "\t"))) {
            Map<String, Object> input = params();
            input.put("fileIds", ids);

            WeaResult<Map<String, Object>> result = action.execute(input);

            assertTrue(result.isStatus(), result.getMsg());
            assertEquals(true, result.getData().get("success"));
            assertEquals(Collections.emptyList(), result.getData().get("savedPaths"));
        }
        verifyNoInteractions(download);
    }

    @Test
    @DisplayName("附件字符串ID集合及目录传入服务并返回实际保存路径")
    void shouldConvertParametersAndReturnPaths() throws Exception {
        SaveAttachmentService service = mock(SaveAttachmentService.class);
        when(service.save(any())).thenReturn(Collections.singletonList("/files/合同(1).pdf"));
        WeaResult<Map<String, Object>> result = new SaveAttachmentAction(service).execute(params());
        assertTrue(result.isStatus(), result.getMsg());
        assertEquals(Collections.singletonList("/files/合同(1).pdf"), result.getData().get("savedPaths"));
        ArgumentCaptor<SaveAttachmentParam> captor = ArgumentCaptor.forClass(SaveAttachmentParam.class);
        verify(service).save(captor.capture());
        assertEquals(Arrays.asList("1234567890123456789", "2"), captor.getValue().getFileIds());
        assertEquals("/files", captor.getValue().getTargetPath());
        assertNull(captor.getValue().getDuplicateRule());
    }

    @Test
    @DisplayName("覆盖和重命名规则通过Action输入正确传递到保存服务")
    void shouldPassDuplicateRules() throws Exception {
        for (String rule : new String[]{"OVERWRITE", "RENAME"}) {
            SaveAttachmentService service = mock(SaveAttachmentService.class);
            when(service.save(any())).thenReturn(Collections.singletonList("/files/合同.pdf"));
            Map<String, Object> input = params();
            input.put("duplicateRule", rule);

            assertTrue(new SaveAttachmentAction(service).execute(input).isStatus());

            ArgumentCaptor<SaveAttachmentParam> captor = ArgumentCaptor.forClass(SaveAttachmentParam.class);
            verify(service).save(captor.capture());
            assertEquals(rule, captor.getValue().getDuplicateRule());
        }
    }

    @Test
    @DisplayName("下载保存失败时返回失败状态和错误信息")
    void shouldReportFailure() throws Exception {
        SaveAttachmentService service = mock(SaveAttachmentService.class);
        when(service.save(any())).thenThrow(new IOException("磁盘写入失败"));
        WeaResult<Map<String, Object>> result = new SaveAttachmentAction(service).execute(params());
        assertFalse(result.isStatus());
        assertEquals(false, result.getData().get("success"));
        assertTrue(result.getMsg().contains("磁盘写入失败"));
    }

    @Test
    @DisplayName("必填参数缺失时不调用保存服务")
    void shouldRejectMissingParameters() {
        SaveAttachmentService service = mock(SaveAttachmentService.class);
        SaveAttachmentAction action = new SaveAttachmentAction(service);
        assertFalse(action.execute(null).isStatus());
        for (String key : new String[]{"fileIds", "targetPath"}) {
            Map<String, Object> input = params();
            input.remove(key);
            assertFalse(action.execute(input).isStatus());
        }
        verifyNoInteractions(service);
    }

    private Map<String, Object> params() {
        // key 为Action输入字段名，value 为附件ID集合或目标目录。
        Map<String, Object> params = new HashMap<>(2);
        params.put("fileIds", Arrays.asList("1234567890123456789", "2"));
        params.put("targetPath", "/files");
        return params;
    }
}
