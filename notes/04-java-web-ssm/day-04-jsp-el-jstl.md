# Day4：JSP 与 EL、JSTL

> 主线：Day3 已经能把数据放进域对象、能拦截请求 → 本篇解决「页面怎么把它显示出来」：JSP 只是 Servlet 的模板外壳，EL 负责取值，JSTL 负责循环与判断。
> 上一篇 Day3 Servlet 进阶 · 下一篇 Day5 JDBC 与数据库访问

---

## 一、JSP 基础

JSP（JavaServer Pages）= HTML + 少量指令，容器在**第一次访问时把它翻译成 Servlet**，之后与普通 Servlet 一样执行。所以 JSP 会写就行，本质仍是 Servlet。

### 1. 编译与访问流程

```text
login.jsp 第一次被请求
  → Jasper 解析成 login_jsp.java（work/Catalina/localhost/<app>/org/apache/jsp/login_jsp.java）
  → 编译成 login_jsp.class
  → 实例化并以 Servlet 身份 service()
  → 之后直接走已编译的 class（内容改了会重新翻译）
```

> **💡 深挖：翻译后的 JSP 长什么样，9 个内置对象从哪来**
> Jasper 生成的类大致是这样（这是理解"内置对象"的唯一正确方式）：`_jspService` 里的 9 个名字都是**局部变量或方法**，不是魔法：
> ```java
> public final class login_jsp extends org.apache.jasper.runtime.HttpJspBase {
>     public void _jspService(final jakarta.servlet.http.HttpServletRequest request,
>                             final jakarta.servlet.http.HttpServletResponse response)
>             throws java.io.IOException, jakarta.servlet.ServletException {
>         final jakarta.servlet.jsp.PageContext pageContext = _jspxFactory.getPageContext(...);
>         final jakarta.servlet.http.HttpSession session = pageContext.getSession();
>         final jakarta.servlet.ServletContext application = pageContext.getServletContext();
>         final jakarta.servlet.ServletConfig config = getServletConfig();
>         final java.lang.Object page = this;
>         final jakarta.servlet.jsp.JspWriter out = pageContext.getOut();
>         // 页面里的 HTML 全被翻译成 out.write("...")
>     }
> }
> ```
> - `<% code %>` → 直接搬进 `_jspService` 方法体；`<%= expr %>` → `out.print(expr)`；`<%! code %>` → 变成**类的成员**（实例字段/方法）。
> - `session` 只在 `session="true"`（默认）时存在；`exception` 只在 `isErrorPage="true"` 时存在；`_jspService` 不能被重写。
> - 关键推论：翻译出的 Servlet 是**单例**，多请求共用一个实例 → `<%! int count = 0; %>` 有线程安全问题，而 `<% int x %>` 是方法局部变量，天然安全。
> - 报错行号指向自动生成的 `login_jsp.java`，这就是 JSP 报错"看起来不在我写的文件里"的原因。

### 2. 语法速查

| 语法 | 名称 | 作用 |
|---|---|---|
| `<%@ page ... %>` | 指令 | 编码、import、session 开关 |
| `<%@ taglib prefix="c" uri="..." %>` | 指令 | 引入标签库 |
| `<%@ include file="x.jsp" %>` | 指令 | 静态包含（翻译期合并） |
| `<% java 代码 %>` | Scriptlet | 写逻辑，**规范禁止** |
| `<%= 表达式 %>` | Expression | 输出，等价 `out.print` |
| `<%! 声明 %>` | Declaration | 声明成员，**禁止** |
| `<%-- 注释 --%>` | JSP 注释 | 不发送到浏览器 |

> `<%-- --%>` 与 HTML 注释 `<!-- -->` 的区别：后者会原样进响应体，用户"查看源代码"能看到。

**标准动作（Action）**：JSP 还提供一批 `<jsp:xxx>` 标签，读旧项目一定会遇到，自己写新代码尽量别用（EL/JSTL 更清晰）。

