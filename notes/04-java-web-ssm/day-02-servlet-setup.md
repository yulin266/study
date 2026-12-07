# Day2：Java Web 开发环境搭建与 Servlet 入门

> 主线：Day1 的报文今天变成 Java 对象。这一篇的目标只有一个——让 `http://localhost:8080/my-web-app/hello` 在这台机器上真的能打开。
> 上一篇：Day1 HTTP 与 Web 基础 ｜ 下一篇：Day3 Servlet 进阶（转发/重定向、Cookie/Session、Filter/Listener）

> 本机实测环境：JDK 21.0.10（Eclipse Temurin，装在 D:\Java）、Maven 3.9.16、Tomcat 10.1.59、MySQL 8.0.46、Windows。JDK 17+ 均可用，本篇按 21 写。

## 一、请求到代码之间隔着什么

一个 `GET /my-web-app/hello` 从浏览器走到你的 `doGet`，中间是这条链：

```text
浏览器 ──TCP──▶ Tomcat(8080)
                  │ 1. 解析字节流 → HttpServletRequest / HttpServletResponse 对象
                  │ 2. 去掉 contextPath，拿 /hello 查映射表
                  │ 3. 命中 HelloServlet → 反射创建实例、调 init() 一次
                  └ 4. 调 service() → doGet()
                              │ 你的代码里查数据库（JDBC → MySQL 3306）
                              ▼
                    写响应 → Tomcat 序列化 → 浏览器
```

| 层 | 组件 | 你负责什么 |
|---|---|---|
| 传输 | TCP 8080 | 不用管 |
| 协议解析 | Tomcat Connector（Coyote） | 不用管 |
| 容器 | Tomcat（Catalina） | 配置部署方式、contextPath |
| **应用** | **Servlet（你写的）** | **读参数、做业务、写响应** |
| 持久层 | JDBC / MyBatis / JPA | 写 SQL（Day5 起） |
| 数据 | MySQL 8.0.46 | 建库建表 |

记住一句话：**Servlet 是容器调用的一个普通类，它没有 `main` 方法**。

## 二、环境：版本速查表 + 5 条安装坑

### 1. 版本速查表

| 组件 | 本机版本 | 关键点 |
|---|---|---|
| JDK | 21.0.10（Temurin） | 装 D:\Java；`JAVA_HOME` 指向 JDK 根目录 |
| Maven | 3.9.16 | `settings.xml` 里配阿里云镜像 |
| Tomcat | 10.1.59 | **Servlet 6.0，包名 `jakarta.servlet.*`，端口 8080** |
| MySQL | 8.0.46 | 驱动 `com.mysql.cj.jdbc.Driver`，端口 3306 |
| IDE | IntelliJ IDEA | Tomcat 集成是 Ultimate 功能；Community 见坑 5 |

**版本对齐的唯一硬规则**：Tomcat 10／11 → `jakarta.servlet-api 6.x`；Tomcat 9 及以前 → `javax.servlet-api 4.x`。包名对不上，运行期必 `ClassNotFoundException`。

### 2. 五条安装坑

1. **`JAVA_HOME` 指错**：要指 JDK 根目录（`D:\Java\jdk-21`），不是 `bin`，也不是 `jre` 子目录。验证：`echo %JAVA_HOME%` 与 `java -version`／`javac -version` 三者版本一致。
2. **`Path` 里旧 JDK 抢在前面**：装过其它 JDK 时 `java -version` 显示 17 而 `javac` 显示 21，就是 Path 顺序问题。把 `%JAVA_HOME%\bin` 提到最前。
3. **Maven 慢或下载失败**：`settings.xml` 放 `C:\Users\<你>\.m2\settings.xml`，加阿里云镜像；`<localRepository>` 路径别带中文和空格。
4. **Tomcat 双击 `startup.bat` 闪退**：先开 cmd 再执行，或用 `catalina.bat run` 看异常；常见原因是 `JAVA_HOME` 没配或 `CATALINA_HOME` 指错。
5. **8080 被占**：`netstat -ano | findstr :8080` 找到 PID，`taskkill /PID <pid> /F`；或改 `conf/server.xml` 的 `<Connector port="8080">`（改了端口，后面所有 URL 都要跟着改）。

> IDEA Community 版没有 Tomcat 运行配置（那是 Ultimate 的功能）。两条替代路线：装 **Smart Tomcat** 插件，或走本篇第五节的方式二——`mvn package` 把 war 丢进 `webapps`，完全不需要 IDE 集成。

### 3. 环境变量与 settings.xml（可直接抄）

```bash
# 管理员身份运行 cmd，改完必须重开终端才生效
setx JAVA_HOME "D:\Java\jdk-21" /M
setx MAVEN_HOME "<maven 解压目录>" /M
setx CATALINA_HOME "<tomcat 解压目录>" /M

# 验证
java -version && mvn -v && echo %JAVA_HOME%
```

`settings.xml` 放在 `C:\Users\<用户名>\.m2\settings.xml`，两处改动就够用：

```xml
<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0">
  <localRepository>D:\dev\.m2\repository</localRepository>
  <mirrors>
    <mirror>
      <id>aliyun</id>
      <mirrorOf>central</mirrorOf>
      <url>https://maven.aliyun.com/repository/central</url>
    </mirror>
  </mirrors>
</settings>
```

`mirrorOf` 写 `central` 只劫持中央仓库（推荐）；写 `*` 会连自定义仓库一起劫持，接入公司私服时容易出问题。

