# 第 00 课：从空目录搭出能跑的骨架（前置课）

> 01 课讲的是“**为什么**要拆三个模块”，本课讲的是“**手怎么动**”：从空文件夹开始，一步步建成一个能 `mvn package`、能 `java -jar` 启动、但还没有任何接口的空壳工程。
>
> 本课结束时的状态：三个模块的 pom 都齐了，`SkyApplication` 能启动，访问 8080 返回 404。**这是正常的**，第一个接口在 02 课才有。
>
> 本课不碰业务代码。写业务之前先把“骨架能立起来”这件事做干净，后面每个报错才好定位。

## 0. 开课前：先确认三件事

在 PowerShell 里逐条执行，三条都过了再往下：

```powershell
java -version
mvn -v
Test-NetConnection -ComputerName 127.0.0.1 -Port 3306 -WarningAction SilentlyContinue
```

> **先看清窗口标题**：`Test-NetConnection` 是 PowerShell 的命令，在 `cmd.exe`（黑底、提示符是 `C:\Users\xxx>`，没有 `PS` 前缀）里执行会报“不是内部或外部命令”，这不是 MySQL 的问题，是跑错窗口了。三种解决办法任选：
>
> - 换成 PowerShell：提示符应该是 `PS C:\Users\yulin>`；
> - 在 cmd 里套一层：`powershell -Command "Test-NetConnection -ComputerName 127.0.0.1 -Port 3306"`
> - 或者用 cmd 自己的命令看端口：`netstat -ano | findstr :3306`，出现 `LISTENING` 就说明 MySQL 在监听。

> **本机特别注意（2026-12-09 实测）**：这台机器的**系统级 Path 变量整个缺失**（`HKLM\...\Session Manager\Environment` 下只剩 `ComSpec`、`PATHEXT` 等，没有 `Path`），用户级 Path 里只有 Maven、JDK、Git 三项。后果是 `cmd` 找不到 `powershell`、`netstat`、`findstr`、`curl` 这些本来就在 `C:\Windows\System32` 里的命令，`mysql` 客户端（装在 `D:\soft\mysql-5.7.19\bin`）同样不在 Path 里。
>
> 临时救急，在当前 cmd 窗口敲一次（只影响这个窗口，关掉就失效）：
>
> ```cmd
> set "PATH=C:\Windows\System32;C:\Windows\System32\WindowsPowerShell\v1.0;D:\soft\mysql-5.7.19\bin;%PATH%"
> ```
>
> 敲完 `netstat -ano | findstr :3306` 和 `powershell` 就都能用了。永久修复见本文档末尾“附：修复系统 Path”。

期望结果：

| 检查项 | 期望 | 本机实测（2026-12-09） |
| --- | --- | --- |
| JDK | 17 或以上 | `openjdk 21.0.13.1`（源码按 17 编译，21 跑没问题） |
| Maven | 3.6 以上 | `Apache Maven 3.9.16`，Maven Home `D:\soft\maven\apache-maven-3.9.16` |
| MySQL 端口 | `TcpTestSucceeded: True` | True，说明数据库服务在跑 |

再看一眼 Maven 的本地仓库在哪，后面离线构建要用。工程还没建，`mvn help:evaluate` 会报 MissingProjectException，所以直接翻配置文件：

```powershell
Select-String -Path "D:\soft\maven\apache-maven-3.9.16\conf\settings.xml" -Pattern 'localRepository'
```

期望输出 `<localRepository>D:/soft/maven/repository</localRepository>`（本机已确认）。如果这里没有、`C:\Users\你的用户名\.m2\settings.xml` 也没有，那就是 Maven 的默认仓库 `~/.m2/repository`，后面所有“依赖下载不到”的判断都要按实际路径去找。

> **为什么强调离线（`-o`）**：这台机器外网不稳，仓库里已有的依赖直接读本地，速度快也不容易卡住。第一次跑如果报“plugin not found”，把 `-o` 去掉再试一次即可。

