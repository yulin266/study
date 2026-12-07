# Day1：HTTP 与 Web 基础

> 主线：这是 14 天的地基。Day2 之后你写的每一个 `HttpServletRequest` 方法，取的都是本篇报文里某一行的值。
> 上一篇：0. 基本概念（静态/动态 Web、URL、容器） ｜ 下一篇：Day2 Java Web 开发环境与 Servlet 入门

> 本篇解决三件事：报文长什么样、状态怎么保持、接口怎么设计。全部可以用本机 Tomcat（`localhost:8080`）加 `curl`／F12 验证。

## 一、HTTP 是什么

HTTP（HyperText Transfer Protocol，超文本传输协议）是**应用层**的请求／响应式文本协议。一次交互永远是：客户端发一份报文，服务器回一份报文，然后（逻辑上）结束。

| 特点 | 具体含义 | 带来的后果 |
|---|---|---|
| 请求／响应 | 客户端主动发起，服务器被动应答 | 服务器不能主动推消息（要推得靠 WebSocket／SSE） |
| 无状态 | 协议本身不记录上一次请求 | 登录状态必须靠 Cookie／Session／Token 自己带 |
| 无连接（逻辑上） | HTTP/1.1 默认 Keep-Alive 复用 TCP 连接 | 复用省下握手开销，但一条连接上仍会队头阻塞 |
| 明文 | 报文是纯文本，可读也可改 | 必须上 HTTPS，否则密码在网络裸奔 |
| 可扩展 | 靠 Header 和 Content-Type 承载任意数据 | 传 JSON、文件、视频都只是换类型 |

**版本演进只记三件事**：HTTP/1.0 每次请求新建连接；HTTP/1.1 引入 Keep-Alive、`Host` 头（一个 IP 托管多个域名）和管道化；HTTP/2 改为二进制分帧 + 单连接多路复用 + HPACK 头部压缩。HTTP/3 换到 QUIC（UDP），绕开 TCP 层的队头阻塞。

**HTTP 与 HTTPS**：默认端口 80／443；HTTPS = HTTP + TLS，多了证书校验、加密与完整性保护。现代站点几乎全 HTTPS，浏览器对 HTTP 页面直接标"不安全"。

### 1. 一次请求在路上经历了什么

```text
① 解析 URL → DNS 查 A 记录（浏览器缓存 → 系统缓存 → hosts → 递归查询）
② TCP 三次握手（HTTP/3 换成 QUIC 的一次往返握手）
③ HTTPS 再加 TLS 握手：校验证书链、协商对称密钥
④ 发请求报文
⑤ 服务器处理，回响应
⑥ 浏览器解析 HTML，按需再发 N 个请求（CSS／JS／图片／字体）
⑦ 连接 Keep-Alive 复用，空闲超时后关闭
```

首屏慢的大头通常在 ①③⑥，而不是 ⑤。这解释了两条优化直觉：**减少请求数**（合并静态资源）和**减少体积**（压缩、按需加载）比优化 SQL 更立竿见影。

### 2. 常打交道的端口

| 端口 | 服务 | 备注 |
|---|---|---|
| 80／443 | HTTP／HTTPS | 浏览器默认端口，URL 里不写 |
| 8080 | Tomcat 默认 | 本机就是 `localhost:8080` |
| 3306 | MySQL | JDBC URL 里的端口 |
| 5173／3000 | Vite／Node 开发服务器 | 前后端分离时跨域的来源 |
| 6379 | Redis | 存 Session、缓存 |

> **💡 深挖：无状态与 Cookie／Session 到底是什么关系**
>
> HTTP 无状态不是缺陷，是取舍：服务器不存上下文，才能任意加机器、任意把请求路由到任一台。代价是"我不认识你"，于是每一份请求都得自带身份。
>
> 补状态有两层，别混：
> - **Cookie 是传输机制**——浏览器在 `Cookie` 头里自动回传一小段文本，它本身不存业务状态。
> - **Session 是存储机制**——数据在服务器内存，`JSESSIONID` 只是那把钥匙，钥匙靠 Cookie 运输。
>
> 所以「Session 依赖 Cookie」说的其实是"钥匙依赖 Cookie 运输"。禁 Cookie 时 Servlet 规范留了 URL 重写（`response.encodeURL()`，把 `;jsessionid=xxx` 拼进 URL），但它会泄露 ID、且对静态资源无效，现代基本不用。
>
> JWT 被称作"无状态方案"，是因为它把状态**签进令牌本身**，服务器只验签不存储——代价是没法主动让某个令牌失效（要踢人得靠黑名单或短过期 + 刷新令牌）。

## 二、HTTP 请求

### 1. 报文结构

```text
请求行：方法 SP 路径 SP 协议版本 CRLF
请求头：Name: value CRLF（可多行）
空行：  CRLF            ← 头和体的分隔符，不能省
请求体：字节（可选）
```

```http
POST /my-web-app/login HTTP/1.1
Host: localhost:8080
User-Agent: Mozilla/5.0 (Windows NT 10.0; Win64; x64)
Content-Type: application/x-www-form-urlencoded
Content-Length: 30
Cookie: JSESSIONID=8A3F1C...

username=admin&password=123456
```

