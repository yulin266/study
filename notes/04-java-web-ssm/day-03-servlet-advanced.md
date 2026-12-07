# Day3：Servlet 进阶（转发、重定向、Cookie、Session、Filter、Listener）

> 主线：Day2 会写单个 Servlet → 本篇解决「请求怎么跳转、HTTP 无状态怎么记住人、横切逻辑怎么不重复写」。
> 上一篇 Day2 Servlet 入门 · 下一篇 Day4 JSP 与 EL、JSTL

---

## 一、请求转发 vs 重定向

### 1. 转发（forward）

容器内部跳转：1 次请求、地址栏不变、`request` 是同一个对象、只能跳本应用内（含 `WEB-INF`）。

```java
@WebServlet("/forward-demo")
public class ForwardServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setAttribute("msg", "来自 ForwardServlet 的问候");
        // "/" 开头 = 相对 contextPath 根，因此能进 WEB-INF
        req.getRequestDispatcher("/WEB-INF/views/result.jsp").forward(req, resp);
        // forward 返回后本方法继续执行，但再写响应体无效
    }
}
```

### 2. 重定向（redirect）

靠响应头让浏览器再发一次请求：2 次请求、两个 `request`、地址栏改变、可跳任意 URL。

```java
@WebServlet("/redirect-demo")
public class RedirectServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        // 实际响应头：HTTP/1.1 302 + Location: /login-demo/login
        resp.sendRedirect(req.getContextPath() + "/login");
    }
}
```

### 3. 对比

| 特性 | 转发 forward | 重定向 redirect |
|---|---|---|
| 本质 | 容器内部 `RequestDispatcher` 调用 | 302 响应头 + 浏览器再请求 |
| 请求次数 / 地址栏 | 1 次 / 不变 | 2 次 / 改变 |
| request 域 | 共享 | 丢失 |
| 目标范围 | 本应用内（可进 `WEB-INF`） | 任意 URL |
| 状态码 | 200 | 302（307 保留方法） |
| 效率 | 高 | 多一次网络往返 |

### 4. 使用场景

- **转发**：查询后渲染结果页；MVC 里 Controller → View。
- **重定向**：表单提交成功后跳转、登录成功跳首页、退出登录、跨应用跳转。

> 💡 **PRG（Post-Redirect-Get）**：POST 处理完立刻重定向到 GET 页面，刷新时重复的是幂等 GET，不会重复下单。这也解释了「失败转发、成功重定向」：失败要带错误信息回显，只能转发。

> **💡 深挖：forward 与 redirect 的本质差异、缓冲区行为、路径解析规则**
> forward 不产生网络交互：Tomcat 的 `ApplicationDispatcher.forward()` 把**同一个** `HttpServletRequest` 包一层 `ApplicationHttpRequest`（只重写 `getServletPath()`、`getRequestURI()` 等路径方法）后直接调目标资源的 `service()`，执行完再把控制权交回原 Servlet。所以 request 域、`getInputStream()` 都是同一份。
> redirect 只写响应头，浏览器收到 302 后发起**全新的** TCP 请求（新 request、重新查 Session），第一次的 request 域全部蒸发。
> 缓冲区：forward 前响应若**未提交**，Tomcat 在 `wrapResponse()` 里 `resetBuffer()`，清掉已写入未 flush 的响应体；若已提交（flush 过或超过缓冲区），直接抛
> `java.lang.IllegalStateException: Cannot forward after response has been committed`。
> ```java
> resp.getWriter().println("处理中...");
> resp.flushBuffer();                                       // 已提交，后面必然抛 ISE
> req.getRequestDispatcher("/ok.jsp").forward(req, resp);
> ```
> 路径解析（两套规则别混）：
> - `req.getRequestDispatcher(path)`：`/` 开头 → 相对 **contextPath 根**；不 `/` 开头 → 相对当前请求路径。
> - `servletContext.getRequestDispatcher(path)` **必须** `/` 开头，传 `"x"` 返回 `null` → `null.forward()` 抛 NPE。
> - `resp.sendRedirect(path)` 的 `/` 是**主机根**，由浏览器解析，所以必须拼 `req.getContextPath()`：部署在 `/login-demo` 时 `sendRedirect("/login")` 会跳到 `http://host/login`（丢应用名）；而 `sendRedirect("login")` 以当前地址栏为基准，在 `/login-demo/admin/` 下会变成 `/login-demo/admin/login`。ROOT 部署时 `getContextPath()` 返回 `""`，`"" + "/login"` 恰好仍是 `/login`，所以「拼 contextPath」两种部署都对。

