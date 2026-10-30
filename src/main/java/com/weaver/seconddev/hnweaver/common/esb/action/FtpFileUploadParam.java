package com.weaver.seconddev.hnweaver.common.esb.action;

import com.alibaba.fastjson.annotation.JSONField;
import com.weaver.seconddev.hnweaver.common.constants.ActionParam;
import lombok.Data;
import lombok.ToString;

/** FTP连接参数、远程文件路径及系统上传归属用户。 */
@Data
public class FtpFileUploadParam {
    @ActionParam(displayName = "FTP服务器地址", required = true, desc = "主机名或 ftp://主机:端口，未指定端口时使用21，仅支持FTP")
    private String ftpServerAddress;
    @ActionParam(displayName = "FTP文件路径", required = true, desc = "FTP账号可访问的完整文件路径，如 /nepm/uploads/example.pdf")
    private String ftpFilePath;
    @ActionParam(displayName = "FTP用户名", required = true)
    private String username;
    @ActionParam(displayName = "FTP密码", required = true)
    @ToString.Exclude
    @JSONField(serialize = false)
    private String password;
    @ActionParam(displayName = "上传用户ID", required = true, desc = "文件在系统中的归属用户ID")
    private Long userId;
}
