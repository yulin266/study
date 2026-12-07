# 学习路线

每一阶段先读笔记，再运行对应示例，最后完成一个可观察的练习结果。

| 阶段 | 阅读入口 | 代码入口 | 建议完成的练习 |
| --- | --- | --- | --- |
| 1. Java SE | [基础章节](../notes/01-java-se/README.md) | [Java SE 示例](../examples/00-java-se/README.md) | 比较两种排序、说明 equals 与 ==、完成文件复制 |
| 2. MySQL | [MySQL 入门](../notes/02-mysql/mysql-basics.md) | [JDBC 示例](../examples/02-jdbc/README.md) | 建表、插入一行、使用 JDBC 查询 |
| 3. HTML/CSS | [CSS 基础](../notes/03-frontend/css.md) | [静态页面](../examples/01-frontend/README.md) | 从 HTML 骨架到外部 CSS 排版 |
| 4. Java Web | [14 天目录](../notes/04-java-web-ssm/README.md)的 Day 01–07 | [Servlet 示例](../examples/03-java-web/README.md) | 部署 WAR、访问参数接口、下载文件 |
| 5. Maven 与 SSM | 同一目录的 Day 08–14 | [Maven 导读](../examples/04-maven/README.md) | 阅读依赖与 scope，跟随教程实现分层、Mapper 与业务服务 |
| 6. 综合项目 | [项目起步笔记](../notes/05-sky-take-out/day-01-project-setup.md) | [苍穹外卖](../projects/sky-take-out/README.md) | 跑通员工登录，追踪 Controller → Service → Mapper → 数据库 |

Java Web、SSM 长篇教程中的代码片段需要按章节自行组成项目。当前仓库并未提供所有章节的完整源码。

## 复习顺序

用 [Web/SSM 精简提纲](../notes/04-java-web-ssm/00-review.md)检查遗忘点，再返回具体章节；用 [知识体系精讲](../notes/06-knowledge-map/java-backend-knowledge-map.md)了解事务、缓存、并发等后续主题。

## 衔接时要注意的环境差异

Servlet 示例的源码导入 `jakarta.servlet.*`，POM 声明 Servlet 6.0；SSM 和苍穹外卖的课程资料包含较早的 Spring 技术栈。逐个项目导入对应 POM，按该章节的依赖使用相应 Servlet 容器，不要把不同教程片段直接混编。
