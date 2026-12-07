# JavaWeb 14 天笔记 · 精简版

> 主线：15 篇详细笔记的「一页纸索引」→ 详细篇：`0.基本.md` + `Day1` ~ `Day14`
> 用法：每天只有 **一句话定位 + 3~5 个必记点 + 1 条口诀**，代码和推导全在详细篇。全程一个比喻：**Web 应用 = 一家餐厅**（浏览器 = 顾客，Tomcat = 大堂，Controller = 领位，Service = 后厨，MyBatis = 库房，MySQL = 食材仓库）。
> 技术栈口径（从 Day 11 起统一）：Spring 6.1.6 + MyBatis 3.5.16 + `jakarta.*` + JDK 17 + Tomcat 10.1 + MySQL 8.0，**全 Java Config，没有 `web.xml`**。

---

## 0｜基本概念（热身）

**定位**：搞清「动态网站」到底是怎么动起来的。

- 静态 Web = 打印好的纸质菜单；动态 Web = 现点现做，同一份模板填不同数据。
- C/S 要装客户端，B/S 只要浏览器——现在的主流是 B/S。
- 整条链永远是六段：浏览器 → Tomcat → Servlet/Controller → Service → DAO → 数据库。

**口诀**：静态是印好的、动态是现做的；B/S 一个浏览器走天下。

↳ 细节 → `0.基本.md`

---

## Day 1｜HTTP 与 Web 基础

**定位**：HTTP 是浏览器（顾客）和服务器（后厨）之间的点菜暗号。

- 请求 = 请求行 + 请求头 + 请求体；**GET 参数在 URL**（明文、可缓存、幂等），**POST 参数在 body**（能传文件、能带 JSON）。
- 状态码四段：2xx 成功、3xx 跳转（302 换地址、304 走缓存）、4xx 你的错（400/401/403/404/405/415）、5xx 我的错。
- **Cookie** 存浏览器：只能存字符串、约 4KB、可伪造；**Session** 存服务器：靠 Cookie 带回的 `sessionId` 找档案，默认 30 分钟过期。
- RESTful = URL 表示资源 + 方法表示动作（GET 查 / POST 增 / PUT 改 / DELETE 删），响应统一 JSON。

**口诀**：GET 喊、POST 递；2 上菜、4 你错、5 我炸；Cookie 在顾客兜里、Session 在店档案里。

↳ 细节 → `Day1：HTTP 与 Web 基础学习文档.md`

---

## Day 2｜环境搭建 + Servlet 入门

**定位**：装好厨房设备，认识第一个核心角色 Servlet（大厨）。

- 四件套：JDK（锅灶）、Maven（采购员，管依赖打包）、Tomcat（**Servlet 容器** = 大堂）、IDEA（料理台）。
- Servlet 生命周期：`init()` 一次（单例）→ `service()` 每请求（按方法分给 `doGet/doPost`）→ `destroy()` 关店。
- `HttpServletRequest` = 接单小票（`getParameter`），`HttpServletResponse` = 上菜托盘（`getWriter().write`）。
- 注册方式两种：`@WebServlet("/path")` 注解，或 `web.xml` 里 `<servlet-mapping>`；**`jakarta.servlet.*` 不是 `javax.*`**。
- 乱码要三处一起设：`req.setCharacterEncoding("UTF-8")`、`resp.setContentType("text/html;charset=UTF-8")`、Tomcat `server.xml` 的 `URIEncoding`。

**口诀**：Tomcat 是大堂、Servlet 是大厨；init 一次、service 每单、destroy 关店。

↳ 细节 → `Day2：Java Web 开发环境搭建与 Servlet 入门.md`

---

## Day 3｜Servlet 进阶：转发、重定向、Cookie、Session、Filter、Listener

**定位**：学会内部交接、给客人指路、记住客人、门口安检、店里监控五种手段。

| | forward 转发 | redirect 重定向 |
|--|--|--|
| 谁执行 | 服务器内部转给另一个 Servlet | 服务器告诉浏览器「去新地址」 |
| 地址栏 / 请求次数 | 不变 / 1 次 | 变 / 2 次 |
| 能否带 request 域 | 能 | 不能，得拼 URL 或存 Session |

- **Filter** 在 Servlet **前后**执行，能改 request/response，拿不到 Controller 方法信息；**链式**执行，`chain.doFilter()` 放行。
- **Listener** 监听应用/会话事件：`SessionListener` 数在线人数，`ServletContextListener` 做启动初始化。
- 表单 POST + 中文乱码：一个 `EncodingFilter` 统一设 UTF-8，别每个 Servlet 抄一遍。