## 三、Maven 的最小必要知识

### 1. 坐标与依赖

Maven 用 GAV（groupId + artifactId + version）唯一确定一个构件。写依赖就是写 GAV。

```xml
<dependency>
    <groupId>jakarta.servlet</groupId>
    <artifactId>jakarta.servlet-api</artifactId>
    <version>6.0.0</version>
    <scope>provided</scope>
</dependency>
```

`scope` 决定了这个 jar 会不会进 war：

| scope | 编译期 | 运行期 | 打进 war | 典型用途 |
|---|---|---|---|---|
| `compile`（默认） | ✅ | ✅ | ✅ | 业务依赖，如 jackson |
| `provided` | ✅ | ✅（由容器提供） | ❌ | **servlet-api、jsp-api** |
| `runtime` | ❌ | ✅ | ✅ | JDBC 驱动 |
| `test` | ✅ | ❌ | ❌ | JUnit |

**`servlet-api` 必须 `provided`**：Tomcat 自己带着这套类，打进 war 就是两个版本打架，症状是各种诡异 `LinkageError`／类转换异常。

### 2. 标准目录

```text
my-web-app/
├── pom.xml
└── src/main/
    ├── java/          → 编译到 WEB-INF/classes
    ├── resources/     → 也进 WEB-INF/classes（jdbc.properties 放这）
    └── webapp/        → war 的根目录（html/css/WEB-INF 都在这）
        ├── index.html
        └── WEB-INF/web.xml
```

放错位置是本篇最高频的"代码明明对但不生效"来源：Java 文件放进 `webapp/` 不会被编译，`web.xml` 放进 `src/main/java` 不会被读到。

### 3. 常用命令

| 命令 | 作用 |
|---|---|
| `mvn clean` | 删 `target/` |
| `mvn compile` | 编译到 `target/classes` |
| `mvn package` | 打包成 `target/*.war` |
| `mvn clean package -DskipTests` | 跳过测试打包（最常用） |
| `mvn dependency:tree` | 看依赖冲突 |

### 4. 依赖冲突长什么样

症状很迷惑：依赖明明加了，运行时却 `NoSuchMethodError`、`AbstractMethodError`、`ClassNotFoundException`。

```bash
# 看某个包被谁引进来、最终用的是哪个版本
mvn dependency:tree -Dincludes=jakarta.servlet
mvn dependency:tree -Dverbose | findstr "omitted"
```

三种处理：① 排除传递依赖（`<exclusions>`）；② 在 `<dependencyManagement>` 里钉死版本；③ 用 `mvn dependency:tree` 确认容器提供的类（`provided`）没有被重复打进 war。

## 四、建第一个 Maven Web 项目（可复现）

### 1. 建项目

IDEA → New Project → **Maven Archetype** → 选 `org.apache.maven.archetypes:maven-archetype-webapp`，填 groupId `com.example`、artifactId `my-web-app`，创建。

生成的骨架有两个坑要当场修：
- `web.xml` 是老掉牙的 2.3 版（`<!DOCTYPE web-app ...>`）→ 换成下面的 6.0 骨架。
- `pom.xml` 里没有 servlet 依赖，`packaging` 一栏要确认是 `war`。

### 2. pom.xml（关键四段）

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>com.example</groupId>
  <artifactId>my-web-app</artifactId>
  <version>1.0-SNAPSHOT</version>
  <packaging>war</packaging>

  <properties>
    <maven.compiler.release>21</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  </properties>

  <dependencies>
    <dependency>
      <groupId>jakarta.servlet</groupId>
      <artifactId>jakarta.servlet-api</artifactId>
      <version>6.0.0</version>
      <scope>provided</scope>
    </dependency>
  </dependencies>

  <build>
    <finalName>my-web-app</finalName>
    <plugins>
      <plugin>
        <groupId>org.apache.maven.plugins</groupId>
        <artifactId>maven-war-plugin</artifactId>
        <version>3.4.0</version>
      </plugin>
    </plugins>
  </build>
</project>
```

- `maven.compiler.release=21` 让 javac 按 21 的 API 编译（用 17 就写 17，两者都能在 JDK 21 上跑）。
- `finalName` 决定 war 名 → 决定部署后的 contextPath。叫 `my-web-app`，地址就是 `/my-web-app/...`。
- `maven-war-plugin 3.x` 默认要求存在 `web.xml`；如果走纯注解、不建 `web.xml`，要加 `<failOnMissingWebXml>false</failOnMissingWebXml>`。

### 3. 目录与两个文件

```text
src/main/webapp/
├── index.html
└── WEB-INF/web.xml
```

```xml
<?xml version="1.0" encoding="UTF-8"?>
<web-app xmlns="https://jakarta.ee/xml/ns/jakartaee"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="https://jakarta.ee/xml/ns/jakartaee
                             https://jakarta.ee/xml/ns/jakartaee/web-app_6_0.xsd"
         version="6.0">
  <display-name>my-web-app</display-name>
  <welcome-file-list>
    <welcome-file>index.html</welcome-file>
  </welcome-file-list>
</web-app>
```

**注册 Servlet 有两条路，本项目任选其一，别两边都写**：
- 注解：类上加 `@WebServlet("/hello")`，`web.xml` 只留上面这个空骨架。
- 配置：`web.xml` 里写 `<servlet>` + `<servlet-mapping>`，类上不写注解。

### 4. HelloServlet

```java
package com.example.web;

