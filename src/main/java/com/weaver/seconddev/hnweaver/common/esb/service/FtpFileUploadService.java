package com.weaver.seconddev.hnweaver.common.esb.service;

import com.weaver.seconddev.hnweaver.common.esb.action.FtpFileUploadParam;
import com.weaver.eteams.file.client.file.FileObj;
import com.weaver.eteams.file.client.param.RemoteUploadParam;
import com.weaver.file.ud.api.FileUploadService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** 将 FTP 文件下载到临时目录，上传至系统并返回文件 ID。 */
@Service
@Slf4j
@RequiredArgsConstructor
public class FtpFileUploadService {
    private final FtpFileDownloadService downloadService;
    private final FileUploadService fileUploadService;

    /**
     * 下载并上传单个 FTP 文件，成功或失败后均清理本地临时文件。
     * @param param FTP连接参数、文件路径及上传用户ID
     * @return 系统文件ID的字符串形式
     * @throws IOException 下载、上传失败或文件ID缺失
     */
    public String upload(FtpFileUploadParam param) throws IOException {
        if (param == null) {
            throw new IllegalArgumentException("Action输入参数不能为空");
        }
        boolean invalidUser = param.getUserId() == null || param.getUserId() <= 0;
        if (invalidUser) {
            throw new IllegalArgumentException("上传用户ID userId 必须为正整数");
        }
        String fileName = downloadService.getFileName(param.getFtpFilePath());
        Path temporaryFile = Files.createTempFile("ftp-system-upload-", ".tmp");
        try {
            downloadService.download(param, temporaryFile);
            RemoteUploadParam uploadParam = new RemoteUploadParam(fileName,
                    String.valueOf(System.currentTimeMillis()), "workflow");
            log.info("开始上传FTP文件到系统，文件名：{}，上传用户ID：{}", fileName, param.getUserId());
            log.debug("FTP文件上传参数：{}", uploadParam);
            FileObj file = fileUploadService.uploadLocalFile(temporaryFile.toFile(), param.getUserId(), null,
                    uploadParam);
            boolean uploadFailed = file == null || file.getId() == null || file.getId() <= 0;
            if (uploadFailed) {
                throw new IOException("系统文件上传失败，未返回有效文件ID");
            }
            log.debug("FTP文件上传返回文件ID：{}", file.getId());
            log.info("FTP文件上传完成，文件名：{}，文件ID：{}", fileName, file.getId());
            return String.valueOf(file.getId());
        } finally {
            deleteTemporaryFile(temporaryFile);
        }
    }

    private void deleteTemporaryFile(Path temporaryFile) {
        try {
            Files.deleteIfExists(temporaryFile);
        } catch (IOException exception) {
            log.error("FTP上传临时文件清理失败，文件：{}", temporaryFile, exception);
        }
    }
}
