package com.weaver.seconddev.hnweaver.common.esb.action;

import com.weaver.common.base.entity.result.WeaResult;
import com.weaver.seconddev.hnweaver.common.AbstractEsbAction;
import com.weaver.seconddev.hnweaver.common.constants.ActionParam;
import com.weaver.seconddev.hnweaver.common.constants.EsbAction;
import com.weaver.seconddev.hnweaver.common.esb.service.SaveAttachmentService;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Map;

/** 将附件保存到二开服务本机目录，返回按输入顺序排列的实际保存路径。 */
@EsbAction(value = "SaveAttachmentAction", desc = "<p>按fileIds下载附件到targetPath指定的服务器绝对目录。"
        + "duplicateRule传OVERWRITE覆盖同名文件，传RENAME在扩展名前追加(1)、(2)等序号，默认RENAME。</p>"
        + "<p>空数组直接成功，空ID自动跳过。返回savedPaths；中途失败时已保存的文件保留。目录需具备写入权限。</p>")
@RequiredArgsConstructor
@Slf4j
public class SaveAttachmentAction extends AbstractEsbAction<SaveAttachmentParam, SaveAttachmentAction.Result> {
    private final SaveAttachmentService saveService;

    @Override
    protected @NotNull WeaResult<Result> doExecute(SaveAttachmentParam params) {
        try {
            return WeaResult.success(new Result(saveService.save(params)));
        } catch (Throwable throwable) {
            log.error("附件保存失败，目标目录：{}，附件ID：{}", params.getTargetPath(), params.getFileIds(), throwable);
            return WeaResult.fail("附件保存失败：" + throwable.getMessage(), throwable);
        }
    }

    @Override
    protected @NotNull SaveAttachmentParam convertToParamObj(Map<String, Object> params) {
        if (params == null) {
            throw new IllegalArgumentException("Action输入参数不能为空");
        }
        return convertToParamObj(params, SaveAttachmentParam.class);
    }

    /** 附件实际保存结果，路径顺序与输入附件ID一致。 */
    @Data
    @AllArgsConstructor
    public static class Result {
        @ActionParam(displayName = "实际保存路径集合", desc = "每个附件保存后的完整路径，包含重命名后的文件名")
        private List<String> savedPaths;
    }
}
