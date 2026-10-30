package com.weaver.seconddev.hnweaver.common.esb.action;

import com.weaver.common.base.entity.result.WeaResult;
import com.weaver.seconddev.hnweaver.common.AbstractEsbAction;
import com.weaver.seconddev.hnweaver.common.constants.EsbAction;
import com.weaver.seconddev.hnweaver.common.esb.service.EbFormBatchSaveService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.NotNull;

import java.util.Map;

/**
 * 批量插入或更新 EB 主表数据。<p>以数据库表名定位表单，字段映射使用dataKey，条件字段按AND匹配。</p>
 * <p>每批最多1000条，批次之间不提供整体事务，失败后须核实已写入的数据再重试。</p>
 */
@EsbAction(value = "EbFormBatchSaveAction", desc = "<p>按formName数据库表名批量写入EB主表。"
        + "fieldMap的key为输入字段名，value为目标字段dataKey。condition使用逗号分隔的目标字段dataKey字符串，例如name,id，按AND匹配。</p>"
        + "<p>支持insert、update、updateOrInsert；匹配多条时全部更新。每批最多1000条，跨批次不保证整体回滚。"
        + "操作人由必填字符串参数userId指定，以该员工所属租户查询表单并执行写入。</p>")
@RequiredArgsConstructor
@Slf4j
public class EbFormBatchSaveAction extends AbstractEsbAction<EbFormBatchSaveParam, AbstractEsbAction.BaseData> {
    private final EbFormBatchSaveService saveService;

    @Override
    protected @NotNull WeaResult<BaseData> doExecute(EbFormBatchSaveParam params) {
        try {
            saveService.save(params);
            return WeaResult.success(new BaseData(true, "EB表数据批量操作成功"));
        } catch (Throwable throwable) {
            log.error("EB表数据批量操作失败，表名：{}，操作用户ID：{}", params.getFormName(), params.getUserId(), throwable);
            return WeaResult.fail(throwable.getMessage(), throwable);
        }
    }

    @Override
    protected @NotNull EbFormBatchSaveParam convertToParamObj(Map<String, Object> params) {
        if (params == null) {
            throw new IllegalArgumentException("Action输入参数不能为空");
        }
        return convertToParamObj(params, EbFormBatchSaveParam.class);
    }
}