## 1. 建目录：先别放进 lab

```powershell
$root = 'D:\study-demo\sky-take-out-rebuild'
New-Item -ItemType Directory -Path $root -Force
New-Item -ItemType Directory -Path "$root\sky-common" -Force
New-Item -ItemType Directory -Path "$root\sky-pojo" -Force
New-Item -ItemType Directory -Path "$root\sky-server" -Force
```

三条约束，都是踩过坑总结出来的：

1. **不要在建好的 `sky-take-out-lab` 里改**。那个工程 14 课已经写满，是“标准答案”。你在答案上改，验收时分不清是自己写对了还是抄对了。
2. **目录名 = 模块名**。`<module>sky-common</module>` 对应的一定是名为 `sky-common` 的目录，大小写、连字符都要一致，否则 Maven 报 “Child module ... does not exist”。
3. **别用中文名字当工程目录**。Maven、`java -jar`、日志编码都容易出问题，路径尽量纯英文数字。

工程名和库名都要和 lab 错开，避免互相污染：

| 项目 | 参考版（app） | 手写版（lab） | 本课新工程 |
| --- | --- | --- | --- |
| 工程目录 | `projects/sky-take-out` | `sky-take-out-lab` | `sky-take-out-rebuild` |
| artifactId | `sky-take-out` | `sky-take-out-lab` | `sky-take-out-rebuild` |
| 数据库 | `sky_take_out` | `sky_take_out_lab` | `sky_take_out_rebuild` |

## 2. 第一步：父 `pom.xml`

在 `D:\study-demo\sky-take-out-rebuild\pom.xml` 新建文件，内容如下（**整段照抄即可**，注释是给你看的）：

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <!-- 1. 继承 Spring Boot 官方父 POM：统一管版本，还自带编译插件、打包插件 -->
    <parent>
        <groupId>org.springframework.boot</groupId>
        <artifactId>spring-boot-starter-parent</artifactId>
        <version>2.7.3</version>
        <relativePath/>   <!-- 留空 = 去远程仓库找，不要去上层目录找 -->
    </parent>

    <!-- 2. 自己这个父工程的坐标。packaging=pom 表示它只做聚合，不产出 jar -->
    <groupId>com.sky</groupId>
    <artifactId>sky-take-out-rebuild</artifactId>
    <version>1.0.0</version>
    <packaging>pom</packaging>

    <!-- 3. 聚合：根目录执行一次 mvn，三个模块按顺序构建 -->
    <modules>
        <module>sky-common</module>
        <module>sky-pojo</module>
        <module>sky-server</module>
    </modules>

    <!-- 4. 版本号集中在这里，子模块引用时不写 version -->
    <properties>
        <java.version>17</java.version>
        <mybatis.spring>2.2.0</mybatis.spring>
        <druid>1.2.1</druid>
        <pagehelper>1.3.0</pagehelper>
        <lombok>1.18.34</lombok>
        <jjwt>0.9.1</jjwt>
        <jaxb-api>2.3.1</jaxb-api>
        <aspectj>1.9.4</aspectj>
        <poi>3.16</poi>
    </properties>

    <!-- 5. 只声明版本，不真的引入。哪个模块要用，去那个模块的 pom 里写一遍（不写版本号） -->
    <dependencyManagement>
        <dependencies>
            <dependency>
                <groupId>org.mybatis.spring.boot</groupId>
                <artifactId>mybatis-spring-boot-starter</artifactId>
                <version>${mybatis.spring}</version>
            </dependency>
            <dependency>
                <groupId>com.alibaba</groupId>
                <artifactId>druid-spring-boot-starter</artifactId>
                <version>${druid}</version>
            </dependency>
            <dependency>
                <groupId>com.github.pagehelper</groupId>
                <artifactId>pagehelper-spring-boot-starter</artifactId>
                <version>${pagehelper}</version>
            </dependency>
            <dependency>
                <groupId>org.projectlombok</groupId>
                <artifactId>lombok</artifactId>
                <version>${lombok}</version>
            </dependency>
            <dependency>
                <groupId>io.jsonwebtoken</groupId>
                <artifactId>jjwt</artifactId>
                <version>${jjwt}</version>
            </dependency>
            <dependency>
                <groupId>javax.xml.bind</groupId>
                <artifactId>jaxb-api</artifactId>
                <version>${jaxb-api}</version>
            </dependency>
            <dependency>
                <groupId>org.aspectj</groupId>
                <artifactId>aspectjrt</artifactId>
                <version>${aspectj}</version>
            </dependency>
            <dependency>
                <groupId>org.aspectj</groupId>
                <artifactId>aspectjweaver</artifactId>
                <version>${aspectj}</version>
            </dependency>
            <dependency>
                <groupId>org.apache.poi</groupId>
                <artifactId>poi</artifactId>
                <version>${poi}</version>
            </dependency>
            <dependency>
                <groupId>org.apache.poi</groupId>
                <artifactId>poi-ooxml</artifactId>
                <version>${poi}</version>
            </dependency>
        </dependencies>
    </dependencyManagement>
