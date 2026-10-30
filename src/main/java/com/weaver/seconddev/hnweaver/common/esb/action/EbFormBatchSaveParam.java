package com.weaver.seconddev.hnweaver.common.esb.action;

import java.util.List;
import java.util.Map;

import com.weaver.seconddev.hnweaver.common.constants.ActionParam;

import lombok.Data;

/** 批量插入或更新 EB 主表数据的参数，表名与字段名均使用数据库表名及 dataKey。 */
@Data
public class EbFormBatchSaveParam {
    @ActionParam(displayName = "操作用户ID", required = true,
            desc = "执行EB批量操作的员工ID，字符串类型；以该用户所属租户查询表单并执行写入")
    private String userId;

    @ActionParam(displayName = "表单数据库表名", required = true, desc = "目标EB主表的数据库表名，例如eb_customer")
    private String formName;

    /** key 为输入字段名，value 为该行输入字段值；长整型ID须传字符串。 */
    @ActionParam(displayName = "批量数据", required = true, desc = "待插入或更新的数据数组，长整型ID须传字符串；空数组不执行写入；"
            + "如果动作流无法传入 List 数据，可修改参数类型为文本，传入 JSON 数组字符串")
    private List<Map<String, Object>> data;

    /** key 为输入数据字段名，value 为目标表单字段的 dataKey，主键使用id。 */
    @ActionParam(displayName = "字段映射", required = true,
            desc = "key为输入字段名，value为目标字段dataKey(数据库字段名)；仅写入映射且在当前行存在的字段")
    private Map<String, String> fieldMap;

    @ActionParam(displayName = "更新条件字段", desc = "目标字段dataKey字符串，多个字段用英文逗号分隔，例如name,id，字段两侧可有空格，按AND匹配；"
            + "update及updateOrInsert必填，每行须通过fieldMap提供全部条件值且不能为空；insert忽略")
    private String condition;

    @ActionParam(displayName = "更新模式", required = true,
            desc = "insert仅新增；update仅更新；updateOrInsert按条件更新，未匹配时新增")
    private String updateMode;
}