**口诀**：转发内部换手、重定向指路重走；Filter 管进门、Listener 管数人头。

↳ 细节 → `Day3：Servlet 进阶（转发、重定向、Cookie，Session、Filter、Listener）.md`

---

## Day 4｜JSP + EL + JSTL

**定位**：让 HTML 菜单页会说话——在页面里动态展示数据。

- JSP 本质是**会被翻译成 Servlet 的模板**，第一次访问时才编译（所以「第一次慢」）。
- 九大内置对象：`request/response/session/application/out/pageContext/...`，不用 `new`。
- **EL `${}`** 按 `page → request → session → application` 顺序找属性，取不到输出空串不报错；`${empty list}` 判空、`${a.b.c}` 自动走 getter。
- **JSTL** 用新 URI：`<%@ taglib prefix="c" uri="jakarta.tags.core" %>`（Tomcat 10 起不再是 `http://java.sun.com/jsp/jstl/core`）。
- 页面只做展示：`<c:forEach>` 循环、`<c:if>` 判断、`<c:out>` 转义防 XSS；SQL 和业务逻辑一律不进 JSP。

**口诀**：JSP 是模板、EL 是扫码、JSTL 是积木；页面只展示、Servlet 只调度。

↳ 细节 → `Day4：JSP 与 EL，JSTL.md`

---

## Day 5｜JDBC 基础

**定位**：Java 连数据库的官方通道，也是理解 MyBatis 的地基。

- 六步：加载驱动 → `getConnection` → 建 `PreparedStatement` → 执行 → 遍历 `ResultSet` → **倒序关**资源。
- `PreparedStatement` 用 `?` 预编译，**天然防注入**；`Statement` 拼串会被 `' OR '1'='1` 打穿。
- 连接池 = 复用连接（HikariCP 快、Druid 带监控），拿到的是**代理对象**，`close()` 是归还不是关闭。
- 事务：`setAutoCommit(false)` → 业务 → `commit()`；异常 `rollback()`。一条连接一个事务，**跨连接不成立**。

**口诀**：驱动连接预编译，执行遍历再关流；`?` 防注入、池子管复用、事务保原子。

↳ 细节 → `Day5：JDBC 基础.md`

---

## Day 6｜数据库基础（MySQL）

**定位**：学会仓库管理——建表、查询、索引、事务、范式。

- SQL 四家：DDL（`CREATE/ALTER/DROP`）、DML（`INSERT/UPDATE/DELETE`）、DQL（`SELECT`）、DCL（`GRANT`）。
- 查询骨架：`WHERE` 筛 → `GROUP BY` 分 → `HAVING` 筛分组 → `ORDER BY` 排 → `LIMIT` 分页。
- **索引**：查得快、写变慢、占空间；`EXPLAIN` 看 `type` 和 `key`，**`LIKE '%x'` 和函数包列会让索引失效**。
- 事务 ACID：原子、一致、隔离、持久；四种隔离级别对应脏读/不可重复读/幻读。
- 三范式一句话：字段不可再分（1NF）、非主键完全依赖主键（2NF）、不存能推导出的冗余（3NF）——**但统计类冗余（评论数）是故意的**。

**口诀**：DDL 盖仓库、DML 上货、DQL 盘点；索引像目录、事务保四性、范式管整洁。

↳ 细节 → `Day6：数据库基础（MySQL）.md`

---

## Day 7｜综合实战：用户管理系统

**定位**：第一次把前六天的功夫做成一桌完整宴席。

- 五层一条链：`MySQL 建表 → DAO(JDBC) → Service → Servlet → JSP`，每层只干一件事。
- 登录流程固定：查用户名 → 判 `status` → MD5 比对 → 用户对象放 Session。
- 密码**绝不存明文**，存 MD5 摘要（本项目无盐；Day14 升级为加盐）。
- 分页 = `LIMIT offset, size` + 一条 `COUNT(*)`，`offset = (page-1)*size`。
- 三个通用件：`EncodingFilter` 治乱码、`AuthFilter` 未登录踢回登录页、`SessionListener` 数在线人数。

**口诀**：表→DAO→Service→Servlet→JSP；MD5 存密码、Filter 管安检、Session 管登录态。

↳ 细节 → `Day7：综合实战：用户管理系统.md`

---