import jakarta.servlet.http.*;
import java.io.IOException;

@WebServlet(name = "hello", urlPatterns = "/hello", loadOnStartup = 1)
public class HelloServlet extends HttpServlet {

    @Override
    public void init() {
        System.out.println("HelloServlet init, hashCode=" + this.hashCode());
    }

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        String name = req.getParameter("name");
        resp.getWriter().printf("<h1>Hello, %s!</h1><p>URI=%s, contextPath=%s</p>",
                name == null ? "Servlet" : name,
                req.getRequestURI(), req.getContextPath());
    }
}
```

如果走 `web.xml` 方式，把注解换成：

```xml
<servlet>
  <servlet-name>hello</servlet-name>
  <servlet-class>com.example.web.HelloServlet</servlet-class>
  <load-on-startup>1</load-on-startup>
</servlet>
<servlet-mapping>
  <servlet-name>hello</servlet-name>
  <url-pattern>/hello</url-pattern>
</servlet-mapping>
```

## 五、跑起来（两种部署方式）

### 1. 方式一：IDEA + 本地 Tomcat（Ultimate）

1. Run → Edit Configurations → **+** → Tomcat Server → Local。
2. `Application server` 选 Tomcat 10.1.59 的安装目录（`conf` 的上一级）。
3. **Deployment** 页 → **+** → Artifact → 选 `my-web-app:war exploded`。
4. **Application context** 填 `/my-web-app`（必须与 `finalName` 一致，否则地址对不上）。
5. 启动，日志里出现 `Server startup in xxx ms` 即成功。

war exploded 的好处：改 Java 代码点 **Update classes and resources** 就生效，不用重新打包。

### 2. 方式二：命令行打包 + 手动部署（任何 IDE 都能用）

```bash
mvn clean package -DskipTests
copy target\my-web-app.war %CATALINA_HOME%\webapps\
%CATALINA_HOME%\bin\startup.bat
```

Tomcat 会自动解压成 `webapps/my-web-app/` 并部署。停止用 `shutdown.bat`；改代码后要重新 package + 覆盖 war，Tomcat 检测到 war 更新会重新部署。

### 3. 验证

浏览器打开：

```text
http://localhost:8080/my-web-app/hello
http://localhost:8080/my-web-app/hello?name=tom
```

命令行验证：

```bash
curl -i "http://localhost:8080/my-web-app/hello?name=tom"
# HTTP/1.1 200
# Content-Type: text/html;charset=UTF-8
# <h1>Hello, tom!</h1><p>URI=/my-web-app/hello, contextPath=/my-web-app</p>
```

**三个必须能解释的现象**：
1. `http://localhost:8080/my-web-app/` 显示 `index.html`（欢迎页生效）。
2. `http://localhost:8080/my-web-app/WEB-INF/web.xml` 返回 404（`WEB-INF` 受保护）。
3. 控制台的 `init, hashCode=xxx` **只出现一次**，刷新多少次都不再打印——这是第六节要讲的单例。

### 4. Tomcat 目录里只需要记五个

| 目录／文件 | 作用 | 什么时候会进去 |
|---|---|---|
| `bin/` | `startup.bat`／`shutdown.bat`／`catalina.bat` | 命令行启停、看 `catalina.bat run` 的异常 |
| `conf/server.xml` | 端口、连接器、虚拟主机 | 改 8080、加 URIEncoding、配 HTTPS |
| `conf/tomcat-users.xml` | 管理后台账号 | 进 `/manager/html` 之前 |
| `webapps/` | 部署目录 | 手动扔 war、确认解压结果 |
| `logs/` | `catalina.<日期>.log`、`localhost.<日期>.log` | **出任何 500 先看这里** |

`work/` 是 JSP 编译产物（Day4 会用到），`temp/` 可删，`lib/` 是容器自己的 jar——**别往 `lib/` 里扔项目依赖**，那是给容器用的，项目依赖放 `WEB-INF/lib`。

### 5. 部署失败了按这个顺序查

```text
① 控制台有没有 "Server startup in xxx ms"？没有 → 端口占用／JAVA_HOME 错
② 有没有 "Deployment of web application archive ... has finished"？没有 → war 结构不对
③ webapps 下有没有解压目录？没有 → 权限／磁盘／war 名带非法字符
④ 目录里的 WEB-INF/classes 有没有 .class？没有 → 编译失败，回去看 mvn 输出
⑤ 访问 404 → 看 contextPath 与 url-pattern 拼出来的完整路径是否与地址一致
⑥ 访问 500 → logs 里搜异常类名，第一行 Caused by 才是根因
```

按这个顺序走，能把"部署问题"和"代码问题"分开，避免在代码里找部署的锅。

## 六、Servlet 的本质：生命周期与单例多线程

### 1. 类层次

`Servlet`（接口：init／service／destroy）→ `GenericServlet`（协议无关的抽象实现）→ `HttpServlet`（只处理 HTTP）。日常只继承 `HttpServlet`，覆写 `doGet`／`doPost`。

### 2. 生命周期

| 阶段 | 谁调用 | 时机 | 次数 |
|---|---|---|---|
| 构造 | 容器反射 `newInstance` | 第一次请求前或 `loadOnStartup` 时 | **1** |
| `init()` | 容器 | 实例创建后、服务前 | **1** |
| `service()` | 容器 | 每次请求 | N |
| `destroy()` | 容器 | 应用停止／重部署 | **1** |

`HttpServlet.service()` 的工作就是按 `req.getMethod()` 分发：

