package com.weaver.seconddev.hnweaver.common.util;

import cn.hutool.core.collection.CollUtil;
import com.weaver.common.form.api.rest.FormRestFactory;
import com.weaver.common.form.api.rest.field.FormFieldRest;
import com.weaver.common.form.dto.field.simple.SimpleFormFieldDto;
import com.weaver.common.form.metadata.field.FormField;
import com.weaver.seconddev.hnweaver.common.constants.RpcGroup;
import com.weaver.teams.domain.user.SimpleEmployee;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jetbrains.annotations.Nullable;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * @author 姚礼林
 * @desc 表单字段工具类
 * @date 2025/9/26
 **/
@Component
@RequiredArgsConstructor
@Slf4j
public class FieldRpcUtil {

    /**
     * 字段库查询的删除状态：0 为未删除
     */
    private static final Integer NOT_DELETED = 0;

    private final FormRestFactory formRestFactory;

    /**
     * 获取表单字段库全集，含主表字段、明细表与明细列，与表单布局无关。
     *
     * <p>对应平台 {@code FormFieldRest#listAllFormFieldByFormId(Long, Integer, SimpleEmployee)}，
     * 入参没有布局标识，因此已创建但未铺入布局的字段同样返回。
     *
     * @param rpcGroup RPC组标识，用于在微服务指定对应的服务
     * @param formId 表单id
     * @param employee 用户
     * @return 字段库列表，查询不到时返回空列表
     */
    public List<SimpleFormFieldDto> listFieldLibrary(RpcGroup rpcGroup, long formId, SimpleEmployee employee) {
        FormFieldRest formFieldRest = formRestFactory.getFormFieldRest(rpcGroup.getValue());
        List<SimpleFormFieldDto> fieldLibrary = formFieldRest.listAllFormFieldByFormId(formId, NOT_DELETED, employee);
        if (CollUtil.isEmpty(fieldLibrary)) {
            log.warn("表单字段库为空，表单id：{}", formId);
            return Collections.emptyList();
        }
        return fieldLibrary;
    }

    /**
     * 根据字段名称获取字段
     * @param rpcGroup RPC组标识，用于在微服务指定对应的服务
     * @param formId 表单id
     * @param subFormId 明细表id，如果是明细字段则必需传入，主表字段可以为空
     * @param fieldName 字段名称
     * @param employee 用户
     * @return 字段信息
     */
    public Optional<FormField> getFieldByName(RpcGroup rpcGroup, long formId, @Nullable Long subFormId,
                                              String  fieldName,
                                              SimpleEmployee employee) {
        Map<Long, FormField> fieldMap = getFieldMapByForm(rpcGroup, formId, employee);
        log.debug("是否有字段数据：{}", CollUtil.isNotEmpty(fieldMap));

        return fieldMap.values().stream().filter(i -> {
                    log.debug("字段名称：{}", i.getDataKey());
                    if (subFormId != null && i.getSubForm() != null) {
                        log.debug("明细表字段，明细表id：{}", i.getSubForm().getId());
                        return i.getDataKey().equals(fieldName) &&
                                subFormId.equals(i.getSubForm().getId());
                    }
                    return i.getDataKey().equals(fieldName);
                })
                .findAny();
    }

    /**
     * 根据表单获取该表所有字段，包括明细字段
     * @param rpcGroup RPC组标识，用于在微服务指定对应的服务
     * @param formId 表单id
     * @param employee 用户
     * @return 字段信息，包括明细字段，map形式，key 为字段id
     */
    public Map<Long, FormField> getFieldMapByForm(RpcGroup rpcGroup, long formId, SimpleEmployee employee) {
        FormFieldRest formFieldRest = formRestFactory.getFormFieldRest(rpcGroup.getValue());
        return formFieldRest.getFieldMapByFormId(formId, employee);
    }
}
