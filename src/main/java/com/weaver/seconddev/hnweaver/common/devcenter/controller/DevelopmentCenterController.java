package com.weaver.seconddev.hnweaver.common.devcenter.controller;

import com.weaver.common.authority.annotation.WeaPermission;
import com.weaver.common.base.entity.result.WeaResult;
import com.weaver.seconddev.hnweaver.common.devcenter.domain.dto.DevelopmentDocumentDTO;
import com.weaver.seconddev.hnweaver.common.devcenter.domain.dto.DevelopmentProjectDTO;
import com.weaver.seconddev.hnweaver.common.devcenter.domain.dto.DevelopmentSourceFileDTO;
import com.weaver.seconddev.hnweaver.common.devcenter.domain.dto.DevelopmentSourceNodeDTO;
import com.weaver.seconddev.hnweaver.common.devcenter.service.DevelopmentDocumentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import com.weaver.teams.domain.user.SimpleEmployee;
import com.weaver.teams.security.context.UserContext;
import com.weaver.seconddev.hnweaver.common.exception.DevelopmentCenterAccessException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 二次开发中心开发文档查询接口，仅允许系统管理员访问。
 *
 * @author 姚礼林
 */
@Slf4j
@RestController
@RequestMapping("/api/secondev/development-center/projects")
@WeaPermission(publicPermission = true)
@RequiredArgsConstructor
public class DevelopmentCenterController {
    private final DevelopmentDocumentService developmentDocumentService;

    /**
     * 获取全部开发项目。
     *
     * @return 开发项目列表
     * @throws DevelopmentCenterAccessException 未登录或非系统管理员时抛出
     */
    @GetMapping
    public WeaResult<List<DevelopmentProjectDTO>> getProjects() {
        requireSystemAdministrator();
        return WeaResult.success(developmentDocumentService.getProjects());
    }

    /**
     * 获取指定开发项目的 Markdown 文档。
     *
     * @param projectId 开发编号
     * @return 开发文档
     * @throws DevelopmentCenterAccessException 未登录或非系统管理员时抛出
     */
    @GetMapping("/{projectId}")
    public WeaResult<DevelopmentDocumentDTO> getDocument(@PathVariable String projectId) {
        requireSystemAdministrator();
        return developmentDocumentService.getDocument(projectId)
                .map(WeaResult::success)
                .orElseGet(() -> WeaResult.fail("未找到对应开发项目：" + projectId));
    }

    /**
     * 获取指定开发项目的源码文件树。
     *
     * @param projectId 开发编号
     * @return 源码文件树，以包路径分层
     * @throws DevelopmentCenterAccessException 未登录或非系统管理员时抛出
     */
    @GetMapping("/{projectId}/source-tree")
    public WeaResult<List<DevelopmentSourceNodeDTO>> getSourceTree(@PathVariable String projectId) {
        requireSystemAdministrator();
        return developmentDocumentService.getSourceTree(projectId)
                .map(WeaResult::success)
                .orElseGet(() -> WeaResult.fail("未找到对应开发项目：" + projectId));
    }

    /**
     * 获取指定开发项目的源码文件内容。
     *
     * @param projectId 开发编号
     * @param path 源码文件相对路径，取自源码文件树节点
     * @return 源码文件内容
     * @throws DevelopmentCenterAccessException 未登录或非系统管理员时抛出
     */
    @GetMapping("/{projectId}/source-file")
    public WeaResult<DevelopmentSourceFileDTO> getSourceFile(@PathVariable String projectId,
                                                             @RequestParam String path) {
        requireSystemAdministrator();
        return developmentDocumentService.getSourceFile(projectId, path)
                .map(WeaResult::success)
                .orElseGet(() -> WeaResult.fail("未找到源码文件：" + path));
    }

    /** 验证当前登录用户为系统管理员，在读取开发资料前拒绝未登录或无权限访问。 */
    private void requireSystemAdministrator() {
        SimpleEmployee user = UserContext.getCurrentUser();
        if (user == null) {
            log.warn("未登录用户访问开发中心接口，已拒绝");
            throw new DevelopmentCenterAccessException("接口需登录后调用");
        }
        if (!user.isAdmin()) {
            log.warn("非系统管理员访问开发中心接口，operatorId={}", user.getId());
            throw new DevelopmentCenterAccessException("仅系统管理员可访问开发中心");
        }
    }
}
