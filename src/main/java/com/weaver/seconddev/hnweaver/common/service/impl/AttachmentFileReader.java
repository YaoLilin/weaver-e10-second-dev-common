package com.weaver.seconddev.hnweaver.common.service.impl;

import com.weaver.common.form.dto.data.FormDataOptionDto;
import com.weaver.common.form.metadata.ModuleSource;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.List;

/**
 * 附件字段的有界文件读取器。<br>
 * 每次转换独立统计：单文件20 MiB、总量100 MiB、100个文件、1000个条目及10层目录。
 * 在遍历和实际读取时分别校验，拒绝符号链接及超限后的部分结果。
 */
final class AttachmentFileReader {
    private final long maxFileBytes;
    private final long maxTotalBytes;
    private final int maxFiles;
    private final int maxEntries;
    private final int maxDepth;

    AttachmentFileReader() {
        this(20L * 1024 * 1024, 100L * 1024 * 1024, 100, 1000, 10);
    }

    /** 测试可注入较小边界，生产入口使用固定限制。 */
    AttachmentFileReader(long maxFileBytes, long maxTotalBytes, int maxFiles, int maxEntries, int maxDepth) {
        this.maxFileBytes = maxFileBytes;
        this.maxTotalBytes = maxTotalBytes;
        this.maxFiles = maxFiles;
        this.maxEntries = maxEntries;
        this.maxDepth = maxDepth;
    }

    /** 收集有界文件清单后逐个读取；任一文件失败时不返回部分附件。 */
    List<FormDataOptionDto> read(Path path) throws IOException {
        List<Path> files = collectFiles(path);
        List<FormDataOptionDto> options = new ArrayList<>(files.size());
        long totalBytes = 0;
        for (Path file : files) {
            byte[] content = readFile(file, maxTotalBytes - totalBytes);
            totalBytes += content.length;
            FormDataOptionDto option = new FormDataOptionDto();
            option.setFileByte(content);
            option.setContent(file.getFileName().toString());
            option.setType(ModuleSource.file);
            options.add(option);
        }
        return options;
    }

    /** 预检文件类型、目录深度、遍历条目数、文件数量及累计大小，避免读取前的无界扫描。 */
    private List<Path> collectFiles(Path path) throws IOException {
        List<Path> files = new ArrayList<>();
        Files.walkFileTree(path, java.util.Collections.emptySet(), maxDepth, new SimpleFileVisitor<Path>() {
            private int entries;
            private long totalSize;

            @Override
            public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) throws IOException {
                checkEntryCount();
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
                checkEntryCount();
                if (attributes.isDirectory()) {
                    throw new IOException("附件目录深度超过限制：" + maxDepth);
                }
                if (!attributes.isRegularFile()) {
                    throw new IOException("附件不允许符号链接或特殊文件：" + file);
                }
                if (files.size() >= maxFiles) {
                    throw new IOException("附件文件数量超过限制：" + maxFiles);
                }
                boolean tooLarge = attributes.size() > maxFileBytes
                        || attributes.size() > maxTotalBytes - totalSize;
                if (tooLarge) {
                    throw new IOException("附件单文件或总大小超过限制：" + file);
                }
                totalSize += attributes.size();
                files.add(file);
                return FileVisitResult.CONTINUE;
            }

            private void checkEntryCount() throws IOException {
                entries++;
                if (entries > maxEntries) {
                    throw new IOException("附件目录条目数量超过限制：" + maxEntries);
                }
            }
        });
        return files;
    }

    /** 分块读取并逐块检查大小，防止文件在元数据检查后增长绕过限制。 */
    private byte[] readFile(Path file, long remainingBytes) throws IOException {
        long limit = Math.min(maxFileBytes, remainingBytes);
        try (InputStream input = Files.newInputStream(file, LinkOption.NOFOLLOW_LINKS);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int length;
            while ((length = input.read(buffer)) != -1) {
                if (length > limit - output.size()) {
                    throw new IOException("附件实际读取大小超过限制：" + file);
                }
                output.write(buffer, 0, length);
            }
            return output.toByteArray();
        }
    }
}