---

## 二、Cookie 实战

Cookie 是服务器存在**客户端**的一小段文本，浏览器每次请求自动带上，用来在无状态的 HTTP 上留痕迹。

### 1. 写 / 读 / 删

```java
// 写：一次响应可 addCookie 多个
Cookie c = new Cookie("username", URLEncoder.encode("张三", StandardCharsets.UTF_8));
c.setMaxAge(7 * 24 * 3600);  // 秒；负数=会话级（关浏览器失效），0=删除
c.setPath("/login-demo");    // 作用路径，删除时必须与原值完全一致
c.setHttpOnly(true);         // 禁止 document.cookie 读取，降低 XSS 窃取风险
// c.setSecure(true);        // 仅 HTTPS 发送，本地 http 调试要关掉
// c.setAttribute("SameSite", "Lax");  // Servlet 6.0 / Tomcat 10.1 才有此方法
resp.addCookie(c);

// 读：可能为 null，必须判空
Cookie[] cookies = req.getCookies();
String v = cookies == null ? null : URLDecoder.decode(cookies[0].getValue(), StandardCharsets.UTF_8);

// 删：同名 + 同 Path + 同 Domain，MaxAge 置 0
Cookie del = new Cookie("username", "");
del.setMaxAge(0);
del.setPath("/login-demo");
resp.addCookie(del);
```

### 2. 常用方法

| 方法 | 说明 |
|---|---|
| `getName()` / `getValue()` | 名称 / 值（值只能是 ASCII） |
| `setMaxAge(int)` | 有效期秒数；负数=会话级，0=删除 |
| `setPath(String)` / `setDomain(String)` | 作用路径 / 作用域 |
| `setHttpOnly(boolean)` | 禁止 JS 访问，防 XSS 偷 Cookie |
| `setSecure(boolean)` | 仅 HTTPS 传输 |
| `setAttribute("SameSite", …)` | Servlet 6.0 起；`Lax`/`Strict`/`None` |

> ⚠️ 值含中文必须先 `URLEncoder.encode(v, "UTF-8")`：RFC 6265 只允许 ASCII，Tomcat 按 ISO-8859-1 写响应头，不编码就是乱码。

> **💡 深挖：Cookie 的真实限制与匹配规则（含「首次请求为什么带不上」）**
> 容量：单条上限 **4096 字节**（name + value + 属性全算）；单域名约 50 条、单浏览器约 180 条；超限浏览器**静默丢弃**，不报错。
> 发送 = 浏览器按 `Domain` / `Path` / `Secure` / `SameSite` 过滤：
> - `Path` 是**前缀匹配**：`Path=/app` 只对 `/app` 及子路径发送；不写 `Path` 时默认取当前请求的目录，所以 `/a/set.jsp` 写的 Cookie 不会带给 `/b/x`。
> - `Domain` 不写 = 仅当前主机（子域不带）；写 `.example.com` 才对所有子域生效，且不能写成别人的域（浏览器拒收）。
> - `Secure` 只走 HTTPS；`SameSite=Lax`（Chrome 默认）会让**跨站 POST / iframe 请求**不带 Cookie。
> **首次请求带不上新 Cookie**：`req.getCookies()` 反映的是请求**进入服务器那一刻**浏览器已有的 Cookie，`addCookie` 只是往**响应头**加东西。所以「A 里 setCookie 再 forward 到 B」，B 读不到；必须等浏览器处理完响应、再发一次请求（重定向/刷新/点链接）才带上——这就是「设完 Cookie 要用 redirect 而不是 forward」的物理原因。
> 前后端分离时前端与后端域名不同，「登录成功但下一个请求 Session 没了」多半是 `SameSite=Lax` + 跨站 XHR 未带 `withCredentials`。

