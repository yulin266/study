# 第 01 课：把骨架在 IDEA 里跑起来（手把手）

> 00 课是在 PowerShell 里"把文件摆到位"，本课换成鼠标：让 IDEA 认出这个 Maven 工程 → 逐个文件核对 → 跑到访问 8080 返回 404。
>
> 本课不写业务代码。每一步都给"在哪点、看什么、不对怎么办"，跟着做完，骨架就算立住了。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`

---

## 0. 开课前：先确认 00 课的产物都在

按 **Win + X** → 选 **终端**（或 Win + R 输入 `powershell`），粘下面三条：

```powershell
cd D:\study-demo\sky-take-out-rebuild
Get-ChildItem -Recurse -File -Include *.java,*.yml,*.xml | Where-Object { $_.FullName -notmatch '\\target\\' } | ForEach-Object { $_.FullName.Substring((Get-Location).Path.Length+1) }
mvn -B -N validate
```

**期望结果**：文件列表里能看到下面 6 个真的文件，最后一条出现 `BUILD SUCCESS`。

| 文件 | 位置 | 谁建的 |
| --- | --- | --- |
| `pom.xml` | 工程根目录 | 00 课第 2 步 |
| `sky-common/pom.xml` | 子模块根 | 00 课第 3 步 |
| `sky-pojo/pom.xml` | 子模块根 | 00 课第 3 步 |
| `sky-server/pom.xml` | 子模块根 | 00 课第 3 步 |
| `sky-common/src/main/java/com/sky/result/Result.java` | common 模块 | 00 课第 4 步 |
| `sky-server/src/main/java/com/sky/SkyApplication.java` | server 模块 | 00 课第 5 步 |
| `sky-server/src/main/resources/application.yml` | server 模块 | 00 课第 6 步 |

少任何一个，回 00 课对应小节补，别往下走。

**如果 `mvn -B -N validate` 报 `MissingProjectException`**：说明 `cd` 没进对目录，先用 `Get-Location` 看一眼当前路径是不是 `D:\study-demo\sky-take-out-rebuild`。

---

## 1. 让 IDEA 把这个文件夹认成 Maven 工程

这一步是 00 课没教、但后面每节课都会用到的地方。做错了会一直遇到"右键没有 `Package`、`java` 文件夹是灰的"。

1. 打开 IDEA。如果已经有别的窗口，`File → Close Project` 先回欢迎页。
2. 欢迎页点 **`Open`**（不是 `New Project`）。
3. 在弹出的选择框里，选中 **`D:\study-demo\sky-take-out-rebuild` 这个文件夹**，点 `OK`。
   - **不要**去选里面的 `pom.xml`，也不要选具体某个文件。选文件夹，IDEA 才能读出整个目录结构。
4. 右下角如果弹出 **`Load Maven Project`**，点 **`Load`**（有的版本按钮叫 `Trust Project`）。
5. 等右下角进度条转完（可能 1～3 分钟，在下载依赖）。

**期望结果**，三件事同时出现才算成功：

- 项目树里 4 个 `pom.xml` 都是**橙色的 M 图标**（不是 `</>` 这种 XML 图标）；
- 每个模块下面自动出现 `src/main/java`，而且 `java` 是**蓝色**的（不是灰色文件夹）；
- 右键 `java` 文件夹 → `New`，菜单里有 **`Package`**。

**如果第 4 步没弹提示，或三件事没出现**，按顺序试：

| 现象                                | 手怎么动                                                                                 |
| --------------------------------- | ------------------------------------------------------------------------------------ |
| `pom.xml` 还是 `</>` 图标             | 右键**根目录的 `pom.xml`** → 菜单里点 `Add as Maven Project`                                   |
| 右键 pom 没有这一项                      | 右侧 **Maven 面板** → 左上角 **`+`** → 选中根 `pom.xml` → `OK`                                 |
| Maven 面板都没有                       | `File → Settings → Plugins` → 搜 `Maven` → 勾上并 Enable → 重启 IDEA                       |
| `java` 文件夹是灰的                     | 右键 `java` → `Mark Directory as` → **`Sources Root`**                                 |
| 整个项目树只有一个根、没有三个模块                 | 右键根 pom → `Add as Maven Project`，或在 Maven 面板点刷新图标                                    |
| 右下角报 `Project JDK is not defined` | `File → Project Structure → Project` → `SDK` 选 **17 或 21** → `Language level` 选 `17` |

> **一个自检信号**：右键 `java` 后如果只有 `Directory`、没有 `Package`，就一定是"没被标成源码根"。包只能在源码根下面建，这是 IDEA 的硬规则，不是菜单藏起来了。

> **为什么要设 Language level 17**：工程 pom 里写的是 `<java.version>17</java.version>`，IDEA 按这个编译。本机 JDK 是 21，语言级别如果停在 21，`mvn` 编译和 IDEA 编译可能对不上，报错会很莫名其妙。

---

## 2. 逐个文件核对：点开看，不用改

00 课是"照抄"，本课是"核对"。打开每个文件，只看下面这几行在不在、对不对。

### 2.1 父 `pom.xml`（工程根目录）

打开方式：项目树第一行 `pom.xml` 双击。

**必须看到这 4 处**：

| 看哪           | 该长什么样                                                                            | 不在会怎样                                                                |
| ------------ | -------------------------------------------------------------------------------- | -------------------------------------------------------------------- |
| `<parent>` 里 | `<artifactId>spring-boot-starter-parent</artifactId>`、`<version>2.7.3</version>` | 依赖版本全部要自己写，写漏就报 `version is missing`                                 |
| `<parent>` 里 | `<relativePath/>` 是**空标签**                                                       | 填了路径，Maven 会先去本地找父 pom，找不到才走远程，容易报 `Non-resolvable parent POM`       |
| 自己的坐标        | `<packaging>pom</packaging>`                                                     | 缺了就是普通 jar 工程，打不出聚合包，报 `did not assign a file to the build artifact` |
| `<modules>`  | 三行：`sky-common`、`sky-pojo`、`sky-server`，全小写带连字符                                  | 名字和目录名差一个字母就报 `Child module ... does not exist`                      |

**顺手确认**：`<properties>` 里 `java.version` 是 `17`，`lombok` 是 `1.18.34`（低版本在 JDK 21 上会编译报错）。

### 2.2 三个子模块的 `pom.xml`

打开方式：分别双击 `sky-common`、`sky-pojo`、`sky-server` 下面的 `pom.xml`。

**每个子 pom 都要有这段**（三行 `<parent>`，`artifactId` 指回根工程）：

```xml
<parent>
    <groupId>com.sky</groupId>
    <artifactId>sky-take-out-rebuild</artifactId>
    <version>1.0.0</version>
