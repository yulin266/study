# 0. 基本概念：从静态 Web 到 Servlet 容器

> 主线：14 天的第 0 天，先把后面要用的名词立成画面。上一篇：无（起点） ｜ 下一篇：Day1 HTTP 与 Web 基础

> 这一篇不写代码，只回答五个"是什么"：静态 Web、动态 Web、Web 应用、URL、容器。读完应当能一句话说清"我敲下 localhost:8080 之后，是谁在读我的请求"。

## 一、静态 Web

静态 Web（static web）指**服务器上存的是写好的文件，请求来了原样发回去**。同一个 URL，谁访问、访问几次，拿到的字节都完全一样。

```text
浏览器 GET /index.html
   → 服务器在磁盘上找到 index.html
   → 读成字节，加一个 Content-Type，塞进响应
   → 结束。没有数据库、没有 Java 代码参与
```

一次访问要经过：DNS 解析 → TCP 握手 → 发请求报文 → 服务器定位磁盘文件 → 回 `200 + Content-Type + 文件字节` → 浏览器解析 HTML 后再为每个 `<script>`／`<img>` 重复一遍。**一个页面通常不是一个请求**，这就是 F12 里首屏几十个请求的原因。

| 类型 | 扩展名 | Content-Type |
|---|---|---|
| 页面 | `.html` `.htm` | `text/html` |
| 样式／脚本 | `.css`／`.js` | `text/css`／`text/javascript` |
| 图片／字体 | `.png` `.jpg` `.svg`／`.woff2` | `image/*`／`font/woff2` |
| 数据 | `.json` `.xml` | `application/json` |

这些文件放进 Tomcat 的 `webapps/项目名/` 就能直接访问，不需要写 Servlet——Tomcat 自带的 `DefaultServlet` 就干这个（Day2 讲 `/` 映射时会再遇到它）。

三个缺点：**数据写死**（改价格要改 HTML）、**无法鉴权**（做不到按人给内容）、**无法交互**（留言／下单要读参数查库）。这就是动态 Web 存在的理由。

## 二、动态 Web

动态 Web（dynamic web）指**响应内容是程序在请求到达那一刻生成的**。同一个 URL，不同用户、不同时间，返回的 HTML 可以完全不同。

判断标准只有一条：**响应字节是不是现算的**。看扩展名判断不了——`.html` 也可能是 Servlet 输出的，`.jsp` 也可能被缓存。

| 路线 | 谁生成 HTML | 典型技术 | 现状 |
|---|---|---|---|
| 服务端渲染 SSR | 服务器 | JSP、Thymeleaf、FreeMarker | 老项目、后台管理页仍在用 |
| 客户端渲染 CSR | 浏览器里的 JS | Vue／React + 后端只给 JSON | 新项目主流 |

JavaWeb 课程里的 Servlet／JSP 属于第一种：**服务器把 HTML 拼好，浏览器只管显示**。

```text
①~③ 同静态：DNS、TCP、请求报文
④ 容器收到请求 → 定位到某个 Servlet / JSP
⑤ 执行业务：读参数 → 查数据库 → 组装数据
⑥ 生成响应体（HTML 或 JSON）→ 回写
```

静态 Web 的第 ④ 步是"找文件"，动态 Web 的第 ④ 步是"找代码"。**把 URL 映射到代码**，就是后面 `@WebServlet` 和 `web.xml` 要干的事。

> **💡 深挖：动态的本质是"把变量拼进模板"**
>
> 动态 Web 的技术演进，本质是"拼接"由谁来做：
> - **JSP**：HTML 里嵌 Java（`<% %>`），容器先把 JSP 编译成一个 Servlet 类再执行。逻辑与样式搅在一起，改一行要重新编译。
> - **Servlet 手写输出**：`resp.getWriter().print("<h1>" + name + "</h1>")`，字符串拼接，最原始也最容易出错。
> - **模板引擎**（Thymeleaf／FreeMarker）：HTML 里写占位符，模板只管渲染，不写业务逻辑。
> - **前后端分离**：后端只返回 JSON，拼 HTML 交给浏览器里的 Vue／React。
>
> 四代技术在解决同一个问题：**让"变的部分"和"不变的部分"分开**。理解这一点，JSP 那堆标签就不是死记硬背，而是"上一代拼法"。

## 三、Web 应用

Web 应用（web application）是**一组能被浏览器访问的资源 + 配置，放在同一个目录（或同一个 war 包）里**，由容器整体加载。

```text
my-web-app/                 ← 部署后的目录，名字就是 contextPath
├── index.html              ← 静态资源，浏览器可直接访问
├── css/  js/  images/
├── hello                   ← 不是文件，是映射到 Servlet 的路径
└── WEB-INF/                ← 客户端永远访问不到（直接请求返回 404）
    ├── web.xml             ← 部署描述符：映射、欢迎页、超时
    ├── classes/            ← 编译后的 .class（含包路径）
    └── lib/                ← 依赖的 jar
```