---

## 三、Session 实战

Session 是服务器端按用户维护的会话对象，数据在**服务器内存**，靠 Cookie 里的 `JSESSIONID` 认人。

### 1. 基本操作

```java
HttpSession session = req.getSession();       // 不存在就新建
HttpSession old = req.getSession(false);      // 不存在返回 null —— 判断登录态一律用这个
session.setAttribute("user", user);           // 存任意 Object（跨实例复制时需可序列化）
session.setMaxInactiveInterval(30 * 60);      // 30 分钟无操作超时，单位秒
req.changeSessionId();                        // 登录成功后换 id，防会话固定攻击
session.invalidate();                         // 销毁
```

### 2. 常用方法

| 方法 | 说明 |
|---|---|
| `getSession()` / `getSession(false)` | 获取或创建 / 仅获取 |
| `setAttribute` / `getAttribute` / `removeAttribute` | 域操作 |
| `getId()` | 会话 id（即 JSESSIONID） |
| `invalidate()` | 立即失效并解绑所有属性 |
| `setMaxInactiveInterval(int)` | 超时秒数；负数=永不超时 |
| `isNew()` | 本次请求是否刚创建 |

### 3. 超时配置

```xml
<!-- web.xml：单位是分钟 -->
<session-config>
    <session-timeout>30</session-timeout>
    <cookie-config><http-only>true</http-only></cookie-config>
</session-config>
```

```java
session.setMaxInactiveInterval(30 * 60);   // 代码：单位是秒，只影响当前会话
```

> 优先级：`setMaxInactiveInterval` > `web.xml` > Tomcat 默认 30 分钟。

### 4. Cookie vs Session

| 特性 | Cookie | Session |
|---|---|---|
| 存储位置 | 客户端 | 服务器内存 |
| 安全性 | 低（可读可改） | 高（id 可被偷） |
| 容量 | 4KB / 条 | 受堆内存限制 |
| 生命周期 | 可长期 | 超时或销毁 |
| 服务器压力 | 无 | 有，且多机难共享 |
| 典型用途 | 记住我、主题、埋点 | 登录态、购物车 |

> 💡 「记住我」= 把 token 存进长 `MaxAge` 的持久 Cookie，下次自动登录；Session 默认是会话 Cookie，关浏览器就没了。

> **💡 深挖：JSESSIONID 生命周期 与 分布式 Session 方案**
> 1. 首次 `getSession()`：Tomcat `Manager` 创建 `StandardSession`，id 由 `SecureRandom` 生成 32 位十六进制，响应头写 `Set-Cookie: JSESSIONID=xxx; Path=/app; HttpOnly`（默认无 `Max-Age`，属会话 Cookie）。
> 2. 后续请求：`Request.parseCookies()` 取 id → `Manager.findSession(id)` 查内存 Map；查不到就**新建一个**并重新下发 id。Session 的"存活"完全依赖这个 id 能被带回来。
> 3. `invalidate()`：从 Manager 移除、触发 `sessionDestroyed`、解绑属性；旧 id **立即作废、不会复活**；下一次 `getSession()` 生成新 id，浏览器旧 Cookie 在下次响应里被覆盖。
> 4. **会话固定攻击**：攻击者先取得合法 id 再诱导你用它登录，登录后 Session 归他。所以登录成功必须 `changeSessionId()`（Servlet 3.1+）或「旧 `invalidate()` + 新 `getSession()`」，只 `setAttribute` 不够。
> 5. 多实例下 Session 在各自 JVM 堆里，四种解法：**粘性会话**（Nginx `ip_hash`，零改造但实例挂了就丢、扩容不均）／**Session 复制**（Tomcat `DeltaManager` 广播全集群，节点多则广播风暴、内存翻倍）／**集中存储**（Spring Session + Redis，可扩容可重启，生产最常用，代价是一次 Redis 往返 + 序列化）／**无状态 JWT**（服务端不存，适合跨端，但无法主动踢人、令牌更大）。口诀：单机原生，多机图省事用粘性，要可靠用 Redis，要跨端用 JWT。
> 6. 禁用 Cookie 时容器可退回 **URL 重写**（`resp.encodeURL(url)` 拼 `;jsessionid=xxx`），现代项目基本不用：id 会进日志和 Referer。