</parent>
```

**再各看一处**：

| 模块 | 特有的一处 | 缺了会怎样 |
| --- | --- | --- |
| `sky-common` | 依赖里有 `spring-boot-starter`、`lombok`、`jjwt`、`jaxb-api` | 02 课写 JWT 时 `io.jsonwebtoken` 包标红 |
| `sky-pojo` | 依赖里有 `swagger-annotations` 1.5.22 | 02 课 VO 上的 `@ApiModelProperty` 标红 |
| `sky-server` | `<build>` 里有 `spring-boot-maven-plugin` | 打出来的 jar 只有几十 KB，`java -jar` 报 `no main manifest attribute` |

### 2.3 `Result.java`（common 模块）

打开方式：项目树 `sky-common → src/main/java → com.sky.result → Result` 双击。

**看第一行**：必须是 `package com.sky.result;`，和目录 `com/sky/result` 一字不差。

**看类头**：`public class Result<T> implements Serializable`，上面有 `@Data`（Lombok 提供 get/set）。

**为什么只建这一个类**：`sky-server` 的每个接口都要用它包一层 `{"code":1,"msg":null,"data":...}`，所以它是所有模块的公共出口，02 课开始天天用。

### 2.4 `SkyApplication.java`（server 模块）

打开方式：`sky-server → src/main/java → com.sky → SkyApplication` 双击。

**看两处**：

| 看哪 | 该长什么样 | 错了会怎样 |
| --- | --- | --- |
| 第一行 `package` | `package com.sky;` | 写成 `com.sky.server`，启动不报错，但所有接口 404 |
| 类上面 | `@SpringBootApplication` | 缺了启动直接失败，或扫描不到任何 Bean |

**判断标准**：文件名左边的图标有一个**绿色三角**（可运行）。没有绿三角说明注解标红，等依赖下载完再刷新一次。

### 2.5 `application.yml`（server 模块的 resources）

打开方式：`sky-server → src/main/resources → application.yml` 双击。

**看三处**：

| 看哪 | 该长什么样 | 错了会怎样 |
| --- | --- | --- |
| `spring.datasource.druid.url` | `jdbc:mysql://localhost:3306/sky_take_out_rebuild?...` | 库名对不上 → 启动日志报 `Unknown database` |
| 数据源前缀 | `spring.datasource.**druid**.` | 写成 `spring.datasource.url`，Druid 读不到，启动报 `'url' attribute is not specified` |
| `map-underscore-to-camel-case` | `true` | 查询结果里 `createTime` 永远是 null |

