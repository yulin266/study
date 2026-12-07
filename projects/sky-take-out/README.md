# 苍穹外卖学习工程

由原课程资料整理。后端目前包含员工登录、退出、JWT 拦截器及公共模块；菜品、订单等 DTO/VO 和完整 API 资料保留为后续学习参考，尚不代表相关业务已实现。前端为原资料中的静态发布文件，未包含前端源码与构建工程。

## 目录

| 目录 | 内容 |
| --- | --- |
| [backend](backend/pom.xml) | Spring Boot 2.7.3 多模块工程：sky-common、sky-pojo、sky-server |
| [frontend](frontend/index.html) | 管理端静态发布文件及资源 |
| [database](database/design.md) | 数据库设计与初始化 SQL |
| [api](api/README.md) | 管理端、用户端接口资料 |
| [deploy](deploy/README.md) | Nginx 配置与部署方法 |

## 启动步骤

1. 准备 JDK 17、Maven 与 MySQL。后端保留课程原有依赖版本。
2. 在专用练习数据库中执行 [sky.sql](database/sky.sql)。**该脚本包含 DROP TABLE，会重建 `sky_take_out` 中的同名表。**
3. 在当前 PowerShell 设置数据库密码和 JWT 密钥；其他连接字段的默认值见 [.env.example](.env.example)。该文件仅供参考，Spring Boot 不会自动加载它。
4. 构建并启动后端，再按部署说明启动 Nginx。

从仓库根目录执行：

```powershell
$env:DB_PASSWORD = '你的本地数据库密码'
$env:JWT_ADMIN_SECRET = '你自行设置的本地签名密钥'
# 可选：DB_HOST、DB_PORT、DB_NAME、DB_USERNAME
mvn -f projects/sky-take-out/backend/pom.xml package -DskipTests
java -jar projects/sky-take-out/backend/sky-server/target/sky-server-1.0-SNAPSHOT.jar
```

后端默认端口 8080，接口文档入口 `/doc.html`，员工登录接口 `POST /admin/employee/login`。默认数据中管理员账号为 `admin`，初始密码为 `123456`。数据库与签名密钥配置见 [application.yml](backend/sky-server/src/main/resources/application.yml)。

源码调用链：`EmployeeController` → `EmployeeServiceImpl` → `EmployeeMapper` → `employee` 表。对照 [Day 01 笔记](../../notes/05-sky-take-out/day-01-project-setup.md) 阅读。

登录保留课程中的 MD5 比对实现。服务仅作为学习工程；本次验证范围见 [验证记录](../../docs/validation.md)。
