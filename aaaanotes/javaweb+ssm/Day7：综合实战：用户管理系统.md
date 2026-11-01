# Day7：综合实战：用户管理系统

> 主线：第 1 周收口 —— 把 Day1~6 的零件（HTTP、Servlet、Session/Filter、JSP/EL/JSTL、JDBC 连接池、MySQL 分页）焊成一个能跑的系统 → 上一篇 Day6：数据库基础 / 下一篇 Day8：Maven 进阶与项目分层架构

> 本篇解决：一条请求从浏览器表单出发，经 Filter → Servlet → Service → DAO → MySQL 再回到 JSP 的完整链路；每一层该写什么、绝不能写什么。

---

## 一、需求与验收口径

### 1. 功能需求

| 模块 | 功能 | 一句话验收 |
|---|---|---|
| 认证 | 登录、注销 | 未登录访问任何业务页 → 302 到 `/login` |
| 用户管理 | 列表（分页）、搜索、新增、编辑、删除、批量删除 | 见「十一、跑通与验收」13 条 |
| 首页 | 欢迎信息、在线人数 | 两个浏览器各开会话，计数随之变化 |

### 2. 非功能需求 → 落地手段

| 要求 | 手段 | 落在哪一层 |
|---|---|---|
| 统一 UTF-8 | Filter 里统一 `setCharacterEncoding("UTF-8")` | Filter |
| 分层 | `servlet` / `service` / `dao` / `entity` 四个包 | 全局 |
| 连接复用 | HikariCP，池上限 10 | util |
| 分页 | `COUNT(*)` + `LIMIT ? OFFSET ?` 两条 SQL | DAO |
| 防 SQL 注入（injection） | 全量 `PreparedStatement` 占位符，不拼串 | DAO |
| 防 XSS | `${}` 默认 HTML 转义 | JSP |
| 密码不落明文 | 加盐摘要后入库 | Service |

### 3. 页面清单

| 页面 | 路径 | 说明 |
|---|---|---|
| 登录 | `/WEB-INF/views/login.jsp` | 表单 POST 到 `/login` |
| 列表 | `/WEB-INF/views/user-list.jsp` | 分页 + 搜索 + 批量操作 |
| 表单 | `/WEB-INF/views/user-form.jsp` | 新增/编辑共用，靠 `empty user.id` 区分 |
| 错误 | `/WEB-INF/views/error.jsp` | `isErrorPage="true"`，由 `web.xml` 兜底 |

### 4. 接口清单（先约定 URL，再写代码）

| 方法 | URL | 参数 | 动作 | 登录 |
|---|---|---|---|---|
| GET | `/login` | — | 转发登录页 | 放行 |
| POST | `/login` | `username` `password` | 校验并建会话 | 放行 |
| GET | `/logout` | — | `session.invalidate()` | 需登录 |
| GET | `/users/list` | `page` `size` `keyword` `status` | 分页列表 | 需登录 |
| GET | `/users/add` | — | 空表单 | 需登录 |
| GET | `/users/edit` | `id` | 回填表单 | 需登录 |
| POST | `/users/save` | 表单字段 | 新增（PRG） | 需登录 |
| POST | `/users/update` | 表单字段 + `id` | 修改（PRG） | 需登录 |
| GET | `/users/delete` | `id` | 删除（PRG） | 需登录 |
| POST | `/users/batchDelete` | `ids` 多值 | 批量删除（PRG） | 需登录 |

先把这张表定下来，后面每个 Servlet 方法都只是它的实现 —— 反过来"边写边想 URL"必然写出 `/userDelServlet?id=` 这种命名。

> 视图一律放 `WEB-INF/` 下：浏览器无法直接请求 JSP，只能经 Servlet 转发（forward），从根上断掉"绕过 Controller 直接看数据"的路。

---

## 二、表结构与工程骨架

### 1. 建表

```sql
CREATE DATABASE IF NOT EXISTS user_mgmt
    DEFAULT CHARACTER SET utf8mb4 DEFAULT COLLATE utf8mb4_unicode_ci;
USE user_mgmt;

CREATE TABLE `sys_user` (
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `username`    VARCHAR(50)  NOT NULL              COMMENT '登录名',
    `password`    VARCHAR(64)  NOT NULL              COMMENT '摘要值，非明文',
    `nickname`    VARCHAR(50),
    `age`         INT,
    `email`       VARCHAR(100),
    `phone`       VARCHAR(20),
    `status`      TINYINT DEFAULT 1                  COMMENT '1 正常 / 0 禁用',
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
    `update_time` DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_username` (`username`),           -- 用户名唯一：并发下的最后一道锁
    KEY `idx_create_time` (`create_time`)            -- 列表默认按时间/ID 排序
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='系统用户表';