## Day 8｜Maven 进阶 + 项目分层架构

**定位**：从单兵作战升级成正规军——依赖管理、多模块、分层规矩。

- 坐标三要素：`groupId` + `artifactId` + `version`；`1.0-SNAPSHOT` 是草稿，`1.0` 是印刷品。
- scope 四档：`compile` 全程、`provided` 容器自带（`jakarta.servlet-api`、`jsp-api` 必须 provided）、`runtime` 运行才要（MySQL 驱动）、`test` 只测试。
- 冲突解决：**最短路径优先 → 先声明优先**；`<exclusions>` 排除、`dependencyManagement` 统一锁版本。
- 生命周期 `clean → compile → test → package → install → deploy`，后面的自动带动前面的。
- 分层铁律：Controller 不写业务、Service 不碰 `HttpServletRequest` 且**只在这里开事务**、DAO 只管 SQL、返回前端用 VO 不是 PO。

**口诀**：坐标三要素、scope 定归属、最短路径解冲突；单向分层，事务落 Service。

↳ 细节 → `Day8：Maven 进阶与项目分层架构.md`

---

## Day 9｜MyBatis 入门

**定位**：把 Day5 手写的 JDBC 换成半自动点货系统——SQL 你写，其余框架包办。

- 对象链：`SqlSessionFactoryBuilder`（用完即弃）→ `SqlSessionFactory`（全局单例）→ `SqlSession`（**线程不安全**）→ Mapper 代理。
- 绑定规则死记：`namespace = 接口全限定名`，`id = 方法名`，对不上就 `Invalid bound statement (not found)`。
- **`#{}` 是 `?` 预编译、防注入；`${}` 是字符串拼接**，只能用于表名/列名/`ORDER BY` 且必须白名单。
- 多参数必须 `@Param("name")`，否则只能叫 `arg0/param0`。
- `resultType` 靠同名或驼峰映射，`resultMap` 管字段对不上和关联对象；`useGeneratedKeys="true" keyProperty="id"` 回填主键。

**口诀**：namespace 对接口、id 对方法；`#{}` 安全填单、`${}` 危险拼接；@Param 起名、useGeneratedKeys 回填。

↳ 细节 → `Day9：MyBatis 入门.md`

---

## Day 10｜MyBatis 进阶

**定位**：把 MyBatis 用熟——动态 SQL、多表关联、缓存、分页。

- 动态标签分工：`<if>` 条件、`<where>` 自动去掉多余 AND/OR、`<set>` 自动去掉多余逗号、`<choose>` 多选一、`<foreach>` 拼 `IN` 和批量插入、`<sql>/<include>` 抽公共片段。
- 关联两种写法：**嵌套结果**（一次 JOIN，配 `association`/`collection`）省 SQL；**嵌套查询**（`select="..."` + `fetchType="lazy"`）可懒加载但会 **N+1**。
- 缓存：一级缓存跟 `SqlSession`（默认开，**同事务内**有效）；二级缓存跟 `namespace`（要 `<cache/>` + `Serializable`，多表关联慎用）。
- PageHelper 原理是**拦截器 + ThreadLocal**：`startPage()` 之后**紧跟**那条查询，中间插别的查询就串台。
- 分页 + 多表 JOIN 会让 count 语句被改写出错，解法：手写 `countByCondition` 或关掉 `count` 改写。

**口诀**：if/where/set/foreach 拼 SQL；association 一对一、collection 一对多；startPage 紧跟查询。

↳ 细节 → `Day10：MyBatis 进阶.md`

---

## Day 11｜Spring 核心：IoC、DI、AOP

**定位**：Spring 是中央总管——对象创建、装配、事务全归它管，代码里不再 `new`。

- **IoC** 反转对象的创建权（交给容器），**DI** 是落地手段（`@Autowired`/构造器注入把依赖递进来）。
- 组件注解：`@Component` 通用、`@Service`、`@Repository`、`@Controller`；Bean 默认**单例**，`@Scope("prototype")` 才每次新建。
- 构造器注入优于字段注入：依赖不可变、能加 `final`、单测不用容器；**循环依赖**字段注入能过、构造器注入直接报错。
- **AOP** 在不动业务代码的前提下加横切逻辑（日志、权限、事务）：切面 `@Aspect` + 切点 `@Pointcut` + 通知 `@Before/@AfterReturning/@Around`，底层是**动态代理**（有接口 JDK，无接口 CGLIB）。
- `@Transactional` 加在 **Service 的 public 方法**上，本质就是一个 AOP 增强。