</project>
```

**写完立刻验一次，不要等三个模块都建完再验：**

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -B -N validate
```

`-N` 表示只看父工程（non-recursive），否则它会去找还不存在的子模块。看到 `BUILD SUCCESS` 就说明 XML 语法、坐标、父 POM 继承都没问题。

四个高频错误，都在这一步暴露：

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| `The packaging for this project did not assign a file to the build artifact` | 忘了 `<packaging>pom</packaging>` | 补上，父工程不能产 jar |
| `Child module ... does not exist` | `<module>` 名字和目录名不一致 | 改名字，不是改路径 |
| `Non-resolvable parent POM` | `<parent>` 坐标写错、版本不存在、或本地仓库没有 | 核对 `2.7.3`；离线时确认本地仓库有 `spring-boot-starter-parent` |
| 编译报“不支持发行版本 17” | `java.version` 没设，或者用的 JDK 版本太低 | 确认 `mvn -v` 里的 Java 是 17+ |

## 3. 第二步：三个子模块的 pom

### 3.1 `sky-common/pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <!-- 指回父工程：不写 relativePath 时 Maven 默认去上一级找 ../pom.xml，这里正好是 -->
    <parent>
        <groupId>com.sky</groupId>
        <artifactId>sky-take-out-rebuild</artifactId>
        <version>1.0.0</version>
    </parent>

    <artifactId>sky-common</artifactId>
    <description>公共模块：统一返回结果、常量、异常、工具类、配置属性</description>

    <dependencies>
        <!-- 提供 @Component、@ConfigurationProperties 等注解 -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter</artifactId>
        </dependency>

        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
        </dependency>

        <!-- JWT 生成与解析（02 课用） -->
        <dependency>
            <groupId>io.jsonwebtoken</groupId>
            <artifactId>jjwt</artifactId>
        </dependency>

        <!-- jjwt 0.9.x 底层要用 Jackson，JacksonObjectMapper 也在这里 -->
        <dependency>
            <groupId>com.fasterxml.jackson.core</groupId>
            <artifactId>jackson-databind</artifactId>
        </dependency>
        <dependency>
            <groupId>com.fasterxml.jackson.datatype</groupId>
            <artifactId>jackson-datatype-jsr310</artifactId>
        </dependency>

        <!-- JDK 11+ 移除了 javax.xml.bind，jjwt 0.9.x 仍依赖它，必须手动补 -->
        <dependency>
            <groupId>javax.xml.bind</groupId>
            <artifactId>jaxb-api</artifactId>
        </dependency>
    </dependencies>