| 动作 | 作用 | 现代替代 |
|---|---|---|
| `<jsp:include page="x.jsp"/>` | 动态包含（运行期） | 保留，仍常用 |
| `<jsp:forward page="/x"/>` | 转发 | `RequestDispatcher.forward()` |
| `<jsp:param name="k" value="v"/>` | 给 include/forward 传参 | `req.setAttribute` |
| `<jsp:useBean>` / `<jsp:setProperty>` | 反射创建并填充 Bean | Controller 里 `setAttribute` |
| `<jsp:useBean scope="session">` | 从域里取 Bean | `${sessionScope.bean}` |

### 3. 九大内置对象

| 对象 | 类型 | 常用点 |
|---|---|---|
| `request` | `HttpServletRequest` | `getParameter`、域操作 |
| `response` | `HttpServletResponse` | `sendRedirect` |
| `session` | `HttpSession` | 登录态 |
| `application` | `ServletContext` | 全局配置、在线人数 |
| `out` | `JspWriter` | `print`，带缓冲 |
| `page` | `Object`（this） | 当前 Servlet 实例 |
| `pageContext` | `PageContext` | **域操作总入口**，能取到其他 8 个 |
| `config` | `ServletConfig` | 初始化参数 |
| `exception` | `Throwable` | 仅 `isErrorPage="true"` 可用 |

**错误页**：`<%@ page errorPage="/WEB-INF/views/error.jsp" %>` 声明本页出错跳到哪；目标页加 `<%@ page isErrorPage="true" %>` 才能用内置对象 `exception`。生产更常用 `web.xml` 全局配置：

```xml
<error-page><error-code>404</error-code><location>/WEB-INF/views/404.jsp</location></error-page>
<error-page><exception-type>java.lang.Throwable</exception-type>
    <location>/WEB-INF/views/error.jsp</location></error-page>
```

> 错误页同样放 `WEB-INF/views` 下，避免用户直接访问；`error.jsp` 里用 `${pageContext.exception.message}` 展示信息，绝不能把完整堆栈输出给用户（泄露路径与依赖版本）。

### 4. 四大作用域

| 作用域 | 存哪 | 生命周期 | 取法 |
|---|---|---|---|
| page | `pageContext` | 当前页面 | `${pageScope.x}` |
| request | `HttpServletRequest` | 一次请求（转发有效） | `${requestScope.x}` |
| session | `HttpSession` | 一次会话 | `${sessionScope.x}` |
| application | `ServletContext` | 整个应用 | `${applicationScope.x}` |

```jsp
<% pageContext.setAttribute("k", "v"); %>            <%-- 默认存 page 域 --%>
<% request.setAttribute("k2", "v2"); %>              <%-- 等价 pageContext 指定 REQUEST_SCOPE --%>
```

### 5. JSP 与 Servlet 的分工

| | Servlet | JSP |
|---|---|---|
| 擅长 | 控制流程、调业务、算数据 | 写 HTML 结构 |
| 输出 | `out.println` 拼字符串（痛苦） | 模板即页面 |
| 定位 | Controller | View（只展示，不做逻辑） |

---

## 二、EL 表达式

EL（Expression Language）用 `${}` 取值，自动做类型转换，比 `<%= %>` 干净得多：**不用 import，也不用判空**。

### 1. 语法与隐式对象

```jsp
${user.nickname}          <!-- 等价 user.getNickname() -->
${user['nickname']}       <!-- 属性名含特殊字符时用 [] -->
${sessionScope.user}      <!-- 显式指定域 -->
${param.username}         <!-- 请求参数（String） -->
${paramValues.hobby[0]}   <!-- 多值参数 -->
${cookie.JSESSIONID.value}
${pageContext.request.contextPath}   <!-- 应用名，拼绝对路径必用 -->
```

| 运算符 | 写法 |
|---|---|
| 算术 / 比较 | `+ - * / (div) % (mod)`、`== (eq) != (ne) < (lt) > (gt) <= (le) >= (ge)` |
| 逻辑 | `&& (and)`、`\|\| (or)`、`! (not)` |
| 空判断 | `empty x`（null、空串、空集合、空数组都为 true）、`not empty x` |
| 三目 | `${empty user ? '游客' : user.name}` |