请求行回答三件事：**干什么**（方法）、**找谁**（路径，不含协议和域名）、**按什么规矩**（版本）。

### 2. 方法语义

| 方法 | 语义 | 幂等 | 安全 | 有体 | 典型用途 |
|---|---|---|---|---|---|
| `GET` | 获取资源 | ✅ | ✅ | 无 | 查询、列表、详情、页面跳转 |
| `POST` | 创建／提交 | ❌ | ❌ | 有 | 新增、表单登录、上传 |
| `PUT` | 全量替换 | ✅ | ❌ | 有 | 覆盖更新 |
| `PATCH` | 局部更新 | ❌ | ❌ | 有 | 改一个字段 |
| `DELETE` | 删除 | ✅ | ❌ | 可无 | 删除 |
| `HEAD`／`OPTIONS` | 只取响应头／查询支持的方法 | ✅ | ✅ | 无 | 探活、CORS 预检 |

- **幂等**：执行一次和 N 次，服务器状态一样（`GET/PUT/DELETE` 是，`POST` 不是）。
- **安全**：不改变服务器状态（只有 `GET/HEAD/OPTIONS` 是）。

**GET 与 POST 的真实差别**（流传的"POST 更安全""GET 只有 2KB"都要打折看）：

| 维度 | GET | POST |
|---|---|---|
| 参数位置 | URL 查询串 | 请求体 |
| 被缓存／收藏／进历史 | 会 | 不会（刷新还会提示重复提交） |
| 长度限制 | 浏览器与服务器 URL 上限（Tomcat `maxHttpHeaderSize` 默认 8KB） | 受 `maxPostSize`（Tomcat 默认 2MB）约束 |
| 编码方式 | 只能 URL 编码 | 表单／JSON／二进制都行 |
| 幂等 | ✅ | ❌ |
| 安全性 | URL 会进日志、Referer、历史记录 | 体不进日志，但**明文一样被抓包**，安全靠 HTTPS |

### 3. URL 的每一段都有用

```text
http://localhost:8080/my-web-app/hello?name=tom#top
└┬─┘   └───┬───┘ └─┬─┘ └────┬────┘ └─┬─┘ └────┬────┘ └┬┘
协议     主机     端口  contextPath  servletPath 查询串  片段
```

`#top` 这个片段**不会发给服务器**，只给浏览器自己用——别指望后端读到锚点。

URL 编码：空格 → `%20`，中文按 UTF-8 编成 `%E4%BD%A0` 这类字节序列；`application/x-www-form-urlencoded` 里空格常写成 `+`。

### 4. 常见请求头

| Header | 作用 | 你会在哪踩到 |
|---|---|---|
| `Host` | 目标主机（HTTP/1.1 必需） | 虚拟主机、Nginx 分流靠它 |
| `Content-Type` | 请求体是什么格式 | 后端收不到参数的头号元凶 |
| `Content-Length` | 体有多少字节 | 服务器靠它决定读多少 |
| `Cookie` | 回传的 Cookie | 登录状态丢失先看它 |
| `Accept` | 能接受什么响应类型 | 返回 406 就是它不匹配 |
| `Authorization` | 认证凭据（`Bearer <token>`） | JWT 放这里，不放 URL |
| `Origin` | 跨域请求的来源 | CORS 校验的输入 |
| `Referer` | 从哪个页面跳来的 | 防盗链、埋点 |
| `If-None-Match`／`If-Modified-Since` | 协商缓存校验 | 304 的来源 |

### 5. Content-Type 的取值

| 值 | 含义 |
|---|---|
| `application/x-www-form-urlencoded` | 表单默认，体是 `a=1&b=2` |
| `multipart/form-data` | 文件上传（每段有 boundary 分隔） |
| `application/json` | 现代 API 主流 |
| `text/plain` | 纯文本 |
| `application/octet-stream` | 二进制流（下载） |

> **💡 深挖：Content-Type 和 charset 到底各管什么**
>
> **Content-Type 决定"谁能解析这个体"**。Servlet 里这条规则是硬编码的：只有 `application/x-www-form-urlencoded`（以及 `@MultipartConfig` 下的 `multipart/form-data`）的请求体，才会被 `getParameter()` 解析成参数。你发 `application/json` 却调 `req.getParameter("username")`，拿到的永远是 `null`——不是参数名错，而是体根本没被解析，必须改用 `req.getReader()` 自己读再反序列化。
>
> **charset 参数决定"用哪个字符集解码这段字节"**，它有两个作用域：
> - 请求体解码：`req.setCharacterEncoding("UTF-8")`。Servlet 规范默认 **ISO-8859-1**，所以 POST 里的中文不设就一定乱码；而且必须在**第一次** `getParameter()` 之前调用，参数一旦解析就被缓存，之后再设无效。
> - 响应体编码：`resp.setContentType("text/html;charset=UTF-8")` 会**顺带**设好 characterEncoding，一句就够；反过来只调 `setCharacterEncoding()` 不会补上 Content-Type。
>
> 两个冷知识：`application/json` 按 RFC 8259 只能是 UTF-8，写 `;charset=UTF-8` 多余但无害；`text/html` 没声明 charset 时浏览器会看 `<meta charset>` 甚至猜，猜错就是经典乱码。