```java
protected void service(HttpServletRequest req, HttpServletResponse resp) {
    String method = req.getMethod();
    if ("GET".equals(method))      doGet(req, resp);
    else if ("POST".equals(method)) doPost(req, resp);
    else if ("PUT".equals(method))  doPut(req, resp);
    // ... DELETE / HEAD / OPTIONS / TRACE
    else resp.sendError(HttpServletResponse.SC_NOT_IMPLEMENTED);
}
```

所以：**只写了 `doGet`，用 POST 访问就是 405**；返回 405 时先怀疑方法没覆写，而不是映射错了。

### 3. 从 socket 字节流到 HttpServletRequest

> **💡 深挖：Tomcat 是怎么把一堆字节变成 `getParameter()` 的**
>
> 你在 `doGet` 里拿到的 `HttpServletRequest` 不是"协议给的"，是 Tomcat 一层层拼出来的。10.1 的处理链：
>
> ```text
> Acceptor ──▶ Poller ──▶ SocketProcessor（线程池）──▶ Http11Processor
>   (accept)   (NIO就绪)      (可跑业务了)              (解析报文)
>                                                        │
>                        CoyoteAdapter ◀─────────────────┘  (Coyote→Catalina 桥梁)
>                              │
>              Mapper 查映射表 → StandardWrapperValve → FilterChain → HelloServlet.service()
> ```
>
> `Http11Processor` 用**字节级状态机**读请求行、头（受 `maxHttpHeaderSize` 默认 8KB 限制）、决定 body 长度；`CoyoteAdapter` 把它包装成 `Request`/`Response` 门面；`Mapper` 就是"URL → Servlet"那张表。
>
> 关键细节：**参数是惰性解析的**。`getParameter()` 第一次被调用时，Tomcat 才检查 `Content-Type`，只有 `application/x-www-form-urlencoded`（或 `@MultipartConfig` 下的 `multipart/form-data`）才去解析 body；解析结果缓存进 `ParameterMap`，且受 `maxParameterCount`（默认 10000）和 `maxPostSize`（默认 2MB）约束，超了参数直接丢。
>
> 这条链解释了三件事：① `application/json` 的 body 为什么 `getParameter()` 拿不到；② `setCharacterEncoding()` 为什么必须在第一次 `getParameter()` 之前；③ **body 只能读一次**——`getParameter()` 和 `getInputStream()` 抢同一个流，先读的那个赢，后一个拿到空。

### 4. 单例 + 多线程：为什么不能有可变成员变量

> **💡 深挖：一个实例，一万个线程——成员变量就是共享内存**
>
> Tomcat 对每个 `<servlet>` 声明**只创建一个实例**（`StandardWrapper` 持有单例，`allocate()` 直接返回它），所有请求线程共用这个对象。所以：
>
> ```java
> // ❌ 错误：name 是实例字段，线程 A 刚 set 完，B 就覆盖了
> public class BadServlet extends HttpServlet {
>     private String name;            // 共享可变状态
>     private int count = 0;          // ++ 不是原子操作（读-改-写三步）
>     protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
>         name = req.getParameter("name");
>         count++;
>         resp.getWriter().print(name + ":" + count);
>     }
> }
> // 并发下会输出 tom:1、jerry:2、tom:3 这种串号，count 还会丢更新
> ```
>
> ```java
> // ✅ 正确一：状态放局部变量（最常用）
> protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
>     String name = req.getParameter("name");        // 每个线程一份栈帧
>     resp.getWriter().print(name);
> }
>
> // ✅ 正确二：确实要全局计数 → 用原子类
> private final AtomicInteger count = new AtomicInteger();
> count.incrementAndGet();
>
> // ✅ 正确三：只读依赖 → final 且不可变，或放 ServletContext 并在启动时初始化
> private final ObjectMapper mapper = new ObjectMapper();   // 内部线程安全，可以这样写
> ```
>
> 判断标准很干脆：**这个字段会被 `doGet` 写吗？** 会写 → 必须同步（`Atomic*`／`ConcurrentHashMap`／`synchronized`）或挪到方法里；只读且线程安全 → 可以留作字段。
>
> 顺带两个事实：`SingleThreadModel` 早已废弃、Servlet 6.0 已将其移除（它就是"给每个请求 new 一个实例"，性能灾难）；同一个类若在 `web.xml` 里配了两个不同 `servlet-name`，会创建两个实例，此时"单例"不成立。

### 5. ServletConfig 与 ServletContext

两个"配置/共享"对象，别混：

| | ServletConfig | ServletContext |
|---|---|---|
| 作用域 | 单个 Servlet | 整个应用 |
| 怎么配 | `<servlet>` 里的 `<init-param>` | `<context-param>`（或 `@WebListener` 里设） |
| 怎么取 | `getServletConfig().getInitParameter("x")` | `getServletContext().getInitParameter("x")` |
| 典型用途 | 单个 Servlet 的分页大小、开关 | 全局配置、共享计数器、读资源文件 |

```xml
<context-param>
  <param-name>appName</param-name>
  <param-value>my-web-app</param-value>
</context-param>
```

```java
String appName = getServletContext().getInitParameter("appName");
getServletContext().setAttribute("onlineCount", 0);        // 应用级共享，注意线程安全

// 读 WEB-INF 下的文件（classpath 资源）
InputStream in = getServletContext().getResourceAsStream("/WEB-INF/config.properties");
// 拿部署目录的真实磁盘路径（能写到磁盘，但可写目录不一定是它）
String path = getServletContext().getRealPath("/upload");
```

