package com.weaver.seconddev.hnweaver.common.service.impl;

import com.weaver.common.form.dto.data.FormDataOptionDto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** 附件遍历及内存预算边界测试，通过小预算验证与生产相同的限制路径。 */
class AttachmentFileReaderTest {
    @TempDir
    Path directory;

    @Test
    @DisplayName("恰好达到文件大小和总大小限制时完整读取嵌套附件")
    void shouldReadAtLimit() throws IOException {
        Files.write(directory.resolve("a.txt"), new byte[]{1, 2, 3});
        Path nested = Files.createDirectory(directory.resolve("nested"));
        Files.write(nested.resolve("b.txt"), new byte[]{4, 5, 6});
        List<FormDataOptionDto> options = new AttachmentFileReader(3, 6, 2, 4, 3).read(directory);
        assertEquals(2, options.size());
        assertEquals(6, options.stream().mapToInt(option -> option.getFileByte().length).sum());
    }

    @Test
    @DisplayName("单文件路径同样受大小限制")
    void shouldLimitSingleFile() throws IOException {
        Path file = Files.write(directory.resolve("a.txt"), new byte[4]);
        assertThrows(IOException.class, () -> new AttachmentFileReader(3, 10, 10, 10, 3).read(file));
    }

    @Test
    @DisplayName("目录中文件超过单文件限制时拒绝")
    void shouldLimitDirectoryFile() throws IOException {
        Files.write(directory.resolve("a.txt"), new byte[4]);
        assertThrows(IOException.class, () -> new AttachmentFileReader(3, 10, 10, 10, 3).read(directory));
    }

    @Test
    @DisplayName("单文件均合规但总大小超限时拒绝")
    void shouldLimitTotalBytes() throws IOException {
        Files.write(directory.resolve("a.txt"), new byte[3]);
        Files.write(directory.resolve("b.txt"), new byte[3]);
        assertThrows(IOException.class, () -> new AttachmentFileReader(3, 5, 10, 10, 3).read(directory));
    }

    @Test
    @DisplayName("大量零字节附件也受文件数量限制")
    void shouldLimitFileCount() throws IOException {
        Files.createFile(directory.resolve("a"));
        Files.createFile(directory.resolve("b"));
        assertThrows(IOException.class, () -> new AttachmentFileReader(3, 10, 1, 10, 3).read(directory));
    }

    @Test
    @DisplayName("大量空目录也受遍历条目限制")
    void shouldLimitEntryCount() throws IOException {
        Files.createDirectory(directory.resolve("a"));
        Files.createDirectory(directory.resolve("b"));
        assertThrows(IOException.class, () -> new AttachmentFileReader(3, 10, 10, 2, 3).read(directory));
    }

    @Test
    @DisplayName("超过最大深度时明确失败而非静默漏掉附件")
    void shouldLimitDepth() throws IOException {
        Files.createDirectories(directory.resolve("a/b"));
        assertThrows(IOException.class, () -> new AttachmentFileReader(3, 10, 10, 10, 2).read(directory));
    }

    @Test
    @DisplayName("拒绝指向目录外文件的符号链接")
    void shouldRejectSymbolicLink() throws IOException {
        Path file = Files.write(directory.resolve("a"), new byte[1]);
        Path link = Files.createSymbolicLink(directory.resolve("link"), file);
        assertThrows(IOException.class, () -> new AttachmentFileReader().read(link));
        assertThrows(IOException.class, () -> new AttachmentFileReader().read(directory));
    }

    @Test
    @DisplayName("空目录正常返回空附件列表")
    void shouldReadEmptyDirectory() throws IOException {
        assertTrue(new AttachmentFileReader().read(directory).isEmpty());
    }
}
