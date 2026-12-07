# Java 后端学习笔记与练习

按「Java SE → MySQL → HTML/CSS → Java Web → SSM → 苍穹外卖」整理的个人学习仓库，包含阶段笔记、独立示例和课程项目初始工程。

## 从这里开始

- [学习路线](docs/learning-path.md)：按阶段串联笔记、代码与练习目标。
- [笔记目录](notes/README.md)：查阅章节、14 天 Web/SSM 教程及复习提纲。
- [代码示例](examples/README.md)：查看环境要求和各示例运行入口。
- [苍穹外卖](projects/sky-take-out/README.md)：查看现有实现范围、数据库和启动方式。
- [整理记录](docs/repository-guide.md)：查看新旧目录对应、命名约定及本地归档说明。

## 目录

```text
study-demo/
├── notes/                      # 分阶段学习笔记
│   ├── 01-java-se/
│   ├── 02-mysql/
│   ├── 03-frontend/
│   ├── 04-java-web-ssm/
│   ├── 05-sky-take-out/
│   └── 06-knowledge-map/
├── examples/                   # 配套练习与构建导读
│   ├── 00-java-se/
│   ├── 01-frontend/
│   ├── 02-jdbc/
│   ├── 03-java-web/
│   └── 04-maven/
├── projects/sky-take-out/       # 后端、前端静态资源、SQL、接口及部署配置
├── assets/images/              # 原有截图资料
├── docs/                       # 学习路线、仓库维护与验证记录
└── scripts/                    # 本地内容检查
```

## 使用方式

Java SE、JDBC 和 Servlet 示例以 JDK 17 为编译目标，使用本地 Maven 构建。Servlet 示例使用 Jakarta Servlet 6.0；苍穹外卖保留原有 Spring Boot 2.7.3 技术栈，具体环境与命令见各自 README。

在仓库根目录运行内容检查：

```powershell
pwsh -ExecutionPolicy Bypass -File scripts/check-repository.ps1
```

本仓库保留学习过程。长篇讲义中的用户管理、博客等项目是教学步骤，代码目录只表示当前实际保存的练习；苍穹外卖目前以员工登录与初始模块为主。

## 提交到 GitHub

`.gitignore` 已排除编辑器配置、构建输出、本地环境配置和 `.local/` 备份。整理过程没有提交或推送 Git，也没有改写历史。

```powershell
git status --short
git add -A
git diff --cached --stat
git diff --cached
# 检查后自行提交、推送
```

课程资料、第三方前端资源和依赖的来源说明见 [资料来源](docs/sources.md)。本次未为这些资料统一添加开源许可证。
