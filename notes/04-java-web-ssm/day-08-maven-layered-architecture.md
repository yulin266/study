# Day8：Maven 进阶与项目分层架构

> 主线：Day2 只会"建工程、跑 `mvn clean package`"，今天把它拆开看 —— 依赖从哪来、冲突怎么裁、多模块怎么组织 → 上一篇 Day7：综合实战：用户管理系统 / 下一篇 Day9：MyBatis 入门

> 本篇解决：单模块工程拆成四个模块后不报"找不到符号"，依赖不打架，事务不失效。

---

## 一、坐标、仓库与解析顺序

### 1. GAV：一个依赖的身份证

```xml
<dependency>
    <groupId>com.mysql</groupId>            <!-- 组织/域名倒写，全局唯一的前缀 -->
    <artifactId>mysql-connector-j</artifactId> <!-- 项目名 -->
    <version>8.3.0</version>                <!-- 版本，配合 scope 才算完整 -->
    <scope>runtime</scope>
</dependency>
```

`groupId:artifactId:version` 三元组合在仓库里唯一对应一个目录，实际路径 = `groupId` 的点换成路径 + `artifactId` + `version` + `artifactId-version.jar`。
`groupId` 约定是**你拥有的域名倒写**，所以第三方库不要写成 `com.example`，否则将来与私服上的同名坐标冲突，只能靠 `exclusions` 硬压。

### 2. 三类仓库与查找顺序

| 仓库 | 位置 | 特点 |
|---|---|---|
| 本地仓库 | `~/.m2/repository`（可用 `settings.xml` 的 `<localRepository>` 改） | 同一个 jar 只下一次 |
| 私服 | Nexus/Artifactory，`settings.xml` 的 `<mirror>` 或 pom 的 `<repositories>` | 团队缓存 + 内部件托管，唯一能放自家包的地方 |
| 中央仓库 | `repo.maven.apache.org`（super POM 里预置） | 只读，全球公有件 |

查找顺序：**先本地，没有再去远程**。远程的顺序是"`settings.xml` 里的 mirror 生效后只剩一个真正地址 → 再按 pom 中 `<repositories>` 声明顺序"，中央仓库由 super POM 兜底。所以配了阿里云 mirror 之后，本机实际上不会再直连中央仓库。

```xml
<!-- ~/.m2/settings.xml -->
<mirror>
    <id>aliyun</id>
    <mirrorOf>central</mirrorOf>
    <url>https://maven.aliyun.com/repository/public</url>
</mirror>
```

`<mirrorOf>*</mirrorOf>` 会把**所有**远程仓库都指向这一个地址 —— 私服上的内部件就拉不到了，这是新手最常见的"配了镜像反而更慢/更缺包"。

公司有私服时的写法（只在 pom 里声明**额外**仓库，公开件仍走 mirror）：

```xml
<repositories>
    <repository>
        <id>nexus-releases</id>                 <!-- id 必须与 settings.xml 里 server 的 id 对应，否则密码取不到 -->
        <url>http://nexus.example.com/repository/maven-releases/</url>
        <releases><enabled>true</enabled></releases>
        <snapshots><enabled>false</enabled></snapshots>   <!-- 发布仓库不该有快照 -->
    </repository>
</repositories>
```

`id` 是唯一能对上 `settings.xml` 里 `<server>` 凭据的键：改了 id 而没改 `server`，表现是 `401 Unauthorized`，而不是"找不到包"。

### 3. 版本与 SNAPSHOT

| 写法 | 含义 |
|---|---|
| `1.0.0` | release，发布后不再变，本地/私服命中即止 |
| `1.0.0-SNAPSHOT` | 快照，每次构建可能不同，Maven 按 `updatePolicy`（默认 daily）去远程探一次 |
| `[1.0,2.0)` / `[1.0]` | 版本区间/锁定，会让构建不可复现，团队里禁用 |

> **💡 深挖：为什么 `mvn install` 了同事还是拉不到你的新代码**
> 三个坑叠在一起：①快照的更新策略默认是 `daily`，当天下过一次就不再探，于是你上午 install 的新代码，同事下午还在用早上的包 —— 加 `-U`（`mvn -U clean install`）强制刷新；②`install` 装进的是**自己的**本地仓库 `~/.m2/repository`，别人机器上没有，必须 `deploy` 到私服才能共享；③装了但没生效，多半是模块版本号写成固定值 `1.0.0`（release）：release 版本在本地一旦命中就永不更新，本地旧 jar 会一直压着私服上的新 jar。
> 判断方法：看 `~/.m2/repository/<groupId路径>/<artifactId>/<version>/` 目录下 jar 的修改时间，和 `_remote.repositories` 里的记录；再看 `mvn dependency:tree -Dverbose` 确认最终选中了哪个版本。