### 6. 一个上传请求的报文长什么样

普通表单是 `a=1&b=2` 一行搞定，文件上传必须换成 `multipart/form-data`，因为要在一份体里塞多个部分：

```http
POST /my-web-app/upload HTTP/1.1
Host: localhost:8080
Content-Type: multipart/form-data; boundary=----X9f2L
Content-Length: 41235

------X9f2L
Content-Disposition: form-data; name="username"

tom
------X9f2L
Content-Disposition: form-data; name="avatar"; filename="a.png"
Content-Type: image/png

<二进制字节>
------X9f2L--
```

`boundary` 是分隔符，由浏览器随机生成，写在 `Content-Type` 里。这就是为什么后端处理上传必须加 `@MultipartConfig`——容器要先按 boundary 切段，才能提供 `req.getPart("avatar")`。

### 7. 一个实验：同一份数据，GET 与 POST 的差别

```bash
# 同样两个参数，只是方法不同
curl -v -G http://localhost:8080/my-web-app/login --data-urlencode "username=张三" -d "password=123"
curl -v -X POST http://localhost:8080/my-web-app/login -d "username=张三&password=123"
```

观察：GET 把参数塞进 URL（`?username=%E5%BC%A0%E4%B8%89&password=123`），请求体为空；POST 的 URL 干干净净，参数在体里。这也解释了为什么 GET 请求能被"复制链接"分享，而 POST 不能。

## 三、HTTP 响应

```http
HTTP/1.1 200 OK
Content-Type: text/html;charset=UTF-8
Content-Length: 132
Date: Mon, 11 Sep 2024 08:00:00 GMT
Set-Cookie: JSESSIONID=8A3F1C9D; Path=/my-web-app; HttpOnly
Cache-Control: no-cache

<html><body><h1>Hello, Servlet!</h1></body></html>
```

状态行 = 协议版本 + 状态码 + 原因短语。原因短语只是给人看的，代码里判断永远用数字。

### 1. 状态码

口诀：**2 成、3 转、4 客错、5 服错**。

| 码 | 含义 | 典型场景 |
|---|---|---|
| 200／201／204 | 成功／已创建／成功无体 | 查询／POST 新增／DELETE |
| 206 | 部分内容 | 断点续传、视频拖动 |
| 301 | 永久重定向 | 域名迁移（会被浏览器长期缓存） |
| 302 | 临时重定向 | 登录成功跳首页 |
| 303 | 用 GET 访问新地址 | PRG 模式 |
| 304 | 未修改，用本地缓存 | 协商缓存命中（不算重定向） |
| 307／308 | 临时／永久重定向，**保持原方法** | 需要 POST 不被改成 GET 时 |
| 400／401／403／404 | 请求有错／未认证／无权限／找不到 | 参数校验失败／没登录／登录了没权／路径错 |
| 405／406／415／429 | 方法不允许／不接受该响应格式／不支持的请求体类型／限流 | GET 打了只支持 POST 的接口／`Accept` 不匹配／忘写 JSON 头／触发限流 |
| 500／502／503／504 | 代码异常／网关连不上后端／服务不可用／网关等后端超时 | 空指针／Nginx 后端没起／维护／后端慢 |

三组易混：**401 是"你是谁"（未认证），403 是"你不配"（无权限）；502 是连不上，504 是连上了没等到；301 永久，302 临时。**

> **💡 深挖：301／302／307 与浏览器缓存（以及 PRG）**
>
> 区别只在两点：**是不是永久**、**要不要保留原方法**。
> - `301`／`308` 是永久，浏览器会把这条映射**写进磁盘缓存**，之后可能连请求都不发；一旦发错，用户清缓存之前一直错，所以灰度迁移先用 302／307。
> - `302` 在历史上被浏览器"擅自"把 POST 改成 GET（这本来该是 `303` 的语义），于是新增了 `307`：**明确禁止改方法**。`308` = 301 + 保持方法。
>
> `304` 不是重定向，是**协商缓存**：浏览器带 `If-None-Match: "abc123"`（对应 `ETag`，强校验）或 `If-Modified-Since`（对应 `Last-Modified`，弱校验、精确到秒），服务器说"没变"就回 304 + 空体，浏览器用本地副本。所以 304 省流量但省不掉那次 RTT。
>
> **PRG（Post-Redirect-Get）**：表单 POST 处理成功后 `sendRedirect` 到结果页，地址栏变 GET，用户刷新不会重复下单。Servlet 里 `resp.sendRedirect()` 默认发的就是 302。

### 2. 常用响应头

| Header | 作用 |
|---|---|
| `Content-Type` | 响应体类型 + 编码（决定浏览器渲染还是下载） |
| `Content-Length`／`Transfer-Encoding: chunked` | 体长度，或分块传输 |
| `Set-Cookie` | 下发 Cookie（可多条） |
| `Cache-Control` | `no-store` 完全不存、`no-cache` 存但每次校验、`max-age=3600` 直接可用 1 小时 |
| `ETag`／`Last-Modified` | 协商缓存标识 |
| `Location` | 配合 3xx 指明跳转目标 |
| `Access-Control-Allow-*` | CORS 放行策略 |