**口诀**：IoC 反转创建权、DI 递到手上、AOP 不动代码加切面、事务靠 public 方法。

↳ 细节 → `Day11：Spring 核心（IoC、DI、AOP）.md`

---

## Day 12｜Spring MVC

**定位**：给 Web 层装上智能前台，所有请求先到总台再分给方法。

- 一次请求的固定链路：`DispatcherServlet.doDispatch` → `HandlerMapping` 出 `HandlerExecutionChain`（含拦截器）→ `HandlerAdapter` 执行 → 返回值处理器 → `ViewResolver` → `View.render`。
- 参数绑定靠**形参注解**决定：简单类型用 `@RequestParam`（不加注解靠形参名，需要 `-parameters`）、POJO 按**属性名**自动装、路径变量用 `@PathVariable`、`@ModelAttribute` 会先建对象再覆盖。
- **`@RequestBody` 背后是 `HttpMessageConverter`**（JSON 就是 `MappingJackson2HttpMessageConverter`）；请求没带 `Content-Type: application/json` 就 **415 Unsupported Media Type**——不是参数错，是「报文格式不认」。
- **Filter 在 Servlet 前后、Interceptor 在 Handler 前后**；Interceptor 能拿到 `HandlerMethod`（判注解、读方法名），Filter 拿不到。`preHandle` 返回 `false` → 请求中断，**后续拦截器和 Controller 都不执行，视图也不会渲染**。
- 统一出口三件套：`@RestControllerAdvice` + `@ExceptionHandler` 接异常、`@Valid` + `BindingResult` 校验（不写 BindingResult 就抛 `MethodArgumentNotValidException`）、`Result<T>` 包数据；**HTTP 状态码和业务 code 各司其职**。

**口诀**：DispatcherServlet 总调度、@ResponseBody 出 JSON；Filter 管店门、Interceptor 管包间。

↳ 细节 → `Day12：Spring MVC.md`

---

## Day 13｜SSM 整合（Spring + Spring MVC + MyBatis）

**定位**：三大件签合同——**Spring 管 Bean、MyBatis 管 SQL、Spring MVC 管路由**。

- 装配链：`@MapperScan` → `MapperScannerConfigurer` → 每个接口一个 `MapperFactoryBean` → `SqlSessionTemplate` → `SqlSessionFactoryBean`（数据源 + MyBatis 配置 + 插件）。**`@Mapper` 和 `@MapperScan` 二选一**，别重复注册（会 `Mapped Statements collection already contains value`）。
- **父子容器**：`RootConfig` 扫 service/dao/事务、`WebConfig` 只扫 `@Controller`；子容器能注入父容器的 Bean，**父容器看不到 Controller**——所以 `@Transactional` 配在 RootConfig（父）里才能管到 service。
- Java Config 时代**没有 `web.xml`**：`AbstractAnnotationConfigDispatcherServletInitializer` 一个类干完 `ContextLoaderListener` + `DispatcherServlet` 的活。
- `@Transactional` 失效六大场景：同类自调用（不走代理）、非 public、异常被 `catch` 掉、默认只回滚 `RuntimeException`（检查异常要 `rollbackFor = Exception.class`）、多线程（事务绑在 ThreadLocal）、数据源/事务管理器不匹配。
- 传播行为最常考 `REQUIRED`（默认，加入现有事务）与 `REQUIRES_NEW`（挂起外层、独立提交）；`readOnly=true` 只是优化提示，不保证不写。

**口诀**：数据源归 Spring、Mapper 自动扫描注入、事务 @Transactional 托管；子容器看得见父容器，反过来不行。

↳ 细节 → `Day13：Spring + MyBatis 整合（SSM）.md`

---

## Day 14｜综合项目：博客系统（SSM 完整实战）

**定位**：毕业验收宴——用 14 天全部功夫独立做一个能部署的博客系统。

- 七张表：`sys_user / article / category / tag / article_tag / comment / like_record`；`article_tag` 用联合主键，但**按标签反查要额外 `idx_tag_id`**。
- 「发文章」= insert 文章（`useGeneratedKeys` 拿 id）→ 批量 insert `article_tag`，**必须在同一个 `@Transactional` 里**：中途失败会留半成品数据，而且库里不会报错。
- 点赞靠 `UNIQUE KEY (user_id, article_id)` 兜底，捕获 `DuplicateKeyException` 做幂等；先查后插在并发下有窗口期。
- 评论树用 `parent_id`：**一次查全量再在内存里组树**，比递归查询（N+1、易栈溢出）更稳。
- 列表查询 = 动态条件 + `EXISTS` 标签筛选 + PageHelper；**多表 JOIN 时 PageHelper 的 count 会被改写出错**，自己写 `countByCondition` 更保险。
- 三道闸收口：拦截器（`/article/*` 要放行**查看**、只拦写）、全局异常、`Result<T>`——前端只需处理一种响应格式。

