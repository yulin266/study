# Servlet 基础练习

构建与部署见 [上级说明](../README.md)，默认上下文为 `/servlet-basics`。

| 路径 | 行为 |
| --- | --- |
| `GET /hello?name=小明` | 返回请求参数、当前时间与请求信息 |
| `GET /download` | 下载 `files/sample.txt` |
| `GET /users`、`GET /users/5` | 返回写在代码中的模拟 JSON |
| `POST /users` | 模拟创建，返回 201 |
| `PUT /users/2` | 模拟更新 |
| `DELETE /users/3` | 模拟删除，返回 204 |

[test-api.http](test-api.http) 可在支持 HTTP 请求文件的编辑器中运行。用户接口用于观察 HTTP 方法与状态码，尚未接入数据库、持久化或完整参数校验。下载示例按 Tomcat 默认解压 WAR 的部署方式读取资源。