### 3. 缓存分两层，别混着答

浏览器拿到响应后要不要存、下次要不要问服务器，由两套机制决定：

```text
第一次请求 ─▶ 200 + Cache-Control: max-age=3600 + ETag: "v1"
                       │
第二次请求（1 小时内）─▶ 直接用本地副本，请求都不发        ← 强制缓存命中
第二次请求（超过 1 小时）─▶ 带 If-None-Match: "v1" 去问
                       ├─ 没变 → 304 + 空体（省流量）      ← 协商缓存命中
                       └─ 变了 → 200 + 新内容 + 新 ETag
```

| 机制 | 靠什么头 | 谁来判断 | 结果 |
|---|---|---|---|
| 强制缓存（本地缓存） | `Cache-Control: max-age`／`Expires` | 浏览器自己算时间 | 命中时**根本不发请求** |
| 协商缓存 | `ETag` + `If-None-Match`／`Last-Modified` + `If-Modified-Since` | 服务器对比 | 没变回 304，变了回 200 |

实践要点：HTML 用 `no-cache`（每次都校验，保证拿到新版本的资源引用）；带哈希名的静态资源（`app.8f2a1c.js`）用 `max-age=31536000, immutable`（一年，反正内容变了文件名就变了）。这是"前端工程化缓存策略"的全部原理。

### 4. 内容协商、压缩与断点续传

| 请求头 | 响应头 | 作用 |
|---|---|---|
| `Accept: application/json` | `Content-Type` | 客户端要什么格式，服务器给什么（给不了可回 406） |
| `Accept-Encoding: gzip, br` | `Content-Encoding: gzip` | 压缩响应体，文本类通常能压到 1/3 |
| `Accept-Language: zh-CN` | `Content-Language` | 多语言站点 |
| `Range: bytes=0-1023` | `206 Partial Content` + `Content-Range` | 断点续传、视频拖动进度条 |

Tomcat 默认开启 gzip（`server.xml` 的 `compression="on"` 需配置，`compressionMinSize` 默认 2048 字节），所以小响应压了反而更大，不必强开。

## 四、Cookie 与 Session

### 1. Cookie

服务器用 `Set-Cookie` 下发，浏览器存下来，之后**每个**匹配的请求自动在 `Cookie` 头里带上。

```http
Set-Cookie: username=tom; Max-Age=604800; Path=/; HttpOnly; SameSite=Lax
```

| 属性 | 真实行为 |
|---|---|
| `Domain` | 缺省 = 只回传给**当前主机名**（`localhost` 就是 `localhost`，不含子域）。显式设置必须是当前域的后缀，写 `example.com` 才会连带子域；`localhost` 这种无点主机名基本设不了 Domain |
| `Path` | **前缀匹配**，不是目录匹配：`Path=/my-web-app` 对 `/my-web-app/hello` 生效，对 `/other` 不生效。路径不匹配，浏览器就不发这个 Cookie |
| `Max-Age`／`Expires` | 不设 = 会话 Cookie，关浏览器即失；设了才是持久 Cookie（落盘） |
| `HttpOnly` | 禁止 `document.cookie` 读取，挡 XSS；但**挡不住**抓包和 CSRF |
| `Secure` | 只在 HTTPS 下发送（`localhost` 被视为安全上下文，本机 http 也能收到） |
| `SameSite` | `Strict` 跨站完全不发；`Lax`（Chrome 默认）仅顶层 GET 导航发送；`None` 全发但必须同时有 `Secure` |

Cookie 的天然缺陷：单个约 4KB、每域名几十个上限、明文存客户端、每次请求都白送带宽。

### 2. Session

数据在服务器内存，客户端只握一个 `JSESSIONID`。

```text
首次请求 → 容器 new HttpSession，生成 JSESSIONID
         → Set-Cookie: JSESSIONID=xxx; Path=/my-web-app; HttpOnly
后续请求 → 浏览器自动带 Cookie
         → 容器用 JSESSIONID 在内存 Map 里找回那个 HttpSession
```

- **创建时机**：第一次 `req.getSession()`（只写 `getSession(false)` 不会创建）。
- **存活**：默认 30 分钟滑动过期，每次请求刷新计时（`web.xml` 的 `<session-timeout>` 可改）。
- **销毁**：`session.invalidate()`、超时、应用重部署或重启（默认不持久化，Tomcat 重启即丢）。

| 对比 | Cookie | Session |
|---|---|---|
| 存储位置 | 客户端浏览器 | 服务器内存 |
| 安全性 | 可读可改，必须验签／加密 | 客户端只拿到一个 ID |
| 容量 | ≤ 4KB | 受堆内存限制 |
| 生命周期 | 可长期 | 会话级，默认 30 分钟 |
| 服务器压力 | 无 | 有，且集群不共享 |

**分布式部署四条路**：会话粘滞（Nginx `ip_hash`，一台挂了就丢）→ 会话复制（Tomcat 集群广播，应用一多就废）→ **集中存储（Redis + Spring Session，主流）** → 干脆无状态（JWT）。本机单机开发不用管，面试必问。