> `empty` 是最该记住的运算符：`${empty user}` 一个表达式覆盖「没登录 / 属性为 null / 空串」三种情况，比 `== null` 稳。`${param.age > 18}` 里 EL 会把字符串自动转成数字，不用手动 parse。

### 2. 深挖查找顺序

> **💡 深挖：EL 的查找顺序、null 语义与常见异常**
> `${x}` 的真实实现是 `pageContext.findAttribute("x")`，按 **page → request → session → application** 顺序找，**命中即停**。同名的 `x` 同时存在于 request 与 session 时，页面显示 request 的——「明明登录了却显示旧值」多半是 request 域里有个同名属性。要精确取就用 `${sessionScope.x}`。
> null 语义：`${x}` 中 x 为 null 时输出**空字符串**，不报错、不打印 "null"；`${user.name}` 在 `user` 为 null 时同样输出空串（EL 对 null 的属性访问直接返回 null，不会 NPE）。
> 但 `user` 存在而**没有 getter** 时抛：
> `jakarta.el.PropertyNotFoundException: Property [nickname] not found on type [com.example.User]`
> ——EL 只认 `getXxx()`/`isXxx()`，字段写成 `public` 也没用，这类报错 90% 是忘了生成 getter。
> `.name` 走的是**属性名**而非字段名：`getName()` ↔ `name`，`isAdmin()` ↔ `admin`。

---

## 三、JSTL 标签库

JSTL（JSP Standard Tag Library）用标签代替 Java 代码做循环、判断、格式化，核心是 core（`c`）与 functions（`fn`）。

> **💡 深挖：Jakarta 环境下 JSTL 的坐标与 uri（最容易踩的坑）**
> Tomcat **不自带** JSTL，必须手动加依赖，而且 Jakarta EE 9+ 之后 groupId、uri 全变了：
> ```xml
> <dependency>
>     <groupId>jakarta.servlet.jsp.jstl</groupId>
>     <artifactId>jakarta.servlet.jsp.jstl-api</artifactId>
>     <version>3.0.0</version>
> </dependency>
> <dependency>
>     <groupId>org.glassfish.web</groupId>
>     <artifactId>jakarta.servlet.jsp.jstl</artifactId>
>     <version>3.0.1</version>
> </dependency>
> ```
> uri 对照：`jakarta.tags.core`（c）/ `jakarta.tags.fmt`（fmt）/ `jakarta.tags.functions`（fn）。老资料里的 `http://java.sun.com/jsp/jstl/core` 与 `javax.servlet:jstl:1.2` 是 javax 时代产物，放到 Tomcat 10 上直接报：
> `org.apache.jasper.JasperException: The absolute uri: [http://java.sun.com/jsp/jstl/core] cannot be resolved in either web.xml or the jar files deployed with this application`
> 见到这个报错先查两件事：uri 是否写成 `jakarta.tags.*`；`WEB-INF/lib` 里是否 api + impl 两个 jar 都在（只加 api 标签一样跑不起来）。

### 1. core 标签

```jsp
<%@ taglib prefix="c" uri="jakarta.tags.core" %>

<c:if test="${not empty error}"><p class="err">${error}</p></c:if>

<c:choose>
    <c:when test="${user.age >= 18}">成年</c:when>
    <c:otherwise>未成年</c:otherwise>
</c:choose>

<c:forEach var="u" items="${userList}" varStatus="s">
    <tr><td>${s.index + 1}</td><td><c:out value="${u.nickname}"/></td></tr>
</c:forEach>

<c:url var="loginUrl" value="/login"/>     <!-- 自动补 contextPath -->
<a href="${loginUrl}">登录</a>
```

