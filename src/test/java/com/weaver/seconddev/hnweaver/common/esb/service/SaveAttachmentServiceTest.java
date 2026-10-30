package com.weaver.seconddev.hnweaver.common.esb.service;

import com.weaver.eteams.file.client.file.FileData;
import com.weaver.eteams.file.client.file.FileObj;
import com.weaver.file.ud.api.FileDownloadService;
import com.weaver.seconddev.hnweaver.common.esb.action.SaveAttachmentParam;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** 验证实际磁盘写入、重名保护、错误清理和文件名边界。 */
class SaveAttachmentServiceTest {
    @TempDir
    Path directory;

    @Test
    @DisplayName("自动创建目录并按输入顺序保存且保留已有文件")
    void shouldSaveAndNumberDuplicates() throws Exception {
        Path target = Files.createDirectories(directory.resolve("nested")).toRealPath();
        Files.write(target.resolve("合同.pdf"), new byte[]{9});
        Files.write(target.resolve("合同(1).pdf"), new byte[]{8});
        FileDownloadService download = mock(FileDownloadService.class);
        when(download.downloadFile(1L)).thenAnswer(call -> file("合同.pdf", new byte[]{1}));
        when(download.downloadFile(2L)).thenAnswer(call -> file("合同.pdf", new byte[]{2}));

        List<String> paths = new SaveAttachmentService(download).save(param(target, "1", "2"));

        assertEquals(Arrays.asList(target.resolve("合同(2).pdf").toString(),
                target.resolve("合同(3).pdf").toString()), paths);
        assertArrayEquals(new byte[]{9}, Files.readAllBytes(target.resolve("合同.pdf")));
        assertArrayEquals(new byte[]{8}, Files.readAllBytes(target.resolve("合同(1).pdf")));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(target.resolve("合同(2).pdf")));
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(target.resolve("合同(3).pdf")));
    }

    @Test
    @DisplayName("无扩展名及隐藏文件重名时在完整名称后追加序号")
    void shouldNumberNamesWithoutExtension() throws Exception {
        FileDownloadService download = mock(FileDownloadService.class);
        when(download.downloadFile(1L)).thenAnswer(call -> file("README", new byte[]{1}));
        when(download.downloadFile(2L)).thenAnswer(call -> file(".config", new byte[]{2}));
        Path target = directory.resolve("new/directory");

        new SaveAttachmentService(download).save(param(target, "1", "1", "2", "2"));

        assertTrue(Files.exists(target.resolve("README(1)")));
        assertTrue(Files.exists(target.resolve(".config(1)")));
    }

    @Test
    @DisplayName("非法ID或相对路径在下载前失败")
    void shouldRejectInvalidParameters() {
        FileDownloadService download = mock(FileDownloadService.class);
        SaveAttachmentService service = new SaveAttachmentService(download);
        for (String id : new String[]{"abc", "0", "-1", "9223372036854775808"}) {
            assertThrows(IllegalArgumentException.class, () -> service.save(param(directory, id)));
        }
        assertThrows(IllegalArgumentException.class, () -> service.save(param(directory, "1", "bad")));
        assertThrows(IllegalArgumentException.class, () -> service.save(param(java.nio.file.Paths.get("relative"), "1")));
        verifyNoInteractions(download);
    }

    @Test
    @DisplayName("空数组和全部为空的ID不下载文件也不创建目录")
    void shouldIgnoreEmptyIds() throws Exception {
        FileDownloadService download = mock(FileDownloadService.class);
        SaveAttachmentService service = new SaveAttachmentService(download);
        Path target = directory.resolve("not-created");

        assertTrue(service.save(param(target)).isEmpty());
        assertTrue(service.save(param(target, null, "", " ", "\t\n")).isEmpty());

        verifyNoInteractions(download);
        assertFalse(Files.exists(target));
    }

    @Test
    @DisplayName("混合空ID时只保存有效附件且保持输入顺序")
    void shouldSkipBlankIdsAndSaveValidIds() throws Exception {
        FileDownloadService download = mock(FileDownloadService.class);
        when(download.downloadFile(1L)).thenAnswer(call -> file("one.txt", new byte[]{1}));
        when(download.downloadFile(2L)).thenAnswer(call -> file("two.txt", new byte[]{2}));

        List<String> paths = new SaveAttachmentService(download)
                .save(param(directory, null, "1", "", " ", "2", "\t"));

        assertEquals(Arrays.asList(directory.toRealPath().resolve("one.txt").toString(),
                directory.toRealPath().resolve("two.txt").toString()), paths);
        verify(download).downloadFile(1L);
        verify(download).downloadFile(2L);
        verifyNoMoreInteractions(download);
    }

    @Test
    @DisplayName("拒绝含目录分隔符或特殊目录的文件名并关闭下载流")
    void shouldRejectUnsafeNamesAndCloseStreams() throws Exception {
        FileDownloadService download = mock(FileDownloadService.class);
        for (String name : new String[]{"../escape.txt", "dir/file", "dir\\file", ".", "..", "", null}) {
            InputStream input = mock(InputStream.class);
            FileData data = file(name, new byte[0]);
            when(data.getInputStream()).thenReturn(input);
            when(download.downloadFile(1L)).thenReturn(data);
            assertThrows(IllegalArgumentException.class,
                    () -> new SaveAttachmentService(download).save(param(directory, "1")));
            verify(input).close();
        }
    }

    @Test
    @DisplayName("附件不存在时返回明确错误且不创建文件")
    void shouldFailWhenDownloadIsMissing() throws Exception {
        FileDownloadService download = mock(FileDownloadService.class);
        assertThrows(IOException.class, () -> new SaveAttachmentService(download).save(param(directory, "1")));
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    @DisplayName("复制中断时删除未完成文件并保留此前已保存的附件")
    void shouldCleanIncompleteFile() throws Exception {
        FileDownloadService download = mock(FileDownloadService.class);
        when(download.downloadFile(1L)).thenAnswer(call -> file("complete.txt", new byte[]{1}));
        FileData broken = file("broken.txt", new byte[0]);
        InputStream input = mock(InputStream.class);
        when(input.read(any(byte[].class))).thenThrow(new IOException("模拟读取失败"));
        when(broken.getInputStream()).thenReturn(input);
        when(download.downloadFile(2L)).thenReturn(broken);

        assertThrows(IOException.class,
                () -> new SaveAttachmentService(download).save(param(directory, "1", "2")));

        assertTrue(Files.exists(directory.resolve("complete.txt")));
        assertFalse(Files.exists(directory.resolve("broken.txt")));
        verify(input).close();
    }

    @Test
    @DisplayName("覆盖模式替换同名文件且同批附件以后写入的内容为准")
    void shouldOverwriteWithLastAttachment() throws Exception {
        Path target = directory.resolve("合同.pdf");
        Files.write(target, new byte[]{9, 9, 9});
        FileDownloadService download = mock(FileDownloadService.class);
        when(download.downloadFile(1L)).thenAnswer(call -> file("合同.pdf", new byte[]{1, 1}));
        when(download.downloadFile(2L)).thenAnswer(call -> file("合同.pdf", new byte[]{2}));
        SaveAttachmentParam input = param(directory, "1", "2");
        input.setDuplicateRule("OVERWRITE");

        List<String> paths = new SaveAttachmentService(download).save(input);

        assertEquals(Arrays.asList(target.toRealPath().toString(), target.toRealPath().toString()), paths);
        assertArrayEquals(new byte[]{2}, Files.readAllBytes(target));
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
    }

    @Test
    @DisplayName("显式重命名规则保留原文件并在扩展名前追加序号")
    void shouldRespectRenameRule() throws Exception {
        Files.write(directory.resolve("合同.pdf"), new byte[]{9});
        FileDownloadService download = mock(FileDownloadService.class);
        when(download.downloadFile(1L)).thenAnswer(call -> file("合同.pdf", new byte[]{1}));
        SaveAttachmentParam input = param(directory, "1");
        input.setDuplicateRule("RENAME");

        new SaveAttachmentService(download).save(input);

        assertArrayEquals(new byte[]{9}, Files.readAllBytes(directory.resolve("合同.pdf")));
        assertArrayEquals(new byte[]{1}, Files.readAllBytes(directory.resolve("合同(1).pdf")));
    }

    @Test
    @DisplayName("非法重名规则在下载及目录创建之前失败")
    void shouldRejectUnknownRule() {
        FileDownloadService download = mock(FileDownloadService.class);
        SaveAttachmentParam input = param(directory.resolve("not-created"), "1");
        input.setDuplicateRule("invalid");

        assertThrows(IllegalArgumentException.class, () -> new SaveAttachmentService(download).save(input));

        verifyNoInteractions(download);
        assertFalse(Files.exists(directory.resolve("not-created")));
    }

    @Test
    @DisplayName("覆盖模式下载中断时保留原文件并清理临时文件")
    void shouldKeepOriginalWhenOverwriteFails() throws Exception {
        Path target = directory.resolve("合同.pdf");
        Files.write(target, new byte[]{9});
        FileDownloadService download = mock(FileDownloadService.class);
        FileData broken = file("合同.pdf", new byte[0]);
        InputStream stream = spy(new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("模拟下载中断");
            }
        });
        when(broken.getInputStream()).thenReturn(stream);
        when(download.downloadFile(1L)).thenReturn(broken);
        SaveAttachmentParam input = param(directory, "1");
        input.setDuplicateRule("OVERWRITE");

        assertThrows(IOException.class, () -> new SaveAttachmentService(download).save(input));

        assertArrayEquals(new byte[]{9}, Files.readAllBytes(target));
        verify(stream).close();
        try (Stream<Path> files = Files.list(directory)) {
            assertEquals(1, files.count());
        }
    }

    @Test
    @DisplayName("覆盖模式不替换同名目录")
    void shouldRejectDirectoryTarget() throws Exception {
        Files.createDirectory(directory.resolve("合同.pdf"));
        FileDownloadService download = mock(FileDownloadService.class);
        when(download.downloadFile(1L)).thenAnswer(call -> file("合同.pdf", new byte[]{1}));
        SaveAttachmentParam input = param(directory, "1");
        input.setDuplicateRule("OVERWRITE");

        assertThrows(IOException.class, () -> new SaveAttachmentService(download).save(input));

        assertTrue(Files.isDirectory(directory.resolve("合同.pdf")));
    }

    @Test
    @DisplayName("并发保存同名附件时分别占用不同名称且内容完整")
    void shouldAvoidConcurrentOverwrite() throws Exception {
        FileDownloadService download = mock(FileDownloadService.class);
        when(download.downloadFile(1L)).thenAnswer(call -> file("same.txt", "content".getBytes(StandardCharsets.UTF_8)));
        SaveAttachmentService service = new SaveAttachmentService(download);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Callable<List<String>> task = () -> service.save(param(directory, "1"));
            List<Future<List<String>>> futures = executor.invokeAll(Arrays.asList(task, task));
            assertNotEquals(futures.get(0).get(), futures.get(1).get());
            assertEquals("content", new String(Files.readAllBytes(directory.resolve("same.txt")), StandardCharsets.UTF_8));
            assertEquals("content", new String(Files.readAllBytes(directory.resolve("same(1).txt")), StandardCharsets.UTF_8));
        } finally {
            executor.shutdownNow();
        }
    }

    private FileData file(String name, byte[] content) {
        FileObj file = new FileObj();
        file.setName(name);
        FileData data = mock(FileData.class);
        when(data.getFileObj()).thenReturn(file);
        when(data.getInputStream()).thenReturn(new ByteArrayInputStream(content));
        return data;
    }

    private SaveAttachmentParam param(Path target, String... ids) {
        SaveAttachmentParam param = new SaveAttachmentParam();
        param.setFileIds(Arrays.asList(ids));
        param.setTargetPath(target.toString());
        return param;
    }
}
