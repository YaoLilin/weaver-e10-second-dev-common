package com.weaver.seconddev.hnweaver.common.devcenter.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.weaver.seconddev.hnweaver.common.devcenter.domain.dto.DevelopmentDocumentDTO;
import com.weaver.seconddev.hnweaver.common.devcenter.domain.dto.DevelopmentProjectDTO;
import com.weaver.seconddev.hnweaver.common.devcenter.domain.dto.DevelopmentSourceFileDTO;
import com.weaver.seconddev.hnweaver.common.devcenter.domain.dto.DevelopmentSourceNodeDTO;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 从二开 JAR 中读取开发文档与源码文件。
 *
 * <p>开发文档位于 JAR 内的 {@code dev-docs/<开发编号>/README.md}，源码文件按
 * {@code dev-docs/srcFile.json} 中的索引从 JAR 根路径读取。
 *
 * @author 姚礼林
 */
@Service
@Slf4j
public class DevelopmentDocumentService {
    private static final String DOC_ROOT = "dev-docs/";
    private static final String SOURCE_FILE_INDEX = DOC_ROOT + "srcFile.json";
    private static final String DOC_FILE_NAME = "/README.md";
    private static final String PATH_SEPARATOR = "/";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Pattern TITLE_PATTERN = Pattern.compile("(?m)^#\\s+(.+?)\\s*$");
    private static final Pattern IMAGE_PATTERN = Pattern.compile("!\\[([^]]*)]\\(([^)]+)\\)");

    /**
     * 获取全部开发项目。
     *
     * @return 按开发编号升序排列的项目列表
     */
    public List<DevelopmentProjectDTO> getProjects() {
        List<DevelopmentProjectDTO> projects = new ArrayList<>();
        for (String projectId : readSourceFileIndex().keySet()) {
            readDocument(projectId).ifPresent(document -> projects.add(
                    new DevelopmentProjectDTO(document.getProjectId(), document.getProjectName())));
        }
        projects.sort(Comparator.comparing(DevelopmentProjectDTO::getProjectId));
        return projects;
    }

    /**
     * 获取指定开发项目的 Markdown 文档。
     *
     * @param projectId 开发编号
     * @return 文档不存在或编号无效时为空
     */
    public Optional<DevelopmentDocumentDTO> getDocument(String projectId) {
        if (!readSourceFileIndex().containsKey(projectId)) {
            return Optional.empty();
        }
        return readDocument(projectId);
    }

    /**
     * 获取指定开发项目的源码文件树。
     *
     * <p>树以首个包名为根节点，子包名为子树节点，源码文件为包下面的叶子节点。
     *
     * @param projectId 开发编号
     * @return 项目不存在时为空；项目未配置源码文件时为空树
     */
    public Optional<List<DevelopmentSourceNodeDTO>> getSourceTree(String projectId) {
        List<String> sourceFilePaths = readSourceFileIndex().get(projectId);
        if (sourceFilePaths == null) {
            return Optional.empty();
        }
        return Optional.of(buildSourceTree(sourceFilePaths));
    }

    /**
     * 获取指定开发项目的源码文件内容。
     *
     * @param projectId 开发编号
     * @param sourceFilePath 源码文件相对路径，必须存在于该项目的源码文件索引中
     * @return 项目不存在、路径不在索引中或源码文件读取失败时为空
     */
    public Optional<DevelopmentSourceFileDTO> getSourceFile(String projectId, String sourceFilePath) {
        List<String> sourceFilePaths = readSourceFileIndex().get(projectId);
        if (sourceFilePaths == null || !sourceFilePaths.contains(sourceFilePath)) {
            log.warn("源码文件不在开发项目索引中，projectId={}，sourceFilePath={}", projectId, sourceFilePath);
            return Optional.empty();
        }
        try {
            return Optional.of(new DevelopmentSourceFileDTO(sourceFilePath, readText(sourceFilePath)));
        } catch (IOException exception) {
            log.error("读取二开源码文件失败，projectId={}，sourceFilePath={}", projectId, sourceFilePath, exception);
            return Optional.empty();
        }
    }

    static String extractTitle(String markdown) {
        Matcher matcher = TITLE_PATTERN.matcher(markdown);
        if (matcher.find()) {
            return matcher.group(1).trim();
        }
        return "未命名开发项目";
    }

    /**
     * 按包路径把源码文件路径构建成树。
     *
     * @param sourceFilePaths 源码文件相对路径列表，如 {@code com/weaver/demo/DemoAction.java}
     * @return 以首个包名为根节点的源码文件树
     */
    static List<DevelopmentSourceNodeDTO> buildSourceTree(List<String> sourceFilePaths) {
        Map<String, SourceNode> rootNodes = new LinkedHashMap<>(16);
        for (String sourceFilePath : sourceFilePaths) {
            appendSourceFilePath(rootNodes, sourceFilePath);
        }
        List<DevelopmentSourceNodeDTO> sourceTree = new ArrayList<>(rootNodes.size());
        for (SourceNode rootNode : rootNodes.values()) {
            sourceTree.add(toNodeDTO(rootNode));
        }
        return sourceTree;
    }