</project>
```

### 3.2 `sky-pojo/pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>com.sky</groupId>
        <artifactId>sky-take-out-rebuild</artifactId>
        <version>1.0.0</version>
    </parent>

    <artifactId>sky-pojo</artifactId>
    <description>实体类模块：entity / dto / vo，只有数据结构，没有业务逻辑</description>

    <dependencies>
        <!-- Lombok：@Data、@Builder 这些 -->
        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
        </dependency>
        <!-- DTO 上的 @DateTimeFormat -->
        <dependency>
            <groupId>org.springframework</groupId>
            <artifactId>spring-context</artifactId>
        </dependency>
        <!-- DTO/VO 上的 @JsonFormat -->
        <dependency>
            <groupId>com.fasterxml.jackson.core</groupId>
            <artifactId>jackson-annotations</artifactId>
        </dependency>
        <!-- VO 上的 @ApiModel / @ApiModelProperty（02 课开始用） -->
        <dependency>
            <groupId>io.swagger</groupId>
            <artifactId>swagger-annotations</artifactId>
            <version>1.5.22</version>
        </dependency>
    </dependencies>
</project>
```

> `sky-pojo` 里**故意不引** `spring-boot-starter-web`、`mybatis`。它一旦引了 Web 层，所有依赖 pojo 的模块都会被拖上整个 MVC 栈——这就是拆模块最想防的事。

### 3.3 `sky-server/pom.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0 http://maven.apache.org/xsd/maven-4.0.0.xsd">
    <modelVersion>4.0.0</modelVersion>

    <parent>
        <groupId>com.sky</groupId>
        <artifactId>sky-take-out-rebuild</artifactId>
        <version>1.0.0</version>
    </parent>

    <artifactId>sky-server</artifactId>
    <description>业务模块：controller / service / mapper / config / handler</description>

    <dependencies>
        <!-- 先引自己的两个模块，版本由父工程统一，不用写 -->
        <dependency>
            <groupId>com.sky</groupId>
            <artifactId>sky-common</artifactId>
            <version>${project.version}</version>
        </dependency>
        <dependency>
            <groupId>com.sky</groupId>
            <artifactId>sky-pojo</artifactId>
            <version>${project.version}</version>
        </dependency>

        <!-- Web：Controller、内嵌 Tomcat -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-web</artifactId>
        </dependency>

        <!-- MyBatis + Druid 连接池 + MySQL 驱动 -->
        <dependency>
            <groupId>org.mybatis.spring.boot</groupId>
            <artifactId>mybatis-spring-boot-starter</artifactId>
        </dependency>
        <dependency>
            <groupId>com.alibaba</groupId>
            <artifactId>druid-spring-boot-starter</artifactId>
        </dependency>
        <dependency>
            <groupId>mysql</groupId>
            <artifactId>mysql-connector-java</artifactId>
            <scope>runtime</scope>
        </dependency>

        <dependency>
            <groupId>org.projectlombok</groupId>
            <artifactId>lombok</artifactId>
        </dependency>

        <!-- 测试：spring-boot-starter-test 自带 JUnit5 -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-test</artifactId>
            <scope>test</scope>
        </dependency>
    </dependencies>

    <build>
        <plugins>
            <!-- 必须是这个插件，java -jar 才能跑；不加打出来的是普通 jar，没有主类清单 -->
            <plugin>
                <groupId>org.springframework.boot</groupId>
                <artifactId>spring-boot-maven-plugin</artifactId>
            </plugin>
        </plugins>
    </build>
</project>
```

**这一步的验证：**

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -B -o dependency:tree
```

如果 `-o` 报插件缺失，去掉 `-o` 再来一次。看到三行 `com.sky:sky-take-out-rebuild:pom:1.0.0` 加各自依赖树，就说明父工程聚合成功、版本继承正常。

