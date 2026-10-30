package com.weaver.seconddev.hnweaver.common.esb.service;

import cn.hutool.core.util.StrUtil;
import com.weaver.common.form.dto.enums.DataUpdatePolicy;
import com.weaver.ebuilder.form.client.entity.data.EBDataReqOperation;
import com.weaver.ebuilder.form.client.entity.data.EBDataReqOperationInfo;
import com.weaver.ebuilder.form.client.entity.data.EBDataUpdateType;
import com.weaver.seconddev.hnweaver.common.EbFormDataChangeClient;
import com.weaver.seconddev.hnweaver.common.bean.FormData;
import com.weaver.seconddev.hnweaver.common.bean.ResultAndMsg;
import com.weaver.seconddev.hnweaver.common.constants.DatasourceGroupType;
import com.weaver.seconddev.hnweaver.common.constants.DetailUpdateType;
import com.weaver.seconddev.hnweaver.common.domain.entity.FormEntity;
import com.weaver.seconddev.hnweaver.common.domain.entity.FormFieldEntity;
import com.weaver.seconddev.hnweaver.common.esb.action.EbFormBatchSaveParam;
import com.weaver.seconddev.hnweaver.common.service.FieldInfoService;
import com.weaver.seconddev.hnweaver.common.service.FormInfoService;
import com.weaver.teams.domain.user.SimpleEmployee;
import com.weaver.workflow.common.cfg.org.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** 按数据库表名定位 EB 表单，以平台批量接口插入或按多个条件字段更新主表数据。 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EbFormBatchSaveService {
    private static final int BATCH_SIZE = 1000;
    private static final DatasourceGroupType GROUP = DatasourceGroupType.WEAVER_EBUILDER_FORM_SERVICE;
    private final FormInfoService formInfoService;
    private final FieldInfoService fieldInfoService;
    private final EbFormDataChangeClient changeClient;
    private final UserService userService;
    private final EbFormBatchDataMapper dataMapper;

    /**
     * 批量写入数据，每1000条调用一次EB接口，任一批次失败立即停止。
     * <p>在写入前校验全部行。跨批次不保证整体回滚，失败提示中的条数指已成功提交的输入行数。</p>
     * @param params 操作用户ID、表名、模式、输入数据、字段映射与AND条件字段
     */
    public void save(EbFormBatchSaveParam params) {
        dataMapper.validate(params);
        if (params.getData().isEmpty()) {
            log.info("EB批量写入数据为空，表名：{}", params.getFormName());
            return;
        }
        SimpleEmployee user = userService.getSimpleEmployeeById(Long.parseLong(params.getUserId()));
        if (user == null) {
            throw new IllegalArgumentException("EB操作用户不存在，userId：" + params.getUserId());
        }
        if (StrUtil.isBlank(user.getTenantKey())) {
            throw new IllegalStateException("EB操作用户缺少租户信息");
        }
        FormEntity form = formInfoService.getFormByTableName(GROUP, params.getFormName(), user.getTenantKey())
                .orElseThrow(() -> new IllegalArgumentException("当前租户下找不到EB表单：" + params.getFormName()));
        // key为主表字段dataKey，value为平台字段ID，主键id保持平台规定的字面量。
        Map<String, String> fieldIds = loadFieldIds(form.getId());
        List<FormData> rows = dataMapper.map(params, fieldIds);
        EBDataReqOperation operation = buildOperation(params, fieldIds);
        log.info("开始EB批量写入，表名：{}，表单ID：{}，操作用户ID：{}，模式：{}，输入行数：{}",
                params.getFormName(), form.getId(), params.getUserId(), params.getUpdateMode(), rows.size());
        writeBatches(params, form.getId(), rows, operation, user);
    }

    private Map<String, String> loadFieldIds(long formId) {
        List<FormFieldEntity> fields = fieldInfoService.getFieldsByFormId(GROUP, formId);
        // key为主表字段dataKey，value为平台字段ID。
        Map<String, String> fieldIds = new HashMap<>(fields.size() + 1);
        for (FormFieldEntity field : fields) {
            if (field.getSubFormId() == null) {
                fieldIds.put(field.getDataKey(), field.getId().toString());
            }
        }
        fieldIds.put("id", "id");
        return fieldIds;
    }

    private EBDataReqOperation buildOperation(EbFormBatchSaveParam params, Map<String, String> fieldIds) {
        EBDataReqOperationInfo main = new EBDataReqOperationInfo();
        main.setUpdateFieldIds(dataMapper.conditionFieldIds(params, fieldIds));
        main.setNeedAdd("updateOrInsert".equals(params.getUpdateMode()));
        main.setUpdatePolicy(DataUpdatePolicy.ALL);
        EBDataReqOperation operation = new EBDataReqOperation();
        operation.setUpdateType(EBDataUpdateType.updatePolicy);
        operation.setAsyncPostProcess(false);
        operation.setMainData(main);
        return operation;
    }

    /** 按接口上限分批写入；失败批次可能部分生效，不自动重试以避免重复插入。 */
    private void writeBatches(EbFormBatchSaveParam params, long formId, List<FormData> rows,
                              EBDataReqOperation operation, SimpleEmployee user) {
        for (int offset = 0; offset < rows.size(); offset += BATCH_SIZE) {
            int end = Math.min(offset + BATCH_SIZE, rows.size());
            List<FormData> batch = rows.subList(offset, end);
            ResultAndMsg result;
            try {
                if ("insert".equals(params.getUpdateMode())) {
                    result = changeClient.batchInsert(batch, formId, user);
                } else {
                    result = changeClient.batchUpdate(batch, formId, operation, DetailUpdateType.UPDATE, user);
                }
            } catch (Exception exception) {
                throw new IllegalStateException(batchFailure(offset) + exception.getMessage(), exception);
            }
            boolean failed = result == null || !result.isSuccess();
            if (failed) {
                String message = result == null ? "EB批量接口未返回结果" : result.getMsg();
                throw new IllegalStateException(batchFailure(offset) + message);
            }
            log.info("EB批次提交成功，表名：{}，已提交输入行数：{}/{}", params.getFormName(), end, rows.size());
        }
    }

    private String batchFailure(int offset) {
        return "第" + (offset / BATCH_SIZE + 1) + "批失败，此前" + offset
                + "条输入已提交成功；本批可能部分生效，请核实后重试：";
    }
}