---

## 四、Filter 过滤器

Filter 在请求到达 Servlet **之前**、响应返回客户端**之后**插入处理，用于编码、鉴权、日志、限流这类横切逻辑。

| 阶段 | 方法 | 时机 |
|---|---|---|
| 初始化 | `init(FilterConfig)` | 应用启动时一次 |
| 过滤 | `doFilter(req, resp, chain)` | 每次匹配请求 |
| 销毁 | `destroy()` | 应用关闭时一次 |

```java
@WebFilter("/*")
public class EncodingFilter implements Filter {
    @Override
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        req.setCharacterEncoding("UTF-8");            // 只对 POST 体生效
        resp.setContentType("text/html;charset=UTF-8");
        chain.doFilter(req, resp);                    // 必须调用，否则请求到此为止
    }
}
```

> ⚠️ `setCharacterEncoding` **管不到 GET 的 query string**：GET 编码由 Tomcat 的 `URIEncoding` 决定（8+ 默认 UTF-8），老项目 GET 乱码去 `server.xml` 的 `<Connector URIEncoding="UTF-8">` 找。

**Filter 链**：按注册顺序进入、逆序返回。

```text
请求 → Filter1 → Filter2 → Filter3 → Servlet
响应 ← Filter1 ← Filter2 ← Filter3 ← Servlet
```

> **💡 深挖：Filter 链的执行模型与 DispatcherType 的坑**
> 链是**递归**的：`Filter1.doFilter` 里调 `chain.doFilter` 才进 `Filter2`，最后进 Servlet；返回后逐层出栈。所以 `chain.doFilter` **上面**是「请求还没到 Servlet」，**下面**是「Servlet 已把响应写完」。
> 想在 `chain.doFilter` 之后改响应，前提是响应未提交；Servlet 里一 `out.flush()` 就什么都晚了——要统一压缩/加签只能用 `HttpServletResponseWrapper` 包一层，用自定义 `OutputStream` 提前截住字节流。
> **顺序不可依赖注解**：多个 `@WebFilter` 的先后由容器扫描顺序决定、不可控；必须定序就用 `web.xml` 的 `<filter-mapping>` 声明顺序，或合成一个 Filter。
> **`DispatcherType` 的坑**：`@WebFilter` 默认只拦 `REQUEST`。转发（FORWARD）到 JSP、`<jsp:include>`（INCLUDE）、`<error-page>`（ERROR）都**不会**再经过你的 Filter——所以「权限 Filter 拦了入口，转发进 `WEB-INF` 的 JSP 时不再校验」是设计如此。反过来，Filter 拦 `/*` 又 `sendRedirect` 到同样被 `/*` 拦的 `/login`，就是**重定向死循环**（`ERR_TOO_MANY_REDIRECTS`），必须用白名单或 `dispatcherTypes` 精确控制。

```java
@WebFilter(urlPatterns = "/*", filterName = "encodingFilter",
           dispatcherTypes = {DispatcherType.REQUEST, DispatcherType.FORWARD})
```

```xml
<filter>
    <filter-name>encodingFilter</filter-name>
    <filter-class>com.example.filter.EncodingFilter</filter-class>
    <init-param><param-name>encoding</param-name><param-value>UTF-8</param-value></init-param>
</filter>
<filter-mapping>
    <filter-name>encodingFilter</filter-name>
    <url-pattern>/*</url-pattern>
</filter-mapping>
```