`getRealPath` 在 war 未解压或容器配置为只读时返回 `null`，生产环境别依赖它落盘——这是"本地能跑、上服务器就 NPE"的经典来源。

### 6. 四大作用域

| 作用域 | 对象 | 存活范围 | 典型用途 |
|---|---|---|---|
| page | `PageContext`（JSP） | 当前 JSP 页面 | 页面内临时变量，Day4 才用 |
| request | `HttpServletRequest` | 一次请求（转发时共享，重定向时丢） | 请求级数据、转发传参 |
| session | `HttpSession` | 一次会话 | 登录用户、购物车 |
| application | `ServletContext` | 应用启动到停止 | 全局配置、缓存 |

```java
req.setAttribute("msg", "ok");                       // request
req.getSession().setAttribute("user", username);     // session
getServletContext().setAttribute("count", 0);        // application
```

一句话记住优先级：**能用 request 就别用 session，能用 session 就别用 application**——作用域越大，越容易串数据、越难清理。

## 七、@WebServlet 与 web.xml：谁说了算

### 1. 两种注册方式对照

| | `@WebServlet` 注解 | `web.xml` |
|---|---|---|
| 位置 | Servlet 类上 | `WEB-INF/web.xml` |
| 改映射要重编译 | 要 | 不用（改完重启即生效） |
| 可读性 | 就近，清楚 | 集中，一眼看全 |
| 能配的东西 | name／urlPatterns／loadOnStartup／initParams | 更全（含 `<security-constraint>`、`<error-page>`） |
| 适用 | 新项目、小项目 | 老项目、需要按环境改配置 |

> **💡 深挖：注解和 web.xml 同时存在，听谁的**
>
> 三条规则，按发生顺序记：
>
> 1. **`metadata-complete="true"` 一票否决**：`<web-app metadata-complete="true">` 时容器**完全跳过注解扫描**，所有 `@WebServlet`／`@WebFilter` 失效，只认 `web.xml`。这是"注解明明写了却 404"的头号原因。
> 2. **同名时 `web.xml` 优先**：`web.xml` 里已有 `<servlet-name>hello</servlet-name>`，类上的 `@WebServlet(name="hello", urlPatterns="/x")` 不再追加映射，以描述符为准。
> 3. **同一个 `url-pattern` 被声明两次 → 部署直接失败**：日志里是 `IllegalArgumentException: The servlets named [a] and [b] are both mapped to the url-pattern [/hello] which is not permitted`。看到这句就是两处都注册了同一个路径，删一处。
>
> 顺带说 `loadOnStartup`：默认 `-1`（懒加载，第一次请求才 `init`）；`≥0` 表示**应用启动时初始化**，数字越小越先。它不改变"只创建一次"的结论，只改变时机。配了 `loadOnStartup` 后启动日志里就能看到 `init`，可以用来确认部署成功——这也是本机验证部署是否生效最快的手段。

### 2. 映射优先级：`/` 与 `/*` 到底差在哪

> **💡 深挖：一个 URL 同时满足多条规则时，谁赢**
>
> Servlet 规范（Jakarta Servlet 6.0 §12.2）给的匹配顺序，从上往下第一个命中的赢：
>
> 1. **精确匹配**：`/users`
> 2. **最长路径前缀**：`/users/*`（比 `/u/*` 更长，赢）
> 3. **扩展名匹配**：`*.do`
> 4. **默认 Servlet**：`/`
>
> 两个必须记牢的结论：
> - **`/*` 是"空前缀的路径映射"**，它排在扩展名匹配之前，所以会把 `/css/a.css`、`/index.html` 全部抢走——映射成 `/*` 之后静态资源集体 404。此时 `getServletPath()` 是空串，`getPathInfo()` 是完整路径（`/users/1` 的 pathInfo 就是 `/users/1`，而不是 `/1`）。
> - **`/` 不是通配符**，它是"默认 Servlet"的映射名，优先级最低，只接住前面全都没命中的请求。Tomcat 的 `DefaultServlet` 就挂在 `/` 上，所以你把它映射给自己的 Servlet，等于接管了全部静态资源。
>
> 现场验证（改完记得改回去）：
>
> ```xml
> <servlet-mapping>
>   <servlet-name>hello</servlet-name>
>   <url-pattern>/</url-pattern>
> </servlet-mapping>
> ```
>
> 部署后访问 `http://localhost:8080/my-web-app/index.html`，如果返回的是 `HelloServlet` 的内容而不是那个 HTML，就说明默认 Servlet 被顶掉了。这条实验是理解"为什么有人一配 `/` 就丢样式"的最快办法。

## 八、HttpServletRequest：请求对象速查

### 1. 请求行

| 方法 | 返回 | 对 `/my-web-app/user/list?id=1` |
|---|---|---|
| `getMethod()` | 方法 | `GET` |
| `getRequestURI()` | 应用内完整路径 | `/my-web-app/user/list` |
| `getRequestURL()` | 不含查询串的完整 URL | `http://localhost:8080/my-web-app/user/list` |
| `getQueryString()` | 原始查询串（未解码） | `id=1` |
| `getContextPath()` | 上下文路径 | `/my-web-app` |
| `getServletPath()` | 匹配到 Servlet 的部分 | `/user`（精确映射时是完整路径） |
| `getPathInfo()` | 通配符剩余部分 | `/list`（精确映射时为 `null`） |
| `getProtocol()` | 协议版本 | `HTTP/1.1` |

