package com.weaver.seconddev.hnweaver.common.esb.service;

import com.weaver.seconddev.hnweaver.common.bean.FormData;
import com.weaver.seconddev.hnweaver.common.esb.action.EbFormBatchSaveParam;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** 验证字段映射、条件值与数据格式校验，避免缺少条件时错误写入。 */
class EbFormBatchDataMapperTest {
    private final EbFormBatchDataMapper mapper = new EbFormBatchDataMapper();

    @Test
    @DisplayName("字段重命名后按目标字段获取多个条件且保留长整型主键字符串")
    void shouldMapFieldsAndResolveConditions() {
        EbFormBatchSaveParam params = params("updateOrInsert");
        mapper.validate(params);
        List<FormData> rows = mapper.map(params, fieldIds());

        assertEquals(Arrays.asList("501", "id"), mapper.conditionFieldIds(params, fieldIds()));
        assertEquals("name", rows.get(0).getMainFieldData().get(0).getFieldName());
        assertEquals("客户甲", rows.get(0).getMainFieldData().get(0).getValue());
        assertEquals("9223372036854775806", rows.get(0).getMainFieldData().get(1).getValue());
        assertEquals(2, rows.get(0).getMainFieldData().size());
    }

    @Test
    @DisplayName("部分行未提供的非条件字段不写入且显式空值保持为空")
    void shouldSkipAbsentFieldsAndKeepExplicitNull() {
        EbFormBatchSaveParam params = params("insert");
        params.getData().get(0).remove("sourceId");
        params.getData().get(0).put("sourceName", null);
        mapper.validate(params);

        List<FormData> rows = mapper.map(params, fieldIds());

        assertEquals(1, rows.get(0).getMainFieldData().size());
        assertNull(rows.get(0).getMainFieldData().get(0).getValue());
        assertTrue(mapper.conditionFieldIds(params, fieldIds()).isEmpty());
    }

    @Test
    @DisplayName("非字符串字段值转换为JSON字符串而原始JSON文本保持不变")
    void shouldSerializeNonStringValues() {
        EbFormBatchSaveParam params = params("insert");
        params.getData().get(0).put("sourceName", Arrays.asList("甲", "乙"));
        assertEquals("[\"甲\",\"乙\"]", mapper.map(params, fieldIds()).get(0)
                .getMainFieldData().get(0).getValue());
        params.getData().get(0).put("sourceName", "{ \"x\": 1 }");
        assertEquals("{ \"x\": 1 }", mapper.map(params, fieldIds()).get(0)
                .getMainFieldData().get(0).getValue());
        params.getData().get(0).put("sourceName", 0);
        assertEquals("0", mapper.map(params, fieldIds()).get(0).getMainFieldData().get(0).getValue());
    }

    @Test
    @DisplayName("更新必须提供非空条件且条件必须来自映射目标字段")
    void shouldRejectUnsafeConditions() {
        EbFormBatchSaveParam params = params("update");
        for (String condition : Arrays.asList("", " ", "sourceName", "name,name", "name, name",
                "name,,id", ",name", "name,", "name，id")) {
            params.setCondition(condition);
            assertThrows(IllegalArgumentException.class, () -> mapper.validate(params));
        }
        params.setCondition(null);
        assertThrows(IllegalArgumentException.class, () -> mapper.validate(params));
    }

    @Test
    @DisplayName("逗号分隔条件忽略两侧空格且字段名按完整名称匹配")
    void shouldTrimConditionFieldsAndMatchExactNames() {
        EbFormBatchSaveParam params = params("update");
        params.setCondition(" name , id ");
        params.getFieldMap().put("extra", "na");
        params.getData().get(0).put("extra", null);
        Map<String, String> ids = fieldIds();
        ids.put("na", "502");

        mapper.validate(params);

        assertEquals(Arrays.asList("501", "id"), mapper.conditionFieldIds(params, ids));
        assertEquals(3, mapper.map(params, ids).get(0).getMainFieldData().size());
    }