| 组成 | 位置 | 作用 |
|---|---|---|
| 静态资源 | 应用根目录 | HTML／CSS／JS／图片 |
| Servlet／Filter／Listener | `WEB-INF/classes` | 处理请求、拦截、监听 |
| 第三方 jar | `WEB-INF/lib` | JSON、数据库驱动 |
| 部署描述符 | `WEB-INF/web.xml` | 映射、欢迎页、Session 超时 |
| 配置文件 | `WEB-INF/classes` | `jdbc.properties` 等，类加载器才读得到 |

**`WEB-INF` 是安全边界**：`http://localhost:8080/my-web-app/WEB-INF/web.xml` 必定 404。所以配置、模板、class 都往里放。

上线时打成 `.war`（Web Application Archive，本质是带 `WEB-INF` 约定的 zip）扔进 `webapps/`，Tomcat 自动解压部署：`mvn clean package` → `target/my-web-app.war`。

> **💡 深挖：contextPath 为什么必须存在**
>
> 一台 Tomcat 在 `localhost:8080` 上要同时跑多个应用，靠的就是 URL 第一段：`/my-web-app`、`/shop`、`/api`。这一段叫 contextPath（上下文路径），与部署目录名（或 IDEA 里配的 Application context）一致。
>
> 三个必须记住的后果：
> 1. **页面里的绝对路径要带它**：`/hello` 指 `localhost:8080/hello`（域名根），不是你的应用。要用 `${pageContext.request.contextPath}/hello` 或 `req.getContextPath()` 拼，否则一跳转就 404。
> 2. **Cookie 的 Path 默认就是 contextPath**：Tomcat 给 `JSESSIONID` 设 `Path=/my-web-app`，浏览器只在访问本应用时才带，不会把你的会话 ID 送给同机器的其它应用。
> 3. **`/` 不是 contextPath**：`sendRedirect("/my-web-app/hello")` 从域名根算起，`sendRedirect("hello")` 相对当前路径。混淆这两者是最经典的 404 来源。
>
> 想让应用挂在根路径（`localhost:8080/hello`），把 war 命名成 `ROOT.war`——那就是 contextPath 为空串的情形。

## 四、URL 与路由

```text
http://localhost:8080/my-web-app/user/list?id=1&page=2#top
└┬─┘   └───┬───┘ └─┬─┘ └────┬────┘ └───┬───┘ └─────┬─────┘ └┬┘
协议    主机名    端口   contextPath   路径部分    查询串    片段
```

- **8080** 是 Tomcat 默认端口，写在 `conf/server.xml` 的 `<Connector port="8080">`。
- **路径部分**（`/my-web-app/user/list`）= contextPath + 应用内路径，Servlet 映射匹配的就是它。
- **查询串**用 `req.getParameter()` 取；**片段**（`#top`）只给浏览器，服务器收不到。

路径部分怎么被切成四段，这几个方法天天用：

| 方法 | 对 `/my-web-app/user/list` 的返回值 |
|---|---|
| `req.getRequestURI()` | `/my-web-app/user/list`（不含协议、主机、端口、查询串） |
| `req.getContextPath()` | `/my-web-app`（无 contextPath 时为空串） |
| `req.getServletPath()` | `/user`（命中 Servlet 的那段，精确映射时是完整路径） |
| `req.getPathInfo()` | `/list`（`/*` 映射时 `*` 匹配到的剩余部分） |

关系是：`requestURI = contextPath + servletPath + pathInfo`。RESTful 的 `@WebServlet("/users/*")` 就靠 `getPathInfo()` 拿 `/1` 这种层级（Day2 有代码）。

## 五、容器

容器（container）是**替 Servlet 管理生命周期、解析 HTTP、分发请求**的宿主程序。JavaWeb 里默认指 Servlet 容器：Tomcat、Jetty、Undertow、WebLogic。

你写的 Servlet 从没 `new` 过，也没调用过 `service()`，都是容器在做：

| 容器做的事 | 自己做要写什么 |
|---|---|
| 监听 8080、接受 TCP 连接 | `ServerSocket.accept()` + 线程池 |
| 把字节流解析成方法／路径／头／Cookie | 手写 HTTP 报文解析器，一行都不能错 |
| 按 URL 找到对应 Servlet | 自己维护 `Map<String, Servlet>` |
| 反射建实例、调 `init()`／`service()`／`destroy()` | 生命周期管理 |
| 把响应序列化回字节写进 socket | 自己拼响应报文、算 `Content-Length` |
| 并发处理请求、管理 Session | 线程池 + 内存 Map + 过期清理 |