| 标签 | 作用 | 关键属性 |
|---|---|---|
| `c:out` | 输出并**默认转义 HTML** | `value`、`default`、`escapeXml` |
| `c:set` / `c:remove` | 设/删域属性 | `var`、`value`、`scope` |
| `c:if` | 单条件（**没有 else**） | `test` |
| `c:choose` / `c:when` / `c:otherwise` | 多分支 | `test` |
| `c:forEach` | 遍历集合/数组/数字 | `items`、`var`、`varStatus`、`begin/end/step` |
| `c:url` / `c:param` | 生成带 contextPath 的 URL | `value`、`var` |

### 2. fmt 与 fn

```jsp
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<fmt:formatDate value="${order.createTime}" pattern="yyyy-MM-dd HH:mm"/>
<fmt:formatNumber value="${order.price}" pattern="#,##0.00"/>

${fn:length(userList)}  ${fn:trim(param.keyword)}  ${fn:escapeXml(param.keyword)}
${fn:contains(name, 'admin')}
```

| 标签/函数 | 作用 |
|---|---|
| `fmt:formatDate` / `fmt:parseDate` | 日期格式化 / 解析 |
| `fmt:formatNumber` | 千分位、百分比、小数位 |
| `fn:length` / `fn:substring` / `fn:trim` | 长度 / 截取 / 去空格 |
| `fn:contains` / `fn:startsWith` / `fn:replace` | 判断与替换 |
| `fn:escapeXml` | HTML 转义（防 XSS） |

> `c:if` 没有 `c:else`，要 else 就用 `c:choose`；`fn:length` 作用在 null 上返回 0，不抛异常。

`varStatus` 是遍历时最容易被忽略的利器：

| 属性 | 含义 |
|---|---|
| `index` | 当前索引（从 0 开始） |
| `count` | 当前序号（从 1 开始） |
| `first` / `last` | 是否第一个 / 最后一个 |
| `current` | 当前元素对象 |

```jsp
<%-- 遍历 Map：entries 是 key=value 的集合 --%>
<c:forEach var="e" items="${deptMap}">
    <li>${e.key} → ${e.value}</li>
</c:forEach>

<%-- 遍历数字：没有 items，用 begin/end --%>
<c:forEach var="i" begin="1" end="5" step="2">
    <input type="radio" name="level" value="${i}">${i}
</c:forEach>
```

---

## 四、MVC 与「JSP 里为什么不该写 Java」

| 层 | 角色 | 例子 |
|---|---|---|
| Model | 数据与业务 | `User`、`UserDao`、`UserService` |
| View | 只负责展示 | `WEB-INF/views/userList.jsp` |
| Controller | 接收请求、调业务、选视图 | `UserServlet` |

链路：`浏览器 → Servlet(Controller) → Service/Dao(Model) → 存域 → 转发到 JSP(View) → EL/JSTL 输出`。

**为什么 JSP 里禁止写 Java**：

1. **职责混杂**：改一个表格样式要动 Java 逻辑，前后端互相卡。
2. **不可测试**：逻辑写在 `_jspService` 里，只能起 Tomcat 手点，写不了 JUnit。
3. **线程不安全**：翻译出的 JSP 是单例，`<%! %>` 成员变量被所有请求共享。
4. **错误难查**：堆栈指向 `login_jsp.java` 的自动生成行号，不是源码行号。
5. **无法复用**：同一段判断被复制到 5 个 JSP；写进 Controller 或 Tag 才能复用。

正确做法：Servlet 里 `req.setAttribute("userList", list)` → 转发 → JSP 里 `${userList}` + `<c:forEach>`。

> 视图放 `WEB-INF/views/` 的原因：`WEB-INF` 不能被浏览器直接访问，只能由 Controller 转发进入，避免用户绕过 Controller 直接打开 JSP 导致数据缺失或跳过校验。