三个子模块的坑：

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| 子模块里的依赖报 `'dependencies.dependency.version' is missing` | 父工程 `dependencyManagement` 里没声明，子模块又没写版本 | 在父工程补，或在子模块写死版本 |
| `Could not find artifact com.sky:sky-common:jar` | 编译 `sky-server` 时 `sky-common` 还没装进本地仓库 | 在**根目录**整体构建，别单独 `cd` 进某个模块 `mvn package` |
| 打出来的 jar 只有几十 KB、`java -jar` 报 `no main manifest attribute` | `sky-server` 漏了 `spring-boot-maven-plugin` | 补上 `build/plugins` |
| 三个模块里都写了一遍版本号，后来改不动 | 版本散落各处 | 统一收到父工程 `<properties>` |

## 4. 第三步：目录与包（先只建一个类）

建完 pom 之后的目录应该是这样：

```text
sky-take-out-rebuild
├── pom.xml
├── sky-common
│   ├── pom.xml
│   └── src/main/java/com/sky/result/Result.java   ← 本课只建这一个类
├── sky-pojo
│   └── pom.xml                                    ← 目录先空着，02 课再建 entity/dto/vo
└── sky-server
    ├── pom.xml
    └── src/main/
        ├── java/com/sky/SkyApplication.java
        └── resources/application.yml
```

`sky-common` 只需要一个类，统一返回结果（`sky-server` 的接口全部靠它回数据）：

```java
package com.sky.result;

import lombok.Data;

import java.io.Serializable;

/**
 * 后端统一返回结果：code=1 成功，code=0 失败
 */
@Data
public class Result<T> implements Serializable {

    private Integer code;
    private String msg;
    private T data;

    public static <T> Result<T> success() {
        Result<T> result = new Result<>();
        result.code = 1;
        return result;
    }

    public static <T> Result<T> success(T object) {
        Result<T> result = new Result<>();
        result.data = object;
        result.code = 1;
        return result;
    }

    public static <T> Result<T> error(String msg) {
        Result<T> result = new Result<>();
        result.msg = msg;
        result.code = 0;
        return result;
    }
}
```

**包路径的硬规则**：`package com.sky.result;` 这一行，必须和目录 `com/sky/result/` 完全对上。差一个字母就编译报错，或者 Spring 扫不到。改完可以跑仓库自带的检查脚本：

```powershell
powershell -File D:\study-demo\scripts\check-repository.ps1
```

空目录不用急着手动建一堆：Git 不跟踪空目录，Maven 也不会因为“src 目录不存在”报错。`sky-pojo` 就让它空着，02 课建第一个实体时一起建。真要现在建，也建议按“用到哪个建哪个”，别提前建十几个空包。

## 5. 第四步：启动类

`sky-server/src/main/java/com/sky/SkyApplication.java`：

```java
package com.sky;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 启动类。@SpringBootApplication 是三个注解的组合：
 * 1. @SpringBootConfiguration —— 声明这是配置类；
 * 2. @EnableAutoConfiguration —— 按依赖自动装配（看到 MyBatis 就配 MyBatis）；
 * 3. @ComponentScan —— 扫描本包及子包下的 @Component / @Service / @RestController。
 *
 * 所以它必须放 com.sky 根位置，放 com.sky.server 下面就扫不到 com.sky.controller。
 */
@SpringBootApplication
@Slf4j
public class SkyApplication {

    public static void main(String[] args) {
        SpringApplication.run(SkyApplication.class, args);
        log.info("server started");
    }
}
```

两个注意点：

1. **包名必须是 `com.sky`**。放到 `com.sky.server`、`com.sky.web` 之类的子包下，启动不报错，但所有接口 404——因为扫描范围只剩那个子包。
2. `@EnableScheduling`（定时任务）、`@MapperScan`（Mapper 扫描）现在**都不加**。前者 14 课才用，后者等 02 课有了第一个 Mapper 再加，现在加了反而报“找不到 Mapper”。

## 6. 第五步：`application.yml`

位置：`sky-server/src/main/resources/application.yml`（**只有这个模块的 resources 会被打进 jar**，放 common 里等于没放）。