常见用途：统一编码、登录/权限校验、请求日志（URL、IP、耗时）、敏感词过滤、CORS。`urlPatterns` 只能用 `/*`、`/admin/*` 这类**路径匹配**（不像 Servlet 能用 `*.do` 扩展名匹配）。

---

## 五、Listener 监听器

监听应用、Session、Request 的生命周期事件，发生时回调。8 个标准接口：

| 接口 | 监听的事件 | 典型用途 |
|---|---|---|
| `ServletContextListener` | 应用启动/关闭 | 初始化连接池、加载配置 |
| `ServletContextAttributeListener` | application 域属性增删改 | 配置热更新监控 |
| `ServletRequestListener` | 请求创建/销毁 | 请求耗时统计 |
| `ServletRequestAttributeListener` | request 域属性增删改 | 调试 |
| `HttpSessionListener` | 会话创建/销毁 | 在线人数 |
| `HttpSessionAttributeListener` | session 域属性增删改 | 登录状态变更日志 |
| `HttpSessionBindingListener` | 对象被绑定/解绑到 Session | 对象自己感知入会话（不需注册） |
| `HttpSessionActivationListener` | 会话钝化/活化（序列化） | 集群复制前处理 |

> 另有 Servlet 3.1 的 `HttpSessionIdListener`（监听 `changeSessionId`），非必考。

```java
@WebListener
public class AppInitListener implements ServletContextListener {
    @Override
    public void contextInitialized(ServletContextEvent sce) {
        sce.getServletContext().setAttribute("appName", "用户管理系统");
        // 初始化连接池 / 预热缓存
    }
    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        // 关闭连接池，否则 Tomcat 停服会报线程泄漏警告
    }
}
```

```java
@WebListener
public class OnlineCountListener implements HttpSessionListener {
    @Override
    public void sessionCreated(HttpSessionEvent se) {
        ServletContext ctx = se.getSession().getServletContext();
        Integer c = (Integer) ctx.getAttribute("onlineCount");
        ctx.setAttribute("onlineCount", (c == null ? 0 : c) + 1);
    }
    @Override
    public void sessionDestroyed(HttpSessionEvent se) {
        ServletContext ctx = se.getSession().getServletContext();
        Integer c = (Integer) ctx.getAttribute("onlineCount");
        ctx.setAttribute("onlineCount", (c == null || c <= 0) ? 0 : c - 1);
    }
}
```

```jsp
<p>当前在线：${applicationScope.onlineCount}</p>
```

> **💡 深挖：为什么「在线人数」几乎一定不准**
> - `sessionDestroyed` 只在手动 `invalidate()` 或**超时被清理线程扫到**时触发（Tomcat `backgroundProcessorDelay` 默认 10 秒轮询，清理本身还有间隔）。用户关浏览器后 Session 还活着，人数要等超时（默认 30 分钟）才减。
> - 关浏览器只丢会话 Cookie，服务端 Session 不受影响；没点「退出」的人一直占计数。
> - 同浏览器多标签共用一个 Session 只算 1 人；但只要访问 Servlet/JSP 就可能触发 `getSession()` 建会话，**匿名爬虫、健康检查都会被算成在线**。
> - 结论：`onlineCount` 是「活跃会话数」不是「在线人数」。要准就用滑动窗口 + 去重（Redis 存 `uid -> 最后访问时间`，统计 N 分钟内活跃 uid），或直接上埋点。

---

## 六、实战：登录会话管理最小链路

`login.jsp` → `LoginServlet`（校验 + 写 Session + 302）→ `AuthFilter`（拦 `/admin/*`）→ `admin/index.jsp`。目录：

```text
webapp/ login.jsp, admin/index.jsp, static/css/style.css, WEB-INF/web.xml
src/main/java/com/example/servlet/{LoginServlet, LogoutServlet}.java
src/main/java/com/example/filter/AuthFilter.java
```

