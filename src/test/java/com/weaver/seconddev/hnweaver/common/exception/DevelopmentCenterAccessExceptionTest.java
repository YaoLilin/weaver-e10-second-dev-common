package com.weaver.seconddev.hnweaver.common.exception;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 验证开发中心拒绝访问的消息符合接口业务异常契约。 */
class DevelopmentCenterAccessExceptionTest {
    @Test
    @DisplayName("保留拒绝原因并支持全局处理器向调用者展示")
    void shouldPreserveAccessDeniedMessage() {
        DevelopmentCenterAccessException exception = new DevelopmentCenterAccessException("无权访问");
        assertEquals("无权访问", exception.getMessage());
        assertTrue(exception instanceof ApiExceptionMsgInterface);
    }
}