INSERT INTO sys_user (username, password, nickname, age, email, status)
VALUES ('admin', 'e10adc3949ba59abbe56e057f20f883e', '管理员', 30, 'admin@example.com', 1);
```

`uk_username` 不只是"提示友好"：`SELECT` 校验用户名是否存在在并发下必漏（两个请求同时查到"不存在"），真正兜底的是唯一索引，Service 捕获 `SQLIntegrityConstraintViolationException` 即可。批量测试数据用 `INSERT ... VALUES (...),(...)` 一次灌 20 条，不必手写。

### 2. 工程结构

```text
user-management/
├── pom.xml
└── src/main/
    ├── java/com/example/
    │   ├── entity/      User.java  PageResult.java
    │   ├── dao/         UserDao.java                 # 只写 SQL
    │   ├── service/     UserService.java             # 只写业务规则
    │   ├── servlet/     LoginServlet  LogoutServlet  UserServlet
    │   ├── filter/      EncodingFilter  AuthFilter
    │   ├── listener/    OnlineCountListener
    │   └── util/        DBUtil  MD5Util
    ├── resources/db.properties
    └── webapp/
        ├── WEB-INF/web.xml + views/*.jsp
        ├── static/css/style.css
        └── index.jsp
```

### 3. 依赖清单

| 依赖 | 坐标（GAV 简写） | scope | 为什么需要 |
|---|---|---|---|
| Servlet API | `jakarta.servlet:jakarta.servlet-api:6.0.0` | `provided` | Tomcat 10 自带，打进 war 反而冲突 |
| JSP API | `jakarta.servlet.jsp:jakarta.servlet.jsp-api:3.1.0` | `provided` | 同上 |
| JSTL API | `jakarta.servlet.jsp.jstl:jakarta.servlet.jsp.jstl-api:3.0.0` | `compile` | 容器不自带 |
| JSTL 实现 | `org.glassfish.web:jakarta.servlet.jsp.jstl:3.0.1` | `compile` | 只有 API 会报标签解析失败 |
| MySQL 驱动 | `com.mysql:mysql-connector-j:8.3.0` | `runtime` | 只在反射加载驱动时需要 |
| 连接池 | `com.zaxxer:HikariCP:5.1.0` | `compile` | 会传递 `slf4j-api` |
| 日志 | `org.slf4j:slf4j-simple:2.0.13` | `compile` | HikariCP 的日志后端 |

```xml
<packaging>war</packaging>
<build>
    <finalName>user-management</finalName>       <!-- 决定 WAR 名，即 context path -->
    <plugins>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-war-plugin</artifactId>
            <version>3.4.0</version>
        </plugin>
    </plugins>
</build>

<dependencies>
    <!-- 容器提供的两个 API：必须 provided，否则与 Tomcat 自带实现冲突 -->
    <dependency>
        <groupId>jakarta.servlet</groupId>
        <artifactId>jakarta.servlet-api</artifactId>
        <version>6.0.0</version>
        <scope>provided</scope>
    </dependency>
    <dependency>
        <groupId>jakarta.servlet.jsp</groupId>
        <artifactId>jakarta.servlet.jsp-api</artifactId>
        <version>3.1.0</version>
        <scope>provided</scope>
    </dependency>

    <!-- JSTL：容器不自带，API 与实现缺一不可 -->
    <dependency>
        <groupId>jakarta.servlet.jsp.jstl</groupId>
        <artifactId>jakarta.servlet.jsp.jstl-api</artifactId>
        <version>3.0.0</version>
    </dependency>
    <dependency>
        <groupId>org.glassfish.web</groupId>
        <artifactId>jakarta.servlet.jsp.jstl</artifactId>
        <version>3.0.1</version>
    </dependency>

    <dependency>
        <groupId>com.mysql</groupId>
        <artifactId>mysql-connector-j</artifactId>
        <version>8.3.0</version>
        <scope>runtime</scope>
    </dependency>
    <dependency>
        <groupId>com.zaxxer</groupId>
        <artifactId>HikariCP</artifactId>
        <version>5.1.0</version>
    </dependency>
    <dependency>
        <groupId>org.slf4j</groupId>
        <artifactId>slf4j-simple</artifactId>
        <version>2.0.13</version>
    </dependency>
</dependencies>
```

JSTL 的 `groupId` 从 Jakarta EE 9 起有变（`jakarta.servlet.jsp.jstl`），网上大量文章的 `javax.servlet:jstl:1.2` 或 `org.glassfish.web:jakarta.servlet.jsp.jstl:2.0.0` 在 Tomcat 10 上会报 `jakarta.servlet.jsp.JspTagException` 或标签不解析。

### 4. db.properties

```properties
jdbc.driver=com.mysql.cj.jdbc.Driver
jdbc.url=jdbc:mysql://localhost:3306/user_mgmt?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true
jdbc.username=root
jdbc.password=123456
jdbc.maxPoolSize=10
jdbc.minIdle=5
```

放 `src/main/resources` 才会进 `WEB-INF/classes`，`getClassLoader().getResourceAsStream("db.properties")` 才找得到。

---

## 三、一条请求的完整链路

```text
GET /users?page=2&keyword=zh
  └─ Tomcat                  解析 socket → HttpServletRequest
  └─ EncodingFilter (/*)     setCharacterEncoding
  └─ AuthFilter    (/*)      session 里有 loginUser？
  └─ UserServlet  /users/*   pathInfo=/list → list(req,resp)
       └─ UserService.findByPage(keyword,status,page,size)   边界修正
            └─ UserDao.findByPage(...)       拼动态 WHERE + LIMIT
            └─ UserDao.countByCondition(...)  COUNT(*)
            └─ new PageResult(list,total,page,size)  算总页数
       └─ req.setAttribute("pageResult",…) → forward user-list.jsp
  └─ JSP                     JSTL 循环输出表格 → HTML → 响应
```

| 层 | 该做 | 绝不该做 |
|---|---|---|
| Servlet | 取参、校验、调 Service、选视图、决定 redirect 还是 forward | 拼 SQL、写业务规则 |
| Service | 业务规则、边界修正、多 DAO 组合、加解密、事务 | 碰 `HttpServletRequest` |
| DAO | SQL、`ResultSet` → 对象 | 判断"用户是否存在"这类业务问题 |
| Entity | 承载字段 | 放业务方法 |

---

## 四、工具类

### 1. DBUtil：静态块建池

```java
public class DBUtil {
    private static final HikariDataSource DATA_SOURCE;

    static {                                     // 类加载执行一次，全应用共用一个池
        try (InputStream is = DBUtil.class.getClassLoader()
                .getResourceAsStream("db.properties")) {
            Properties p = new Properties();
            p.load(is);
            HikariConfig c = new HikariConfig();
            c.setJdbcUrl(p.getProperty("jdbc.url"));
            c.setUsername(p.getProperty("jdbc.username"));
            c.setPassword(p.getProperty("jdbc.password"));
            c.setMaximumPoolSize(Integer.parseInt(p.getProperty("jdbc.maxPoolSize", "10")));
            c.setConnectionTimeout(3000);        // 拿不到连接最多等 3s，快速失败
            c.setMaxLifetime(1800000);           // 要小于 MySQL wait_timeout（默认 8h）
            DATA_SOURCE = new HikariDataSource(c);
        } catch (Exception e) {
            throw new ExceptionInInitializerError("初始化连接池失败: " + e.getMessage());
        }
    }

    public static Connection getConnection() throws SQLException {
        return DATA_SOURCE.getConnection();      // 借出的是代理对象，close() 是归还
    }
}
```

两个细节：`getConnection()` 拿到的 `Connection` 必须 `close()`（归还池），所以 DAO 一律 `try (Connection c = …)`；`connectionTimeout` 别用默认 30s，压测时会让 Tomcat 线程全堆在这。

### 2. MD5Util

```java
private static final String SALT = "user_mgmt_2024";
public static String encrypt(String raw) {
    MessageDigest md = MessageDigest.getInstance("MD5");
    byte[] bytes = md.digest((raw + SALT).getBytes(StandardCharsets.UTF_8));
    StringBuilder sb = new StringBuilder();
    for (byte b : bytes) sb.append(String.format("%02x", b));
    return sb.toString();                        // 32 位小写十六进制
}
```

---

## 五、实体与分页

### 1. User

```java
public class User {                              // 对应 sys_user
    private Long id; private String username; private String password;
    private String nickname; private Integer age; private String email;
    private String phone; private Integer status;
    private LocalDateTime createTime; private LocalDateTime updateTime;
    // 省略 getter/setter/构造器
}
```

### 2. PageResult

```java
public class PageResult<T> {
    private final List<T> list; private final long total;
    private final int page; private final int size; private final int totalPages;

    public PageResult(List<T> list, long total, int page, int size) {
        this.list = list; this.total = total; this.page = page; this.size = size;
        this.totalPages = (int) Math.ceil((double) total / size);
    }
    public boolean isHasPrev() { return page > 1; }
    public boolean isHasNext() { return page < totalPages; }
    public int getPrevPage()   { return Math.max(1, page - 1); }
    public int getNextPage()   { return Math.min(totalPages, page + 1); }

    /** 页码窗口：当前页前后各 2 页，避免 500 页时渲染 500 个链接 */
    public List<Integer> getPageNumbers() {
        int start = Math.max(1, page - 2);
        int end   = Math.min(Math.max(totalPages, 1), start + 4);
        List<Integer> nums = new ArrayList<>();
        for (int i = start; i <= end; i++) nums.add(i);
        return nums;
    }
}
```

`getPageNumbers()` 里 `Math.max(totalPages, 1)` 是为了 `totalPages = 0` 时窗口不空转；`start` 先算再回推 `end`，保证最后一页时窗口仍然有 5 个数字，而不是只剩 1 个。

> **💡 深挖：分页的边界值比公式更容易错**
> `totalPages = ceil(total / size)` 藏着两个坑：①`total = 0` 时 `totalPages = 0`，`getNextPage()` 返回 `min(0, page+1)`，JSP 渲染出的"下一页"就是 `page=0` 的非法链接；②`page` 超范围（用户手改 URL 成 `page=999`，或删光了最后一页的数据）时 SQL 返回空列表，但 `total` 仍大于 0，页面同时显示"暂无数据"和"共 100 条"，看着像 bug。
> 正确顺序是**先 count 再定 page**：`totalPages = max(1, ceil(total/size)); page = min(max(1,page), totalPages)`，然后才查列表；`total = 0` 时强制 `page = 1`。总页数只能由 count 结果驱动，不能拿"当前页有几条数据"反推。

---

## 六、DAO 层

### 1. 动态条件 + 分页（唯一需要展开的方法）

```java
public List<User> findByPage(String keyword, Integer status, int page, int size)
        throws SQLException {
    StringBuilder sql = new StringBuilder("SELECT * FROM sys_user WHERE 1=1");
    List<Object> params = new ArrayList<>();
    if (keyword != null && !keyword.isBlank()) {
        sql.append(" AND (username LIKE ? OR nickname LIKE ? OR email LIKE ?)");
        String like = "%" + keyword.trim() + "%";
        params.add(like); params.add(like); params.add(like);
    }
    if (status != null) { sql.append(" AND status = ?"); params.add(status); }
    sql.append(" ORDER BY id DESC LIMIT ? OFFSET ?");
    params.add(size); params.add((page - 1) * size);

    List<User> list = new ArrayList<>();
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql.toString())) {
        for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapRow(rs));
        }
    }
    return list;
}
```

`WHERE 1=1` 是拼接时代价最小的写法；条件与参数**必须同步 append**，这是手写动态 SQL 唯一的自检点（条件多一个 `?`、参数少一个值，报 `No value specified for parameter 3`）。

### 2. count 与 insert：分页的另一半、主键回填

```java
public long countByCondition(String keyword, Integer status) throws SQLException {
    StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM sys_user WHERE 1=1");
    List<Object> params = new ArrayList<>();
    // ← 条件部分必须与 findByPage 逐字一致，只有 SELECT 子句不同
    if (keyword != null && !keyword.isBlank()) {
        sql.append(" AND (username LIKE ? OR nickname LIKE ? OR email LIKE ?)");
        String like = "%" + keyword.trim() + "%";
        params.add(like); params.add(like); params.add(like);
    }
    if (status != null) { sql.append(" AND status = ?"); params.add(status); }
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql.toString())) {
        for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getLong(1) : 0L;
        }
    }
}

