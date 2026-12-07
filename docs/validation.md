# 整理验证记录

验证日期：2026-12-07。本机环境：Windows 11、Microsoft OpenJDK 21.0.13.1、Maven 3.9.16。Java SE、JDBC 和 Servlet 示例按 POM 的 Java 17 目标构建；未额外使用 JDK 17 重跑。

| 项目 | 结果 |
| --- | --- |
| 仓库内容检查 | Markdown 相对链接、POM XML、Java 包路径、HTML/CSS 资源均通过 |
| Java SE | Maven package 成功；15 个 main 入口运行成功 |
| IO 复制 | 默认文件和 4097 字节二进制文件复制后 SHA-256 一致；同源目标被拒绝且源文件保持完整 |
| JDBC | Maven package 成功，3 个 Java 源文件编译成功 |
| Servlet Hello | Maven package 成功，生成 servlet-hello.war |
| Servlet Basics | Maven package 成功，生成 servlet-basics.war |
| 苍穹外卖 | 父工程及 sky-common、sky-pojo、sky-server 全部构建成功，生成可执行 JAR |
| 接口与静态数据 | 3 个 JSON 文件解析成功 |
| 原图保留 | 两张截图与整理前备份逐字节一致 |
| Git | 未暂存、未提交、未推送；本地归档与构建输出已被忽略 |

构建命令使用 `mvn -B -f <模块>/pom.xml package -DskipTests`。仓库原无自动测试套件，构建成功表示编译与打包通过。

未启动 MySQL、Tomcat 或 Nginx，因此 JDBC 数据操作、Servlet HTTP 请求、苍穹外卖登录及前后端联调尚未实测。管理员初始化 SQL 的密码已按现有服务代码改为 MD5 值，避免原明文种子值与比对逻辑不一致。长篇讲义保留原内容，仅对部分基础笔记做了修订，未逐段执行所有代码片段。
