# 表单助手字段接口

`GET /api/secondev/hnweaver/form-assist/field-value`

仅允许已登录的系统管理员调用。使用当前用户访问平台服务，不使用管理员身份兜底。调用方须将此接口加入 E-code 请求准入名单。

| 参数 | 类型 | 说明 |
| --- | --- | --- |
| formId | 十进制 ID 字符串 | 当前表单 SDK 的表单 ID |
| dataId | 十进制 ID 字符串 | 当前已保存记录的数据 ID |
| module | 字符串 | `workflow` 或 `ebuilderform`；省略时默认为 `workflow` |

主表与明细字段清单来自字段库，包含未铺入当前布局的字段；字段值为平台完整数据接口返回的已保存值。未保存的新建表单暂无数据 ID，不能查询完整记录。每张明细表最多返回 1000 行，超出时返回 `truncated: true`，`totalRows` 为实际行数。前端每页 50 行的分页只针对接口已返回数据。

成功返回示例：

```json
{
  "status": true,
  "data": {
    "formId": "1001",
    "dataId": "2001",
    "mainFields": [],
    "detailTables": []
  }
}
```

失败返回 `WeaResult.fail`，携带可读错误信息；不返回空数据冒充成功。

E-code 调用示例：

```javascript
const baseInfo = formSdk.getBaseInfo();
const result = await devRequest({
    url: '/api/secondev/hnweaver/form-assist/field-value',
    method: 'GET',
    params: {
        formId: baseInfo.formId,
        dataId: baseInfo.dataId,
        module: baseInfo.module,
    },
});
```

后端通过 `FormRestFactory` 按模块取得字段服务。工作流保留 `WfcFormDataRest#getFullFormData`；EB 使用 `FormRestFactory#getFormDataRest("ebuilderform")` 的 `getFullFormData`。返回数据均投影为助手 DTO，避免直接序列化平台对象产生循环引用。

部署时必须先更新后端 JAR，再更新前端 e-code 应用。旧调用方省略 module 时继续查询工作流数据；EB 前端必须配合此版本后端。