---

## 二、scope 与"四条 classpath"

Maven 有四个 classpath，scope 决定一个依赖出现在其中哪几个：

| classpath | 谁在用 |
|---|---|
| 编译 classpath | `mvn compile`，`src/main/java` 下代码可见的依赖 |
| 测试 classpath | `mvn test-compile` / `test` |
| 运行 classpath | 真正启动时（war 的 `WEB-INF/lib`） |
| 打包 classpath | 打进产物（war/jar 里的 lib） |

| scope | 编译 | 测试 | 运行 | 打包 | 典型用法 |
|---|---|---|---|---|---|
| `compile`（默认） | ✓ | ✓ | ✓ | ✓ | spring-core、JSTL 实现 |
| `provided` | ✓ | ✓ | ✗ | ✗ | `jakarta.servlet-api`（容器提供） |
| `runtime` | ✗ | ✓ | ✓ | ✓ | `mysql-connector-j`、JDBC 驱动 |
| `test` | ✗ | ✓ | ✗ | ✗ | JUnit、Mockito |
| `system` | ✓ | ✓ | ✗ | ✗ | 显式 `<systemPath>` 指向本地 jar，已废弃，禁用于新项目 |
| `import` | — | — | — | — | 只能写在 `<dependencyManagement>` 里，`<type>pom</type>`，用于导入 BOM |

三条最容易踩的：

- **Servlet API 写成 `compile`**：war 里带上 `jakarta.servlet-api`，Tomcat 自己的实现被覆盖，启动报 `ClassCastException` 或 `NoSuchMethodError`。必须 `provided`。
- **MySQL 驱动写成 `provided`**：编译过了，运行期 `ClassNotFoundException: com.mysql.cj.jdbc.Driver`。
- **JSTL 只写 `-api`**：接口在，标签实现不在，JSP 报"绝对 URI 无法解析"。API + 实现两个都要。

> `scope` 还会**传染**：`provided` 依赖在传递时对下游变成"不可见"，所以 A 模块 `provided` 了 servlet-api，B 模块要自己再声明一遍，别指望传递。

---

## 三、依赖调解：冲突是怎么被裁掉的

### 1. 两条规则，按顺序生效

1. **最短路径优先**：依赖树里离根最近的版本胜出。
2. **路径相同先声明优先**：深度一样时，pom 中先写的那条胜出。

```text
项目
├── spring-web 6.1.6
│   └── spring-core 6.1.6        深度 2
└── spring-core 5.3.31           深度 1   ← 胜出（路径更短）
```

结果：`spring-web 6.1.6` 跑在 `spring-core 5.3.31` 上。

> **💡 深挖：版本被"降级"之后，编译期一切正常**
> 上面这棵树是真实会发生的：项目直接 `compile` 一个老版本 `spring-core`，某个新依赖又传递来更深的 `6.1.6`，最短路径规则把新版本裁掉，留下 5.3.31。编译期只用到 `spring-core` 里那几个老 API，一个字不报；运行期 `spring-web 6.1.6` 调 `AnnotatedElementUtils` 的新重载，直接 `java.lang.NoSuchMethodError: org.springframework.core.annotation.AnnotatedElementUtils.getMergedRepeatableAnnotations(...)` —— 堆栈里指向的是 spring-web 的类，而真正的问题在你的 pom。
> 这类问题的共同特征：**`NoClassDefFoundError` / `NoSuchMethodError` / `AbstractMethodError` 且编译通过**。第一反应不该是改代码，而是 `mvn dependency:tree -Dincludes=org.springframework:spring-core` 看看到底谁把它拽下来了。
> 修法优先级：①直接依赖升级到与新库匹配（并 `exclusions` 掉那句老传递）；②如果只是"我这层不该依赖它"，用 `provided` 或删掉；③确实要同时保留两个版本才考虑 `shade` 重定位，成本很高。

### 2. 排查三板斧