**四个安全问题**：XSS 偷 Cookie（`HttpOnly` + 输出转义）、CSRF 伪造请求（`SameSite` + CSRF Token）、会话固定（登录成功后 `req.changeSessionId()`）、会话劫持（HTTPS + 定期换 ID）。

### 3. 在 Tomcat 里配 Session

超时可以在两处改：部署描述符和应用启动参数，前者优先。

```xml
<!-- WEB-INF/web.xml -->
<session-config>
  <session-timeout>30</session-timeout>   <!-- 单位：分钟 -->
  <cookie-config>
    <http-only>true</http-only>
    <secure>false</secure>                <!-- 生产环境应 true -->
  </cookie-config>
</session-config>
```

```java
session.setMaxInactiveInterval(3600);      // 单位：秒，只影响当前会话
session.invalidate();                      // 立即销毁，退出登录用
req.changeSessionId();                     // 登录成功后换 ID，防会话固定
```

默认不持久化：Tomcat 重启即失。想让会话在重启后保留，要在 `conf/context.xml` 里换成 `PersistentManager`——单机调试够用，分布式一律走 Redis。

### 4. 手写一遍：Session 版登录与校验

```java
@WebServlet("/login")
public class LoginServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        req.setCharacterEncoding("UTF-8");
        if ("admin".equals(req.getParameter("username"))
                && "123456".equals(req.getParameter("password"))) {
            req.changeSessionId();                                  // 防会话固定
            req.getSession().setAttribute("user", "admin");
            resp.sendRedirect(req.getContextPath() + "/home");      // 302 + PRG
        } else {
            resp.sendError(401);                                    // 认证失败用 401
        }
    }
}
```

```java
// 校验放哪儿？先用最土的办法：每个需要登录的 Servlet 开头查一下
Object user = req.getSession(false) == null ? null : req.getSession().getAttribute("user");
if (user == null) {
    resp.sendRedirect(req.getContextPath() + "/login.html");
    return;                                     // 必须 return，否则继续写响应会报已提交
}
```

这种"每个 Servlet 复制一段"的写法就是 Day3 要解决的对象：改成 Filter，一次配置全局生效。

## 五、跨域与 CORS

**同源** = 协议 + 域名 + 端口三者全同，任一不同即为跨域。浏览器拦的是"读响应"，**请求本身可能已经发出去了**——写操作可能已生效，这是最坑的地方。

```text
页面在 http://localhost:5173（Vite 开发服务器）
请求 http://localhost:8080/my-web-app/hello  → 跨域（端口不同）
```

三条解法：① 服务端加 CORS 响应头；② Nginx／开发服务器反向代理，让浏览器眼中变成同源；③ 前后端部署到同一域名（生产最常见）。

```java
// 在 Servlet 里手写 CORS（统一放在 Filter 里更合适，Day3 讲）
resp.setHeader("Access-Control-Allow-Origin", "http://localhost:5173");
resp.setHeader("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
resp.setHeader("Access-Control-Allow-Headers", "Content-Type, Authorization");
resp.setHeader("Access-Control-Allow-Credentials", "true");
```

> **💡 深挖：一次 CORS 预检请求到底发了什么**
>
> 浏览器把请求分两类：**简单请求**（方法属于 GET/HEAD/POST，且只带安全头，且 Content-Type 属于 `x-www-form-urlencoded`／`multipart/form-data`／`text/plain`）直接发，只校验响应头；其余都是**非简单请求**（`PUT`/`DELETE`、带 `Authorization`、`Content-Type: application/json`——也就是说前端用 JSON 调后端接口，几乎必然触发预检）。
>
> 非简单请求会先发一次 `OPTIONS`：
>
> ```http
> OPTIONS /my-web-app/users/1 HTTP/1.1
> Origin: http://localhost:5173
> Access-Control-Request-Method: PUT
> Access-Control-Request-Headers: content-type, authorization
> ```
>
> 注意它**不带 Cookie、不带业务体**，只问"我能不能这么发"。服务器要回 2xx（通常 204）+ 三个头：`Access-Control-Allow-Origin`（带凭证时必须是具体来源，不能写 `*`）、`Access-Control-Allow-Methods`、`Access-Control-Allow-Headers`，再加 `Access-Control-Max-Age: 600` 缓存这次结论（Chrome 上限 2 小时），免得每个请求都预检一遍。
>
> 三个高频坑：① 后端鉴权拦截器没放行 `OPTIONS`，直接 401／302，浏览器却报 CORS 错——**真因在鉴权，不在 CORS**；② `Allow-Credentials: true` 配 `Allow-Origin: *` 是无效组合；③ 跨站带 Cookie 还要求 Cookie 自身是 `SameSite=None; Secure`，否则浏览器根本不带。

## 六、RESTful API 设计

REST（Representational State Transfer）是一种**架构风格**，不是协议也不是框架。核心一句：**URL 表示资源（名词），HTTP 方法表示动作（动词），状态码表示结果**。

```text
✅  GET /users           列表          POST   /users           创建（201）
    GET /users/1         详情          PUT    /users/1         全量更新（200/204）
    DELETE /users/1      删除（204）    GET    /users/1/articles  子资源

❌  GET /getUsers   POST /createUser   GET /user/list   GET /users/delete/1
```