**口诀**：注册登录保安全、文章分类标签评论一套全；唯一索引防重复、事务包住多对多、三道闸统一出口。

↳ 细节 → `Day14：综合项目：博客系统（SSM 完整实战）.md`

---

## 附一：14 天全景速览表

| 阶段 | 天 | 主题 | 一句话记忆 |
|--|--|--|--|
| 热身 | 0 | Web 基本概念 | 静态是印好的、动态是现做的 |
| 地基 | Day1 | HTTP 与 Web | GET 喊、POST 递、2/4/5 状态码 |
| 地基 | Day2 | 环境 + Servlet | Tomcat 接单、Servlet 炒菜、单例 |
| 进阶 | Day3 | 转发/重定向/会话/Filter/Listener | 转发不变地址、重定向换地址 |
| 进阶 | Day4 | JSP / EL / JSTL | EL 扫码取值、JSTL 用 `jakarta.tags` |
| 数据 | Day5 | JDBC | 预编译防注入、连接池复用 |
| 数据 | Day6 | MySQL | 索引像目录、事务保四性 |
| 实战 | Day7 | 用户管理系统 | 五层一条链、Filter 护驾 |
| 工程 | Day8 | Maven + 分层 | 单向分层、事务落 Service |
| 数据 | Day9 | MyBatis 入门 | `#{}` 安全、`${}` 危险 |
| 数据 | Day10 | MyBatis 进阶 | 动态 SQL、懒加载、PageHelper |
| 框架 | Day11 | Spring IoC/DI/AOP | 反转创建、注入到手、切面不动代码 |
| 框架 | Day12 | Spring MVC | DispatcherServlet 调度一切 |
| 框架 | Day13 | SSM 整合 | 数据源/事务全托管、父子容器 |
| 框架 | Day14 | 博客系统 | 全套技术一次跑通 |

---

## 附二：高频易错点（考前小抄）

1. **转发 vs 重定向**：转发地址栏不变、1 次请求、能带 request 数据；重定向地址栏变、2 次请求、带不了。
2. **`#{}` vs `${}`**：`#{}` 预编译防注入；`${}` 拼接只能用于表名/列名并做白名单。
3. **多参数不加 `@Param`**：只能用 `arg0/param1`，改个参数名就全错。
4. **Mapper 绑定报错**：`namespace` = 接口全限定名、`id` = 方法名，否则 `Invalid bound statement (not found)`。
5. **中文乱码**：请求、响应、JDBC URL 的 `characterEncoding` 三处都要 UTF-8。
6. **Tomcat 10 的包名**：`jakarta.servlet.*` 不是 `javax.servlet.*`；JSTL 的 URI 也换成 `jakarta.tags.core`。
7. **PageHelper 串台**：`startPage()` 后必须紧跟那条查询；多表 JOIN 时 count 会被改写出错。
8. **一级缓存跟 SqlSession、二级缓存跟 namespace**：要 `Serializable`，多表关联慎用。
9. **事务边界放 Service**，不放 DAO/Controller；**同类自调用 `@Transactional` 失效**（没走代理）。
10. **默认只回滚 `RuntimeException`**：抛检查异常要写 `rollbackFor = Exception.class`。
11. **`@RequestBody` 报 415**：请求头缺 `Content-Type: application/json`，不是参数校验失败。
12. **`preHandle` 返回 `false`**：Controller 和视图都不执行，容易「页面一片空白却没报错」。
13. **Filter 管全部请求、Interceptor 只管 Controller**，需要方法上的注解信息只能选 Interceptor。
14. **PO/DTO/VO 别混**：返回前端用 VO，别把带密码的 PO 直接甩出去。
15. **点赞/收藏类接口**：靠唯一索引 + `DuplicateKeyException` 做幂等，别只靠先查后插。

---

*本精简版是 15 篇详细笔记的索引页：只保留定位、必记点和口诀，完整代码、排错表、练习题见各 Day 文件。*