```bash
mvn dependency:tree                                   # 全树，人眼看重复
mvn dependency:tree -Dincludes=org.springframework   # 只看某坐标谁引入
mvn dependency:analyze                               # 声明了没用/用了没声明
mvn help:effective-pom -Doutput=effective.xml        # 继承+插值后的最终 pom
```

`dependency:analyze` 报 `Used undeclared dependencies` 是"靠传递吃到了别人的依赖"，某天上游改了自己就挂；报 `Unused declared dependencies` 多半是运行期反射用的（比如 JDBC 驱动），不用急着删。

`dependency:tree` 的输出要会读：

```text
com.example:user-web:war:1.0.0-SNAPSHOT
+- com.example:user-service:jar:1.0.0-SNAPSHOT:compile
|  \- com.example:user-dao:jar:1.0.0-SNAPSHOT:compile
|     \- com.zaxxer:HikariCP:jar:5.1.0:compile
|        \- (org.slf4j:slf4j-api:jar:2.0.13:compile - omitted for duplicate)
\- org.springframework:spring-web:jar:6.1.6:compile
   \- (org.springframework:spring-core:jar:6.1.6:compile - omitted for conflict with 5.3.31)
```

`omitted for duplicate`（同版本已出现过）无害；`omitted for conflict with X` 才是裁掉了另一个版本 —— 这一行就是"版本被降级/升级"的直接证据。

### 3. optional 与 exclusions 的区别

```xml
<!-- optional：我不阉割自己的功能，但我的用户不继承这个依赖 -->
<dependency>
    <groupId>com.zaxxer</groupId>
    <artifactId>HikariCP</artifactId>
    <version>5.1.0</version>
    <optional>true</optional>
</dependency>

<!-- exclusions：从某个依赖的子树里剔除某个坐标，精确到单个依赖 -->
<dependency>
    <groupId>com.example</groupId>
    <artifactId>user-service</artifactId>
    <version>1.0.0</version>
    <exclusions>
        <exclusion>
            <groupId>commons-logging</groupId>
            <artifactId>commons-logging</artifactId>
        </exclusion>
    </exclusions>
</dependency>
```

`optional` 是"**库作者**对下游的声明"：它不出现在下游的依赖树里，下游需要就自己写。`exclusions` 是"**使用者**的局部手术"：只影响这一条依赖的子树，别处传递进来的同一坐标不受影响 —— 这也是它最容易失效的原因。

---

## 四、dependencyManagement 与 BOM

### 1. 只声明版本，不引入依赖

```xml
<dependencyManagement>
    <dependencies>
        <dependency>
            <groupId>org.springframework</groupId>
            <artifactId>spring-core</artifactId>
            <version>6.1.6</version>
        </dependency>
    </dependencies>
</dependencyManagement>
```

子模块里只写 `groupId + artifactId`，版本自动继承。`dependencyManagement` 里的条目**不会**变成依赖，只提供默认版本；真正引入依赖的还是 `<dependencies>`。这带来两个能力：一是版本唯一来源，改一处全项目生效；二是**"按需引入，统一版本"** —— 父 pom 不必替子模块做决定。

> **💡 深挖：为什么 dependencyManagement 能"压"住版本，而 dependencies 不能**
> 层级不同：`<dependencies>` 是"我要这个依赖"，它在依赖树里算深度 1，参与最短路径比赛；`<dependencyManagement>` 根本不进树，它是**构建时的版本仲裁表** —— Maven 在解析任何一个依赖（无论来自直接声明还是传递）时，只要 `dependencyManagement` 里有匹配坐标，就无条件用表里的版本替换，且这条被替换的依赖在树里**不增加深度**。
> 所以父 pom 的 `dependencyManagement` 能把子模块的三层传递依赖强行拉到指定版本，而父 pom 的 `<dependencies>` 只能让所有子模块都拥有这个依赖（往往正是你不想要的）。给子模块"收口"版本一律用前者。
> 团队里更省事的方式是导入 BOM（Bill of Materials）：`<scope>import</scope>` + `<type>pom</type>`，把别人维护好的一整张版本表搬进来，Spring Boot 的 `spring-boot-dependencies` 就是最典型的 BOM。

---

## 五、三套生命周期与命令边界

