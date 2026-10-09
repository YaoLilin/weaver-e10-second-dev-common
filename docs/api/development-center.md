# 开发中心查询接口

开发中心接口只允许当前登录的系统管理员访问。每个接口在读取文档、索引或源码前，通过 `UserContext.getCurrentUser()` 获取当前用户，并使用 `isAdmin()` 校验系统管理员角色。保留 `@WeaPermission(publicPermission = true)` 供平台注册接口，角色限制由后端显式执行。

未登录或非系统管理员访问时，抛出 `DevelopmentCenterAccessException`，由现有全局异常处理器转换为 `WeaResult` 业务失败响应，提示分别为“接口需登录后调用”和“仅系统管理员可访问开发中心”。不使用管理员账号兜底。

| 方法 | 路径 | 参数 | 成功响应的 data |
| --- | --- | --- | --- |
| GET | `/api/secondev/development-center/projects` | 无 | 开发项目列表，每项含 `projectId`、`projectName` |
| GET | `/api/secondev/development-center/projects/{projectId}` | `projectId`：开发编号 | 文档详情：`projectId`、`projectName`、`content` |
| GET | `/api/secondev/development-center/projects/{projectId}/source-tree` | `projectId`：开发编号 | 源码树节点列表，每项含 `name`、`path`、`leaf`、`children` |
| GET | `/api/secondev/development-center/projects/{projectId}/source-file` | `projectId`：开发编号；查询参数 `path`：索引中的源码相对路径 | 源码详情：`path`、`content` |

调用示例（使用当前登录会话，以部署系统同源路径调用）：

```text
GET /api/secondev/development-center/projects
GET /api/secondev/development-center/projects/{projectId}/source-file?path={sourcePath}
```

成功响应的 `data` 示例（项目列表为空时）：

```json
[]
```

所有接口统一返回 `WeaResult`。项目或源码不存在时返回失败结果及对应中文提示。源码只能从指定项目的源码索引中读取，无法通过任意路径访问其它资源。图片读取失败时保留原 Markdown 图片引用，并记录包含异常堆栈的诊断日志。