> **💡 深挖：一个"什么都没有"的 Web 服务器长什么样**
>
> 用 JDK 自带的 `com.sun.net.httpserver` 手写一个，就知道容器省了什么：
>
> ```java
> HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
> server.createContext("/hello", exchange -> {
>     String query = exchange.getRequestURI().getQuery();      // ?name=tom 要自己解析
>     byte[] body = ("<h1>Hello " + query + "</h1>").getBytes(StandardCharsets.UTF_8);
>     exchange.getResponseHeaders().add("Content-Type", "text/html;charset=UTF-8");
>     exchange.sendResponseHeaders(200, body.length);          // 长度算错浏览器就卡住
>     try (OutputStream os = exchange.getResponseBody()) { os.write(body); }
> });
> server.start();
> ```
>
> 这段代码已经暴露了全部麻烦：查询串要自己解、响应头要自己设、长度要自己算，而且**没有 Session、没有 Filter、没有错误页、没有静态资源处理、没有连接复用**。真实场景还要处理分块编码、`multipart` 上传、URL 解码、超时、并发。
>
> 容器的价值不是"少写几行"，而是**把这些规范细节做对**——Servlet 规范就是这份"做对了"的约定，你只写 `doGet`，剩下的由容器保证。

**规范与实现**：规范是 Jakarta Servlet 6.0（旧名 Java Servlet），定义 `HttpServlet`、`HttpServletRequest`、`Filter`、`Listener` 该有什么行为；Tomcat 10.1、Jetty 11、Undertow 是它的实现。

**包名分水岭**：Servlet 5.0 之前是 `javax.servlet.*`（Tomcat 9 及以前），6.0 起全部改为 `jakarta.servlet.*`（Tomcat 10 及以后）。**本机 Tomcat 10.1.59 只能用 `jakarta.servlet`，导错包必 `ClassNotFoundException`。**

## 六、常见坑与排错

| 现象 | 根因 | 排查/修复 |
|---|---|---|
| `/hello` 404，`/my-web-app/hello` 正常 | 忘了拼 contextPath | 用 `req.getContextPath()` 或 `${pageContext.request.contextPath}` 拼 |
| 请求 `/WEB-INF/web.xml` 返回 404 | `WEB-INF` 被容器保护 | 正确行为；要暴露的文件放应用根目录 |
| 页面 `/css/a.css` 加载失败 | 以 `/` 开头从域名根算 | 改成 `${pageContext.request.contextPath}/css/a.css` |
| war 里没有 `WEB-INF/classes` | `packaging` 不是 `war`，或源码不在 `src/main/java` | 检查 `pom.xml` 与 Maven 标准目录 |
| 访问应用根路径显示目录列表 | 没有 `index.html` 或没配欢迎页 | 加 `<welcome-file-list>` |
| 改完 JSP／HTML 刷新还是旧内容 | 浏览器或容器缓存 | Ctrl+F5；确认 `webapps` 下是解压目录 |
| `ClassNotFoundException: javax.servlet.http.HttpServlet` | Tomcat 10 却依赖 `javax.servlet-api` | 换 `jakarta.servlet-api:6.0.0`，scope `provided` |
| 同机两个应用串 Session | Cookie 的 `Path` 被设成 `/` | 用容器默认 `Path=/{contextPath}`，别手写 `Path=/` |

## 七、小结

### 一句话记住

1. 静态 Web = 发文件；动态 Web = 现算内容；看"响应是不是程序生成的"，不看扩展名。
2. Web 应用 = 静态资源 + `WEB-INF`（class／jar／web.xml）打成一个整体，`WEB-INF` 客户端访问不到。
3. `requestURI = contextPath + servletPath + pathInfo`，四条路径方法的分界线就是这一行。
4. 容器替你做三件大事：解析 HTTP、按 URL 找 Servlet、管生命周期与并发。
5. Tomcat 10 起是 `jakarta.servlet.*`，与 Tomcat 9 的 `javax.servlet.*` 不兼容。

### 高频面试题

1. **静态资源和动态资源有什么区别？** 静态是现成文件原样返回；动态是请求到达时由程序生成，内容随参数、用户、时间变化。
2. **`WEB-INF` 为什么不能直接访问？** 规范把它定义为容器内部目录（放 class、jar、web.xml），不对客户端暴露，防止配置和字节码被下载。
3. **什么是 contextPath，它影响什么？** 应用在容器里的上下文路径，出现在 URL 第一段、Cookie 的 Path、以及所有绝对路径的拼接处。
4. **Servlet 容器到底做了什么？** 监听端口、解析 HTTP 报文、按映射表分发请求、管 Servlet 生命周期与 Session、把响应写回 socket。
5. **`javax.servlet` 和 `jakarta.servlet` 为什么不能混用？** Jakarta EE 9 把包名从 `javax.*` 迁到 `jakarta.*`，两者是完全不同的类，Tomcat 10 只认后者。

### 明日衔接

下一篇把"请求报文"和"响应报文"拆到字段级：方法、状态码、头部、Cookie——你现在画的流程图，每一格都会变成一个具体的方法调用。
