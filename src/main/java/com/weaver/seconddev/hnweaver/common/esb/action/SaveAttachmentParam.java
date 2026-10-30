package com.weaver.seconddev.hnweaver.common.esb.action;

import com.weaver.seconddev.hnweaver.common.constants.ActionParam;
import lombok.Data;

import java.util.List;

/** 将系统附件保存到服务器目录的输入参数。 */
@Data
public class SaveAttachmentParam {
    @ActionParam(displayName = "附件ID集合", required = true, desc = "List<String>，允许空数组；null、空字符串和纯空白ID自动跳过")
    private List<String> fileIds;

    @ActionParam(displayName = "文件存放路径", required = true, desc = "二开服务所在服务器的绝对目录路径，不存在时自动创建")
    private String targetPath;

    @ActionParam(displayName = "重名处理规则", desc = "OVERWRITE：覆盖同名文件；RENAME：扩展名前追加序号。未传时默认RENAME")
    private String duplicateRule;
}