### 2. 请求头与参数

```java
String ua = req.getHeader("User-Agent");
String ct = req.getContentType();          // 等价 getHeader("Content-Type")
Enumeration<String> names = req.getHeaderNames();

String name = req.getParameter("name");            // 单值，重复取第一个
String[] hobbys = req.getParameterValues("hobby"); // 多值：checkbox、多选
Map<String, String[]> all = req.getParameterMap(); // 一次性拿全
```

### 3. 编码与 body

```java
req.setCharacterEncoding("UTF-8");   // 只对 POST body 有效，必须在首次 getParameter 前
// GET 的中文在 Tomcat 8+ 由 Connector 的 URIEncoding 处理，默认已是 UTF-8

// 读 JSON body（此时不能再用 getParameter）
String json = req.getReader().lines().reduce("", String::concat);
```

### 4. Cookie 与 Session

```java
Cookie[] cookies = req.getCookies();                 // 没带 Cookie 时为 null，要判空
HttpSession session = req.getSession();              // 没有就创建
HttpSession s2 = req.getSession(false);              // 没有返回 null，不创建
```

### 5. 其它常用的几个方法

| 方法 | 返回 | 注意 |
|---|---|---|
| `getRemoteAddr()` | 客户端 IP | 过 Nginx 后是代理 IP，要看 `X-Forwarded-For` |
| `getServerName()`／`getServerPort()` | 主机名／端口 | 拼绝对 URL 时用 |
| `getScheme()` | `http`／`https` | 判断是否 HTTPS |
| `isSecure()` | 布尔 | 同上，更直接 |
| `getLocale()` | 语言区域 | 国际化 |
| `getRequestedSessionId()` | 客户端带来的会话 ID | 可能已失效，不代表会话存在 |
| `getAttribute(name)` | 域中数据 | 转发过来的参数在这里，不在 `getParameter` |

### 6. 请求转发的入口（Day3 详讲）

```java
req.setAttribute("msg", "from hello");
req.getRequestDispatcher("/result").forward(req, resp);   // 服务器内部转交，地址栏不变
```

路径规则在这里先记一句：**以 `/` 开头是相对 context 根，不以 `/` 开头是相对当前请求路径**。`getServletContext().getRequestDispatcher("/result")` 则必须写 `/` 开头，否则抛 `IllegalArgumentException`。

## 九、HttpServletResponse：响应对象速查

```java
resp.setStatus(201);                                  // 只设状态码
resp.sendError(404, "用户不存在");                     // 设状态码 + 错误页，后面不能再写
resp.setHeader("X-Trace-Id", "abc");                  // 覆盖
resp.addHeader("Set-Cookie", "a=1");                  // 追加
resp.setContentType("application/json;charset=UTF-8"); // 一次设好类型+编码
resp.setCharacterEncoding("UTF-8");                    // 不设 Content-Type
```

### 1. 字符流与字节流只能选一个

```java
resp.getWriter().print("文本");                 // 字符流
resp.getOutputStream().write(bytes);            // 字节流（下载、图片）
```

两个都调 → `IllegalStateException: getWriter() has already been called for this response`。写文本用 `getWriter`，传文件用 `getOutputStream`，别混。

### 2. 返回 JSON 与重定向

```java
resp.setContentType("application/json;charset=UTF-8");
resp.getWriter().print("{\"code\":200,\"msg\":\"ok\"}");

resp.sendRedirect(req.getContextPath() + "/login.html");  // 302，浏览器再发一次请求
resp.setHeader("Location", "..."); resp.setStatus(302);    // 等价手写
```

`sendRedirect` 之后 `return`，否则继续往下写会报响应已提交。

### 3. 下发 Cookie

```java
Cookie c = new Cookie("token", "abc123");
c.setMaxAge(7 * 24 * 3600);   // 秒；负数=会话 Cookie，0=删除
c.setPath("/my-web-app");     // 不设则默认当前请求路径，容易漏发
c.setHttpOnly(true);          // 挡 XSS 读取
resp.addCookie(c);
```

`setPath` 不设是本机最容易复现的坑：默认 Path 是当前请求路径（比如 `/my-web-app/login`），下次访问 `/my-web-app/hello` 浏览器就不带这个 Cookie 了。

### 4. 几个容易忽略的方法

```java
resp.setContentLengthLong(bytes.length);      // 下载时明确长度，浏览器才能显示进度
resp.setDateHeader("Expires", 0);             // 告诉浏览器别缓存
resp.encodeURL("/my-web-app/home");           // 禁 Cookie 时把 jsessionid 拼进 URL
resp.flushBuffer();                           // 强制把缓冲区内容发给客户端
boolean done = resp.isCommitted();            // 已提交后再改头/重定向都会抛异常
resp.reset();                                 // 清空缓冲（未提交时才有效）
```

`isCommitted()` 是最实用的一个：写日志前判断、重定向前判断，能省掉一大批
`IllegalStateException: Cannot call sendRedirect() after the response has been committed`。

## 十、实战：登录表单 + RESTful 用户接口

### 1. 表单登录（POST + 重定向）

```html
<!-- webapp/login.html -->
<form action="login" method="post">
  用户名 <input name="username"> 密码 <input type="password" name="password">
  <button>登录</button>
</form>
```