### 1. `login.jsp`

```jsp
<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<h2>用户登录</h2>
<c:if test="${not empty error}"><p style="color:red">${error}</p></c:if>
<form action="${pageContext.request.contextPath}/login" method="post">
    用户名：<input type="text" name="username" value="${param.username}">
    密码：<input type="password" name="password">
    <label><input type="checkbox" name="remember" value="1"> 记住我</label>
    <button type="submit">登录</button>
</form>
```

### 2. `LoginServlet`

```java
@WebServlet("/login")
public class LoginServlet extends HttpServlet {
    @Override   // GET：打开登录页
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.getRequestDispatcher("/login.jsp").forward(req, resp);
    }

    @Override   // POST：校验
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        String username = req.getParameter("username");
        String password = req.getParameter("password");

        if ("admin".equals(username) && "123456".equals(password)) {   // 真实项目查库 + BCrypt 比对
            HttpSession session = req.getSession();
            session.setAttribute("user", username);
            session.setAttribute("loginTime", new java.util.Date());
            req.changeSessionId();                                     // 防会话固定
            if ("1".equals(req.getParameter("remember"))) {
                Cookie c = new Cookie("rememberUser", URLEncoder.encode(username, "UTF-8"));
                c.setMaxAge(7 * 24 * 3600);
                c.setPath(req.getContextPath());
                c.setHttpOnly(true);
                resp.addCookie(c);
            }
            resp.sendRedirect(req.getContextPath() + "/admin/index.jsp");   // PRG
        } else {
            req.setAttribute("error", "用户名或密码错误");                     // 失败才转发回显
            req.getRequestDispatcher("/login.jsp").forward(req, resp);
        }
    }
}
```

### 3. `AuthFilter`（白名单 + 静态资源放行 + 鉴权）

```java
@WebFilter(urlPatterns = "/*", dispatcherTypes = DispatcherType.REQUEST)
public class AuthFilter implements Filter {
    private static final Set<String> WHITE_LIST = Set.of("/login", "/logout", "/login.jsp");
    private static final List<String> STATIC_SUFFIX =
            List.of(".css", ".js", ".png", ".jpg", ".ico", ".woff2");

    @Override
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) resp;
        // 去掉 contextPath，得到应用内路径，如 /admin/index.jsp
        String path = request.getRequestURI().substring(request.getContextPath().length());

        if (path.startsWith("/static/") || STATIC_SUFFIX.stream().anyMatch(path::endsWith)
                || WHITE_LIST.contains(path) || !path.startsWith("/admin/")) {
            chain.doFilter(req, resp);          // 静态资源/白名单/非后台：直接放行
            return;
        }
        HttpSession session = request.getSession(false);   // 不顺手创建会话
        if (session == null || session.getAttribute("user") == null) {
            response.sendRedirect(request.getContextPath() + "/login.jsp");
            return;
        }
        chain.doFilter(req, resp);
    }
}
```

> 静态资源必须放行，否则登录页是无样式的裸 HTML、CSS 请求全部 302；白名单必须包含 `/login`，否则重定向到登录页又被拦，形成死循环。

### 4. `admin/index.jsp` 与 `LogoutServlet`

```jsp
<%@ page contentType="text/html;charset=UTF-8" %>
<h2>后台首页</h2>
<p>欢迎，${sessionScope.user}！登录时间：${sessionScope.loginTime}</p>
<p>当前在线：${applicationScope.onlineCount}</p>
<a href="${pageContext.request.contextPath}/logout">退出登录</a>
```

```java
@WebServlet("/logout")
public class LogoutServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        HttpSession session = req.getSession(false);
        if (session != null) session.invalidate();
        resp.sendRedirect(req.getContextPath() + "/login.jsp");
    }
}
```

### 5. 验收

