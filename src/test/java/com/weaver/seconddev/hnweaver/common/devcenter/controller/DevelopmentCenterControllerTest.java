package com.weaver.seconddev.hnweaver.common.devcenter.controller;

import com.weaver.seconddev.hnweaver.common.devcenter.service.DevelopmentDocumentService;
import com.weaver.seconddev.hnweaver.common.exception.DevelopmentCenterAccessException;
import com.weaver.teams.domain.user.SimpleEmployee;
import com.weaver.teams.security.context.UserContext;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/** 验证开发中心四个入口均在读取资料前校验系统管理员身份。 */
class DevelopmentCenterControllerTest {
    private final DevelopmentDocumentService service = mock(DevelopmentDocumentService.class);
    private final DevelopmentCenterController controller = new DevelopmentCenterController(service);

    @Test
    @DisplayName("未登录访问四个接口均被拒绝且不读取任何资料")
    void shouldRejectAllEndpointsWithoutLogin() {
        assertAllEndpointsRejected(null, "接口需登录后调用");
    }

    @Test
    @DisplayName("普通登录用户访问四个接口均被拒绝且不读取任何资料")
    void shouldRejectAllEndpointsForNonAdministrator() {
        SimpleEmployee user = new SimpleEmployee();
        user.setAdmin(false);
        assertAllEndpointsRejected(user, "仅系统管理员可访问开发中心");
    }

    @Test
    @DisplayName("系统管理员可调用全部接口，查询参数正常透传")
    void shouldAllowAllEndpointsForSystemAdministrator() {
        SimpleEmployee user = new SimpleEmployee();
        user.setAdmin(true);
        try (MockedStatic<UserContext> context = Mockito.mockStatic(UserContext.class)) {
            context.when(UserContext::getCurrentUser).thenReturn(user);
            when(service.getProjects()).thenReturn(Collections.emptyList());
            when(service.getDocument("project")).thenReturn(Optional.empty());
            when(service.getSourceTree("project")).thenReturn(Optional.empty());
            when(service.getSourceFile("project", "source.java")).thenReturn(Optional.empty());
            assertTrue(controller.getProjects().isStatus());
            assertFalse(controller.getDocument("project").isStatus());
            assertFalse(controller.getSourceTree("project").isStatus());
            assertFalse(controller.getSourceFile("project", "source.java").isStatus());
            verify(service).getProjects();
            verify(service).getDocument("project");
            verify(service).getSourceTree("project");
            verify(service).getSourceFile("project", "source.java");
        }
    }

    private void assertAllEndpointsRejected(SimpleEmployee user, String message) {
        try (MockedStatic<UserContext> context = Mockito.mockStatic(UserContext.class)) {
            context.when(UserContext::getCurrentUser).thenReturn(user);
            List<Executable> endpoints = Arrays.asList(
                    () -> controller.getProjects(),
                    () -> controller.getDocument("project"),
                    () -> controller.getSourceTree("project"),
                    () -> controller.getSourceFile("project", "source.java"));
            for (Executable endpoint : endpoints) {
                DevelopmentCenterAccessException exception = assertThrows(
                        DevelopmentCenterAccessException.class, endpoint);
                assertEquals(message, exception.getMessage());
            }
            verifyNoInteractions(service);
        }
    }
}