```java
@WebServlet("/login")
public class LoginServlet extends HttpServlet {

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("text/html;charset=UTF-8");
        resp.getWriter().print("<form action='login' method='post'>"
                + "用户名<input name='username'> 密码<input type='password' name='password'>"
                + "<button>登录</button></form>");
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");                 // 必须在 getParameter 之前
        String username = req.getParameter("username");
        String password = req.getParameter("password");
        if ("admin".equals(username) && "123456".equals(password)) {
            req.getSession().setAttribute("user", username);
            resp.sendRedirect(req.getContextPath() + "/hello");   // PRG，避免刷新重复提交
        } else {
            resp.setContentType("text/html;charset=UTF-8");
            resp.getWriter().print("<p>用户名或密码错误</p><a href='login'>返回</a>");
        }
    }
}
```

验证：

```bash
curl -i -X POST http://localhost:8080/my-web-app/login \
  -d "username=admin&password=123456"
# HTTP/1.1 302  Location: /my-web-app/hello
# Set-Cookie: JSESSIONID=...; Path=/my-web-app; HttpOnly
```

浏览器打开 `http://localhost:8080/my-web-app/login` 走一遍，F12 看 302 和 `Set-Cookie`。

### 2. 一个 Servlet 干完一套 RESTful

```java
@WebServlet("/users/*")
public class UserServlet extends HttpServlet {

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        resp.setContentType("application/json;charset=UTF-8");
        String path = req.getPathInfo();          // "/1" 或 null
        String method = req.getMethod();
        if ("GET".equals(method) && path == null) {
            resp.getWriter().print("[{\"id\":1,\"name\":\"tom\"}]");
        } else if ("GET".equals(method)) {
            resp.getWriter().print("{\"id\":" + path.substring(1) + ",\"name\":\"tom\"}");
        } else if ("POST".equals(method)) {
            resp.setStatus(201);
            resp.getWriter().print("{\"code\":201}");
        } else if ("DELETE".equals(method)) {
            resp.setStatus(204);                  // 204 不写 body
        } else {
            resp.sendError(405);
        }
    }
}
```

```bash
curl -i        http://localhost:8080/my-web-app/users
curl -i        http://localhost:8080/my-web-app/users/1
curl -i -X POST   http://localhost:8080/my-web-app/users -d "name=jerry"
curl -i -X DELETE http://localhost:8080/my-web-app/users/1
```

注意 `getPathInfo()` 的取值：`/users` → `null`，`/users/1` → `/1`。靠它做 RESTful 分发，是 `/*` 映射的典型用法。

### 3. 多值参数与表单校验的最小闭环

```html
<form action="register" method="post">
  爱好：<input type="checkbox" name="hobby" value="read">读书
        <input type="checkbox" name="hobby" value="code">写代码
        <input type="checkbox" name="hobby" value="game">打游戏
  <button>提交</button>
</form>
```

```java
protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
    req.setCharacterEncoding("UTF-8");
    String[] hobbys = req.getParameterValues("hobby");   // 一个都没勾时为 null
    if (hobbys == null) {
        resp.sendError(400, "至少选一个爱好");
        return;
    }
    resp.setContentType("text/html;charset=UTF-8");
    resp.getWriter().print("选了 " + hobbys.length + " 项：" + String.join("、", hobbys));
}
```

三个必踩点：① 一个都没勾时 `getParameterValues` 返回 `null` 而不是空数组；② `getParameter` 只取第一个值；③ 同名参数靠 `name` 一致，`value` 才是值。

用 Postman 复现同样省钱：Body → `x-www-form-urlencoded` 里加两行同名的 `hobby` 键，就能验证多值；换成 `form-data` 则要配合 `@MultipartConfig`。

## 十一、三个递进实践任务

### 任务 1：让页面把请求信息打印出来

做一个 `/echo` Servlet，用表格输出方法、URI、contextPath、servletPath、pathInfo、所有请求头和所有参数。访问 `?a=1&a=2&b=中文`。

**验收**：多值参数 `a` 能完整显示两个值；中文不乱码；用 POST 访问返回 405（说明你没有覆写 `doPost`）。

### 任务 2：登录 + 会话 + 退出

在第十节基础上加 `/logout`（`session.invalidate()` 后重定向到 `/login`），并让 `/hello` 在未登录时重定向到 `/login`。

**验收**：登录后 `curl -b cookies.txt /my-web-app/hello` 能拿到页面；退出后用同一个 cookie 文件访问会被 302 到登录页；`setMaxAge(0)` 删 Cookie 后浏览器端 `JSESSIONID` 消失。

### 任务 3：把 `/users/*` 做成内存版 CRUD

用 `ConcurrentHashMap<Integer, User>` 存数据（**不是普通 `HashMap` 成员变量**），实现列表、详情、新增、删除，状态码分别用 200／200／201／204，并返回统一 JSON `{code,msg,data}`。

**验收**：Postman 跑通四个请求；用 `ab -n 100 -c 10` 或两个浏览器并发访问，数据不串、不丢；代码里所有可变状态都在方法内或并发容器里。

## 十二、常见坑与排错