要点：复数名词、全小写、多词用 `-`、层级不超过 2 层；过滤／排序／分页走查询串 `?status=1&sort=age,desc&page=1&size=10`；版本放路径（`/v1/users`）最省事。

### 1. 一个能直接抄的接口设计

以"文章"资源为例，五个接口覆盖 90% 的增删改查场景：

| 方法 + 路径 | 语义 | 成功状态码 | 响应体 |
|---|---|---|---|
| `GET /articles?page=1&size=10` | 分页列表 | 200 | `{code,msg,data:{list,total}}` |
| `GET /articles/12` | 详情 | 200 / 404 | 单条对象 |
| `POST /articles` | 创建 | 201 + `Location` 头 | 新建对象（含 id） |
| `PUT /articles/12` | 全量更新 | 200 / 204 | 可空 |
| `DELETE /articles/12` | 删除 | 204 | 空 |

```http
POST /my-web-app/articles HTTP/1.1
Content-Type: application/json

{"title":"HTTP 入门","content":"...","tags":["web","http"]}
```

```http
HTTP/1.1 201 Created
Location: /my-web-app/articles/13
Content-Type: application/json;charset=UTF-8

{"code":201,"msg":"created","data":{"id":13,"title":"HTTP 入门"}}
```

三条纪律：**路径里不放动词**；**错误也走统一结构**（`{"code":40001,"msg":"标题不能为空"}`，别只回状态码）；**分页返回 total**，前端才知道有几页。

### 2. 常见反例与改法

| 反例 | 问题 | 改法 |
|---|---|---|
| `GET /getArticleById?id=12` | 动词进路径，且暴露实现 | `GET /articles/12` |
| `POST /articles/delete/12` | 用 POST 做删除，破坏语义 | `DELETE /articles/12` |
| `GET /articles?type=1&category=2&tag=a&sort=1&order=2` | 查询串无命名规范 | 统一 `status=` `sort=field,asc` `page=&size=` |
| 全部返回 200，错误放在 body 里 | 监控与网关无法识别失败 | 4xx／5xx 用真状态码，业务码放 body |

## 七、JSON

三条铁律：**键必须双引号**、**最后一个成员后不能有逗号**、**不支持注释**。

| JSON | Java |
|---|---|
| `{}` / `[]` | `Map`、POJO / `List`、数组 |
| `"str"` / `123` / `3.14` / `true` / `null` | `String` / `Integer`、`Long` / `Double`、`BigDecimal` / `Boolean` / `null` |

```json
{ "code": 200, "msg": "success",
  "data": { "list": [{"id":1,"name":"张三"}], "total": 100, "pageNum": 1, "pageSize": 10 } }
```

统一返回体（`code`／`msg`／`data`）是实践惯例：HTTP 状态码表示"这次通信怎么样"，`code` 表示"业务怎么样"，两层别混。

```java
public class User {
    @JsonProperty("user_name") private String username;   // 字段名与 JSON 不一致
    @JsonIgnore private String password;                  // 不参与序列化
    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss") private LocalDateTime createTime;
}
```

JSON 相比 XML：体积小、天然带类型、解析简单；XML 的命名空间和注释在现代 API 里基本用不上。

### 1. Java 侧收发的三个必会操作

```xml
<!-- pom.xml：Jackson（Day9 之后可以换成 Spring 的自动转换） -->
<dependency>
  <groupId>com.fasterxml.jackson.core</groupId>
  <artifactId>jackson-databind</artifactId>
  <version>2.17.2</version>
</dependency>
```

```java
ObjectMapper mapper = new ObjectMapper();

// 1. 序列化：对象 → JSON 字符串
String json = mapper.writeValueAsString(user);

// 2. 反序列化：JSON → 对象（字段不存在会抛 UnrecognizedPropertyException）
User u = mapper.readValue(json, User.class);
mapper.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false); // 忽略多余字段

// 3. 只取部分字段：树模型，不用为临时结构建类
JsonNode root = mapper.readTree(json);
String title = root.path("data").path("title").asText();
```

`readValue` 抛 `JsonProcessingException`（受检异常）就说明体不合法，对应 400；`writeValueAsString` 遇到循环引用会栈溢出，用 `@JsonIgnore` 断开。

### 2. 五个最容易写错的 JSON

| 错误写法 | 正确写法 | 原因 |
|---|---|---|
| `{'name': 'tom'}` | `{"name": "tom"}` | 键必须双引号，单引号不合法 |
| `{"name": "tom",}` | `{"name": "tom"}` | 尾逗号不合法 |
| `{// 注释\n}` | 去掉注释 | 标准 JSON 不支持注释 |
| `{"date": 2024-09-11}` | `{"date": "2024-09-11"}` | 日期当字符串，别裸写 |
| 传 `Long` id 给前端 | 用 `String` 或前端用 BigInt | JS 的 Number 超过 2^53 会丢精度 |

### 3. JSON 与 XML

| | JSON | XML |
|---|---|---|
| 体积 | 小（无闭合标签） | 大 |
| 类型 | 数字、布尔原生 | 全是文本，靠自己约定 |
| 解析 | `JSON.parse` 一行 | DOM／SAX／JAXB |
| 强项 | Web API、配置文件 | 文档结构、需要 schema 校验的场景 |