**位置也要确认**：`application.yml` 只有放在 `sky-server` 的 `resources` 里才会被打进 jar。放 `sky-common` 里等于没放。

---

## 3. 三条命令验收（在 PowerShell 里跑）

全部在工程根目录执行，不要 `cd` 进子模块。

### 3.1 只验父 pom

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -B -N validate
```

**期望结果**：

```text
[INFO] ---< com.sky:sky-take-out-rebuild >---
[INFO] Building sky-take-out-rebuild 1.0.0
[INFO] --------------------------------[ pom ]---------------------------------
[INFO] BUILD SUCCESS
```

`-N` = non-recursive，只看父 pom，不会去找子模块。方括号里是 `[pom]`，说明打包方式对了。

### 3.2 验三个模块的依赖链

```powershell
mvn -B dependency:tree
```

**期望结果**：开头出现 4 行 Reactor，每个模块下面能列出依赖树，结尾 `BUILD SUCCESS`：

```text
com.sky:sky-take-out-rebuild:pom:1.0.0
com.sky:sky-common:jar:1.0.0
com.sky:sky-pojo:jar:1.0.0
com.sky:sky-server:jar:1.0.0
```

如果 `sky-server` 的依赖树里看不到 `com.sky:sky-common`，说明子 pom 里少写了模块依赖，回 00 课 3.3 补。

### 3.3 全量构建

```powershell
mvn -o -B package -DskipTests
```

**期望结果**：

```text
sky-take-out-rebuild ............................... SUCCESS
sky-common ......................................... SUCCESS
sky-pojo ........................................... SUCCESS
sky-server ......................................... SUCCESS
[INFO] BUILD SUCCESS
```

`-o` 是离线，读本地仓库；报 `plugin not found` 就去掉 `-o` 走在线。

---

## 4. 启动：跑到 404 才算过关

```powershell
java -jar sky-server\target\sky-server-1.0.0.jar
```

jar 名是 `artifactId-version.jar`。**期望日志**（顺序可能略有不同）：

```text
Tomcat started on port(s): 8080 (http)
Started SkyApplication in 2.345 seconds
server started
```

**再开一个新 PowerShell 窗口**（原来的窗口别关，程序还在跑），执行：

```powershell
Test-NetConnection -ComputerName 127.0.0.1 -Port 8080 -WarningAction SilentlyContinue
curl.exe -i http://localhost:8080/
```

**期望结果**：`TcpTestSucceeded : True`；`curl` 返回 `HTTP/1.1 404`。

> **404 是本课的正确答案**，不是失败：还没有任何 Controller。02 课才有第一个接口。
> 停程序：回到运行的那个窗口按 **Ctrl + C**。

---

## 5. 卡住了看这里

| 报错关键字 | 真实原因 | 怎么改 |
| --- | --- | --- |
| `Non-resolvable parent POM` | 父 POM 坐标错、版本不存在、离线时本地仓库没有 | 核对 `2.7.3`；临时去掉 `-o` |
| `dependencies.dependency.version is missing` | 子模块引了依赖，父工程没声明版本 | 父工程 `dependencyManagement` 补一行，或子模块写死版本 |
| `Failed to configure a DataSource: 'url' attribute is not specified` | yml 放错模块，或前缀写成 `spring.datasource.url` | 文件挪到 `sky-server/src/main/resources`，前缀改成 `druid` |
| `Access denied for user 'root'@'localhost'` | MySQL 密码不是 123456 | 启动前设 `$env:DB_PASSWORD='你的密码'`，或改 yml 默认值 |
| `Unknown database 'sky_take_out_rebuild'` | 库没建，或名字不一致 | 回 00 课第 7 步建库，逐字核对 |
| `no main manifest attribute` | `sky-server` 漏了 `spring-boot-maven-plugin` | 补 `<build><plugins>` |
| 启动正常但接口全 404 | 启动类不在 `com.sky` 根包 | 把 `SkyApplication` 挪到 `com.sky` |
| IDEA 里 `java` 灰、没有 `Package` | 工程没被识别成 Maven | 见本课第 1 节，`Add as Maven Project` |
| `无效的源发行版: 17` | Maven 用了低版本 JDK | `mvn -v` 里 Java 必须是 17+ |

---

## 6. 本课交付清单

全打勾才算过关，缺一项就补：

- [ ] IDEA 里 4 个 `pom.xml` 都是橙色 M 图标，`java` 是蓝色
- [ ] 右键 `java` 有 `Package` 菜单
- [ ] 父 pom 有 `<packaging>pom</packaging>`、三行 `<modules>`、`<dependencyManagement>`
- [ ] 三个子 pom 都指回父工程
- [ ] `Result.java` 的 `package` 与目录一致
- [ ] `SkyApplication` 在 `com.sky` 根包，有绿三角
- [ ] `application.yml` 在 `sky-server/src/main/resources`，库名 `sky_take_out_rebuild`
- [ ] `mvn -B -N validate` 和 `mvn -o -B package -DskipTests` 都是 `BUILD SUCCESS`
- [ ] `java -jar` 看到 `Started SkyApplication`
- [ ] 8080 能连通，根路径返回 404

---

## 7. 自查 6 问

先自己答，答案在下面。

1. 父工程为什么必须是 `packaging=pom`？
2. `<dependencyManagement>` 和 `<dependencies>` 的区别？
3. 启动类放到 `com.sky.server` 会怎样，为什么？
4. Druid 的数据源前缀是什么？写成 `spring.datasource.url` 会怎样？
5. `sky-pojo` 为什么不能引 `spring-boot-starter-web`？
6. 打出来的 jar 只有 8 KB、`java -jar` 找不到主类，最可能漏了哪一处？

**答案**

1. 父工程只做聚合和版本管理、不产 jar；`pom` 告诉 Maven 不为它执行 jar 生命周期。
2. `<dependencies>` 里的东西真的进 classpath 且被所有子模块继承；`<dependencyManagement>` 只登记版本，子模块要用还得自己写一遍（但可以不写版本号）。
3. 启动不报错，但 `@ComponentScan` 只扫 `com.sky.server` 及其子包，`com.sky.controller` 扫不到，所有接口 404。
4. 前缀是 `spring.datasource.druid.*`；写成 `spring.datasource.url` 时 Druid 自动配置读不到 url，启动直接失败。
5. pojo 是纯数据结构、被所有模块引用；它一带 Web 层，所有引用实体的模块都被迫拖上整个 MVC 栈，编译变慢、依赖变脏，也违背拆模块的初衷。
6. `sky-server/pom.xml` 的 `<build>` 里漏了 `spring-boot-maven-plugin`；或者打包的是 `sky-common` 而不是 `sky-server`。

---

## 8. 下一课

骨架验收通过后进 [02-employee-login.md](02-employee-login.md)：建 `employee` 表 → 实体/DTO/VO → `EmployeeMapper` → MD5 校验 → JWT → 全局异常，最后 `POST /admin/employee/login` 返回三种结果。