| 生命周期 | 阶段 | 说明 |
|---|---|---|
| `clean` | `pre-clean → clean → post-clean` | 删 `target/`，与另两套互不相干 |
| `default` | `validate → initialize → … → compile → test → package → verify → install → deploy` | 构建主干 |
| `site` | `pre-site → site → post-site → site-deploy` | 生成项目文档站点 |

关键点：**生命周期之间互相独立**，`mvn package` 不会先 `clean`（所以才有 `mvn clean package`）；调用某个阶段会**按序执行它前面的所有阶段**，`mvn install` = `compile` + `test` + `package` + 装本地仓库。

### 1. package / install / deploy 的边界

| 命令 | 产物落在哪 | 谁看得见 |
|---|---|---|
| `mvn package` | 本模块 `target/*.jar` / `*.war` | 只有你，且下一次 `clean` 就没了 |
| `mvn install` | `~/.m2/repository/...` | 本机所有项目 |
| `mvn deploy` | 私服/远程仓库 | 全团队、CI |

> **💡 深挖：install 了为什么还是"找不到符号"**
> 多模块项目的标准构建顺序是"**父 → 被依赖的模块 → 依赖它的模块**"，因为模块间只在 `install` 之后才互相可见。手工按 IDEA 的模块列表顺序点，或只对 `user-web` 单模块 `mvn package`，编译器在解析 `com.example:user-dao:1.0.0` 时只会去本地仓库找，找不到就报 `程序包 com.example.dao 不存在` / `Could not resolve dependencies ... was not found in ... during a previous attempt`。
> 两个解法：①一条命令 `mvn clean install`（在父目录执行，reactor 自动排好序）；②用 `-pl` + `-am` 精确构建（见下节）。另外 IDEA 里"Build Project"走的是它自己的增量编译器，绕过了 Maven 的 reactor，子模块改完不 install 就开始报错 —— 这类"IDEA 报错但命令行能过"的问题，先看是不是这个原因。

### 2. 常用命令

| 命令 | 用途 |
|---|---|
| `mvn clean package` | 清干净再打包 |
| `mvn clean install -DskipTests` | 跳过测试跑，本地装包（`-Dmaven.test.skip=true` 连测试类都不编译） |
| `mvn -pl user-web -am clean package` | 只构建 `user-web` 及它依赖的模块（`-am` = also make） |
| `mvn -pl user-service -amd install` | 构建 `user-service` 及依赖它的模块（`-amd` = also make dependents） |
| `mvn test -Dtest=UserServiceTest#testLogin` | 只跑一个测试方法 |
| `mvn clean deploy -P prod` | 激活 `prod` profile 并推私服 |
| `mvn dependency:tree -Dverbose` | 带冲突裁掉的信息看依赖树 |

### 3. 插件与 pluginManagement

插件也是 GAV，也要版本。`<build><plugins>` 里不写版本会用 Maven 内置的默认版本（各 Maven 版本不同，构建不可复现）；写在父 pom 的 `<pluginManagement>` 里则"只定版本，子模块要用才声明"—— 与 `dependencyManagement` 是同一种思路。

```xml
<build>
    <pluginManagement>
        <plugins>
            <plugin>
                <groupId>org.apache.maven.plugins</groupId>
                <artifactId>maven-compiler-plugin</artifactId>
                <version>3.13.0</version>
                <configuration><release>17</release><encoding>UTF-8</encoding></configuration>
            </plugin>
        </plugins>
    </pluginManagement>
</build>
```

`<release>17</release>` 比 `source/target` 更严格：它还会校验 API 是否属于该版本。中文注释乱码一律是 `encoding` 没配。

### 4. Profile：一套 pom，两套配置

| Profile 手段 | 能改什么 |
|---|---|
| `<properties>` | 版本号、开关变量（最常用） |
| `<dependencies>` | 只在某环境引入的依赖，如本地 H2 |
| `<build><resources>` | 资源目录过滤，切换 `db.properties` |
| `<repositories>` | 测试环境走另一套私服 |

```xml
<profiles>
    <profile>
        <id>dev</id>
        <activation><activeByDefault>true</activeByDefault></activation>
        <properties><db.url>jdbc:mysql://localhost:3306/user_mgmt</db.url></properties>
    </profile>
    <profile>
        <id>prod</id>
        <properties><db.url>jdbc:mysql://prod-db:3306/user_mgmt</db.url></properties>
    </profile>
</profiles>
```

