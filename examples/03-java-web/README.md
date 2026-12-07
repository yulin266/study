# Servlet 示例

对应 [Day 02：环境与 Servlet 入门](../../notes/04-java-web-ssm/day-02-servlet-setup.md) 和 [Day 03：Servlet 进阶](../../notes/04-java-web-ssm/day-03-servlet-advanced.md)。

| 模块 | 内容 | WAR 名称与默认上下文 |
| --- | --- | --- |
| [servlet-hello](servlet-hello/README.md) | 生命周期、GET / POST | `servlet-hello.war` → `/servlet-hello` |
| [servlet-basics](servlet-basics/README.md) | 参数、模拟用户接口、文件下载 | `servlet-basics.war` → `/servlet-basics` |

两者使用 JDK 17+、Jakarta Servlet 6.0、Tomcat 10.1。每个示例独立部署；POM 的 provided 依赖由 Tomcat 在运行时提供。

```powershell
mvn -f examples/03-java-web/servlet-hello/pom.xml package
mvn -f examples/03-java-web/servlet-basics/pom.xml package
```

把各模块 `target/` 下的 WAR 复制到自己的 Tomcat `webapps/` 目录后启动 Tomcat。浏览器地址为 `http://localhost:8080/servlet-hello/` 和 `http://localhost:8080/servlet-basics/`。如果 IDE 自定义了上下文路径，以实际部署设置为准。