| 现象 | 根因 | 排查/修复 |
|---|---|---|
| 访问 `/hello` 404，但 `/my-web-app/hello` 正常 | 少了 contextPath | 地址补上应用名，或页面里用 `req.getContextPath()` 拼 |
| 部署后任何路径都 404 | war 没解压成功／`finalName` 与 Application context 不一致 | 看 `webapps` 下有没有解压目录，日志搜 `Deployment of web application` |
| 访问 `/hello` 返回 405 | 只覆写了 `doGet`，却用 POST 访问 | 补 `doPost`，或用 `curl -X GET` |
| 500 且日志有 `NullPointerException` | `getParameter` 返回 null 没判空／`getCookies()` 为 null | 判空；测试时始终带参数访问 |
| 表单 POST 中文变 `????` | 没在 `getParameter` 之前 `setCharacterEncoding("UTF-8")` | 放到 `doPost` 第一行 |
| 页面中文乱码或弹下载框 | 只设 `setCharacterEncoding` 没设 Content-Type | `setContentType("text/html;charset=UTF-8")` |
| `ClassNotFoundException: javax.servlet.http.HttpServlet` | Tomcat 10 + `javax.servlet-api` 依赖 | 换 `jakarta.servlet-api:6.0.0`，scope `provided` |
| 打包时 `web.xml is missing` | 走了纯注解但没关校验 | 加 `<failOnMissingWebXml>false</failOnMissingWebXml>`，或补 `web.xml` |
| 改了 Java 代码刷新没变化 | war exploded 没重新编译／war 没覆盖 | IDEA 点 Update classes；命令行重新 `package` 并覆盖 war |
| `IllegalStateException: getWriter() has already been called` | 同一响应混用字符流与字节流 | 二选一；下载用 `getOutputStream` |
| `@WebServlet` 不生效 | `web.xml` 写了 `metadata-complete="true"`，或两处都注册同一 url-pattern | 删掉 `metadata-complete`，或删一处重复注册 |
| 部署报 `both mapped to the url-pattern` | 同一路径被两个 Servlet 占用 | 改 `@WebServlet` 的 value 或 `web.xml` 的 `<url-pattern>` |
| 成员变量在多请求间串值 | Servlet 单例 + 实例字段 | 改局部变量／`Atomic*`／`ConcurrentHashMap` |
| Cookie 下次请求不带上 | `setPath` 设成了当前页路径 | `c.setPath(req.getContextPath())` |
| 端口占用，启动即退出 | 8080 被占 | `netstat -ano \| findstr :8080` → `taskkill /PID <pid> /F` |
| 打开应用根路径显示目录列表 | 缺 `index.html` 或没配欢迎页 | 在 `web.xml` 加 `<welcome-file>index.html</welcome-file>` |
| `Cannot call sendRedirect() after the response has been committed` | 之前已写入并提交了响应 | 跳转放到最前面；必要时先判 `resp.isCommitted()` |
| 部署后日志报 `ClassNotFoundException: com.mysql.cj.jdbc.Driver` | 驱动 scope 写成 `provided`，没进 `WEB-INF/lib` | 驱动用默认 `compile` 或 `runtime` |
| 启动慢几十秒 | 熵源不足（`SecureRandom` 阻塞） | 加 JVM 参数 `-Djava.security.egd=file:/dev/./urandom`（Linux）或换 Tomcat 10.1 的新版启动脚本 |

## 十三、小结

### 一句话记住

1. Servlet 没有 `main`：**容器创建、容器调用、一次实例、多线程共用**。
2. `@WebServlet("/hello")` + `provided` 的 `jakarta.servlet-api:6.0.0` + `packaging war` + `finalName=my-web-app` = 能跑起来的最短配置。
3. 地址永远是 `http://localhost:8080/{contextPath}/{url-pattern}`，本机是 `http://localhost:8080/my-web-app/hello`。
4. `setCharacterEncoding` 在 `getParameter` 之前，`setContentType` 一次解决响应编码，`getWriter` 与 `getOutputStream` 只能选一个。
5. 字段会不会被 `doGet` 写？会 → 挪进方法里。

### 高频面试题

1. **Servlet 生命周期？** 容器反射构造 → `init()` 一次 → `service()` 每次请求（内部按方法分发到 `doGet`／`doPost`）→ `destroy()` 一次。`loadOnStartup ≥ 0` 时 `init` 提前到应用启动。
2. **Servlet 是单例吗，线程安全吗？** 每个 `<servlet>` 声明只有一个实例、被多线程共享；Servlet 本身不是线程安全的，安全与否取决于你有没有写可变实例字段。
3. **`@WebServlet` 和 `web.xml` 冲突怎么办？** `metadata-complete="true"` 时只认 `web.xml`；同名 servlet 以 `web.xml` 为准；同一 `url-pattern` 重复注册会导致部署失败。
4. **`/` 和 `/*` 有什么区别？** `/` 是替换容器默认 Servlet 的 catch-all，只接住没有被更精确规则命中的请求（静态资源仍走它）；`/*` 是路径映射，优先级高于扩展名映射，会把静态资源也抢过来。此时 `getServletPath()` 为空串，`getPathInfo()` 是完整路径。
5. **`getParameter` 和 `getInputStream` 能一起用吗？** 不能。请求体是同一个流，`getParameter` 解析过就被缓存，`getInputStream` 再读只会得到空；JSON 请求要么用 `getReader()`，要么改用表单编码。
6. **`sendRedirect` 和 `forward` 区别？** 前者是响应 302 让浏览器重新发请求（地址栏变、request 域丢、能跨应用）；后者是服务器内部转交（地址栏不变、request 域保留、只能站内）。Day3 展开。

### 明日衔接

Day3 补上今天故意绕开的三块：转发与重定向的选择、Cookie/Session 的真实用法、Filter 与 Listener——它们决定了"登录校验"这件事该写在哪一层。