激活方式三选一：`-P prod`、`settings.xml` 里的 `<activeProfiles>`、`-Ddb.url=...` 直接覆盖属性。**别把密码写进 profile**：pom 会进 Git，密码该放 `settings.xml` 的 `<server>` 或用环境变量。

```properties
# src/main/resources/db.properties 里用占位符，Maven 资源过滤时替换
jdbc.url=${db.url}
```

资源过滤要求 `<resources><resource><filtering>true</filtering>`，且 `db.properties` 必须显式列进 `<resources>`，否则它不会被过滤（`src/main/resources` 只默认"拷贝"，不默认"过滤"）。

---

## 六、聚合与继承：两个正交的概念

| | 聚合 `aggregation` | 继承 `inheritance` |
|---|---|---|
| 写在哪 | **父** pom 的 `<modules>` | **子** pom 的 `<parent>` |
| 解决什么 | 一条命令构建多个模块（reactor 排序） | 复用配置（版本、插件、依赖） |
| 是否必须 `packaging=pom` | 父必须是 `pom` | 子可以是任意类型 |
| 能否只做其中一个 | 能：父 `<modules>` 列子模块，子 pom 不认这个父 | 能：子 `<parent>` 指向一个包，父不列它 |

实现上常常"一个父 pom 同时干两件事"，但**它们是独立的**：删掉父 pom 的 `<modules>`，聚合没了，继承照旧；删掉子 pom 的 `<parent>`，继承没了，父的 `mvn install` 仍能构建它。

### 1. 父 pom 骨架

```xml
<groupId>com.example</groupId>
<artifactId>user-management-parent</artifactId>
<version>1.0.0-SNAPSHOT</version>
<packaging>pom</packaging>

<modules>
    <module>user-common</module>
    <module>user-dao</module>
    <module>user-service</module>
    <module>user-web</module>
</modules>

<properties>
    <maven.compiler.release>17</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    <spring.version>6.1.6</spring.version>
    <mysql.version>8.3.0</mysql.version>
    <servlet.version>6.0.0</servlet.version>
    <junit.version>5.10.2</junit.version>
</properties>

<dependencyManagement>
    <dependencies>
        <!-- 内部模块：版本用 ${project.version}，改父版本号全模块同步 -->
        <dependency>
            <groupId>com.example</groupId>
            <artifactId>user-common</artifactId>
            <version>${project.version}</version>
        </dependency>
        <dependency>
            <groupId>com.example</groupId>
            <artifactId>user-dao</artifactId>
            <version>${project.version}</version>
        </dependency>
        <!-- 第三方：统一版本 -->
        <dependency>
            <groupId>com.mysql</groupId>
            <artifactId>mysql-connector-j</artifactId>
            <version>${mysql.version}</version>
        </dependency>
    </dependencies>
</dependencyManagement>
```

### 2. 子模块骨架

```xml
<!-- user-web/pom.xml：只写"我要什么"，版本全从父继承 -->
<parent>
    <groupId>com.example</groupId>
    <artifactId>user-management-parent</artifactId>
    <version>1.0.0-SNAPSHOT</version>
    <relativePath>../pom.xml</relativePath>   <!-- 默认就是这个值，写明更直观 -->
</parent>
<artifactId>user-web</artifactId>
<packaging>war</packaging>

<dependencies>
    <dependency><groupId>com.example</groupId><artifactId>user-service</artifactId></dependency>
    <dependency>
        <groupId>jakarta.servlet</groupId>
        <artifactId>jakarta.servlet-api</artifactId>
        <scope>provided</scope>
    </dependency>
</dependencies>
```

依赖方向的硬约束：`web → service → dao → common`，**只能单向**。`dao` 依赖 `service`（哪怕只为用一个工具方法）就会形成环，Maven 直接报 `The projects selected for the reactor contain a cyclic reference`。

### 3. 只有 web 模块需要打包插件

```xml
<!-- user-web/pom.xml -->
<build>
    <finalName>user-management</finalName>   <!-- 决定 WAR 名 = context path -->
    <plugins>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-war-plugin</artifactId>
            <version>3.4.0</version>         <!-- 版本从父 pluginManagement 继承时可省 -->
            <configuration>
                <failOnMissingWebXml>false</failOnMissingWebXml>  <!-- 全注解时可去掉 web.xml -->
            </configuration>
        </plugin>
    </plugins>
</build>
```