    private static void appendSourceFilePath(Map<String, SourceNode> rootNodes, String sourceFilePath) {
        String[] segments = sourceFilePath.split(PATH_SEPARATOR);
        Map<String, SourceNode> currentLevel = rootNodes;
        String parentPath = "";
        for (int index = 0; index < segments.length; index++) {
            String segment = segments[index];
            boolean leaf = index == segments.length - 1;
            String nodePath = parentPath.isEmpty() ? segment : parentPath + PATH_SEPARATOR + segment;
            SourceNode node = currentLevel.get(segment);
            if (node == null) {
                node = new SourceNode(segment, nodePath, leaf);
                currentLevel.put(segment, node);
            }
            parentPath = nodePath;
            currentLevel = node.getChildren();
        }
    }

    private static DevelopmentSourceNodeDTO toNodeDTO(SourceNode node) {
        List<DevelopmentSourceNodeDTO> children = new ArrayList<>(node.getChildren().size());
        for (SourceNode child : node.getChildren().values()) {
            children.add(toNodeDTO(child));
        }
        return new DevelopmentSourceNodeDTO(node.getName(), node.getPath(), node.isLeaf(), children);
    }

    private Optional<DevelopmentDocumentDTO> readDocument(String projectId) {
        try {
            String markdown = readText(DOC_ROOT + projectId + DOC_FILE_NAME);
            String projectName = extractTitle(markdown);
            return Optional.of(new DevelopmentDocumentDTO(projectId, projectName, replaceImageUrls(projectId, markdown)));
        } catch (IOException exception) {
            log.error("读取二开开发文档失败，projectId={}", projectId, exception);
            return Optional.empty();
        }
    }

    /**
     * 读取源码文件索引，索引结构为「开发编号 -> 源码文件相对路径列表」。
     *
     * @return 保持索引内项目顺序的源码文件索引，读取失败时为空
     */
    private Map<String, List<String>> readSourceFileIndex() {
        try {
            return OBJECT_MAPPER.readValue(readText(SOURCE_FILE_INDEX),
                    new TypeReference<LinkedHashMap<String, List<String>>>() {
                    });
        } catch (IOException exception) {
            log.error("读取二开源码文件索引失败", exception);
            return Collections.emptyMap();
        }
    }

    private String replaceImageUrls(String projectId, String markdown) {
        Matcher matcher = IMAGE_PATTERN.matcher(markdown);
        StringBuffer convertedMarkdown = new StringBuffer();
        while (matcher.find()) {
            String imagePath = matcher.group(2).trim();
            String imageDataUrl = toImageDataUrl(projectId, imagePath);
            String replacement = imageDataUrl == null ? matcher.group() : "![" + matcher.group(1) + "](" + imageDataUrl + ")";
            matcher.appendReplacement(convertedMarkdown, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(convertedMarkdown);
        return convertedMarkdown.toString();
    }

    private String toImageDataUrl(String projectId, String imagePath) {
        String normalizedPath = normalizeImagePath(imagePath);
        if (normalizedPath == null) {
            return null;
        }
        try {
            byte[] imageBytes = readBytes(DOC_ROOT + projectId + "/" + normalizedPath);
            return "data:" + getMimeType(normalizedPath) + ";base64," + Base64.getEncoder().encodeToString(imageBytes);
        } catch (IOException exception) {
            log.warn("读取二开开发文档图片失败，projectId={}, imagePath={}", projectId, imagePath);
            return null;
        }
    }

    private String normalizeImagePath(String imagePath) {
        String normalizedPath = imagePath.startsWith("./") ? imagePath.substring(2) : imagePath;
        if (normalizedPath.startsWith("/") || normalizedPath.contains("..") || normalizedPath.contains(":")
                || normalizedPath.contains("${")) {
            return null;
        }
        return normalizedPath;
    }

    private String getMimeType(String imagePath) {
        if (imagePath.endsWith(".jpg") || imagePath.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        if (imagePath.endsWith(".gif")) {
            return "image/gif";
        }
        return "image/png";
    }

    private String readText(String resourcePath) throws IOException {
        return new String(readBytes(resourcePath), StandardCharsets.UTF_8);
    }

    private byte[] readBytes(String resourcePath) throws IOException {
        InputStream inputStream = DevelopmentDocumentService.class.getClassLoader().getResourceAsStream(resourcePath);
        if (inputStream == null) {
            throw new IOException("未找到资源：" + resourcePath);
        }
        try (InputStream resourceStream = inputStream; ByteArrayOutputStream outputStream = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int readLength;
            while ((readLength = resourceStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, readLength);
            }
            return outputStream.toByteArray();
        }
    }

    /**
     * 构建源码文件树时使用的可变节点。
     *
     * @author 姚礼林
     */
    @Getter
    @RequiredArgsConstructor
    private static class SourceNode {
        private final String name;
        private final String path;
        private final boolean leaf;
        private final Map<String, SourceNode> children = new LinkedHashMap<>(16);
    }
}