## 八、前端怎么调后端

```javascript
// fetch：原生。注意它只在网络错误时 reject，4xx/5xx 仍走 then
const res = await fetch('/my-web-app/api/user', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username: 'tom', password: '123456' })
});
if (!res.ok) throw new Error('HTTP ' + res.status);
const data = await res.json();
```

```javascript
// axios：自动 JSON、有拦截器，工程里最常用
axios.interceptors.request.use(cfg => {
    const token = localStorage.getItem('token');
    if (token) cfg.headers.Authorization = 'Bearer ' + token;
    return cfg;
});
axios.interceptors.response.use(r => r.data, err => {
    if (err.response?.status === 401) location.href = '/login';
    return Promise.reject(err);
});
```

| | XMLHttpRequest | fetch | axios |
|---|---|---|---|
| 原生 / Promise / 拦截器 | 原生 / ❌ / ❌ | 原生 / ✅ / ❌ | 第三方 / ✅ / ✅ |
| 超时 | 手动 | 手动（`AbortController`） | 内置 `timeout` |
| 推荐度 | 低 | 中 | 高 |

### 三种提交方式的编码差异

| 写法 | 实际 Content-Type | 后端怎么取 |
|---|---|---|
| `<form method="post">`（无 enctype） | `application/x-www-form-urlencoded` | `req.getParameter()` |
| `<form enctype="multipart/form-data">` | `multipart/form-data; boundary=...` | `@MultipartConfig` + `req.getPart()` |
| `fetch` + `JSON.stringify` | `application/json` | `req.getReader()` + Jackson |

这张表能解释 80% 的"参数为 null"。

### XHR 版本（老代码里常见）

```javascript
const xhr = new XMLHttpRequest();
xhr.open('POST', '/my-web-app/api/user');
xhr.setRequestHeader('Content-Type', 'application/json');   // 必须手设
xhr.onreadystatechange = () => {
    if (xhr.readyState === 4 && xhr.status === 200) {
        console.log(JSON.parse(xhr.responseText));
    }
};
xhr.send(JSON.stringify({ username: 'tom' }));
```

XHR 的坑：`status` 为 0 是请求被拦（跨域／断网），不是服务器返回 0；`readyState` 要等 4 才是完成。这两点让 fetch／axios 全面取代了它。

## 九、本机可直接验证

前提：Day2 的 `my-web-app` 已部署（Tomcat 10.1.59，端口 8080，跑在 JDK 21 上），`contextPath = /my-web-app`。

```bash
# 1. 只取响应头（HEAD），看清状态行和 Content-Type
curl -I http://localhost:8080/my-web-app/hello

# 2. -v 打印完整报文：> 开头是请求，< 开头是响应
curl -v "http://localhost:8080/my-web-app/hello?name=tom"

# 3. 收 Cookie 到文件，再带着它请求，观察 JSESSIONID 是否复用
curl -i -c cookies.txt http://localhost:8080/my-web-app/hello
curl -b cookies.txt http://localhost:8080/my-web-app/hello

# 4. 看 302 与 Location 头（加 -L 让 curl 自己跟随）
curl -i http://localhost:8080/my-web-app/login

# 5. 模拟浏览器发预检：看有没有 Access-Control-Allow-* 头
curl -i -X OPTIONS http://localhost:8080/my-web-app/hello \
  -H "Origin: http://localhost:5173" \
  -H "Access-Control-Request-Method: PUT"

# 6. 用错 Content-Type，验证"参数为 null"
curl -i -X POST http://localhost:8080/my-web-app/login \
  -H "Content-Type: application/json" -d '{"username":"admin"}'
```

浏览器侧：F12 → Network，勾上 Preserve log；点开任一请求看 Headers（Request／Response 分栏）、Payload、Timing（DNS／TCP／TTFB）；Application → Cookies 看 `Path`、`HttpOnly`、`SameSite` 三个值。

预期现象（第 5 条）：Tomcat 的 `HttpServlet.doOptions` 会自动补 `Allow: GET, HEAD, POST, PUT, DELETE, OPTIONS`，但没有 `Access-Control-Allow-Origin`，所以浏览器侧仍报 CORS——这说明"服务器回应了，但没给授权"。

### Postman 里怎么复现同一套实验

1. 新建 Request，方法选 `POST`，URL 填 `http://localhost:8080/my-web-app/login`。
2. **Body** 页签 → `x-www-form-urlencoded` → 填 `username=admin`、`password=123456` → Send，看到 302。
3. 切到 **Body → raw → JSON**，`Content-Type` 随之变成 `application/json` → Send，后端 `getParameter` 拿到 null（就是上面第 6 条的对照实验）。
4. 注意 Postman **不受同源策略限制**——这正是"Postman 正常、浏览器报 CORS"的原因，别拿 Postman 的结果当真机结论。
5. 想模拟完整会话：打开 Cookies 管理器，先跑登录请求，`JSESSIONID` 会自动出现，后续请求自动携带。

## 十、常见坑与排错

