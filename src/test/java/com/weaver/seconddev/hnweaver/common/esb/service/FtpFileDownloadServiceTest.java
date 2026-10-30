package com.weaver.seconddev.hnweaver.common.esb.service;

import com.weaver.seconddev.hnweaver.common.esb.action.FtpFileUploadParam;
import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** FTP下载测试，使用替身连接隔离真实FTP服务器。 */
class FtpFileDownloadServiceTest {
    @TempDir
    Path temporaryDirectory;
    private FTPClient client;
    private FtpFileDownloadService service;
    private FtpFileUploadParam param;

    @BeforeEach
    void setUp() throws Exception {
        client = mock(FTPClient.class);
        service = new FtpFileDownloadService(() -> client);
        param = new FtpFileUploadParam();
        param.setFtpServerAddress("ftp://ftp.example.test:2121");
        param.setFtpFilePath("/files/采购文件.pdf");
        param.setUsername("test-user");
        param.setPassword("test-password");
        when(client.getReplyCode()).thenReturn(220);
        when(client.login(anyString(), anyString())).thenReturn(true);
        when(client.setFileType(FTP.BINARY_FILE_TYPE)).thenReturn(true);
        when(client.isConnected()).thenReturn(true);
        when(client.retrieveFile(anyString(), any(OutputStream.class))).thenAnswer(invocation -> {
            OutputStream output = invocation.getArgument(1);
            output.write(new byte[]{0, 1, -1, 13, 10});
            return true;
        });
    }

    @Test
    @DisplayName("指定端口下载二进制文件并关闭FTP连接")
    void shouldDownloadBinaryFileAndCloseConnection() throws Exception {
        Path target = temporaryDirectory.resolve("download.tmp");

        service.download(param, target);

        assertArrayEquals(new byte[]{0, 1, -1, 13, 10}, Files.readAllBytes(target));
        verify(client).connect("ftp.example.test", 2121);
        verify(client).setDataTimeout(Duration.ofSeconds(30));
        verify(client).enterLocalPassiveMode();
        verify(client).setFileType(FTP.BINARY_FILE_TYPE);
        verify(client).logout();
        verify(client).disconnect();
    }

    @Test
    @DisplayName("主机地址未配置端口时使用21端口")
    void shouldUseDefaultPort() throws Exception {
        param.setFtpServerAddress("ftp.example.test");

        service.download(param, temporaryDirectory.resolve("download.tmp"));

        verify(client).connect("ftp.example.test", 21);
    }

    @Test
    @DisplayName("FTP登录失败时不下载文件且仍释放连接")
    void shouldCloseConnectionWhenLoginFails() throws Exception {
        when(client.login(anyString(), anyString())).thenReturn(false);

        assertThrows(IOException.class, () -> service.download(param, temporaryDirectory.resolve("download.tmp")));

        verify(client, never()).retrieveFile(anyString(), any());
        verify(client).disconnect();
    }

    @Test
    @DisplayName("FTP服务器返回下载失败时抛出异常并释放连接")
    void shouldFailWhenRetrieveReturnsFalse() throws Exception {
        when(client.retrieveFile(anyString(), any())).thenReturn(false);

        assertThrows(IOException.class, () -> service.download(param, temporaryDirectory.resolve("download.tmp")));

        verify(client).disconnect();
    }

    @Test
    @DisplayName("FTP连接异常时仍尝试释放已连接资源")
    void shouldCloseConnectionWhenConnectThrows() throws Exception {
        doThrow(new IOException("连接失败")).when(client).connect(anyString(), anyInt());

        assertThrows(IOException.class, () -> service.download(param, temporaryDirectory.resolve("download.tmp")));

        verify(client).disconnect();
    }

    @Test
    @DisplayName("非法地址协议账号信息和路径在连接前拒绝")
    void shouldRejectInvalidAddressesBeforeConnecting() throws Exception {
        for (String address : new String[]{"", "sftp://ftp.example.test", "ftp://u:p@ftp.example.test",
                "ftp://ftp.example.test/path", "ftp://ftp.example.test:0", "ftp://ftp.example.test:70000"}) {
            param.setFtpServerAddress(address);
            assertThrows(IllegalArgumentException.class,
                    () -> service.download(param, temporaryDirectory.resolve("download.tmp")));
        }
        verify(client, never()).connect(anyString(), anyInt());
    }

    @Test
    @DisplayName("空用户名密码或含控制字符时不建立连接")
    void shouldRejectInvalidCredentials() throws Exception {
        for (String password : new String[]{null, "", "abc\r\ndef"}) {
            param.setPassword(password);
            assertThrows(IllegalArgumentException.class,
                    () -> service.download(param, temporaryDirectory.resolve("download.tmp")));
        }
        verify(client, never()).connect(anyString(), anyInt());
    }

    @Test
    @DisplayName("文件路径必须包含文件名且不能含穿越目录或控制字符")
    void shouldValidateFilePath() {
        assertEquals("采购文件.pdf", service.getFileName("/files/采购文件.pdf"));
        for (String path : new String[]{null, "", "/files/", "a.pdf", "/../a.pdf", "/./a.pdf", "/a\nb.pdf"}) {
            assertThrows(IllegalArgumentException.class, () -> service.getFileName(path));
        }
    }

    @Test
    @DisplayName("下载超过大小上限时停止写入")
    void shouldEnforceDownloadSizeLimit() throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try (OutputStream limited = new FtpFileDownloadService.LimitedOutputStream(output, 3)) {
            limited.write(new byte[]{1, 2, 3});
            assertThrows(IOException.class, () -> limited.write(4));
            assertEquals(3, output.size());
        }
    }
}