> **💡 深挖：`<%@ include %>` 静态包含 与 `<jsp:include>` 动态包含**
> - **静态包含**（`<%@ include file="header.jsp" %>`）：发生在**翻译期**，两个文件源码被合并进同一个 `_jspService`，最终只有**一个** Servlet 类；被包含页能直接用父页的变量（同一编译单元），性能最好。代价是被包含文件里不能再写重复的 `page` 指令（`contentType` 冲突会报 `Page directive: illegal to have multiple occurrences of contentType`）。
> - **动态包含**（`<jsp:include page="footer.jsp"/>`）：发生在**运行期**，容器用 `RequestDispatcher.include()` 调另一个 JSP 的 Servlet，产生**两个**类；request 域共享、page 域隔离，可 `<jsp:param name="year" value="2026"/>` 传参，被包含页用 `${param.year}` 取。
> - 动态包含的 `DispatcherType` 是 `INCLUDE`，Day3 里默认只拦 `REQUEST` 的 Filter **拦不到**它；静态包含因为已合并，走父页的 Filter。
> - 选择：页头/页脚/侧边栏这类纯静态片段用静态包含；内容随参数变化、需要独立逻辑的用动态包含。

---

## 五、XSS：EL 输出默认不转义

XSS（Cross-Site Scripting）= 用户输入被当成 HTML/JS 执行。JSP 的 `${}` **原样输出**，不做任何转义。

```jsp
<!-- 危险：关键词输入 <script>alert(1)</script> 会直接在页面执行 -->
<p>你搜索的是：${param.keyword}</p>

<!-- 安全：c:out 默认 escapeXml="true"，把 < > & " ' 转成 HTML 实体 -->
<p>你搜索的是：<c:out value="${param.keyword}"/></p>

<!-- 等价写法：fn:escapeXml，可用于属性值等 c:out 用不了的位置 -->
<input type="text" value="${fn:escapeXml(param.keyword)}">
```

> **💡 深挖：为什么"转义"必须由输出端负责**
> 数据在库里、在 request 域里时都只是文本，危险只发生在**拼进 HTML 的那一刻**。把转义放在输入端（存库前 replace 掉 `<script>`）会污染数据：导出 CSV、发邮件、给 App 返回 JSON 时都得还原，还原逻辑一漏就再次 XSS。
> EL 不转义是**语法设计**（它只负责求值并输出），`<c:out>` 默认 `escapeXml="true"` 才是安全默认值。所以**凡是输出到 HTML 文本节点的用户输入，一律 `<c:out>` 或 `${fn:escapeXml(...)}`**；直接写 `${...}` 只用于自己代码产生的确定安全的值（如 `${pageContext.request.contextPath}`）。
> 两处常见漏网：属性值里（`<c:out>` 不能放属性里，要用 `${fn:escapeXml(x)}`）、以及内联脚本 `<script>var n='${param.name}'</script>`——只做 HTML 转义仍可能被 `');alert(1)//` 逃出，用户输入最好别塞进 JS。
> 存储型 XSS（脏数据进了库，所有访问者中招）比反射型更危险；Cookie 加 `HttpOnly` 能降低 Session 被偷的损失。Spring 侧对应写法是 Thymeleaf `th:text`（**不是** `th:utext`）。

---

## 六、实战：MVC 登录最小链路

`login.jsp` → `LoginServlet`（校验 → 存 Session → 302）→ `AuthFilter`（登录态校验）→ `AdminServlet`（取数据放域）→ 转发 `/WEB-INF/views/admin.jsp`（只展示）。

```text
webapp/
├── login.jsp
├── static/css/style.css
└── WEB-INF/
    ├── web.xml
    └── views/admin.jsp          ← 只能被转发进入，不能直接访问
src/main/java/com/example/
├── model/User.java              （username、nickname + getter，字段略）
├── servlet/LoginServlet.java
├── servlet/AdminServlet.java
├── servlet/LogoutServlet.java   （同 Day3，略）
└── filter/AuthFilter.java       （同 Day3 的白名单写法，略）
```

### 1. `login.jsp`

```jsp
<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>
<!DOCTYPE html>
<html><head><title>登录</title>
    <link rel="stylesheet" href="${pageContext.request.contextPath}/static/css/style.css">
</head><body>
    <h2>用户登录</h2>
    <c:if test="${not empty error}"><p style="color:red"><c:out value="${error}"/></p></c:if>
    <form action="${pageContext.request.contextPath}/login" method="post">
        用户名：<input type="text" name="username" value="${fn:escapeXml(param.username)}">
        密码：<input type="password" name="password">
        <button type="submit">登录</button>
    </form>
</body></html>
```

