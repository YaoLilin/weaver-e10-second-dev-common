package com.weaver.seconddev.hnweaver.common.esb.service;

import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URI;
import java.time.Duration;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Supplier;

import org.apache.commons.net.ftp.FTP;
import org.apache.commons.net.ftp.FTPClient;
import org.apache.commons.net.ftp.FTPReply;
import org.springframework.stereotype.Service;

import com.weaver.seconddev.hnweaver.common.esb.action.FtpFileUploadParam;

import cn.hutool.core.util.StrUtil;
import lombok.extern.slf4j.Slf4j;

/** 使用 FTP 二进制被动模式下载指定文件，限制传输大小并释放连接。 */
@Slf4j
@Service
public class FtpFileDownloadService {
    private static final int TIMEOUT_MILLIS = 30000;
    private static final long MAX_FILE_BYTES = 100L * 1024 * 1024;
    private final Supplier<FTPClient> clientFactory;

    /** 每次下载独立创建 FTP 连接，避免并发任务共享会话。 */
    public FtpFileDownloadService() {
        this(FTPClient::new);
    }

    FtpFileDownloadService(Supplier<FTPClient> clientFactory) {
        this.clientFactory = clientFactory;
    }

    /**
     * 下载 FTP 文件到调用方指定的临时文件。<br>
     * 连接和读取超时为30秒，单个文件最大100 MiB；调用方负责清理临时文件。
     * 
     * @param param  FTP连接信息和远程文件路径
     * @param target 本地临时文件
     * @throws IOException 连接、登录、下载失败或超过大小上限
     */
    public void download(FtpFileUploadParam param, Path target) throws IOException {
        URI address = parseAddress(param.getFtpServerAddress());
        validateCredentials(param);
        getFileName(param.getFtpFilePath());
        FTPClient client = clientFactory.get();
        try {
            connect(client, address, param);
            log.info("开始下载FTP文件，主机：{}，文件：{}", address.getHost(), param.getFtpFilePath());
            try (OutputStream output = new LimitedOutputStream(Files.newOutputStream(target), MAX_FILE_BYTES)) {
                boolean downloaded = client.retrieveFile(param.getFtpFilePath(), output);
                if (!downloaded) {
                    throw new IOException("FTP文件下载失败，状态码：" + client.getReplyCode());
                }
            }
            log.info("FTP文件下载完成，文件：{}", param.getFtpFilePath());
        } finally {
            disconnect(client);
        }
    }

    /**
     * 从合法 FTP 文件路径中提取原始文件名。
     * 
     * @param path FTP文件路径
     * @return 不含目录的文件名
     */
    public String getFileName(String path) {
        boolean invalidPath = StrUtil.isBlank(path) || !path.startsWith("/") || path.endsWith("/")
                || path.contains("\\") || path.chars().anyMatch(Character::isISOControl);
        if (invalidPath) {
            throw new IllegalArgumentException("FTP文件路径必须是以 / 开头且包含文件名的路径");
        }
        for (String segment : path.split("/")) {
            boolean traversal = ".".equals(segment) || "..".equals(segment);
            if (traversal) {
                throw new IllegalArgumentException("FTP文件路径不能包含 . 或 .. 目录");
            }
        }
        return path.substring(path.lastIndexOf('/') + 1);
    }

    private URI parseAddress(String address) {
        if (StrUtil.isBlank(address)) {
            throw new IllegalArgumentException("FTP服务器地址不能为空");
        }
        URI uri = URI.create(address.contains("://") ? address : "ftp://" + address);
        boolean invalid = !"ftp".equalsIgnoreCase(uri.getScheme()) || StrUtil.isBlank(uri.getHost())
                || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || uri.getPort() == 0 || uri.getPort() > 65535
                || !(StrUtil.isEmpty(uri.getPath()) || "/".equals(uri.getPath()));
        if (invalid) {
            throw new IllegalArgumentException("FTP服务器地址应为主机名或 ftp://主机:端口，不包含账号或文件路径");
        }
        return uri;
    }

    private void validateCredentials(FtpFileUploadParam param) {
        boolean missing = StrUtil.isBlank(param.getUsername()) || StrUtil.isBlank(param.getPassword());
        if (missing) {
            throw new IllegalArgumentException("FTP用户名和密码不能为空");
        }
        boolean controlCharacters = param.getUsername().chars().anyMatch(Character::isISOControl)
                || param.getPassword().chars().anyMatch(Character::isISOControl);
        if (controlCharacters) {
            throw new IllegalArgumentException("FTP用户名和密码不能包含控制字符");
        }
    }

    private void connect(FTPClient client, URI address, FtpFileUploadParam param) throws IOException {
        client.setConnectTimeout(TIMEOUT_MILLIS);
        client.setDefaultTimeout(TIMEOUT_MILLIS);
        client.setDataTimeout(Duration.ofMillis(TIMEOUT_MILLIS));
        client.setControlEncoding("UTF-8");
        int port = address.getPort() == -1 ? 21 : address.getPort();
        client.connect(address.getHost(), port);
        client.setSoTimeout(TIMEOUT_MILLIS);
        if (!FTPReply.isPositiveCompletion(client.getReplyCode())) {
            throw new IOException("FTP连接失败，状态码：" + client.getReplyCode());
        }
        if (!client.login(param.getUsername(), param.getPassword())) {
            throw new IOException("FTP登录失败，请检查用户名和密码");
        }
        client.enterLocalPassiveMode();
        if (!client.setFileType(FTP.BINARY_FILE_TYPE)) {
            throw new IOException("FTP设置二进制传输模式失败");
        }
    }

    private void disconnect(FTPClient client) {
        if (!client.isConnected()) {
            return;
        }
        try {
            client.logout();
        } catch (IOException exception) {
            log.warn("FTP退出登录失败", exception);
        } finally {
            try {
                client.disconnect();
            } catch (IOException exception) {
                log.warn("FTP断开连接失败", exception);
            }
        }
    }

    /** 限制下载字节数，防止远程文件无限占用本地磁盘。 */
    static class LimitedOutputStream extends FilterOutputStream {
        private final long limit;
        private long written;

        LimitedOutputStream(OutputStream output, long limit) {
            super(output);
            this.limit = limit;
        }

        @Override
        public void write(int value) throws IOException {
            write(new byte[] { (byte) value }, 0, 1);
        }

        @Override
        public void write(byte[] bytes, int offset, int length) throws IOException {
            if (written + length > limit) {
                throw new IOException("FTP文件超过下载大小上限");
            }
            out.write(bytes, offset, length);
            written += length;
        }
    }
}