其余三个模块是 jar（默认就是 jar，`packaging` 可省）。`finalName` 不写时产物叫 `user-web-1.0.0-SNAPSHOT.war`，访问路径就变成 `/user-web-1.0.0-SNAPSHOT/` —— 前端资源、`contextPath` 全跟着变。

### 4. `-pl` / `-am` / `-amd`

```bash
mvn -pl user-web -am package        # 构建 user-web + 它依赖的 common/dao/service
mvn -pl user-web package            # 只构建 user-web，前提是依赖已 install 过
mvn -pl user-dao,user-service install  # 逗号分隔指定多个
mvn -pl :user-web -am package       # 用 :artifactId 也是合法写法：冒号即坐标
```

`-pl` 接受相对路径或 `:artifactId`；`-am`（also make）向上补齐依赖，`-amd`（also make dependents）向下补齐。改了 `user-common` 想验证全链路，用 `-amd`；只改 `user-web` 的页面，用 `-am`。

---

## 七、分层架构

### 1. 依赖方向是第一原则

```text
  web（Servlet/Controller 层）   ← 只依赖 service 接口
        ↓
  service（业务规则 + 事务边界）
        ↓
  dao（SQL + 结果映射）
        ↓
  common（实体、工具、异常、常量）
```

`common` 是被所有人依赖的叶子，所以它**不能依赖任何人**，也不能出现 Spring 的 `@Service`、Servlet 的 `HttpServletRequest` —— 一旦混进去，`dao` 想用 `common` 就得把整条 web 技术栈拖下来，多模块就白拆了。

| 层 | 该做 | 绝不该做 |
|---|---|---|
| web | 取参、校验格式、调 service、组装响应、选视图 | 写 SQL、开事务、写业务规则 |
| service | 业务规则、组合多个 DAO、事务、DTO 转换 | 依赖 `HttpServletRequest`、拼 HTML |
| dao | SQL、`ResultSet` 映射、单表 CRUD | 业务判断、调 service（反向依赖） |
| common | 实体、异常、工具、常量 | 依赖任何上层模块 |

### 2. DTO / VO / PO / BO

| 后缀 | 是什么 | 边界 |
|---|---|---|
| PO / Entity | 与**表**一一对应，含主键、时间戳、逻辑删除字段 | 只在 dao 与 service 内部流转，**不出 service** |
| DTO | 层间传输对象，如 `UserQueryDTO`、`UserSaveDTO` | web ↔ service 之间 |
| VO | 给**前端**看的对象，字段裁剪 + 格式化 | service 返回给 web，或 controller 转 JSON |
| BO | 业务对象：多表拼装后的聚合体 | service 内部，通常不暴露 |

> **💡 深挖：为什么不直接用 PO 一路传到底**
> 直接暴露 PO 有四个具体代价：①**越权字段泄露** —— `UserPO` 带 `password`，`${user.password}` 或 JSON 序列化一下就出去了，忘记 `@JsonIgnore` 一次就是事故；②**改表就改接口** —— 数据库加个 `deleted` 字段，前端契约跟着变；③**格式化无处安放** —— `status=1` 到底显示"正常"还是"启用"，放在 JSP 里就变成视图层的 if，放 PO 的 getter 里又污染持久化对象；④**入参污染** —— 表单提交的 `UserPO` 里 `id` 是攻击者可控的，"新增"接口被塞了 `id` 就变成"覆盖别人的记录"。
> 转换时机要固定：**dao 返回 PO；service 出口转 VO（或 DTO）给 web；web 入参转 DTO 进 service**。转换只发生在 service 边界这一个地方，一搜 `new UserVO(` 就知道有哪些出口。
> 小项目里全盘 PO/VO 分离确实啰嗦，可以接受的最小集是：**入参一定用 DTO（防 `id` 注入），出参至少要裁掉密码等敏感字段**。其余按需再拆。

### 3. 接口与实现分离

```java
// user-service/src/main/java/com/example/service/UserService.java
public interface UserService {
    UserVO login(String username, String password);
    PageResult<UserVO> findByPage(UserQueryDTO query);
}

// .../service/impl/UserServiceImpl.java
@Service
public class UserServiceImpl implements UserService { /* ... */ }
```

收益不是"看起来规范"，而是三条可验证的：