```yaml
server:
  port: 8080

spring:
  application:
    name: sky-take-out-rebuild
  datasource:
    druid:
      driver-class-name: com.mysql.cj.jdbc.Driver
      url: jdbc:mysql://localhost:3306/sky_take_out_rebuild?serverTimezone=Asia/Shanghai&useUnicode=true&characterEncoding=utf-8&zeroDateTimeBehavior=convertToNull&useSSL=false&allowPublicKeyRetrieval=true
      username: root
      password: ${DB_PASSWORD:123456}

mybatis:
  configuration:
    # create_time -> createTime 自动映射，不写这行实体字段全对不上
    map-underscore-to-camel-case: true
    # 学习阶段必须开：控制台能看见真实执行的 SQL
    log-impl: org.apache.ibatis.logging.stdout.StdOutImpl

logging:
  level:
    com.sky: info
```

逐项说明：

| 配置 | 作用 | 错了会怎样 |
| --- | --- | --- |
| `spring.datasource.druid.*` | Druid 连接池接管数据源 | 写成 `spring.datasource.url` 时 Druid 不认，启动报 url 未配置 |
| `serverTimezone=Asia/Shanghai` | 时区，避免时间差 8 小时 | 插入时间少 8 小时，或者查询报时区错误 |
| `${DB_PASSWORD:123456}` | 环境变量优先，没有就用冒号后的默认值 | 生产环境别这么写，密钥不能进版本库 |
| `map-underscore-to-camel-case` | 下划线转驼峰 | 查询结果里 `createTime` 永远是 null |
| `log-impl: StdOutImpl` | 打印 SQL | 出问题只能靠猜 |

**本课故意不写的配置**：`sky.jwt.*`（02 课加，配 `JwtProperties` 时一起）、`spring.redis.*`（03 课加）、`sky.upload.dir`（07 课加）、`spring.main.allow-circular-references: true`（05 课引 PageHelper 时才需要，因为 PageHelper 1.3.0 和 Spring Boot 2.6+ 有循环依赖）。

> 提前写没引依赖的配置不一定会报错，但 `@ConfigurationProperties` 一旦绑不上就会启动失败，排查很绕。宁可后面再加。

## 7. 第六步：建库

先建一个**空库**给本工程用，表结构留到 02 课：

```sql
CREATE DATABASE IF NOT EXISTS `sky_take_out_rebuild`
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_general_ci;
```

执行方式选一种：

- **客户端**：Navicat / SQLyog / 小皮面板的数据库管理，连上 `127.0.0.1:3306`，新建查询，粘贴执行。
- **命令行**（`mysql` 已加进 PATH 时）：

```powershell
mysql -uroot -p --default-character-set=utf8mb4 -e "CREATE DATABASE IF NOT EXISTS sky_take_out_rebuild DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;"
```

注意两条：

1. **库名必须和 yml 里的 `.../sky_take_out_rebuild?` 一字不差**，否则启动日志里 Druid 报 `Unknown database`。
2. **不要直接执行 lab 里的 `database/01-employee.sql`**。那个脚本里写死了 `CREATE DATABASE sky_take_out_lab`，跑下去会把专题工程的库名占掉，后面你会分不清两个工程用哪个库。

> 库不存在时，多数情况应用还能启动（Druid 默认延迟建连接），但第一个查询就会炸，而且报错位置在 SQL 层，很容易误判成 Mapper 写错了。先建库省事。

## 8. 第七步：构建 + 启动（本课的验收）

```powershell
cd D:\study-demo\sky-take-out-rebuild

# 1. 构建（-o 离线，-B 非交互，跳过测试）
mvn -o -B package -DskipTests

# 2. 运行
java -jar sky-server\target\sky-server-1.0.0.jar
```

jar 名是 `artifactId-version.jar`，所以是 `sky-server-1.0.0.jar`，不是 `sky-server.jar`。