    @Test
    @DisplayName("任意行缺失或留空条件值时在写入前拒绝整个输入")
    void shouldRejectMissingConditionValues() {
        EbFormBatchSaveParam params = params("update");
        params.getData().get(0).remove("sourceId");
        assertThrows(IllegalArgumentException.class, () -> mapper.map(params, fieldIds()));
        params.getData().get(0).put("sourceId", " ");
        assertThrows(IllegalArgumentException.class, () -> mapper.map(params, fieldIds()));
    }

    @Test
    @DisplayName("拒绝重复目标映射和不存在的主表字段")
    void shouldRejectInvalidMapping() {
        EbFormBatchSaveParam params = params("insert");
        params.getFieldMap().put("sourceId", "name");
        assertThrows(IllegalArgumentException.class, () -> mapper.validate(params));
        params.getFieldMap().put("sourceId", "unknown");
        assertThrows(IllegalArgumentException.class, () -> mapper.map(params, fieldIds()));
        params.getFieldMap().put("", "id");
        assertThrows(IllegalArgumentException.class, () -> mapper.validate(params));
    }

    @Test
    @DisplayName("拒绝数字类型主键、空数据行和没有映射字段的数据行")
    void shouldRejectInvalidRows() {
        EbFormBatchSaveParam params = params("insert");
        params.getData().get(0).put("sourceId", 123L);
        assertThrows(IllegalArgumentException.class, () -> mapper.map(params, fieldIds()));
        params.setData(Collections.singletonList(null));
        assertThrows(IllegalArgumentException.class, () -> mapper.map(params, fieldIds()));
        params.setData(Collections.singletonList(Collections.emptyMap()));
        assertThrows(IllegalArgumentException.class, () -> mapper.map(params, fieldIds()));
    }

    @Test
    @DisplayName("拒绝未支持的模式和缺失的基本参数")
    void shouldRejectInvalidParameters() {
        assertThrows(IllegalArgumentException.class, () -> mapper.validate(null));
        EbFormBatchSaveParam params = params("delete");
        assertThrows(IllegalArgumentException.class, () -> mapper.validate(params));
        params.setUpdateMode("insert");
        params.setFormName(" ");
        assertThrows(IllegalArgumentException.class, () -> mapper.validate(params));
        params.setFormName("eb_customer");
        params.setData(null);
        assertThrows(IllegalArgumentException.class, () -> mapper.validate(params));
        params.setData(Collections.emptyList());
        params.setFieldMap(Collections.emptyMap());
        assertThrows(IllegalArgumentException.class, () -> mapper.validate(params));
    }

    @Test
    @DisplayName("操作用户ID必填且必须为long范围内的正整数")
    void shouldRejectInvalidUserIds() {
        EbFormBatchSaveParam params = params("insert");
        for (String userId : Arrays.asList(null, "", " ", "not-an-id", "0", "-1", "1.5",
                "9223372036854775808")) {
            params.setUserId(userId);
            assertThrows(IllegalArgumentException.class, () -> mapper.validate(params));
        }
        params.setUserId("9223372036854775806");
        assertDoesNotThrow(() -> mapper.validate(params));
    }

    private EbFormBatchSaveParam params(String mode) {
        EbFormBatchSaveParam params = new EbFormBatchSaveParam();
        params.setUserId("123");
        params.setFormName("eb_customer");
        params.setUpdateMode(mode);
        // key为输入字段名，value为目标字段dataKey。
        Map<String, String> mapping = new LinkedHashMap<>(2);
        mapping.put("sourceName", "name");
        mapping.put("sourceId", "id");
        params.setFieldMap(mapping);
        params.setCondition("name,id");
        // key为输入字段名，value为待写入的字段值。
        Map<String, Object> row = new LinkedHashMap<>(3);
        row.put("sourceName", "客户甲");
        row.put("sourceId", "9223372036854775806");
        row.put("unmapped", "忽略");
        params.setData(Collections.singletonList(row));
        return params;
    }

    private Map<String, String> fieldIds() {
        // key为目标dataKey，value为平台字段ID。
        Map<String, String> ids = new LinkedHashMap<>(2);
        ids.put("name", "501");
        ids.put("id", "id");
        return ids;
    }
}
