# 第 01 课：工程骨架

> 工程位置：`sky-take-out-lab/`
> 验收：`mvn -o -B package -DskipTests` 成功，`java -jar` 能启动。

## 1. 为什么要分三个模块

一个 Spring Boot 项目完全可以只建一个模块。拆开是为了**约束依赖方向**：

```text
sky-server  ──依赖──▶  sky-common
     │                    ▲
     └────依赖────▶ sky-pojo
```

- `sky-pojo` 只放数据类。它不该依赖 Spring MVC，否则任何引用实体的地方都被拖上整个 Web 层。
- `sky-common` 放返回结果、常量、异常、工具类。它被所有模块使用，所以它自己不能依赖任何业务模块。
- `sky-server` 才允许出现 Controller、Service、Mapper。

好处很具体：改 `Employee` 实体不会触发 `sky-common` 重新编译；写单元测试时也不用启动整个 Web 容器。

## 2. 父 POM 做了两件事

```xml
<modules> ... </modules>          <!-- 聚合：根目录执行一次 mvn，三个模块按序构建 -->
<dependencyManagement> ... </dependencyManagement> <!-- 只声明版本，不引入依赖 -->
```

`dependencyManagement` 里的依赖**不会真的进 classpath**，子模块需要哪个再写哪个，并且可以不写版本号。
这样全工程只有一处版本定义，不会出现 common 用 1.2.1、server 用 1.2.9 的错位。

> 常见坑：父工程 `<relativePath/>` 留空表示“去远程仓库找父 POM”；如果写成 `<relativePath/>` 却填了路径，Maven 会先找本地文件，找不到才走远程。

## 3. application.yml 的关键配置

| 配置 | 作用 |
| --- | --- |
| `spring.datasource.druid.*` | Druid 连接池 + MySQL 连接串 |
| `mybatis.mapper-locations` | XML Mapper 的位置（本课还没有 XML，启动时会提示未找到，正常） |
| `map-underscore-to-camel-case` | `create_time` → `createTime` 自动映射 |
| `log-impl: StdOutImpl` | 控制台打印 SQL，学习阶段一定要开 |
| `sky.jwt.*` | 自定义配置，由 `JwtProperties` 绑定 |

密码和密钥用 `${DB_PASSWORD:123456}` 这种写法：环境变量优先，没有就用冒号后的默认值。
**生产环境不能把密钥写死在 yml 里。**

## 4. 启动类为什么必须在 com.sky 根包

`@SpringBootApplication` 里的 `@ComponentScan` 默认扫描**启动类所在包及其子包**。
放到 `com.sky.server` 下，`com.sky.controller` 就扫不到，启动后所有接口 404。

## 自测

```bash
mvn -o -B package -DskipTests
java -jar sky-server/target/sky-server-1.0.0.jar
# 看到 "Started SkyApplication" 和 "server started" 即为成功
```

此时还没有任何接口，访问 `http://localhost:8080/` 返回 404 是正常的——下一课才有第一个接口。