1. **可替换/可 Mock**：`web` 层测试只依赖 `UserService` 接口，`Mockito.mock(UserService.class)` 一行就能跑，不必起数据库。
2. **AOP 代理有落脚点**：Spring 的事务、缓存、日志大多基于 JDK 动态代理 —— 代理对象只能实现接口。所以 `@Transactional` 放在**类**上时，若类没有实现接口，Spring 会更倾向走 CGLIB；一旦走 JDK 代理，注入 `UserServiceImpl` 类型直接报 `NoSuchBeanDefinitionException`，注入接口才正常。
3. **依赖倒置**：`web` 编译期只认识 `service-api`，实现模块可以在运行期换掉（多数据源、灰度实现）。

代价是每个业务多一个文件；但拆模块之后，"接口在 `service`、实现在 `service-impl`"能把 `web` 与具体实现彻底隔开。

### 4. 事务边界为什么必须在 Service

一个业务动作常常跨多个 DAO 调用（扣款 + 加款 + 记流水）。事务要覆盖整段，就必须由"知道这段业务从哪开始到哪结束"的层来开 —— 只有 service 知道。DAO 各自开事务等于三个独立事务，中间失败无法回滚。

> **💡 深挖：`@Transactional` 明明加了却不回滚的四种情况**
> ①**同类内部调用**：`this.saveBatch()` 调本类的 `@Transactional` 方法，不经过代理，注解等于没写 —— 要拆到另一个 Bean，或自注入代理；②**异常被吞**：`catch (Exception e) { log.error(...); }` 之后事务提交了，默认只对 `RuntimeException` / `Error` 回滚；受检异常要显式 `@Transactional(rollbackFor = Exception.class)`；③**非 public 方法**：Spring 的事务拦截只作用于 public 方法；④**方法所在类没被 Spring 管**：自己 `new UserServiceImpl()` 出来的对象没有任何代理。
> 还有一个隐蔽点：事务与连接池的配合 —— 事务未提交时连接一直被占用，service 方法里再调一个慢的外部 HTTP 接口，连接会被长时间 hold 住，池打满后报 `Connection is not available, request timed out`。事务里只放数据库操作。

---

## 八、实战：把 Day7 的工程拆成多模块

### 1. 拆分映射

| 模块 | 吸收 Day7 的 | 打包 | 依赖 |
|---|---|---|---|
| `user-common` | `entity/`、`util/`、`exception/`、`constant/` | jar | 无 |
| `user-dao` | `dao/`、`db.properties`、HikariCP | jar | common |
| `user-service` | `service/` + `impl` | jar | dao |
| `user-web` | `servlet/`、`filter/`、`listener/`、`webapp/`、`web.xml` | war | service、servlet-api(provided) |

`db.properties` 放 `user-dao/src/main/resources`，因为它只有 DAO 用；放 `user-web` 也会被 `user-dao` 的 `DBUtil` 读到（合并进同一个 `WEB-INF/classes`），但那是靠"恰好同处一个 classpath"的巧合，拆出去就断。

### 2. 两个必加的"通用件"

```java
// user-common：业务异常，带错误码，Controller 统一翻译成提示
public class BusinessException extends RuntimeException {
    private final int code;
    public BusinessException(String message) { this(400, message); }
    public BusinessException(int code, String message) { super(message); this.code = code; }
    public int getCode() { return code; }
}

// user-common：统一返回体，给前后端分离或 AJAX 用
public class Result<T> {
    private int code; private String msg; private T data;
    public static <T> Result<T> ok(T data) { return new Result<>(200, "ok", data); }
    public static <T> Result<T> error(int code, String msg) { return new Result<>(code, msg, null); }
}
```

有了 `Result`，Servlet 里就不必每次手写 `resp.setContentType("application/json")` + 拼字符串；有了 `BusinessException`，"用户名已存在"这类可预期错误不走 500 页面，而是给前端一条明确提示。

### 3. 启动顺序（照着做不会错）

```bash
mvn -v                                  # 确认 JDK 17 + Maven 3.9.x
mvn clean install -DskipTests           # 父目录下执行，按 reactor 顺序构建四个模块
mvn -pl user-web -am clean package      # 日常只改 web 时的快速验证
# 产物：user-web/target/user-management.war → 丢进 Tomcat 10.1 的 webapps
```

---

## 九、常见坑与排错

