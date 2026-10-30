package com.weaver.seconddev.hnweaver.common.esb.service;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSON;
import com.weaver.seconddev.hnweaver.common.bean.FormData;
import com.weaver.seconddev.hnweaver.common.bean.FormFieldData;
import com.weaver.seconddev.hnweaver.common.esb.action.EbFormBatchSaveParam;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 校验批量数据及字段映射，将输入数据转换成 EB 批量接口需要的主表数据。 */
@Component
public class EbFormBatchDataMapper {
    /**
     * 校验模式、表名、映射与条件配置，在任何写入前拒绝无条件更新。
     * @param params 批量写入参数
     */
    public void validate(EbFormBatchSaveParam params) {
        if (params == null) {
            throw new IllegalArgumentException("批量写入参数不能为空");
        }
        boolean validMode = "insert".equals(params.getUpdateMode()) || "update".equals(params.getUpdateMode())
                || "updateOrInsert".equals(params.getUpdateMode());
        if (!validMode) {
            throw new IllegalArgumentException("updateMode仅支持insert、update、updateOrInsert");
        }
        if (StrUtil.isBlank(params.getFormName())) {
            throw new IllegalArgumentException("formName不能为空");
        }
        validateUserId(params.getUserId());
        if (params.getData() == null) {
            throw new IllegalArgumentException("data不能为空");
        }
        validateFieldMap(params.getFieldMap());
        if (!"insert".equals(params.getUpdateMode())) {
            validateCondition(params);
        }
    }

    /**
     * 转换全部输入行，保留显式空值，未传入的映射字段不参与写入。
     * @param params 批量写入参数
     * @param fieldIds key为目标主表dataKey，value为平台字段ID（主键为字面量id）
     * @return 完成校验的全部数据行
     */
    public List<FormData> map(EbFormBatchSaveParam params, Map<String, String> fieldIds) {
        for (String target : params.getFieldMap().values()) {
            if (!fieldIds.containsKey(target)) {
                throw new IllegalArgumentException("目标主表字段不存在：" + target);
            }
        }
        List<FormData> rows = new ArrayList<>(params.getData().size());
        List<String> conditions = conditionFields(params);
        for (int index = 0; index < params.getData().size(); index++) {
            FormData row = mapRow(params, index, conditions);
            rows.add(row);
        }
        return rows;
    }

    /**
     * 将AND匹配的条件字段转换为平台字段ID。
     * @param params 批量写入参数
     * @param fieldIds key为目标主表dataKey，value为平台字段ID
     * @return 条件字段ID列表，insert模式返回空列表
     */
    public List<String> conditionFieldIds(EbFormBatchSaveParam params, Map<String, String> fieldIds) {
        List<String> ids = new ArrayList<>();
        if (!"insert".equals(params.getUpdateMode())) {
            for (String name : conditionFields(params)) {
                ids.add(fieldIds.get(name));
            }
        }
        return ids;
    }

    private void validateUserId(String userId) {
        if (StrUtil.isBlank(userId)) {
            throw new IllegalArgumentException("操作用户ID userId不能为空");
        }
        try {
            boolean positiveId = Long.parseLong(userId) > 0;
            if (!positiveId) {
                throw new IllegalArgumentException("操作用户ID userId须为正整数");
            }
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("操作用户ID userId须为long范围内的正整数字符串", exception);
        }
    }

    private void validateFieldMap(Map<String, String> fieldMap) {
        boolean emptyMapping = fieldMap == null || fieldMap.isEmpty();
        if (emptyMapping) {
            throw new IllegalArgumentException("fieldMap不能为空");
        }
        Set<String> targets = new HashSet<>();
        for (Map.Entry<String, String> field : fieldMap.entrySet()) {
            boolean blankField = StrUtil.isBlank(field.getKey()) || StrUtil.isBlank(field.getValue());
            if (blankField) {
                throw new IllegalArgumentException("fieldMap的输入字段名和目标字段名不能为空");
            }
            if (!targets.add(field.getValue())) {
                throw new IllegalArgumentException("fieldMap不能重复映射目标字段：" + field.getValue());
            }
        }
    }

    private void validateCondition(EbFormBatchSaveParam params) {
        List<String> conditions = conditionFields(params);
        Set<String> unique = new HashSet<>();
        for (String condition : conditions) {
            boolean invalid = StrUtil.isBlank(condition) || !params.getFieldMap().containsValue(condition)
                    || !unique.add(condition);
            if (invalid) {
                throw new IllegalArgumentException("condition须为fieldMap中的目标字段且不能重复：" + condition);
            }
        }
    }

    private FormData mapRow(EbFormBatchSaveParam params, int index, List<String> conditions) {
        // key为输入字段名，value为该行字段值。
        Map<String, Object> source = params.getData().get(index);
        if (source == null) {
            throw new IllegalArgumentException("data第" + (index + 1) + "行不能为空");
        }
        List<FormFieldData> fields = new ArrayList<>(params.getFieldMap().size());
        for (Map.Entry<String, String> mapping : params.getFieldMap().entrySet()) {
            String target = mapping.getValue();
            Object value = source.get(mapping.getKey());
            validateConditionValue(conditions, target, value, index);
            if (source.containsKey(mapping.getKey())) {
                boolean numericId = "id".equals(target) && value instanceof Number;
                if (numericId) {
                    throw new IllegalArgumentException("data第" + (index + 1) + "行主键id须为字符串");
                }
                fields.add(new FormFieldData(target, fieldValue(value)));
            }
        }
        if (fields.isEmpty()) {
            throw new IllegalArgumentException("data第" + (index + 1) + "行没有可写入的映射字段");
        }
        FormData result = new FormData();
        result.setMainFieldData(fields);
        return result;
    }

    private void validateConditionValue(List<String> conditions, String target, Object value, int index) {
        boolean conditionField = conditions.contains(target);
        boolean emptyValue = value == null || value instanceof String && StrUtil.isBlank((String) value);
        if (conditionField && emptyValue) {
            throw new IllegalArgumentException("data第" + (index + 1) + "行缺少条件值：" + target);
        }
    }

    /** 按英文逗号解析条件，保留空项供校验拒绝，避免多余逗号被静默忽略。 */
    private List<String> conditionFields(EbFormBatchSaveParam params) {
        if ("insert".equals(params.getUpdateMode())) {
            return Collections.emptyList();
        }
        if (StrUtil.isBlank(params.getCondition())) {
            throw new IllegalArgumentException("更新模式必须提供condition，禁止无条件更新");
        }
        String[] names = params.getCondition().split(",", -1);
        List<String> fields = new ArrayList<>(names.length);
        for (String name : names) {
            fields.add(name.trim());
        }
        return fields;
    }

    private String fieldValue(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof String) {
            return (String) value;
        }
        return JSON.toJSONString(value);
    }
}