public Long insert(User user) throws SQLException {
    String sql = "INSERT INTO sys_user(username,password,nickname,age,email,phone,status) "
               + "VALUES (?,?,?,?,?,?,?)";
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
        // ... 逐个 setXxx
        ps.executeUpdate();
        try (ResultSet keys = ps.getGeneratedKeys()) {
            return keys.next() ? keys.getLong(1) : null;   // 回填自增主键
        }
    }
}
```

`count` 与 `findByPage` 的条件部分**必须一起改**：只给列表加了个筛选、忘了给 count 加，表现是"第 2 页之后点不动/列表只显示首页的 10 条但总页数写着 1 页"。这是分页功能最典型的半成品 bug。`getGeneratedKeys()` 在不返回主键的驱动上直接返回空 `ResultSet`，别 `.next()` 不判空。

### 3. 其余方法（各一句话）

| 方法 | 要点 |
|---|---|
| `countByCondition(keyword, status)` | 与上面字对字一致的 WHERE，只换 `SELECT COUNT(*)` |
| `insert(User)` | `prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)`，再 `getGeneratedKeys()` 回填自增主键 |
| `findById` / `findByUsername` | 无结果返回 `null`，不要抛异常也不要返回空对象 |
| `existsUsername(username, excludeId)` | 编辑时排除自身：`AND id != ?` |
| `update(User)` | 不含 `username`、`password`（用户名不可改，改密走独立入口） |
| `deleteById` / `deleteBatch(ids)` | 批量用 `IN (?,?,?)` 占位符拼接，**不能**把 ID 拼进 SQL |
| `mapRow(ResultSet)` | 手写列名映射；`Timestamp` 判空后再 `toLocalDateTime()` |

---

## 七、Service 层

### 1. 登录

```java
public User login(String username, String password) throws SQLException {
    User user = userDao.findByUsername(username);
    if (user == null) return null;                       // 不区分"用户不存在/密码错"
    if (user.getStatus() != null && user.getStatus() == 0) {
        throw new BusinessException("账号已被禁用");
    }
    return MD5Util.matches(password, user.getPassword()) ? user : null;
}
```

"不区分用户名错还是密码错"是有意的：区分开等于免费送攻击者一个用户名枚举接口。

### 2. 新增（校验 + 加密都在这里）

```java
public void save(User user) throws SQLException {
    if (user.getPassword() == null || user.getPassword().length() < 6) {
        throw new BusinessException("密码至少 6 位");
    }
    if (userDao.existsUsername(user.getUsername(), null)) {
        throw new BusinessException("用户名已存在");       // 快速失败，唯一索引兜底
    }
    user.setPassword(MD5Util.encrypt(user.getPassword())); // 明文只活到这一行
    userDao.insert(user);
}
```

### 3. 事务边界在哪

这套手写 JDBC 版本里每个 DAO 方法各自 `getConnection()`，**没有事务** —— `deleteBatch` 删一半失败就是真删了一半。要加事务只有一条路：把 `Connection` 用 `ThreadLocal` 绑到当前线程，Service 开头 `setAutoCommit(false)`、结尾 `commit()`、异常 `rollback()`，DAO 改为取那个共享连接。这正是 Day13 让 `@Transactional` 自动完成的事，**边界永远是 Service 方法**，既不是 DAO 也不是 Servlet。

手写一版的最小形态（理解了它，`@Transactional` 就不再是黑盒）：

```java
// DBUtil 增加两个方法：一个线程一次业务调用共用一个连接
private static final ThreadLocal<Connection> HOLDER = new ThreadLocal<>();