1. 直接访问 `/admin/index.jsp` → 302 到登录页；`curl -i` 能看到 `Location: /login-demo/login.jsp`。
2. 输错密码 → 停在登录页显示红字，URL **不变**（转发）；输对 → URL 变为 `/admin/index.jsp`（重定向），按 F5 不重复提交。
3. 清掉浏览器 Cookie 再访问后台 → 又被拦回登录页。

---

## 常见坑与排错

| 现象 | 根因 | 排查/修复 |
|---|---|---|
| `IllegalStateException: Cannot forward after response has been committed` | forward 前已 `flush()` 或写了超过缓冲区的内容 | 先 `setAttribute` 再 forward，中间不写响应体 |
| 转发后 404 | 路径没以 `/` 开头（被当成相对当前 Servlet 路径），或目录写错 | 打印 `req.getRequestURI()`，转发路径一律以 `/` 开头 |
| `NullPointerException` 在 `forward` 那行 | `servletContext.getRequestDispatcher("x")` 不以 `/` 开头，返回 `null` | 补前导 `/` |
| 重定向后 404 且地址栏少了应用名 | `sendRedirect("/login")` 是主机根，不是 contextPath 根 | 一律 `req.getContextPath() + "/login"` |
| `ERR_TOO_MANY_REDIRECTS` | Filter 拦 `/*` 又重定向到同样被拦的 `/login` | 加白名单或精确 `urlPatterns` |
| 登录页样式全丢、CSS 返回 302 | Filter 把静态资源也拦了 | 放行 `/static/` 与 `.css/.js` 后缀 |
| 登录成功但下一次请求 Session 丢了 | Cookie 没带上：`Path` 写错、跨站被 `SameSite=Lax` 拦、前端未开 `withCredentials` | 看 Network 的 `Cookie` 请求头，对比 `Set-Cookie` 的 `Path`/`Domain` |
| `session.getAttribute` 一直为 null | 用了 `getSession()` 造出空会话；或两次请求落在不同实例 | 读值用 `getSession(false)`；多实例检查 Session 方案 |
| Cookie 值乱码 | 中文没做 `URLEncoder` | 写时 encode、读时 decode，统一 UTF-8 |

---

## 小结

### 一句话记住

- 转发是容器内部换人处理同一个 request（1 次请求）；重定向是让浏览器再敲一次门（2 次请求）。
- 失败用转发带数据回显，成功用重定向防重复提交（PRG）。
- Cookie 存客户端（4KB、可篡改），Session 存服务器（靠 `JSESSIONID` 认人），登录成功记得 `changeSessionId()`。
- Filter 拦在 Servlet 前后，`chain.doFilter` 必须调；多 Filter 顺序别信注解，定序用 web.xml。
- Listener 监听生命周期事件，`HttpSessionListener` 数出来的只是「活跃会话数」。

### 高频面试题

1. **转发和重定向的区别？** 转发由容器内部 `RequestDispatcher` 完成，1 次请求、共享 request、地址栏不变；重定向返回 302，浏览器重新请求，2 次请求、request 数据丢失。
2. **为什么重定向能防重复提交？** 提交后地址栏变成 GET 的 URL，刷新重复的是幂等 GET，而不是 POST 表单。
3. **Cookie 和 Session 的关系？** Session 依赖 Cookie 传 `JSESSIONID`；禁用 Cookie 时可退回 URL 重写（`encodeURL`），现代项目基本不用。
4. **Session 什么时候被销毁？** 超时、手动 `invalidate()`、应用卸载；关浏览器只丢 Cookie，服务端 Session 仍在。
5. **Filter 和 Listener 的区别？** Filter 链式拦截、能改请求响应、作用于每次请求；Listener 是事件回调、不能改数据、作用于生命周期事件。
6. **`getRequestDispatcher` 的路径怎么解析？** `/` 开头相对 contextPath 根；否则相对当前请求路径；`ServletContext` 版本必须 `/` 开头，否则返回 null。

### 明日衔接

下一篇 Day4：把今天写在 Servlet 里的页面拼接和 JSP 脚本换成 EL + JSTL，用 MVC 重新组织这条登录链路。
