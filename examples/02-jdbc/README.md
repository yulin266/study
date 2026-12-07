# JDBC 练习

对应 [JDBC 基础](../../notes/04-java-web-ssm/day-05-jdbc-basics.md) 和 [MySQL 入门](../../notes/02-mysql/mysql-basics.md)。整理为标准 Maven 目录，驱动由 POM 管理。

## 准备与运行

在 MySQL 客户端执行 [database/schema.sql](database/schema.sql)，会创建独立的 `jdbcstudy.users` 练习表。脚本不会清空现有表；如本机已有同名但不同结构的练习表，请使用单独的空数据库，并修改 `JDBC_URL`。

从仓库根目录进入模块，在 PowerShell 中设置连接参数：

```powershell
cd examples/02-jdbc
$env:JDBC_URL = 'jdbc:mysql://localhost:3306/jdbcstudy?serverTimezone=Asia/Shanghai'
$env:JDBC_USERNAME = 'root'
$env:JDBC_PASSWORD = '你的本地数据库密码'
mvn package dependency:copy-dependencies
java -cp "target/classes;target/dependency/*" com.kuangshen.lesson02.TestInsert
java -cp "target/classes;target/dependency/*" com.kuangshen.lesson01.JdbcFirstDemo
```

Linux/macOS 下 classpath 分隔符使用 `:`。环境变量优先于 [db.properties](src/main/resources/db.properties) 的默认值，仓库不保存本地数据库密码。

`TestInsert` 每运行一次插入一行；查询示例输出已有记录。示例使用参数化 SQL 和 try-with-resources。该表的 password 字段只是课程练习数据。
