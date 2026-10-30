package com.weaver.seconddev.hnweaver.common.esb.action;

import java.util.Map;

import org.jetbrains.annotations.NotNull;

import com.weaver.common.base.entity.result.WeaResult;
import com.weaver.seconddev.hnweaver.common.AbstractEsbAction;
import com.weaver.seconddev.hnweaver.common.constants.ActionParam;
import com.weaver.seconddev.hnweaver.common.constants.EsbAction;
import com.weaver.seconddev.hnweaver.common.esb.service.FtpFileUploadService;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/** 下载 FTP 文件并上传到系统，以字符串返回文件 ID；入口日志不记录连接密码。 */
@EsbAction(value = "FtpFileUploadAction", desc = "<p>按FTP服务器地址、文件路径、用户名和密码下载单个文件，"
        + "使用userId作为上传用户，返回系统文件ID：fileId（字符串）。</p>"
        + "<p>支持FTP二进制被动传输，默认端口21；单文件最大100 MiB，连接及读取超时30秒。</p>")
@RequiredArgsConstructor
@Slf4j
public class FtpFileUploadAction extends AbstractEsbAction<FtpFileUploadParam, FtpFileUploadAction.Result> {
    private final FtpFileUploadService uploadService;

    @Override
    protected @NotNull WeaResult<Result> doExecute(FtpFileUploadParam params) {
        try {
            return WeaResult.success(new Result(uploadService.upload(params)));
        } catch (Throwable throwable) {
            log.error("FTP文件下载或上传失败", throwable);
            return WeaResult.fail("FTP文件下载或上传失败，请检查连接参数、远程文件和系统上传日志",throwable);
        }
    }

    @Override
    protected @NotNull FtpFileUploadParam convertToParamObj(Map<String, Object> params) {
        if (params == null) {
            throw new IllegalArgumentException("Action输入参数不能为空");
        }
        return convertToParamObj(params, FtpFileUploadParam.class);
    }

    /** 系统文件上传结果，使用字符串避免长整型文件ID精度丢失。 */
    @Data
    @AllArgsConstructor
    public static class Result {
        @ActionParam(displayName = "文件ID", desc = "FTP文件上传到系统后返回的文件ID，字符串类型")
        private String fileId;
    }
}