成功的标志，日志里必须出现这几行（顺序可能略有不同）：

```text
Tomcat started on port(s): 8080 (http)
Started SkyApplication in 2.345 seconds
server started
```

然后再开一个 PowerShell 窗口验证端口：

```powershell
Test-NetConnection -ComputerName 127.0.0.1 -Port 8080 -WarningAction SilentlyContinue
# 期望 TcpTestSucceeded: True

curl.exe -i http://localhost:8080/
# 期望 HTTP/1.1 404，或者返回一页默认错误页
```

**404 不是失败，是本课的正确答案**：还没有任何 Controller。停止程序用 `Ctrl + C`。

## 9. 报错对照表

| 报错关键字                                                                | 真实原因                                                                            | 处理                                                |
| -------------------------------------------------------------------- | ------------------------------------------------------------------------------- | ------------------------------------------------- |
| `Non-resolvable parent POM`                                          | 父 POM 坐标错、版本不存在、离线且本地仓库没有                                                       | 核对 `spring-boot-starter-parent:2.7.3`；临时去掉 `-o`   |
| `dependencies.dependency.version is missing`                         | 子模块引了依赖但父工程没声明版本                                                                | 到父工程 `dependencyManagement` 补一行                   |
| `Failed to configure a DataSource: 'url' attribute is not specified` | yml 放错模块，或键名写成 `spring.datasource.url` 而 Druid 只认 `spring.datasource.druid.url` | 确认文件在 `sky-server/src/main/resources`，前缀是 `druid` |
| `Access denied for user 'root'@'localhost'`                          | 密码不对                                                                            | 设 `$env:DB_PASSWORD='你的密码'` 再启动，或改 yml 默认值        |
| `Unknown database 'sky_take_out_rebuild'`                            | 库没建、或名字不一致                                                                      | 按第 7 步建库，逐字核对                                     |
| `no main manifest attribute`                                         | 漏了 `spring-boot-maven-plugin`，或打包的是 `sky-common`                                | 检查 `sky-server/pom.xml` 的 `<build>`               |
| 启动正常但所有接口 404                                                        | 启动类放在 `com.sky` 子包里；或 Controller 不在扫描范围内                                        | 把 `SkyApplication` 挪到 `com.sky` 根包                |
| `Consider defining a bean of type 'xxxMapper'`                       | 没加 `@MapperScan("com.sky.mapper")` 或 Mapper 没 `@Mapper`                         | 02 课统一处理，本课不该出现                                   |
| 编译报 `程序包 com.sky.xxx 不存在`                                            | `sky-server` 没引 `sky-common` / `sky-pojo`                                       | 补依赖，版本用 `${project.version}`                      |

## 10. 本课交付清单

全部打勾才算过关：

- [ ] `java -version` 是 17+，`mvn -v` 正常
- [ ] 工程目录建好，三个子目录名字和 `<module>` 一致
- [ ] 父 pom 有 `<packaging>pom</packaging>`、`<modules>` 三行、`<dependencyManagement>`
- [ ] `mvn -B -N validate` BUILD SUCCESS
- [ ] 三个子 pom 都能指回父工程，`mvn -B dependency:tree` 正常
- [ ] `sky-common` 只有 `Result` 一个类，包路径和目录一致
- [ ] `SkyApplication` 在 `com.sky` 根包
- [ ] `application.yml` 在 `sky-server/src/main/resources`
- [ ] 库 `sky_take_out_rebuild` 已建，yml 里库名一致
- [ ] `mvn -o -B package -DskipTests` 成功
- [ ] `java -jar` 看到 `Started SkyApplication` 和 `server started`
- [ ] 8080 端口可连，访问根路径返回 404（正常）

## 11. 自查 6 问（先自己答，答案在下面）

