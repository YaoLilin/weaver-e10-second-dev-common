package com.weaver.seconddev.hnweaver.common.formassist.controller;

import com.weaver.common.authority.annotation.WeaPermission;
import com.weaver.common.base.entity.result.WeaResult;
import com.weaver.seconddev.hnweaver.common.formassist.domain.dto.FormFieldDataDTO;
import com.weaver.seconddev.hnweaver.common.formassist.service.FormFieldValueService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 流程表单助手接口：查询表单全部字段与字段值。
 *
 * <p>接口位于 /api/secondev 前缀下，需登录后访问；业务上再由服务层校验只有系统管理员可调用。
 *
 * @author 姚礼林
 */
@RestController
@RequestMapping("/api/secondev/hnweaver/form-assist")
@WeaPermission(publicPermission = true)
@RequiredArgsConstructor
public class FormAssistController {

    private final FormFieldValueService formFieldValueService;

    /**
     * 查询表单全部字段值，含未铺入表单布局的字段。
     *
     * @param formId 表单 ID
     * @param dataId 表单数据 ID
     * @return 主表字段与明细表分组
     */
    @GetMapping("/field-value")
    public WeaResult<FormFieldDataDTO> getFieldValue(@RequestParam Long formId, @RequestParam Long dataId) {
        return WeaResult.success(formFieldValueService.getFormFieldData(formId, dataId));
    }
}
