package com.weaver.seconddev.hnweaver.common.esb.service;

import com.weaver.seconddev.hnweaver.common.esb.action.FtpFileUploadParam;
import com.weaver.eteams.file.client.file.FileObj;
import com.weaver.eteams.file.client.param.RemoteUploadParam;
import com.weaver.file.ud.api.FileUploadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** FTP下载后上传系统的测试，覆盖原始文件名、长ID和临时文件清理。 */
class FtpFileUploadServiceTest {
    private FtpFileDownloadService download;
    private FileUploadService upload;
    private FtpFileUploadService service;
    private FtpFileUploadParam param;
    private final AtomicReference<Path> downloadedFile = new AtomicReference<>();

    @BeforeEach
    void setUp() throws Exception {
        download = mock(FtpFileDownloadService.class);
        upload = mock(FileUploadService.class);
        service = new FtpFileUploadService(download, upload);
        param = new FtpFileUploadParam();
        param.setFtpFilePath("/files/采购.pdf");
        param.setUserId(123L);
        when(download.getFileName(param.getFtpFilePath())).thenReturn("采购.pdf");
        doAnswer(invocation -> {
            Path target = invocation.getArgument(1);
            downloadedFile.set(target);
            Files.write(target, new byte[]{1, 2, 3});
            return null;
        }).when(download).download(eq(param), any(Path.class));
    }

    @Test
    @DisplayName("上传使用原文件名和指定用户并返回无精度损失的字符串ID")
    void shouldUploadWithOriginalFileNameAndUser() throws Exception {
        FileObj uploaded = new FileObj();
        uploaded.setId(1234567890123456789L);
        when(upload.uploadLocalFile(any(File.class), eq(123L), isNull(), any())).thenAnswer(invocation -> {
            File file = invocation.getArgument(0);
            assertTrue(file.isFile());
            return uploaded;
        });

        assertEquals("1234567890123456789", service.upload(param));

        ArgumentCaptor<RemoteUploadParam> captured = ArgumentCaptor.forClass(RemoteUploadParam.class);
        verify(upload).uploadLocalFile(any(File.class), eq(123L), isNull(), captured.capture());
        assertEquals("采购.pdf", captured.getValue().getName());
        assertEquals("workflow", captured.getValue().getModule());
        assertFalse(Files.exists(downloadedFile.get()));
    }

    @Test
    @DisplayName("上传接口未返回有效文件ID时失败且清理临时文件")
    void shouldFailAndCleanWhenUploadResultInvalid() throws Exception {
        when(upload.uploadLocalFile(any(File.class), anyLong(), isNull(), any()))
                .thenReturn(null, new FileObj());

        assertThrows(IOException.class, () -> service.upload(param));
        assertFalse(Files.exists(downloadedFile.get()));
        assertThrows(IOException.class, () -> service.upload(param));
        assertFalse(Files.exists(downloadedFile.get()));
    }

    @Test
    @DisplayName("下载失败时清理部分文件且不调用系统上传")
    void shouldCleanAndNotUploadWhenDownloadFails() throws Exception {
        doAnswer(invocation -> {
            Path target = invocation.getArgument(1);
            downloadedFile.set(target);
            Files.write(target, new byte[]{1});
            throw new IOException("下载中断");
        }).when(download).download(eq(param), any(Path.class));

        assertThrows(IOException.class, () -> service.upload(param));

        verifyNoInteractions(upload);
        assertFalse(Files.exists(downloadedFile.get()));
    }

    @Test
    @DisplayName("系统上传抛出异常时仍清理临时文件")
    void shouldCleanWhenUploadThrows() throws Exception {
        when(upload.uploadLocalFile(any(File.class), anyLong(), isNull(), any()))
                .thenThrow(new IllegalStateException("上传失败"));

        assertThrows(IllegalStateException.class, () -> service.upload(param));

        assertFalse(Files.exists(downloadedFile.get()));
    }

    @Test
    @DisplayName("上传用户缺失或非法时不访问FTP和系统上传接口")
    void shouldRejectMissingUser() {
        assertThrows(IllegalArgumentException.class, () -> service.upload(null));
        for (Long userId : new Long[]{null, 0L, -1L}) {
            param.setUserId(userId);
            assertThrows(IllegalArgumentException.class, () -> service.upload(param));
        }
        verifyNoInteractions(download, upload);
    }
}
