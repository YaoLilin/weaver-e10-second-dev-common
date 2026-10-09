package com.weaver.seconddev.hnweaver.common.devcenter.service;

import com.weaver.seconddev.hnweaver.common.devcenter.domain.dto.DevelopmentSourceNodeDTO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 二次开发文档服务测试。
 *
 * @author 姚礼林
 */
class DevelopmentDocumentServiceTest {

    @Test
    @DisplayName("提取一级标题作为开发项目名称")
    void shouldExtractFirstLevelTitle() {
        String title = DevelopmentDocumentService.extractTitle("# 202640-代理机构抽取开发说明\n\n正文");

        assertEquals("202640-代理机构抽取开发说明", title);
    }

    @Test
    @DisplayName("没有一级标题时返回默认项目名称")
    void shouldReturnDefaultTitleWhenFirstLevelTitleIsMissing() {
        String title = DevelopmentDocumentService.extractTitle("## 二级标题\n\n正文");

        assertEquals("未命名开发项目", title);
    }

    @Test
    @DisplayName("按包路径构建源码文件树，包为子树节点、源码文件为叶子节点")
    void shouldBuildSourceTreeByPackagePath() {
        List<DevelopmentSourceNodeDTO> sourceTree = DevelopmentDocumentService.buildSourceTree(Arrays.asList(
                "com/weaver/demo/action/ActionA.java",
                "com/weaver/demo/action/ActionB.java",
                "com/weaver/demo/service/ServiceA.java"));

        DevelopmentSourceNodeDTO expectedTree = new DevelopmentSourceNodeDTO("com", "com", false,
                Collections.singletonList(new DevelopmentSourceNodeDTO("weaver", "com/weaver", false,
                        Collections.singletonList(new DevelopmentSourceNodeDTO("demo", "com/weaver/demo", false,
                                Arrays.asList(
                                        new DevelopmentSourceNodeDTO("action", "com/weaver/demo/action", false,
                                                Arrays.asList(
                                                        new DevelopmentSourceNodeDTO("ActionA.java",
                                                                "com/weaver/demo/action/ActionA.java", true,
                                                                Collections.emptyList()),
                                                        new DevelopmentSourceNodeDTO("ActionB.java",
                                                                "com/weaver/demo/action/ActionB.java", true,
                                                                Collections.emptyList()))),
                                        new DevelopmentSourceNodeDTO("service", "com/weaver/demo/service", false,
                                                Collections.singletonList(new DevelopmentSourceNodeDTO(
                                                        "ServiceA.java", "com/weaver/demo/service/ServiceA.java", true,
                                                        Collections.emptyList())))))))));

        assertEquals(Collections.singletonList(expectedTree), sourceTree);
    }

    @Test
    @DisplayName("多个根包按在源码文件列表中出现的顺序生成根节点")
    void shouldKeepRootPackageOrder() {
        List<DevelopmentSourceNodeDTO> sourceTree = DevelopmentDocumentService.buildSourceTree(Arrays.asList(
                "org/demo/BAction.java",
                "com/weaver/demo/AAction.java"));

        assertEquals(2, sourceTree.size());
        assertEquals("org", sourceTree.get(0).getName());
        assertEquals("com", sourceTree.get(1).getName());
    }

    @Test
    @DisplayName("项目未配置源码文件时构建出空树")
    void shouldBuildEmptyTreeWhenNoSourceFile() {
        List<DevelopmentSourceNodeDTO> sourceTree = DevelopmentDocumentService.buildSourceTree(Collections.emptyList());

        assertEquals(Collections.emptyList(), sourceTree);
    }

    @Test
    @DisplayName("从资源索引读取项目列表与开发文档标题")
    void shouldReadProjectsFromResourceIndex() {
        DevelopmentDocumentService service = new DevelopmentDocumentService();
        assertEquals("review-fixture", service.getProjects().get(0).getProjectId());
        assertEquals("文档读取测试项目", service.getProjects().get(0).getProjectName());
    }

    @Test
    @DisplayName("图片缺失或路径越界时保留引用，文档仍可读取")
    void shouldKeepImageReferenceWhenImageCannotBeRead() {
        DevelopmentDocumentService service = new DevelopmentDocumentService();
        String content = service.getDocument("review-fixture").get().getContent();
        assertTrue(content.contains("![缺失图片](images/missing.png)"));
        assertTrue(content.contains("![越界图片](../outside.png)"));
        assertFalse(service.getDocument("unknown-project").isPresent());
    }

    @Test
    @DisplayName("只读取项目索引内的源码，拒绝未登记文件和越界路径")
    void shouldRestrictSourceFileToProjectIndex() {
        DevelopmentDocumentService service = new DevelopmentDocumentService();
        assertTrue(service.getSourceFile("review-fixture", "review-fixture/Example.java")
                .get().getContent().contains("class Example"));
        assertFalse(service.getSourceFile("review-fixture", "../outside.java").isPresent());
        assertFalse(service.getSourceFile("unknown-project", "review-fixture/Example.java").isPresent());
        assertTrue(service.getSourceTree("review-fixture").isPresent());
        assertFalse(service.getSourceTree("unknown-project").isPresent());
    }
}
