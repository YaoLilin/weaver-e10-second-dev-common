package com.weaver.seconddev.hnweaver.common.esb.action;

import com.alibaba.fastjson.JSON;
import com.weaver.common.base.entity.result.WeaResult;
import com.weaver.seconddev.hnweaver.common.AbstractEsbAction;
import com.weaver.seconddev.hnweaver.common.esb.service.FtpFileUploadService;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** FTP上传Action测试，验证返回字段、参数转换和密码保护。 */
class FtpFileUploadActionTest {
    @Test
    @DisplayName("Action返回字符串fileId且密码正常传递但不参与参数对象日志序列化")
    void shouldReturnFileIdWithoutExposingPassword() throws Exception {
        FtpFileUploadService service = mock(FtpFileUploadService.class);
        when(service.upload(any())).thenReturn("1234567890123456789");
        FtpFileUploadAction action = new FtpFileUploadAction(service);

        assertEquals(FtpFileUploadParam.class, action.getParamType());
        WeaResult<Map<String, Object>> result = action.execute(params());

        assertTrue(result.isStatus(), result.getMsg());
        assertEquals(true, result.getData().get("success"));
        assertEquals("1234567890123456789", result.getData().get("fileId"));
        ArgumentCaptor<FtpFileUploadParam> captured = ArgumentCaptor.forClass(FtpFileUploadParam.class);
        verify(service).upload(captured.capture());
        assertEquals("test-password", captured.getValue().getPassword());
        assertEquals(123L, captured.getValue().getUserId());
        assertFalse(captured.getValue().toString().contains("test-password"));
        assertFalse(JSON.toJSONString(captured.getValue()).contains("test-password"));
    }

    @Test
    @DisplayName("下载或上传异常时返回失败状态且不返回文件ID")
    void shouldReturnFailureWhenTransferFails() throws Exception {
        FtpFileUploadService service = mock(FtpFileUploadService.class);
        when(service.upload(any())).thenThrow(new IOException("连接失败"));

        WeaResult<Map<String, Object>> result = new FtpFileUploadAction(service).execute(params());

        assertFalse(result.isStatus());
        assertEquals(false, result.getData().get("success"));
        assertFalse(result.getData().containsKey("fileId"));
    }

    @Test
    @DisplayName("参数为空或用户ID格式错误时返回失败且不调用上传")
    void shouldRejectInvalidInput() {
        FtpFileUploadService service = mock(FtpFileUploadService.class);
        FtpFileUploadAction action = new FtpFileUploadAction(service);
        assertFalse(action.execute(null).isStatus());
        Map<String, Object> params = params();
        params.put("userId", "not-an-id");

        assertFalse(action.execute(params).isStatus());

        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("复用基类入口时校验必填参数且不调用上传服务")
    void shouldValidateRequiredParametersInBaseAction() {
        FtpFileUploadService service = mock(FtpFileUploadService.class);
        FtpFileUploadAction action = new FtpFileUploadAction(service);
        for (String required : new String[]{"ftpServerAddress", "ftpFilePath", "username", "password", "userId"}) {
            Map<String, Object> input = params();
            input.remove(required);
            WeaResult<Map<String, Object>> result = action.execute(input);
            assertFalse(result.isStatus());
            assertEquals(false, result.getData().get("success"));
            assertTrue(result.getMsg().contains(required));
        }
        verifyNoInteractions(service);
    }

    @Test
    @DisplayName("基类调试日志保留普通参数且不泄露FTP密码")
    void shouldExcludePasswordFromBaseActionDebugLogs() throws Exception {
        FtpFileUploadService service = mock(FtpFileUploadService.class);
        when(service.upload(any())).thenReturn("1234567890123456789");
        Logger logger = (Logger) LogManager.getLogger(AbstractEsbAction.class);
        Level originalLevel = logger.getLevel();
        List<String> messages = new ArrayList<>();
        AbstractAppender appender = new AbstractAppender("ftp-password-test", null,
                PatternLayout.createDefaultLayout(), false) {
            @Override
            public void append(LogEvent event) {
                messages.add(event.getMessage().getFormattedMessage());
            }
        };
        appender.start();
        logger.addAppender(appender);
        logger.setLevel(Level.DEBUG);
        try {
            assertTrue(new FtpFileUploadAction(service).execute(params()).isStatus());
            String output = String.join("\n", messages);
            assertTrue(output.contains("ftpServerAddress"));
            assertFalse(output.contains("test-password"));
        } finally {
            logger.removeAppender(appender);
            logger.setLevel(originalLevel);
            appender.stop();
        }
    }

    private Map<String, Object> params() {
        // key 为Action输入参数名，value 为连接配置、远程路径或用户ID。
        Map<String, Object> params = new HashMap<>(8);
        params.put("ftpServerAddress", "ftp://ftp.example.test:21");
        params.put("ftpFilePath", "/files/example.pdf");
        params.put("username", "test-user");
        params.put("password", "test-password");
        params.put("userId", "123");
        return params;
    }
}