### 2. `LoginServlet`（Controller）

```java
@WebServlet("/login")
public class LoginServlet extends HttpServlet {
    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        String username = req.getParameter("username");
        String password = req.getParameter("password");

        if ("admin".equals(username) && "123456".equals(password)) {  // 真实项目：UserDao 查库 + BCrypt
            User user = new User(username, "管理员");
            req.getSession().setAttribute("user", user);   // Model 放进 session
            req.changeSessionId();
            resp.sendRedirect(req.getContextPath() + "/admin/home");
        } else {
            req.setAttribute("error", "用户名或密码错误");    // 失败：转发回显
            req.getRequestDispatcher("/login.jsp").forward(req, resp);
        }
    }
}
```

### 3. `AdminServlet`（取数据 + 选视图）

```java
@WebServlet("/admin/home")
public class AdminServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setAttribute("menu", List.of("用户管理", "订单管理", "系统设置"));  // 模拟业务数据
        req.getRequestDispatcher("/WEB-INF/views/admin.jsp").forward(req, resp);
    }
}
```

### 4. `WEB-INF/views/admin.jsp`（View）

```jsp
<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<!DOCTYPE html>
<html><body>
    <h2>后台首页</h2>
    <c:choose>
        <c:when test="${empty sessionScope.user}"><p>未登录</p></c:when>
        <c:otherwise><p>欢迎，<c:out value="${sessionScope.user.nickname}"/>！</p></c:otherwise>
    </c:choose>
    <ul>
        <c:forEach var="m" items="${menu}" varStatus="s">
            <li>${s.index + 1}. <c:out value="${m}"/></li>
        </c:forEach>
    </ul>
    <a href="${pageContext.request.contextPath}/logout">退出登录</a>
</body></html>
```

### 5. 验收

1. 直接访问 `/WEB-INF/views/admin.jsp` → 404（`WEB-INF` 不可直达）；访问 `/admin/home` 未登录 → 302 回 `/login.jsp`。
2. 登录成功 → 地址栏变为 `/admin/home`，页面渲染出菜单列表；按 F5 不会重复提交表单。
3. 用户名框输入 `<script>alert(1)</script>` 并提交错误密码 → 页面把它**显示成文本**、不弹窗（`c:out` 生效）；把模板改成 `${param.username}` 立刻复现弹窗，这就证明了转义的必要性。

### 6. 从 Day3 写法到 Day4 写法

| 场景 | Day3（Servlet 拼 HTML / JSP 脚本） | Day4（MVC + EL/JSTL） |
|---|---|---|
| 输出变量 | `out.println("<p>" + user + "</p>")` | `<p>${user}</p>` |
| 判空 | `if (user != null)` | `<c:if test="${not empty user}">` |
| 循环表格 | `for (User u : list) { out.println("<tr>...") }` | `<c:forEach var="u" items="${list}">` |
| 拼 URL | `"/login-demo/login"` 硬编码 | `${pageContext.request.contextPath}/login` |
| 跳转 | JSP 里 `response.sendRedirect` | Controller 里 `sendRedirect` + 302 |
| 页面位置 | `webapp/admin/index.jsp` 可直接访问 | `WEB-INF/views/*.jsp` 只能被转发进入 |

> JSP 在真实项目里已基本被 Thymeleaf、Vue/React 取代，但课程与老项目仍在用；这一篇的价值是「看得懂 + 能把 Day3 的乱拼字符串重构成 MVC」。

---

## 常见坑与排错