| 现象 | 根因 | 排查/修复 |
|---|---|---|
| `getParameter()` 拿到 `null` | `Content-Type: application/json` 的体不会被解析成参数 | 改读 `req.getReader()` 再反序列化，或前端改用表单编码 |
| POST 中文变 `????` | 没设请求编码，默认按 ISO-8859-1 解码 | `req.setCharacterEncoding("UTF-8")` 放在**第一次** `getParameter` 之前 |
| 响应中文乱码 | 只调了 `setCharacterEncoding` 或都没调 | `resp.setContentType("text/html;charset=UTF-8")` 一次搞定 |
| 415 Unsupported Media Type | 发了 JSON 体但没写 `Content-Type` | 补 `Content-Type: application/json` |
| 浏览器报 CORS 但 Postman 正常 | 同源策略只在浏览器生效 | 服务端加 `Access-Control-Allow-*`，并放行 `OPTIONS` |
| 带了 `Allow-Origin: *` 仍被拦 | 请求带 Cookie／凭证，`*` 无效 | 回显具体 `Origin` + `Allow-Credentials: true` |
| 登录后刷新掉登录 | `JSESSIONID` 的 `Path` 与请求路径不匹配 | F12 看 Cookie 的 Path／Domain，与 `getContextPath()` 对齐 |
| 第二个请求变成新会话 | 跨域没开凭证（`credentials: 'include'`） | 前后端同时开凭证，Cookie 设 `SameSite=None; Secure` |
| 改域名后一直被跳到老站 | 301 被浏览器永久缓存 | 迁移期改用 302；中招用户只能清缓存 |
| 刷新页面重复提交订单 | 没做 PRG | 处理成功后 `sendRedirect` 到 GET 结果页 |
| 304 一直不出现 | 只发了 `Last-Modified` 而秒级内改动，或响应带 `no-store` | 用 `ETag` + `If-None-Match` 做精确校验 |
| 更新前端后用户还是旧页面 | HTML 被强制缓存，引用了旧的 js／css | HTML 设 `Cache-Control: no-cache`，静态资源带哈希名 |
| `curl` 传中文参数，后端收到乱码 | URL 里的中文没编码 | 用 `--data-urlencode "name=张三"` 或 `-G` 配合 |
| 上传大文件报 413 | 超过 Tomcat `maxPostSize`（默认 2MB）或 `maxSwallowSize` | 调 `@MultipartConfig(maxFileSize=...)` 与 Connector 配置 |
| `curl: (7) Failed to connect to localhost port 8080` | Tomcat 没启动，或端口不是 8080 | 看 `logs/catalina.out`；`netstat -ano \| findstr :8080` |
| 浏览器提示 `ERR_CERT_AUTHORITY_INVALID` | 用了自签证书 | 本地开发先跑 http，或把证书导入受信任根 |

## 十一、小结

### 一句话记住

1. HTTP 是**一次性、无状态、明文**的请求／响应文本协议；状态靠 Cookie 运输、Session 存储。
2. 方法表只记：`GET` 查不改、`POST` 改不幂等、`PUT` 改幂等、`DELETE` 删幂等；`OPTIONS` 专管预检。
3. 状态码：2 成 3 转 4 客错 5 服错；401 vs 403 = 没登录 vs 没权限。
4. `Content-Type` 决定体能不能被解析，`charset` 决定用什么字符集解码——"参数为 null"和"乱码"九成出在这一格。
5. REST = 名词 URL + 方法表意 + 状态码表结果。

### 高频面试题

1. **HTTP 无状态，为什么还能保持登录？** 协议不存状态，靠 Cookie 每次携带 `JSESSIONID`，服务器拿它在内存里找回 `HttpSession`；或客户端持有 JWT，服务器验签即可。
2. **GET 和 POST 的本质区别？** 语义不同（安全、幂等），具体表现是参数位置、能否缓存、是否进历史记录。长度限制来自浏览器和服务器配置，不是协议规定。
3. **301、302、307 怎么选？** 永久用 301／308，临时用 302／307；要保住 POST 方法就用 307／308；301 会被浏览器长期缓存，迁移慎用。
4. **Cookie 和 Session 的区别与联系？** Cookie 存客户端、4KB、可长期；Session 存服务器、能放对象、默认 30 分钟。二者是"钥匙与锁"，Session 靠 Cookie 传 ID。
5. **CORS 预检发了什么，为什么有时找不到业务请求？** 非简单请求先发 `OPTIONS` + `Origin` + `Access-Control-Request-Method/Headers`；预检不通过浏览器直接报错，业务请求根本没发出。
6. **`no-cache` 和 `no-store` 一样吗？** 不一样：`no-cache` 可以存但每次都要回源校验（可能得 304），`no-store` 完全不存。
7. **JWT 和 Session 怎么选？** 单体应用、要能"立刻踢人"、会话里有大量数据 → Session；多端（App／小程序）、服务无状态横向扩容、跨域 → JWT，代价是要自己做吊销（黑名单／短过期 + 刷新令牌）。
8. **`304` 算请求成功吗？** 算。它是协商缓存命中，浏览器用本地副本渲染，DevTools 里会显示为灰色或 "(from disk cache)" 一类的标记。

### 明日衔接

Day2 把这些名词全变成 Java 对象：`HttpServletRequest` 是请求报文，`HttpServletResponse` 是响应报文，Tomcat 是那个替你把 socket 字节解析成对象的容器。