1. 父工程为什么必须是 `packaging=pom`？
2. `<dependencyManagement>` 和 `<dependencies>` 的区别是什么？
3. 启动类放到 `com.sky.server` 会发生什么？为什么？
4. Druid 的数据源配置前缀是什么？写成 `spring.datasource.url` 会怎样？
5. 为什么 `sky-pojo` 不能引 `spring-boot-starter-web`？
6. 打出来的 jar 只有 8 KB 且 `java -jar` 报找不到主类，最可能是哪一处漏了？

**答案**

1. 父工程只做聚合和版本管理，不产 jar；`pom` 打包方式告诉 Maven 不为它执行 jar 生命周期。
2. `<dependencies>` 里的东西会真的进 classpath，且被所有子模块继承；`<dependencyManagement>` 只登记版本，子模块要用还得自己写一遍（但可不写版本号）。
3. 启动不报错，但 `@ComponentScan` 只扫 `com.sky.server` 及其子包，`com.sky.controller` 扫不到，所有接口 404。
4. 前缀是 `spring.datasource.druid.*`；写成 `spring.datasource.url` 时 Druid 的自动配置读不到 url，启动直接失败。
5. pojo 是纯数据结构，被所有模块引用；它一旦带 Web 层，任何引用实体的模块都被迫拖上整个 MVC 栈，编译变慢、依赖变脏，也违背拆分初衷。
6. `sky-server/pom.xml` 的 `<build>` 里漏了 `spring-boot-maven-plugin`，或者打包时打的是 `sky-common` 而不是 `sky-server`。

## 12. 下一课

骨架验收通过后进 [02-employee-login.md](02-employee-login.md)：建 `employee` 表 → 实体/DTO/VO → `EmployeeMapper` → MD5 校验 → JWT → 全局异常，一直到 `POST /admin/employee/login` 能返回三种结果。

本课常见问题速查（命令都在根目录执行）：

```powershell
mvn -B -N validate                              # 只验父 pom
mvn -B -o dependency:tree                       # 验三模块依赖
mvn -o -B package -DskipTests                   # 全量构建
java -jar sky-server\target\sky-server-1.0.0.jar
Test-NetConnection 127.0.0.1 -Port 8080
```

## 附：修复系统 Path（本机专用）

**症状**：`powershell`、`netstat`、`findstr`、`curl`、`mysql` 全部提示“不是内部或外部命令”，但 `java`、`mvn`、`git` 正常。

**原因**：系统变量里的 `Path` 被删掉了（不是空字符串，是整个值不存在）。`java`/`mvn` 能用，是因为它们写在**用户变量**的 Path 里。

**永久修复步骤**（需要管理员，自己动手，别用脚本一把梭）：

1. `Win + R` 输入 `sysdm.cpl` 回车，进“系统属性”。
2. 点“高级”→“环境变量”。
3. 在**系统变量**区域找到 `Path`。如果不存在，点“新建”，变量名 `Path`；如果存在，选中后点“编辑”。
4. 用“新建”按钮逐条添加下面这几行（Win11 的编辑框是一行一个，不要写成一条用分号连）：

```text
C:\Windows\System32
C:\Windows
C:\Windows\System32\Wbem
C:\Windows\System32\WindowsPowerShell\v1.0
C:\Windows\System32\OpenSSH
```

5. 再补上你自己的工具目录（可选，但建议）：

```text
D:\soft\mysql-5.7.19\bin
```

6. 一路点“确定”保存。**已经开着的 cmd 不会自动更新**，关掉重开一个新窗口才生效。验证：

```cmd
where netstat
where powershell
where mysql
```

三行都打印出路径，就修好了。

> 千万别用 `setx PATH "..."` 去设：`setx` 有 1024 字符限制，而且会把你现在的用户 Path 一起覆盖掉，属于典型的“修完更坏”。一定要走图形界面逐条加。



我想说的
1.整个文件的pom.xml文件要按Maven项目导入
2.```src/main/java
这个语句是建立三个层次的文件夹，Java文件夹会变成蓝色，下面的建立包，
通过建包在使用目录结构
