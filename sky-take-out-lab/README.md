# 苍穹外卖 · 从零手写版（sky-take-out-lab）

这是跟着课程一行一行写出来的学习工程；仓库里原来的 [`projects/sky-take-out`](../../projects/sky-take-out/README.md) 是整理好的参考版，两者互不影响：

| | 参考版 | 本工程 |
| --- | --- | --- |
| 位置 | `projects/sky-take-out` | 仓库根目录 `sky-take-out-lab` |
| 数据库 | `sky_take_out` | `sky_take_out_lab` |
| 定位 | 对照阅读、查漏补缺 | 自己动手写、每课可运行 |

## 模块划分

```text
sky-take-out-lab
├── pom.xml                 # 父工程：只做版本管理和模块聚合
├── sky-common              # 公共层：Result、常量、异常、JWT 工具、配置属性
├── sky-pojo                # 实体层：entity / dto / vo
└── sky-server              # 业务层：controller / service / mapper / handler
```

依赖方向是单向的：`sky-server → sky-common、sky-pojo`，公共层和实体层互不依赖业务代码。

## 环境

- JDK 21（源码按 Java 17 编译）
- Maven 3.9（本地仓库 `D:/soft/maven/repository`）
- MySQL 5.7，root 密码默认取环境变量 `DB_PASSWORD`，未设置时用 `123456`

## 启动

```bash
# 1. 建库建表
mysql -uroot -p --default-character-set=utf8mb4 < database/01-employee.sql

# 2. 构建
mvn -o -B package -DskipTests

# 3. 运行
java -jar sky-server/target/sky-server-1.0.0.jar
```

默认账号 `admin` / `123456`。

## 课程进度

| 课 | 内容 | 笔记 | 状态 |
| --- | --- | --- | --- |
| 01 | 工程骨架、模块拆分、统一返回 | [笔记](../../notes/05-sky-take-out/01-engineering-setup.md) | 已完成 |
| 02 | 员工表、MyBatis、登录、JWT、全局异常 | [笔记](../../notes/05-sky-take-out/02-employee-login.md) | 已完成 |
| 03 | 登录拦截器、ThreadLocal | — | 下一课 |

完整路线见 [学习路线](../../notes/05-sky-take-out/00-roadmap.md)。
