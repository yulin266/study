# 仓库整理与维护

## 新旧位置

| 原位置 | 整理后位置 |
| --- | --- |
| `aaaanotes/javase` | `notes/01-java-se` |
| `aaaanotes/mysql` | `notes/02-mysql` |
| `aaaanotes/javaweb+ai/notes` | `notes/03-frontend` |
| `aaaanotes/javaweb+ssm` | `notes/04-java-web-ssm` |
| `aaaanotes/苍穹外卖` | `notes/05-sky-take-out` |
| `aaaanotes/讲义` | `notes/06-knowledge-map` |
| `aaaabianma/src/JAVAse` | `examples/00-java-se/src/main/java/study/javase`，按主题分包 |
| `aaaanotes/javaweb+ai/*.html` | `examples/01-frontend` |
| 外卖目录中的 `jdbc1` | `examples/02-jdbc` |
| `apply` | `examples/03-java-web/servlet-hello` |
| `my-web-app` | `examples/03-java-web/servlet-basics` |
| 多层 `waimai/sky-take-out-main/...` | `projects/sky-take-out` |
| `图片` | `assets/images` |

## 命名与内容约定

- 目录以小写英文和连字符命名；中文笔记使用统一编号与简明标题。
- Java 类使用英文 PascalCase，包名表达主题；文件位置与 package 一致。
- 笔记使用 Markdown 相对链接，避免依赖 Obsidian 私有链接或本机绝对路径。
- 示例的输入数据放 `data/`，输出放 `target/`；各代码模块有独立 POM 和 README。
- Web/SSM 的 `00-overview.md` 为基础导读，`00-review.md` 为复习提纲，Day 01–14 为详细章节，保留不同阅读层次。
- 项目 API 文件描述课程目标范围，实际支持的接口以 Controller 源码为准。

## 本次修改

统一目录、章节和示例命名；补上多级索引、学习路线与运行说明。修正 Java 文件复制、JDBC 驱动与插入示例，补齐 JDBC 建表脚本、字符串示例和新闻 CSS；将管理员种子密码调整为与现有登录代码匹配的 MD5 值；用文字与代码替代缺失截图。数据库密码与 JWT 签名密钥改为本地环境变量。

## 本地备份与精简

整理前的文件快照在 `.local/original/`，包含当时未提交的代码、笔记及 IDE 状态；该目录已被 Git 忽略。

IDE 配置、Tomcat 本地配置、编译输出、手动复制的驱动 JAR、外卖原始 ZIP 与 Nginx 程序分发文件均归入 `.local/`。空 Maven 骨架、空的 `String_18` 类、空 Obsidian 视图和无实际内容的目录不作为正式学习条目；字符串示例已补成可运行版本。

前端静态发布文件保留在项目 `frontend/`，包括关联资源与 source map，因为仓库没有对应前端源码。未把这些文件当作本次开发成果。

整理没有执行 Git 提交、推送、历史重写或暂存。旧路径删除与新路径新增会在下一次 `git add -A` 时由 Git 识别；本地归档不会随正常提交进入仓库。