| 现象 | 根因 | 修复 |
|---|---|---|
| `Could not resolve dependencies ... was not found in https://... during a previous attempt` + 目录里全是 `*.lastUpdated` | 上次下载中断被缓存成失败标记 | 删掉对应目录的 `*.lastUpdated`，或 `mvn -U clean install` |
| `程序包 com.example.dao 不存在` | 被依赖模块没 `install` | 父目录 `mvn clean install`，或 `-pl user-web -am` |
| `The projects selected for the reactor contain a cyclic reference` | 模块间循环依赖（dao 反向依赖 service） | 抽公共部分下沉到 common，或改接口回调 |
| 子模块报 `Non-resolvable parent POM` | `<relativePath>` 指错，或父 pom 没 install | 检查 `../pom.xml`；父 pom 也要 `install` |
| `java.lang.NoSuchMethodError` / `NoClassDefFoundError`，编译却通过 | 依赖调解把版本降级了 | `mvn dependency:tree -Dincludes=<坐标>` 定位，`exclusions` 或抬直接依赖版本 |
| war 里没有 `WEB-INF/lib` 或启动缺类 | 依赖写成 `provided`/`test` | 改成 `compile`/`runtime` 重新打包 |
| `ClassNotFoundException: com.mysql.cj.jdbc.Driver` | 驱动 scope 写成 `provided` | 改 `runtime` |
| `java: 错误: 不支持发行版本 17` / `无效的目标发行版: 17` | `maven.compiler.release` 与运行 Maven 的 JDK 不一致 | `mvn -v` 看 JDK；统一 `JAVA_HOME` 到 17 |
| 编译警告 `编码 GBK 的不可映射字符` / 中文乱码 | 没设 `project.build.sourceEncoding` | 父 pom `<properties>` 里设 `UTF-8` |
| IDEA 里模块变灰、依赖标红但命令行正常 | IDEA 未重新导入 Maven 模型 | Maven 面板 Reload，或删 `.idea` 重开 |
| 改了模块代码，同事拉下来行为没变 | SNAPSHOT 未刷新 / 没 deploy | `mvn -U`；共享靠 `deploy` 而非 `install` |

---

## 十、小结

### 一句话记住

- 依赖先看本地仓库，远程只认 mirror 后的那一个地址；`*` 通配会屏蔽私服。
- `scope` 决定依赖在四条 classpath 里的可见性，容器提供的 API 一律 `provided`。
- 冲突只看两条：路径最短者胜，同深度先声明者胜 —— 它能让你的版本**悄悄降级**。
- `dependencyManagement` 只定版本不进依赖树，是唯一的统一版本手段；`import` 用来搬 BOM。
- `package` 进 `target`，`install` 进本地仓库，`deploy` 才进私服；改模块先 install 再构建下游。
- 聚合靠父的 `<modules>`，继承靠子的 `<parent>`，两件事互不依赖。
- 依赖方向单向 `web → service → dao → common`，事务边界钉死在 service 的 public 方法上。

### 高频面试题

1. **依赖冲突怎么解决？** `dependency:tree` 定位后，用 `exclusions` 剔除或用 `dependencyManagement` 强制版本；理解最短路径与先声明优先两条规则，才解释得清"为什么我的版本没用"。
2. **`provided` 和 `compile` 的差别？** 前者编译/测试可见但不打包，专给容器提供的 API；后者全程可见并打进产物。写错会出现"本地能跑、部署就 `NoClassDefFoundError`"或反之。
3. **`install` 和 `deploy` 的区别？** `install` 只到本机 `~/.m2`，`deploy` 才推私服给他人；多模块本地构建靠前者，团队共享靠后者。
4. **聚合和继承能只用一个吗？** 能，两者正交：聚合解决"一次构建多个模块"，继承解决"配置复用"。
5. **为什么 `@Transactional` 加在 DAO 上没用？** 事务要覆盖整个业务动作，DAO 各自提交就是多个独立事务；且 service 内部调用、异常类型、非 public 方法都会让注解失效。
6. **接口有什么用，不是多写一个文件吗？** 可 Mock 测试、给 AOP 代理留落脚点、让 web 只依赖抽象以便替换实现。

### 明日衔接

Day9 进 MyBatis：`user-dao` 模块里的手写 JDBC + `mapRow` 会整体换成 Mapper 接口 + XML，而今天这套"接口在 service、实现在 impl、事务在 service"的骨架正好接上 —— MyBatis 的 Mapper 之所以能只写接口不写实现，就是靠动态代理。