| 现象 | 根因 | 排查/修复 |
|---|---|---|
| `JasperException: The absolute uri: [http://java.sun.com/jsp/jstl/core] cannot be resolved` | 用了 javax 时代的 JSTL uri 或缺依赖 | 改 `jakarta.tags.core`，且 api + impl 两个 jar 都在 `WEB-INF/lib` |
| `PropertyNotFoundException: Property [nickname] not found on type [...User]` | EL 找不到 getter | 补 `getNickname()`；EL 只认 `getXxx`/`isXxx`，public 字段无效 |
| 页面里 `${user.name}` 原样不解析 | 老 `web.xml`（2.3）或 `isELIgnored="true"` | 升到 Servlet 6.0 的 web.xml，或删掉 isELIgnored |
| `<c:forEach>` 什么都不输出 | `items` 为 null，或忘写 `taglib` 导致标签被当纯文本 | 先用 `${empty userList}` 确认数据；检查 uri 与前缀 |
| `${x}` 显示了不该出现的旧值 | EL 按 page→request→session→application 命中即停 | 用 `${requestScope.x}` / `${sessionScope.x}` 显式指定域 |
| `Page directive: illegal to have multiple occurrences of contentType` | 静态包含的两个文件都写了 `page contentType` | 被包含页删掉重复的 page 指令 |
| 中文乱码 | 缺 `pageEncoding` / `contentType` 的 charset | `<%@ page contentType="text/html;charset=UTF-8" pageEncoding="UTF-8" %>` |
| 表单回显丢失 | `${param.x}` 只对**当前请求**有效，重定向后已是第二次请求 | 回显走 request 域属性 + 转发 |
| `JasperException: Unable to compile class for JSP` | JSP 里用了没 import 的类 | `<%@ page import="com.example.model.User" %>` |
| Filter 拦不到被 `<jsp:include>` 的页面 | 动态包含的 `DispatcherType.INCLUDE` 不在默认拦截范围 | 需要拦就显式加 `dispatcherTypes` |
| 富文本内容被显示成源码 | 对含 HTML 的可信内容用了 `c:out` | 可信片段用 `${}` 直出，或 `escapeXml="false"` |

---

## 小结

### 一句话记住

- JSP 第一次访问被翻译成 Servlet，9 个内置对象就是 `_jspService` 里的局部变量。
- EL 按 page→request→session→application 取值，null 输出空串，`empty` 一个顶三个判断。
- JSTL 在 Jakarta 下的 uri 是 `jakarta.tags.core`，不是 `http://java.sun.com/jsp/jstl/core`。
- 视图放 `WEB-INF/views`，JSP 里不写 Java：它是单例、不可测、报错行号还看不懂。
- 静态包含在翻译期合并（一个类），动态包含在运行期转发（两个类、可传参）。
- 用户输入输出到 HTML 一律 `c:out` / `fn:escapeXml`，EL 默认不转义。

### 高频面试题

1. **JSP 和 Servlet 的关系？** JSP 是 Servlet 的模板写法，第一次访问被 Jasper 翻译成 Servlet 类（`_jspService`），编译执行完全一样，只是写页面更方便。
2. **9 个内置对象怎么来的？** 容器翻译时在 `_jspService` 里声明的局部变量/方法：request、response、session、application、out、page、pageContext、config、exception。
3. **`${}` 取不到值怎么排查？** 先看四个域里有没有（`${empty x}`），再确认属性有 getter，最后用 `${sessionScope.x}` 排除同名覆盖。
4. **静态包含和动态包含的区别？** 静态在翻译期合并成一个 Servlet、共享变量、被包含页改完要重新翻译；动态在运行期用 `RequestDispatcher.include` 调用、独立 Servlet、可传参。
5. **JSP 里为什么不能写 Java 代码？** 违反 MVC 分层、无法单元测试、JSP 单例导致成员变量线程不安全、异常定位困难。
6. **如何防止 JSP 页面 XSS？** 输出端转义：`<c:out>` 或 `${fn:escapeXml(...)}`，不要把用户输入拼进 JS/属性；Cookie 配 `HttpOnly`。

### 明日衔接

下一篇 Day5：把今天写在 Servlet 里的模拟数据换成 JDBC + MySQL，让登录真正查库。
