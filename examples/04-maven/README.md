# 用现有示例学习 Maven

原来分散的 `maven`、`maven1`、`jdbc` 目录只有空 POM 或无实际源码，已归入本地备份。这里使用能构建的现有模块学习 Maven。

| 观察对象 | 学习内容 |
| --- | --- |
| [Java SE POM](../00-java-se/pom.xml) | 坐标、版本、编译目标、源码编码 |
| [JDBC POM](../02-jdbc/pom.xml) | 运行时依赖、依赖复制 |
| [Servlet POM](../03-java-web/servlet-hello/pom.xml) | WAR 打包、provided scope、finalName |
| [苍穹外卖父 POM](../../projects/sky-take-out/backend/pom.xml) | parent、modules、dependencyManagement |

```powershell
mvn -f examples/02-jdbc/pom.xml dependency:tree
mvn -f projects/sky-take-out/backend/pom.xml validate
```

理论与分层设计见 [Day 08](../../notes/04-java-web-ssm/day-08-maven-layered-architecture.md)。