public static Connection currentConnection() throws SQLException {
    Connection conn = HOLDER.get();
    return conn != null ? conn : getConnection();   // 无事务时仍走池
}

// Service 里唯一需要事务的地方：批量删除
public int deleteBatch(Long[] ids) throws SQLException {
    Connection conn = DBUtil.getConnection();
    try {
        conn.setAutoCommit(false);                  // 开事务
        HOLDER.set(conn);                           // 绑到线程，DAO 才拿得到
        int n = userDao.deleteBatch(ids);
        conn.commit();
        return n;
    } catch (SQLException | RuntimeException e) {
        conn.rollback();                            // 失败整体回滚
        throw e;
    } finally {
        HOLDER.remove();                            // 必须清，线程池会复用线程
        conn.setAutoCommit(true);
        conn.close();                               // 归还池
    }
}
```

`HOLDER.remove()` 漏写的后果非常隐蔽：Tomcat 的线程是复用的，下一个请求会拿到上一个请求残留的、已关闭的连接。DAO 里的 `deleteBatch` 也只是一句 `DELETE FROM sys_user WHERE id IN (?,?)`，改从 `DBUtil.currentConnection()` 取连接。

> **💡 深挖：密码存 MD5 为什么不够**
> 三个独立问题叠加：①MD5 的设计目标是快，单卡每秒可算百亿级候选，字典 + 规则爆破在分钟级；②不加盐时相同密码摘要相同，彩虹表（rainbow table，预算好的明文→摘要大表）可直接反查，`123456` 一秒出结果；③本项目的盐是**全局常量**，等于所有用户共用一把盐，攻击者只针对这一个盐重建表，效果与不加盐一样。
> 正确姿势是每用户独立随机盐 + 慢哈希。BCrypt 把算法、代价因子、盐全部编进结果串：`$2a$10$N9qo8uLOickgx2ZMRZoMye…`，校验时函数自己从串里取盐，不需要另存字段。代价因子 10 单次约 100ms —— 登录慢 100ms 用户无感，爆破成本却放大几万倍。
> ```java
> String hash = BCrypt.hashpw(rawPassword, BCrypt.gensalt(10));  // 入库，字段直接给 VARCHAR(100)
> boolean ok  = BCrypt.checkpw(rawPassword, storedHash);          // 校验
> ```

---

## 八、Filter 与 Listener

### 1. EncodingFilter（必须最先执行）

```java
@WebFilter("/*")
public class EncodingFilter implements Filter {
    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        req.setCharacterEncoding("UTF-8");    // 只管请求体，必须在第一次 getParameter 之前
        resp.setCharacterEncoding("UTF-8");   // 只管响应体
        chain.doFilter(req, resp);
    }
}
```

**Filter 的执行顺序 = `web.xml` 里 `<filter-mapping>` 的声明顺序**，与 `<filter>` 的顺序无关；全用 `@WebFilter` 注释时顺序由容器决定（Tomcat 按类名字母序），所以有先后要求就别用注解：

```xml
<!-- 编码必须在最前，否则 AuthFilter 里读参数已经用默认字符集解过了 -->
<filter-mapping><filter-name>encodingFilter</filter-name><url-pattern>/*</url-pattern></filter-mapping>
<filter-mapping><filter-name>authFilter</filter-name><url-pattern>/*</url-pattern></filter-mapping>
```

反过来，`@WebFilter` 与 `web.xml` 混用时，注释声明的 Filter 会被容器再注册一遍 —— 同一个类跑两次，日志里能看到两行 `skip=`。

### 2. AuthFilter

```java
@WebFilter("/*")
public class AuthFilter implements Filter {

    private static final Set<String> EXACT = Set.of("/", "/index.jsp", "/login", "/favicon.ico");
    private static final List<String> PREFIX = List.of("/static/", "/css/", "/js/");

    public void doFilter(ServletRequest req, ServletResponse resp, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest request = (HttpServletRequest) req;
        HttpServletResponse response = (HttpServletResponse) resp;
        String path = request.getRequestURI()
                              .substring(request.getContextPath().length());

        if (EXACT.contains(path) || PREFIX.stream().anyMatch(path::startsWith)) {
            chain.doFilter(req, resp); return;
        }
        HttpSession session = request.getSession(false);   // false：没有就返回 null，不新建
        if (session == null || session.getAttribute("loginUser") == null) {
            response.sendRedirect(request.getContextPath() + "/login");
            return;
        }
        chain.doFilter(req, resp);
    }
}
```

> **💡 深挖：放行名单为什么几乎人人都写漏**
> 原始写法把 `"/"` 放进白名单又用 `startsWith` 判断，`"/users".startsWith("/")` 恒为真 —— **整个拦截器形同虚设，而登录功能照样"正常"**，所以功能测试永远发现不了，上线等于后台裸奔。四种典型漏法：①`equals("/")` 与 `startsWith("/")` 混用，根路径放行变成全局放行；②目录写 `/static` 而不是 `/static/`，`/staticXxx` 也被放行（反向的常见问题是漏写斜杠，CSS 自己被拦，登录页裸排版）；③只在 GET 分支加白名单，漏掉 `/login` 的 POST；④漏掉 `/error`、`/favicon.ico`，表现是"登录页样式全丢 + 无限 302 循环"。
> 自检方法：拦截器里打一行 `log.info("skip={} path={}", hit, path)`，然后**不登录**手打 `/`、`/users`、`/users/list`、`/static/css/style.css`、`/login`、`/error` 六个 URL，日志里应当只剩 `/`、`/login`、`/static/**` 三条。

### 3. OnlineCountListener

```java
@WebListener
public class OnlineCountListener implements HttpSessionListener {
    public void sessionCreated(HttpSessionEvent se) {
        ServletContext ctx = se.getSession().getServletContext();
        synchronized (ctx) {                       // setAttribute 不是原子累加
            Integer n = (Integer) ctx.getAttribute("onlineCount");
            ctx.setAttribute("onlineCount", n == null ? 1 : n + 1);
        }
    }
    // sessionDestroyed 对称减一，且判 n > 0 防负数
}
```

`sessionDestroyed` 只在 `invalidate()` 或超时（`web.xml` 里配 30 分钟）时触发，用户直接关页面不算 —— 所以"在线人数"天生是估算值。

---

## 九、Servlet 层

### 1. LoginServlet

```java
@WebServlet("/login")
public class LoginServlet extends HttpServlet {

    private final UserService userService = new UserService();   // 无状态，可复用

    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.getRequestDispatcher("/WEB-INF/views/login.jsp").forward(req, resp);
    }

    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String username = req.getParameter("username");
        String password = req.getParameter("password");
        try {
            User user = userService.login(username, password);
            if (user == null) {
                req.setAttribute("error", "用户名或密码错误");
                req.setAttribute("username", username);           // 回显用户名，密码绝不回显
                req.getRequestDispatcher("/WEB-INF/views/login.jsp").forward(req, resp);
                return;
            }
            req.getSession().setAttribute("loginUser", user);     // 登录成功才创建 Session
            resp.sendRedirect(req.getContextPath() + "/users");   // 成功跳转用 redirect
        } catch (BusinessException e) {
            req.setAttribute("error", e.getMessage());
            req.getRequestDispatcher("/WEB-INF/views/login.jsp").forward(req, resp);
        } catch (SQLException e) {
            throw new ServletException("登录失败", e);            // 交给 error-page
        }
    }
}
```

口诀：**失败 forward（保住参数和错误信息），成功 redirect（换 URL，F5 不会重发）**。

### 2. UserServlet：一个 Servlet 管所有用户动作

映射 `/users/*`，用 `getPathInfo()` 分发（等价于 `?action=list` 的写法，见深挖）：

```java
@WebServlet("/users/*")
public class UserServlet extends HttpServlet {

    private final UserService userService = new UserService();

    protected void doGet(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String p = req.getPathInfo() == null ? "/list" : req.getPathInfo();
        try {
            switch (p) {
                case "/list"   -> list(req, resp);
                case "/add"    -> form(req, resp, null);
                case "/edit"   -> form(req, resp, parseLong(req.getParameter("id")));
                case "/delete" -> { userService.delete(parseLong(req.getParameter("id")));
                                    resp.sendRedirect(req.getContextPath() + "/users"); }
                default -> resp.sendError(404);
            }
        } catch (SQLException | BusinessException e) {
            throw new ServletException(e);
        }
    }

    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        String p = req.getPathInfo() == null ? "" : req.getPathInfo();
        try {
            switch (p) {
                case "/save"        -> saveOrUpdate(req, resp, false);
                case "/update"      -> saveOrUpdate(req, resp, true);
                case "/batchDelete" -> batchDelete(req, resp);
                default -> resp.sendError(404);
            }
        } catch (SQLException | BusinessException e) {
            throw new ServletException(e);
        }
    }

    private void list(HttpServletRequest req, HttpServletResponse resp)
            throws SQLException, ServletException, IOException {
        int page = parseInt(req.getParameter("page"), 1);
        int size = parseInt(req.getParameter("size"), 10);
        String keyword = req.getParameter("keyword");
        Integer status = parseInteger(req.getParameter("status"));

        req.setAttribute("pageResult", userService.findByPage(keyword, status, page, size));
        req.setAttribute("keyword", keyword);              // 回填搜索框
        req.setAttribute("status", status);                // 下拉框保持选中
        req.getRequestDispatcher("/WEB-INF/views/user-list.jsp").forward(req, resp);
    }

    private void saveOrUpdate(HttpServletRequest req, HttpServletResponse resp, boolean isEdit)
            throws SQLException, ServletException, IOException {
        User user = new User();
        user.setUsername(req.getParameter("username"));
        user.setPassword(req.getParameter("password"));
        user.setNickname(req.getParameter("nickname"));
        user.setAge(parseInteger(req.getParameter("age")));
        user.setEmail(req.getParameter("email"));
        user.setPhone(req.getParameter("phone"));
        user.setStatus(parseInt(req.getParameter("status"), 1));
        if (isEdit) user.setId(parseLong(req.getParameter("id")));
        try {
            if (isEdit) userService.update(user); else userService.save(user);
            resp.sendRedirect(req.getContextPath() + "/users");        // PRG
        } catch (BusinessException e) {
            req.setAttribute("error", e.getMessage());
            req.setAttribute("user", user);                            // 回填，别让用户重填
            req.getRequestDispatcher("/WEB-INF/views/user-form.jsp").forward(req, resp);
        }
    }
    // parseInt/parseInteger/parseLong：空串或格式错返回默认值，从源头掐掉 NumberFormatException
    private static int parseInt(String s, int def) {
        try { return (s == null || s.isBlank()) ? def : Integer.parseInt(s.trim()); }
        catch (NumberFormatException e) { return def; }
    }
    private static Integer parseInteger(String s) {
        try { return (s == null || s.isBlank()) ? null : Integer.valueOf(s.trim()); }
        catch (NumberFormatException e) { return null; }
    }
    private static Long parseLong(String s) {
        try { return (s == null || s.isBlank()) ? null : Long.valueOf(s.trim()); }
        catch (NumberFormatException e) { return null; }
    }
}
```

`parseInt` 一律「容错 + 默认值」，等于给 URL 加了一层护栏：手改 `?page=abc` 不会 500，最多回到第 1 页。但它不能替代业务校验 —— `page=-5` 要通过 `PageResult` 的边界修正处理，不能指望解析函数。

批量删除是唯一"一个请求删多条"的动作：

```java
private void batchDelete(HttpServletRequest req, HttpServletResponse resp)
        throws SQLException, IOException {
    String[] raw = req.getParameterValues("ids");          // 同名多值 → 数组
    if (raw == null || raw.length == 0) {                  // 空选：直接回列表，不报错
        resp.sendRedirect(req.getContextPath() + "/users");
        return;
    }
    Long[] ids = Arrays.stream(raw)
            .filter(s -> s != null && !s.isBlank())
            .map(Long::valueOf)
            .toArray(Long[]::new);
    userService.deleteBatch(ids);
    resp.sendRedirect(req.getContextPath() + "/users");    // PRG
}
```

注意 `req.getParameterValues` 与 `getParameter` 的区别：复选框同名多值时前者才是数组，后者只会返回第一个 —— 用错的表现是"多选只删掉了第一条"。

> **💡 深挖：一个 Servlet 管多动作 vs RESTful**
> 优点很实在：编码、日志、登录校验、异常处理只有一个入口；不用为 8 个动作写 8 个类；URL 短。缺点同样实在：`switch` 越写越长，最后长成 800 行的"上帝 Servlet"；HTTP 方法语义被浪费 —— 查询、删除、批量删除全靠路径区分，缓存、幂等、按方法配权限都没法做；搬到 Spring MVC 后这套写法会退化成一个 `@RequestMapping("/user")` 里塞十个 `if`，跟框架能力对着干。
> RESTful 版：`GET /users`（列表）、`GET /users/{id}`（详情）、`POST /users`（新增）、`PUT /users/{id}`（全量更新）、`PATCH /users/{id}`（改状态）、`DELETE /users/{id}`。"资源 + 方法"两个维度正交，网关和权限都能按方法配；代价是 HTML 表单只支持 GET/POST，得加隐藏域 `_method` + Filter 里 `req.getParameter("_method")` 覆盖，或前端走 `fetch`。教学项目 `action` 分发足够，一旦要对外提供接口就该换。

---

## 十、JSP 视图

### 1. login.jsp（只留关键部分）

```jsp
<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<form action="${pageContext.request.contextPath}/login" method="post">
    <c:if test="${not empty error}"><p class="error">${error}</p></c:if>
    <input type="text"     name="username" value="${username}" required autofocus>
    <input type="password" name="password" required>
    <button type="submit">登录</button>
</form>
```

### 2. user-list.jsp：表格 + 分页

```jsp
<%@ taglib prefix="c" uri="jakarta.tags.core" %>

<!-- 搜索栏：method 必须 get，用 POST 的话刷新就会重复提交 -->
<form action="${pageContext.request.contextPath}/users" method="get">
    <input type="text" name="keyword" value="${keyword}" placeholder="用户名/昵称/邮箱">
    <select name="status">
        <option value="">全部</option>
        <option value="1" ${status == 1 ? 'selected' : ''}>正常</option>
        <option value="0" ${status == 0 ? 'selected' : ''}>禁用</option>
    </select>
    <button type="submit">搜索</button>
</form>

<table>
    <c:choose>
        <c:when test="${empty pageResult.list}">
            <tr><td colspan="8">暂无数据</td></tr>
        </c:when>
        <c:otherwise>
            <c:forEach items="${pageResult.list}" var="u">
                <tr>
                    <td><input type="checkbox" name="ids" value="${u.id}" form="batchForm"></td>
                    <td>${u.id}</td><td>${u.username}</td><td>${u.nickname}</td>
                    <td>${u.age}</td><td>${u.email}</td>
                    <td>${u.status == 1 ? '正常' : '禁用'}</td>
                    <td>${u.createTime}</td>
                </tr>
            </c:forEach>
        </c:otherwise>
    </c:choose>
</table>

<!-- 分页：链接必须带上全部查询条件，否则一翻页搜索条件就丢 -->
<c:if test="${pageResult.totalPages > 0}">
    <span>共 ${pageResult.total} 条 / ${pageResult.totalPages} 页</span>
    <c:if test="${pageResult.hasPrev}">
        <a href="?page=${pageResult.prevPage}&keyword=${keyword}&status=${status}">上一页</a>
    </c:if>
    <c:forEach begin="1" end="${pageResult.totalPages}" var="i">
        <c:choose>
            <c:when test="${i == pageResult.page}"><b>${i}</b></c:when>
            <c:otherwise>
                <a href="?page=${i}&keyword=${keyword}&status=${status}">${i}</a>
            </c:otherwise>
        </c:choose>
    </c:forEach>
    <c:if test="${pageResult.hasNext}">
        <a href="?page=${pageResult.nextPage}&keyword=${keyword}&status=${status}">下一页</a>
    </c:if>
</c:if>
```

批量删除的 `<form id="batchForm" method="post" action=".../users/batchDelete">` 只包一个提交按钮，表格里的复选框用 HTML5 的 `form="batchForm"` 关联，避免 `<form>` 嵌 `<form>`。样式全部丢给 `static/css/style.css`，别在 JSP 里写 CSS。

全选与二次确认是唯一值得留在页面里的脚本：

```html
<script>
  const all = document.getElementById('checkAll');
  const boxes = () => document.querySelectorAll('input[name="ids"]');
  all.addEventListener('change', () => boxes().forEach(b => b.checked = all.checked));

  document.getElementById('batchForm').addEventListener('submit', e => {
    const n = document.querySelectorAll('input[name="ids"]:checked').length;
    if (n === 0) { e.preventDefault(); alert('请先勾选要删除的用户'); return; }
    if (!confirm(`确认删除选中的 ${n} 个用户？`)) e.preventDefault();
  });
</script>
```

注意 `confirm()` 必须在 `submit` 事件里同步调用：写成 `setTimeout` 或 `async` 里等 `await` 之后再 `preventDefault()` 已经来不及，表单早就提交了。

### 3. user-form.jsp：新增/编辑共用

```jsp
<form action="${pageContext.request.contextPath}/users/${empty user.id ? 'save' : 'update'}"
      method="post">
    <c:if test="${not empty user.id}">
        <input type="hidden" name="id" value="${user.id}">
    </c:if>
    <input type="text" name="username" value="${user.username}"
           ${empty user.id ? 'required' : 'readonly'}>
    <c:if test="${empty user.id}">
        <input type="password" name="password" required minlength="6">
    </c:if>
    <input type="text"   name="nickname" value="${user.nickname}">
    <input type="number" name="age"      value="${user.age}" min="1" max="150">
    <input type="email"  name="email"    value="${user.email}">
    <input type="text"   name="phone"    value="${user.phone}">
    <select name="status">
        <option value="1" ${user.status != 0 ? 'selected' : ''}>正常</option>
        <option value="0" ${user.status == 0 ? 'selected' : ''}>禁用</option>
    </select>
    <button type="submit">保存</button>
</form>
```

`readonly` 只挡前端，Service 的 `update` 里同样不能更新 `username` —— HTML 属性不是安全边界。状态下拉用 `!= 0` 而不是 `== 1`，是为了新增时 `status` 为 `null` 也能选中"正常"。

### 4. error.jsp 与 web.xml

```jsp
<%@ page contentType="text/html;charset=UTF-8" isErrorPage="true" %>
<h1>出错了</h1><p>${pageContext.exception.message}</p>
```

```xml
<error-page><error-code>404</error-code><location>/WEB-INF/views/error.jsp</location></error-page>
<error-page><error-code>500</error-code><location>/WEB-INF/views/error.jsp</location></error-page>
<error-page><exception-type>java.lang.Throwable</exception-type>
           <location>/WEB-INF/views/error.jsp</location></error-page>
<session-config><session-timeout>30</session-timeout></session-config>
```

`isErrorPage="true"` 才能用 `pageContext.exception`；生产环境别把 `exception.message` 直接吐给用户（会泄露 SQL、路径、类名），换成一个错误编号 + 服务端日志。

> **💡 深挖：表单重复提交与 PRG**
> 三个来源要分开治：①**刷新重发** —— 浏览器对 POST 结果按 F5 会重发最后一次请求，`save` 就插两条；②**双击提交** —— 按钮点两下，两个请求几乎同时到达；③**后退再提交 / 网络重试**。
> PRG（Post/Redirect/Get）解决①③：POST 处理完 `sendRedirect` 到一个 GET 地址，地址栏换成 GET，F5 只是重新 GET。本项目所有写操作都按 PRG 写（`resp.sendRedirect(ctx + "/users")`），这是最便宜也最该先做的一步。
> ② 要靠幂等令牌：提交前把 `UUID` 同时放进 Session 和表单隐藏域，处理时 `session.removeAttribute(token)`，取不到就拒绝 —— `remove` 是原子的，天然抗并发。重定向后要显示一次性提示就用 flash 消息：`msg` 暂存 Session，JSP 显示后立刻删除，否则提示会一直挂在页面上。

---

## 十一、跑通与验收

| 步骤 | 动作 | 期望 |
|---|---|---|
| 1 | 执行建表 SQL | `sys_user` 存在，`admin` 可查 |
| 2 | 改 `db.properties` | 用户名/密码/端口与本机一致 |
| 3 | 打包 | `mvn clean package` 生成 `target/user-management.war` |
| 4 | 部署 | Tomcat 10.1 部署 war（或 IDEA 配 war exploded） |
| 5 | 访问 | `http://localhost:8080/user-management/` |

| # | 验收项 | 判断标准 |
|---|---|---|
| 1 | 未登录拦截 | 直接访问 `/users` → 302 到 `/login` |
| 2 | 登录失败 | 提示"用户名或密码错误"，用户名回显、密码不回显 |
| 3 | 登录成功 | 跳到列表，页头显示昵称 |
| 4 | 分页 | 点第 2 页数据变化，搜索条件仍在 URL 里 |
| 5 | 搜索 | 用户名/昵称/邮箱模糊匹配 + 状态筛选 |
| 6 | 新增 | 重名报错并回填；库里密码是 32 位摘要 |
| 7 | 编辑 | 数据回显，用户名只读 |
| 8 | 删除 | 二次确认；`admin` 删不掉 |
| 9 | 批量删除 | 全选后一次删多条，空选不报错 |
| 10 | 在线人数 | 两个浏览器各登录一次，计数 +2，退出 -1 |
| 11 | 中文 | 新增含中文的昵称，列表不乱码 |
| 12 | SQL 注入 | 用户名输 `' OR '1'='1` 登录失败 |
| 13 | 刷新 | 新增成功后按 F5，不重复插入 |

---

## 十二、常见坑与排错

| 现象 | 根因 | 排查/修复 |
|---|---|---|
| 未登录也能进列表页 | 白名单含 `"/"` 且用 `startsWith`，恒命中 | 精确路径用 `equals`，目录用 `startsWith("/static/")`；不登录手打 6 个 URL 验证 |
| 登录页样式全丢 / 无限 302 循环 | `/static/css/*` 没放行，CSS 请求被重定向到登录页 | 白名单加 `/static/`；看 Network 面板里 `style.css` 的状态码 |
| `jakarta.servlet.ServletException: 无法在响应已提交后转发` | 先 `resp.getWriter().print()` 或先 `sendRedirect` 又去 `forward` | 一个请求只能二选一：forward 或 redirect |
| 创建时间列空白或抛 `ELException` | `<fmt:formatDate>` 只吃 `java.util.Date`，`LocalDateTime` 不行 | 直接 `${u.createTime}`，或实体提供格式化好的 `getCreateTimeStr()` |
| POST 中文乱码，GET 正常 | Filter 在 `getParameter` 之后才设编码，或 Filter 顺序不定 | 编码 Filter 必须最靠前；有顺序要求就写 `web.xml` 的 `<filter-mapping>` 顺序，别靠注解 |
| `程序包 jakarta.servlet 不存在` / `Cannot resolve symbol 'servlet'` | Tomcat 9 及以下是 `javax.*`，依赖与容器不匹配 | 统一 Tomcat 10.1 + `jakarta.servlet-api:6.0.0` |
| 页面出现 `${…}` 原样文本 | 缺 JSTL，或 `web.xml` 版本过低（`web-app 2.3` 直接关掉 EL） | 补 JSTL 实现依赖；`web.xml` 用 6.0 的 `jakartaee` 命名空间 |
| `JSTL 标签不识别` / `绝对 URI 无法解析` | 用了 `http://java.sun.com/jsp/jstl/core`（1.x）配 jakarta 3.0 | uri 改 `jakarta.tags.core` / `jakarta.tags.fmt` |
| `Access denied for user 'root'@'localhost' (using password: YES)` | `db.properties` 密码或端口错 | 命令行先 `mysql -uroot -p` 验证，再改配置 |
| `Public Key Retrieval is not allowed` | MySQL 8 默认 `caching_sha2_password`，URL 缺参数 | URL 加 `allowPublicKeyRetrieval=true&useSSL=false` |
| `HikariPool-1 - Connection is not available, request timed out` | DAO 里 `Connection` 没关，池被借空 | 所有 `Connection/PreparedStatement/ResultSet` 一律 try-with-resources |
| 翻到第 2 页搜索条件丢失 | 分页链接只带了 `page` | 链接拼上 `keyword`、`status` 全部条件 |
| 点删除链接被预加载策略误删 | 删除用 `<a href>` + GET，没有幂等语义 | 删除改 POST；GET 只用于查询 |
| 批量删除抛 `NumberFormatException` | `ids` 里有空串或非数字 | 先 `filter(s -> s != null && !s.isBlank())` 再 `map` |
| `Unknown column 'createTime' in 'field list'` | 实体字段与列名不一致，`mapRow` 按驼峰取值 | `mapRow` 里一律用真实列名 `create_time` |

---

## 十三、小结

### 一句话记住

- Filter 管横切（编码/登录/日志），Servlet 管调度，Service 管规则与事务，DAO 只管 SQL。
- 失败 forward、成功 redirect；所有写操作一律 PRG。
- 视图放 `WEB-INF`，页面里所有路径都带 `contextPath`。
- `PreparedStatement` 是防注入的底线，唯一索引是并发的底线。
- 密码存"每用户随机盐 + 慢哈希"，MD5 加不加盐都不合格。

### 高频面试题

1. **转发和重定向在这个项目里分别用在哪？** 登录失败、校验失败用 forward（同一请求，能带 `request` 属性和表单值）；登录成功、增删改成功用 redirect（换 URL，避免 F5 重发）。
2. **为什么 DAO 层不能写业务判断？** 业务规则会变（比如"管理员不可删"），写进 SQL 后换库换框架就要重写；DAO 保持纯 SQL 映射才能被 MyBatis 直接替换。
3. **`AuthFilter` 怎么保证不放漏？** 精确路径 `equals`、目录用带斜杠的 `startsWith` 前缀；不登录手打全部 URL 自测；拦截器里打 hit 日志。
4. **登录为什么用 `getSession(false)`？** 拦截器不能为未登录用户创建 Session，否则每个爬虫请求都生成会话，内存和在线人数都会失真。
5. **手写 JDBC 项目的事务该加在哪？** Service 方法上，用 `ThreadLocal` 让一次业务调用共享一个 `Connection`；DAO 只执行 SQL，不提交。
6. **密码用 MD5 加盐够吗？** 不够。全局固定盐等效于不加盐；要用每用户随机盐 + 慢哈希（BCrypt/PBKDF2/Argon2），用代价因子抬高爆破成本。
7. **分页的两条 SQL 怎么保证一致？** 条件拼接封装成同一个方法（`buildCondition`），`count` 与 `select` 都调它；只改一处就会出现"总页数对不上、翻页点不动"。
8. **JSP 放在 `WEB-INF` 下怎么访问？** 只能经 Servlet `forward`；这样所有入口都过了 Filter 与参数校验，也避免用户直接访问带 SQL 逻辑的页面。

### 明日衔接

Day8 把这份单模块工程按 `web → service → dao → common` 拆成 Maven 多模块，顺便把"事务边界、接口与实现、统一返回"这些今天靠人肉守的规矩，变成工程结构上的约束。
