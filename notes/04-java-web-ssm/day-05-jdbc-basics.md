# Day 5：JDBC 基础

> 主线：14 天的第 5 天 —— Servlet 收到的参数要真正落进 MySQL，本篇就是「Java 代码 → 数据库」这一段。上一篇 Day4 JSP 与 EL/JSTL，下一篇 Day6 MySQL 基础。
> 本篇解决：跑通 JDBC 六步、用 `PreparedStatement` 写 CRUD、配好 HikariCP、封装 `DBUtil` 与事务模板。

## 一、JDBC 概述

### 1. 定位

JDBC（Java Database Connectivity）是 JDK 自带的一套**接口规范**（`java.sql` 包），各数据库厂商提供实现（驱动 jar）。换库只换驱动与 URL，业务代码不动；它也是 MyBatis / Hibernate 的底座——`#{}` 最终仍然走 `PreparedStatement`。

| 接口/类 | 作用 | 最常用方法 |
|---|---|---|
| `DriverManager` | 管理驱动、创建连接 | `getConnection(url, user, pwd)` |
| `Connection` | 一个数据库会话 | `prepareStatement` / `setAutoCommit` / `commit` / `rollback` |
| `Statement` | 执行静态 SQL 文本 | `executeQuery` / `executeUpdate` |
| `PreparedStatement` | 执行带 `?` 占位的 SQL | `setXxx` / `executeUpdate` / `getGeneratedKeys` |
| `ResultSet` | 查询结果游标 | `next` / `getXxx` / `getObject` |
| `DataSource` | 连接池抽象 | `getConnection` |
| `SQLException` | 受检异常 | `getErrorCode` / `getSQLState` |

### 2. 依赖与 URL（本项目 MySQL 8.0.46、JDK 17+（实测 JDK 21））

```xml
<dependency>
    <groupId>com.mysql</groupId>
    <artifactId>mysql-connector-j</artifactId>
    <version>8.3.0</version>
</dependency>
```

> 8.x 坐标是 `com.mysql:mysql-connector-j`（老坐标 `mysql:mysql-connector-java` 停在 8.0.33）；驱动类 `com.mysql.cj.jdbc.Driver`，写成 `com.mysql.jdbc.Driver` 会直接 `ClassNotFoundException`。

```bash
jdbc:mysql://localhost:3306/mydb?serverTimezone=Asia/Shanghai&characterEncoding=utf8&sslMode=DISABLED&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true
```

| 参数 | 取值 | 为什么必须写 |
|---|---|---|
| `serverTimezone` | `Asia/Shanghai` | 服务端时区是 `CST` 这类有歧义的值时，8.0 驱动直接抛 `The server time zone value ... is unrecognized`；显式指定最稳 |
| `characterEncoding` | `utf8` | 驱动按 UTF-8 编解码，8.0 起会协商到服务端 `utf8mb4`；不写时中文在 `WIN1252` 环境下会乱码 |
| `sslMode` | `DISABLED` | 本地没配证书；8.0.13 起用 `sslMode` 取代 `useSSL=false`（`useSSL` 仍兼容但已废弃） |
| `allowPublicKeyRetrieval` | `true` | 8.0 默认认证插件是 `caching_sha2_password`，非 SSL 且认证缓存未命中时要取服务端 RSA 公钥，否则报 `Public Key Retrieval is not allowed` |
| `rewriteBatchedStatements` | `true` | 让 `addBatch` 的 N 条 INSERT 在协议层合并成一条多值 INSERT，批量写入提速常在 10 倍量级 |
| `useServerPrepStmts` | `true` | 打开服务端预编译（四、深挖里解释它到底改变了什么），默认 false |

## 二、六步流程

```java
// 1. 加载驱动：JDBC 4 之后靠 SPI（META-INF/services/java.sql.Driver）自动注册，可省略
Class.forName("com.mysql.cj.jdbc.Driver");

// 2. 获取连接
String url = "jdbc:mysql://localhost:3306/mydb?serverTimezone=Asia/Shanghai&characterEncoding=utf8"
           + "&sslMode=DISABLED&allowPublicKeyRetrieval=true";
Connection conn = DriverManager.getConnection(url, "root", "123456");

// 3. 创建 PreparedStatement 并赋值（下标从 1 开始）
String sql = "SELECT id, name, age FROM user WHERE age > ?";
PreparedStatement ps = conn.prepareStatement(sql);
ps.setInt(1, 18);

// 4. 执行：查询用 executeQuery，增删改用 executeUpdate（返回影响行数）
ResultSet rs = ps.executeQuery();

// 5. 处理结果
while (rs.next()) {
    System.out.println(rs.getLong("id") + " - " + rs.getString("name"));
}

// 6. 释放资源，后开先关
rs.close();
ps.close();
conn.close();
```

### 用 try-with-resources 收口

```java
String sql = "SELECT id, name, age, email FROM user WHERE age > ?";
try (Connection conn = DBUtil.getConnection();
     PreparedStatement ps = conn.prepareStatement(sql)) {
    ps.setInt(1, 18);
    try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
            // 映射成对象，别把 ResultSet 往外传
        }
    }
} catch (SQLException e) {
    throw new RuntimeException("查询用户失败", e);   // 受检异常转运行时，交给上层
}
```

> **💡 深挖：`try-with-resources` 的关闭顺序，以及 `ResultSet` 为什么必须跟着 `Statement` 关**
> 多个资源写进同一个 `try(...)`，按**声明的逆序**关闭：`conn, ps, rs` → 先 `rs.close()`、再 `ps.close()`、最后 `conn.close()`；每个 `close()` 各自独立，前一个抛异常不影响后面继续关（被压进 `addSuppressed`）。
> `ResultSet` 不是独立资源，它只是 `Statement` 上的一个游标：`Statement.close()` 会连带关掉它当前的 `ResultSet`，`Connection.close()` 又会连带关掉它建过的所有 `Statement`。所以"最少要关的是 Connection"，显式声明 `rs` 只是让它更早释放游标占的内存。
> 最经典的翻车：方法里 `return rs;`，出方法时 `try` 已经把 `conn` 关了 → 调用方一读就 `Operation not allowed after ResultSet closed`。正确做法是**在方法内部用 `mapRow` 把行转成对象再返回**。

## 三、CRUD：一张表跑通增删改查

### 1. 建表与实体（后续章节引用，不再重复贴）

```sql
CREATE TABLE `user` (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    name        VARCHAR(50) NOT NULL,
    age         INT,
    email       VARCHAR(100) UNIQUE,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

```java
public class User {
    private Long id;
    private String name;
    private Integer age;
    private String email;
    private LocalDateTime createTime;
    // 省略无参构造、getter/setter、toString
}
```

### 2. 新增：拿回自增主键

```java
public Long insert(User u) throws SQLException {
    String sql = "INSERT INTO user(name, age, email) VALUES(?, ?, ?)";
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
        ps.setString(1, u.getName());
        ps.setInt(2, u.getAge());
        ps.setString(3, u.getEmail());
        if (ps.executeUpdate() == 0) return null;
        try (ResultSet keys = ps.getGeneratedKeys()) {   // 返回的是 ResultSet，不是一个 long
            return keys.next() ? keys.getLong(1) : null;
        }
    }
}
```

### 3. 查单条 / 改 / 删（结构同构，各 5 行）

```java
public User findById(Long id) throws SQLException {
    String sql = "SELECT id, name, age, email, create_time FROM user WHERE id = ?";
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql)) {
        ps.setLong(1, id);
        try (ResultSet rs = ps.executeQuery()) {
            return rs.next() ? mapRow(rs) : null;
        }
    }
}

public int update(User u) throws SQLException {   // UPDATE user SET name=?,age=?,email=? WHERE id=?
    // setXxx 按 1..4 顺序赋值，return ps.executeUpdate();
}

public int delete(Long id) throws SQLException {  // DELETE FROM user WHERE id=?
    // 同上
}
```

### 4. 分页与动态条件

```java
/** 分页：page 从 1 开始 */
public List<User> findByPage(int page, int size) throws SQLException {
    String sql = "SELECT id, name, age, email, create_time FROM user ORDER BY id LIMIT ? OFFSET ?";
    List<User> list = new ArrayList<>();
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql)) {
        ps.setInt(1, size);
        ps.setInt(2, (page - 1) * size);     // MySQL 的 PreparedStatement 支持 LIMIT ? OFFSET ?
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) list.add(mapRow(rs));
        }
    }
    return list;
}

/** 动态条件：SQL 结构可变，参数值仍走 ? */
public List<User> search(String name, Integer minAge, Integer maxAge) throws SQLException {
    StringBuilder sql = new StringBuilder(
            "SELECT id, name, age, email, create_time FROM user WHERE 1=1");
    List<Object> params = new ArrayList<>();
    if (name != null && !name.isEmpty()) { sql.append(" AND name LIKE ?"); params.add("%" + name + "%"); }
    if (minAge != null)                  { sql.append(" AND age >= ?");   params.add(minAge); }
    if (maxAge != null)                  { sql.append(" AND age <= ?");   params.add(maxAge); }
    sql.append(" ORDER BY id");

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

private User mapRow(ResultSet rs) throws SQLException {
    User u = new User();
    u.setId(rs.getLong("id"));
    u.setName(rs.getString("name"));
    u.setAge(rs.getInt("age"));
    u.setEmail(rs.getString("email"));
    u.setCreateTime(rs.getObject("create_time", LocalDateTime.class));  // Connector/J 8 直接支持
    return u;
}
```

> `WHERE 1=1` 只是免去判断"第一个条件要不要加 AND"，没有性能问题；不喜欢可以改成 `List<String> conds` + `String.join(" AND ")`。

### 5. 批量插入

```java
public int batchInsert(List<User> users) throws SQLException {
    String sql = "INSERT INTO user(name, age, email) VALUES(?, ?, ?)";
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql)) {
        for (User u : users) {
            ps.setString(1, u.getName());
            ps.setInt(2, u.getAge());
            ps.setString(3, u.getEmail());
            ps.addBatch();
        }
        return ps.executeBatch().length;
    }
}
```

> 批量不自动带事务：`executeBatch` 每条仍是独立提交（开了 `rewriteBatchedStatements=true` 才合并成一条多值 INSERT）。要"要么全成功"，外面套第六章的事务模板。

## 四、SQL 注入与 PreparedStatement

### 1. 拼接字符串的写法

```java
// 危险写法：用户输入直接进 SQL 文本
String sql = "SELECT * FROM user WHERE username = '" + username
           + "' AND password = '" + password + "'";
Statement stmt = conn.createStatement();
ResultSet rs = stmt.executeQuery(sql);
```

> **💡 深挖：`' OR '1'='1` 是怎么把 `Statement` 击穿的**
> 用户输入 `username=admin`、`password=' OR '1'='1`，拼完的 SQL 文本长这样（引号恰好配平，语法完全合法）：
> ```sql
> SELECT * FROM user WHERE username = 'admin' AND password = '' OR '1'='1'
> ```
> MySQL 的优先级是 `AND` 高于 `OR`，上式等价于 `(username='admin' AND password='') OR ('1'='1')`；后半段恒真 → `WHERE` 对全表成立 → `rs.next()` 为 `true`，任何密码都能登录。
> 更狠的变体 `' OR 1=1 -- `（MySQL 里 `--` 后面**必须**跟一个空格）直接把后半句注释掉：
> ```sql
> SELECT * FROM user WHERE username = 'admin' AND password = '' OR 1=1 -- '
> ```
> 想靠"过滤单引号"堵漏是徒劳的：反斜杠转义、GBK 宽字节（`%bf%27`）、数值型字段、`ORDER BY` / `LIMIT` 注入都能绕过。唯一稳的解法是**让用户输入永远不进入 SQL 文本**。

### 2. 参数化写法

```java
String sql = "SELECT * FROM user WHERE username = ? AND password = ?";
try (Connection conn = DBUtil.getConnection();
     PreparedStatement ps = conn.prepareStatement(sql)) {
    ps.setString(1, username);
    ps.setString(2, password);
    try (ResultSet rs = ps.executeQuery()) {
        return rs.next();
    }
}
```

> **💡 深挖：`PreparedStatement` 在 MySQL 上到底预编译了什么**
> - **默认 `useServerPrepStmts=false`**：所谓"预编译"其实发生在**客户端**。驱动把 `?` 替换成按类型转义后的字面量，再用 `COM_QUERY` 发过去——服务端每次都要重新解析整条 SQL，既没有服务端预编译，也没有服务端语句缓存。这个模式下挡住注入的是驱动的转义逻辑（转义用的字符集与 `characterEncoding` 一致，所以那个参数不能乱写）。
> - **`useServerPrepStmts=true`**：走两段协议。`COM_STMT_PREPARE` 把只含 `?` 的 SQL 发给服务端解析一次，拿回 stmt id 与每个参数的类型；`COM_STMT_EXECUTE` 再把参数值按**二进制类型化字段**逐个下发。此时参数值根本不进入 SQL 文本解析器——这才是"参数化防注入"的本质：**不是把引号转义得更努力，而是值和 SQL 走的是两条物理上不同的通道**。
> - 开了服务端预编译还得配 `cachePrepStmts=true`（默认 false），否则每条 SQL 仍是 prepare → execute → close 三次往返，可能比不预编译更慢。常用组合：`useServerPrepStmts=true&cachePrepStmts=true&prepStmtCacheSize=250&prepStmtCacheSqlLimit=2048`。
> - 注意：MyBatis 的 `${}`、手写 `StringBuilder` 拼接都会绕开这一层——参数化只保护 `?`。

### 3. 对比与限制

| 维度 | `Statement` | `PreparedStatement` |
|---|---|---|
| 注入 | 拼串，可被击穿 | 参数不进 SQL 文本，结构不可改 |
| 执行 | 每次重新解析 | 服务端预编译可复用执行计划（需配置） |
| 参数 | 手写引号与日期格式 | `setXxx` 按类型绑定 |
| 可读性 | 引号地狱 | 与 SQL 形态一致 |
| 结论 | 只用于无参数的 DDL | 默认选它 |

**不能占位的地方**：表名、列名、`ORDER BY` 的字段名、`ASC/DESC` 都只能用字符串拼——因为它们在**解析期**就要确定，不是"值"。这类参数必须走白名单：

```java
private static final Set<String> SORTABLE = Set.of("id", "age", "create_time");
if (!SORTABLE.contains(sortBy)) throw new IllegalArgumentException("非法排序字段");
String sql = "SELECT * FROM user ORDER BY " + sortBy + " DESC";
```

## 五、连接池

### 1. 为什么需要

连接池做三件事：启动时先建好 N 个连接；`getConnection()` 从池里取（微秒级）；`close()` 是**归还**而不是断开。收益是省掉建连开销，并把并发连接数关在笼子里保护数据库。

> **💡 深挖：`DriverManager.getConnection()` 到真正建连，中间发生了什么**
> 1. `DriverManager` 从 SPI 注册表里挑一个接受该 URL 的 `Driver`（这就是 JDBC 4 之后 `Class.forName` 可省的原因）；`NonRegisteringDriver.connect()` 解析 URL 拿到 host/port/库名/参数，交给 `ConnectionImpl.getInstance()`。
> 2. **TCP 三次握手**：`new Socket()` 连 `127.0.0.1:3306`。连本机也躲不掉，跨机房这里就是 1 个 RTT。
> 3. **MySQL 握手 + 认证**：服务端先发 `Initial Handshake`（协议版本、connection id、20 字节 salt、能力位），客户端回 `HandshakeResponse`（用户名、按认证插件算出的密文、字符集、要选的库）。8.0 默认插件 `caching_sha2_password`，在非 SSL 且认证缓存未命中时还要走一轮 RSA 公钥交换（`allowPublicKeyRetrieval=true` 才允许）——**额外 1~2 个 RTT**。
> 4. **会话初始化**：`SET NAMES`、`SET autocommit`、时区与 `sql_mode` 同步等若干条语句，最后服务端回 OK 包。
> 一次冷连接常见 20~100ms。连接池把这 4 步在启动时做一次，之后 `getConnection()` 只是从 `ConcurrentBag` 里捞一个 `PoolEntry`。**所以"连接池快"= 省掉 TCP + 认证 + 会话初始化这三份开销，跟 SQL 本身快慢无关**——这也解释了为什么在池里跑一条 1ms 的 SQL，新建连接却要 30ms。

### 2. HikariCP 配置

```xml
<dependency>
    <groupId>com.zaxxer</groupId>
    <artifactId>HikariCP</artifactId>
    <version>5.1.0</version>          <!-- 5.x 需要 JDK 11+；JDK 8 只能用 4.0.3 -->
</dependency>
```

```java
HikariConfig config = new HikariConfig();
config.setJdbcUrl("jdbc:mysql://localhost:3306/mydb?serverTimezone=Asia/Shanghai"
        + "&characterEncoding=utf8&sslMode=DISABLED&allowPublicKeyRetrieval=true"
        + "&rewriteBatchedStatements=true");
config.setUsername("root");
config.setPassword("123456");
config.setMaximumPoolSize(10);
config.setMinimumIdle(10);          // 与 maximumPoolSize 相同 = 固定池大小
config.setConnectionTimeout(3000);  // 拿不到连接最多等 3s，别用默认 30s
config.setIdleTimeout(600000);
config.setMaxLifetime(1740000);     // 29 分钟，比 MySQL wait_timeout 短一截
config.setLeakDetectionThreshold(20000);
HikariDataSource ds = new HikariDataSource(config);
```

### 3. 参数取值与连接泄漏排查

| 参数 | 默认 | 建议 | 说明 |
|---|---|---|---|
| `maximumPoolSize` | 10 | `CPU 核数 × 2 + 有效磁盘数`，通常 5~15 | 不是越大越好：池越大，数据库侧上下文切换与锁竞争越重 |
| `minimumIdle` | 等于最大值 | 与最大值相同 | Hikari 建议固定池大小，避免连接反复创建销毁 |
| `connectionTimeout` | 30000ms | 2000~5000ms | 拿不到连接的最长等待，快速失败优于把请求拖死 |
| `idleTimeout` | 600000ms | 10~30 分钟 | 只在 `minimumIdle < maximumPoolSize` 时生效 |
| `maxLifetime` | 1800000ms | 比 `wait_timeout`、LB 空闲断连短 30s 以上 | 超时连接被"退休"，避免拿到服务端已单方关闭的连接 |

> **💡 深挖：`HikariPool-1 - Connection is not available, request timed out after 3000ms` 怎么查**
> 这条异常的语义只有一种：`connectionTimeout` 内没从池里借到连接。两个方向，先分清再动手：
> - **借了没还**（泄漏）：开 `leakDetectionThreshold(20000)`，超时未归还的连接会打印带**借用点堆栈**的日志 `Connection leak detection triggered for ...`，顺栈找哪一层没关。**调大池子只会把泄漏藏得更久，30 分钟后一起爆。**
> - **真不够用**：看池的 stats 日志 `total=10, active=10, idle=0, waiting=17`，`active` 打满且 `waiting` 持续增长才是容量问题；此时先用 `SHOW FULL PROCESSLIST` 看有没有慢 SQL 占着连接，再考虑扩池。
> - 还有一个隐蔽原因：事务里做 HTTP 调用、发消息、睡循环，连接被长事务一直持有，池再大也没用——事务边界要尽量短。

### 4. Druid（需要监控时用）

```java
DruidDataSource ds = new DruidDataSource();
ds.setUrl(URL);
ds.setUsername("root");
ds.setPassword("123456");
ds.setInitialSize(5);
ds.setMaxActive(10);      // 注意 Druid 叫 maxActive，不叫 maximumPoolSize
ds.setMinIdle(5);
ds.setMaxWait(3000);
```

选型：默认 HikariCP（Spring Boot 默认、代码最少、最快）；需要 SQL 监控面板、SQL 防火墙、慢 SQL 统计时换 Druid。

## 六、事务

### 1. 手写事务模板

```java
public void transfer(Long fromId, Long toId, BigDecimal amount) throws SQLException {
    Connection conn = DBUtil.getConnection();
    try {
        conn.setAutoCommit(false);                     // ① 关闭自动提交 = 开启事务
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE account SET balance = balance - ? WHERE id = ?")) {
            ps.setBigDecimal(1, amount);
            ps.setLong(2, fromId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE account SET balance = balance + ? WHERE id = ?")) {
            ps.setBigDecimal(1, amount);
            ps.setLong(2, toId);
            ps.executeUpdate();
        }
        conn.commit();                                 // ② 提交
    } catch (SQLException e) {
        conn.rollback();                               // ③ 任何一步失败整体回滚
        throw e;
    } finally {
        conn.setAutoCommit(true);                      // ④ 恢复默认，否则污染下一个使用者
        conn.close();                                  // 归还给池
    }
}
```

> **💡 深挖：事务没提交就把连接还给池，会发生什么**
> HikariCP 的 `ProxyConnection.close()` 里判断 `isCommitStateDirty && !isAutoCommit`，成立就先 `delegate.rollback()`，然后重置 `autoCommit`、清 warning、`recycle()` 回池。
> 于是"忘记 `commit()`"的现场是：**每条 SQL 都执行成功、一行异常都没有、库里就是没数据**——归还那一刻被静默回滚了。这类 bug 光看日志永远找不到。
> 三个连带结论：
> - `setAutoCommit(false)` 之后，`try { commit(); } catch { rollback(); } finally { setAutoCommit(true); }` 三步一个都不能少。
> - **`conn.setAutoCommit(true)` 会隐式提交**尚未提交的事务（JDBC 规范如此，MySQL 驱动照做），所以它只能放在事务已结束之后，绝不能当"清理动作"用。
> - 事务里的所有 SQL 必须跑在**同一个 `Connection`** 上。DAO 每次 `DBUtil.getConnection()` 拿到的可能是不同连接，事务就形同虚设——这是第七章 `ThreadLocal` 的用途。

## 七、封装 DBUtil

### 1. 配置与静态块

```properties
# src/main/resources/db.properties
jdbc.url=jdbc:mysql://localhost:3306/mydb?serverTimezone=Asia/Shanghai&characterEncoding=utf8&sslMode=DISABLED&allowPublicKeyRetrieval=true&rewriteBatchedStatements=true
jdbc.username=root
jdbc.password=123456
jdbc.maxPoolSize=10
```

```java
public final class DBUtil {

    private static final HikariDataSource DS;

    static {                                     // 类加载时执行一次，失败即 ExceptionInInitializerError
        try (InputStream is = DBUtil.class.getClassLoader()
                .getResourceAsStream("db.properties")) {
            Properties p = new Properties();
            p.load(Objects.requireNonNull(is, "db.properties 未找到，确认在 src/main/resources 下"));
            HikariConfig c = new HikariConfig();
            c.setJdbcUrl(p.getProperty("jdbc.url"));
            c.setUsername(p.getProperty("jdbc.username"));
            c.setPassword(p.getProperty("jdbc.password"));
            c.setMaximumPoolSize(Integer.parseInt(p.getProperty("jdbc.maxPoolSize", "10")));
            c.setMinimumIdle(c.getMaximumPoolSize());
            c.setConnectionTimeout(3000);
            c.setMaxLifetime(1740000);
            c.setLeakDetectionThreshold(20000);
            DS = new HikariDataSource(c);
        } catch (IOException e) {
            throw new ExceptionInInitializerError("加载数据库配置失败：" + e.getMessage());
        }
    }

    private DBUtil() {}

    public static Connection getConnection() throws SQLException {
        return DS.getConnection();
    }

    public static void close() {                 // 只在应用关闭时调用
        if (!DS.isClosed()) DS.close();
    }
}
```

### 2. 通用查询/更新

```java
public static int update(String sql, Object... params) throws SQLException {
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql)) {
        bind(ps, params);
        return ps.executeUpdate();
    }
}

public static List<Map<String, Object>> query(String sql, Object... params) throws SQLException {
    List<Map<String, Object>> rows = new ArrayList<>();
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql)) {
        bind(ps, params);
        try (ResultSet rs = ps.executeQuery()) {
            ResultSetMetaData meta = rs.getMetaData();
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                for (int i = 1; i <= meta.getColumnCount(); i++) {
                    row.put(meta.getColumnLabel(i), rs.getObject(i));
                }
                rows.add(row);
            }
        }
    }
    return rows;
}

private static void bind(PreparedStatement ps, Object... params) throws SQLException {
    if (params != null) for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
}
```

> 这就是 Spring `JdbcTemplate` 的雏形。它同时暴露了 JDBC 的两个痛点：SQL 与 Java 混在一起、结果映射全手写——Day9 的 MyBatis 正是来解决这两件事的。

### 3. `ThreadLocal` 把事务连接绑定到当前线程

```java
public final class TxManager {

    private static final ThreadLocal<Connection> HOLDER = new ThreadLocal<>();

    /** DAO 统一从这里取连接：事务内拿到同一个连接，事务外等价于普通取连接 */
    public static Connection getConnection() throws SQLException {
        Connection conn = HOLDER.get();
        return conn != null ? conn : DBUtil.getConnection();
    }

    public static void begin() throws SQLException {
        Connection conn = DBUtil.getConnection();
        conn.setAutoCommit(false);
        HOLDER.set(conn);
    }

    public static void commit() throws SQLException {
        Connection conn = HOLDER.get();
        try {
            if (conn != null) conn.commit();
        } finally {
            release(conn);
        }
    }

    public static void rollback() {
        Connection conn = HOLDER.get();
        try {
            if (conn != null) conn.rollback();
        } catch (SQLException ignored) {
        } finally {
            release(conn);
        }
    }

    private static void release(Connection conn) {
        HOLDER.remove();                       // 必须先 remove，否则线程池复用线程会串连接
        if (conn != null) {
            try {
                conn.setAutoCommit(true);      // 事务已结束，此时重置不会隐式提交
                conn.close();                  // 归还池
            } catch (SQLException ignored) {
            }
        }
    }
}
```

Service 层写法：

```java
try {
    TxManager.begin();
    accountDao.deduct(fromId, amount);     // 内部用 TxManager.getConnection()
    accountDao.add(toId, amount);
    TxManager.commit();
} catch (Exception e) {
    TxManager.rollback();
    throw e;
}
```

> 为什么用 `ThreadLocal`：JDBC 连接没有"隐式上下文"，事务原子性依赖**同一条连接**；而 Web 应用里一次请求跑在一个线程上，`ThreadLocal` 恰好提供了"线程即事务边界"的绑定。Spring 的 `DataSourceUtils` + `TransactionSynchronizationManager` 就是这套思路的工业版。用线程池时**必须在 finally 里 `remove()`**，否则下一个请求会拿到上一个事务的连接。

## 八、常见坑与排错

| 现象 | 根因 | 排查 / 修复 |
|---|---|---|
| `java.sql.SQLException: No suitable driver found for jdbc:mysql://...` | URL 前缀写错，或驱动 jar 不在 classpath | 确认以 `jdbc:mysql://` 开头；Maven 项目看 `target/classes` 同级有没有 `mysql-connector-j-*.jar` |
| `Communications link failure` | 服务端没起、端口不通，或连接已被 `wait_timeout` 断开 | `telnet 127.0.0.1 3306`；`maxLifetime` 设得比 `wait_timeout` 短 |
| `Access denied for user 'root'@'localhost' (using password: YES)` | 密码错，或该用户没有 `localhost` 授权 | 命令行 `mysql -uroot -p` 验证；`SELECT user,host FROM mysql.user` |
| `Public Key Retrieval is not allowed` | 8.0 的 `caching_sha2_password` 在非 SSL 下需要取公钥 | URL 加 `allowPublicKeyRetrieval=true`（或改 `sslMode=REQUIRED`） |
| `The server time zone value '?D1ú±ê×?ê±??' is unrecognized` | 没指定时区 | URL 加 `serverTimezone=Asia/Shanghai` |
| 中文变 `???` | 连接字符集不对 | URL 加 `characterEncoding=utf8`；再查 `SHOW VARIABLES LIKE 'character_set_client'` 应为 `utf8mb4` |
| `Operation not allowed after ResultSet closed` | 方法已关闭连接却把 `ResultSet` 返回出去 | 在方法内 `mapRow` 转成对象再返回 |
| `HikariPool-1 - Connection is not available, request timed out after 3000ms` | 连接泄漏或池太小 | 开 `leakDetectionThreshold` 看借用点堆栈；再看 `active` 是否长期打满 |
| SQL 全成功但库里没数据 | `setAutoCommit(false)` 后忘了 `commit`，归还池时被静默回滚 | 事务模板补 `commit`；临时开 `general_log` 对照 |
| `ExceptionInInitializerError` / 读配置 NPE | `db.properties` 没打进 `target/classes` | 确认放在 `src/main/resources`；`getResourceAsStream` 用 ClassLoader 且不带前导 `/` |
| 批量插 10 万行极慢 | 没开 `rewriteBatchedStatements=true`，N 条独立往返 | 加该参数，并把批量放进一个事务 |
| `Duplicate entry 'x' for key 'user.uk_email'` | 唯一索引冲突 | 业务前置查重，或改 `INSERT ... ON DUPLICATE KEY UPDATE` |

## 九、递进练习

**任务 1（基础）**：把 `UserDao` 的增删改查 + `findByPage` 全部跑通。
验收：`insert` 能返回自增 id；`findByPage(2, 10)` 返回第 11~20 条；`count()` 与手写 `SELECT COUNT(*)` 结果一致。

**任务 2（综合）**：给 `user` 加余额字段，用第七章的 `TxManager` 实现转账，并在 Service 中故意抛异常验证回滚。
验收：异常时两边余额都没变（用 `SELECT` 复核）；再把 `commit()` 注释掉跑一次，能解释"没异常但数据没变"是 HikariCP 归还时的隐式回滚。

**任务 3（进阶）**：造 10 万条数据，对比三种批量写法的耗时：① 循环单条 `executeUpdate`；② `addBatch` + `executeBatch`；③ ② 加 `rewriteBatchedStatements=true`。
验收：能说出 ①→③ 的耗时差几个量级，并指出差距来自"往返次数"而不是"数据库写入能力"。

## 十、小结

### 一句话记住

- 六步：加载驱动 → 取连接 → 建 `PreparedStatement` → 执行 → 处理结果 → 关资源（逆序）。
- 查询 `executeQuery` 出 `ResultSet`，增删改 `executeUpdate` 出影响行数，自增主键走 `RETURN_GENERATED_KEYS`。
- 防注入靠参数化，不靠过滤引号；`${}` 与手写拼串不受保护。
- 连接池快在建连开销（TCP + 认证 + 会话初始化），不在 SQL。
- 事务三件套：`setAutoCommit(false)` → `commit/rollback` → 恢复自动提交；所有 SQL 必须同一连接。

### 高频面试题

1. **`PreparedStatement` 为什么能防 SQL 注入？** 参数值走独立的绑定通道，不参与 SQL 文本解析，SQL 结构在占位符阶段就固定了；默认客户端模式下靠驱动按类型转义，`useServerPrepStmts=true` 时走 `COM_STMT_EXECUTE` 二进制传值。
2. **MySQL 上 `PreparedStatement` 真的预编译了吗？** 默认没有——Connector/J 默认 `useServerPrepStmts=false`，是客户端替换字面量；开了服务端预编译还要配 `cachePrepStmts=true` 才有复用收益。
3. **连接池为什么比 `DriverManager` 快？** 省掉 TCP 三次握手、MySQL 握手与认证（`caching_sha2_password` 可能还要一轮 RSA 交换）、会话初始化这三份固定开销，`getConnection` 退化为内存取对象。
4. **事务没提交，连接归还池会怎样？** HikariCP 检测到未提交的脏状态会先 `rollback()` 再归还，表现为"无异常但数据丢失"。另外 `setAutoCommit(true)` 本身会隐式提交。
5. **`maxLifetime` 为什么要设？** 数据库 `wait_timeout` 或中间件会单方面断开空闲连接，池里留着死连接就会 `Communications link failure`；设得比它们更短，让池主动淘汰。
6. **事务里 DAO 各自 `getConnection()` 行不行？** 不行，事务原子性绑定在同一条连接上；要用 `ThreadLocal` 把连接绑到当前线程，或交给 Spring 的事务同步管理器。

### 明日衔接

Day6 转到数据库侧：为什么 `WHERE name LIKE '%张'` 会让索引失效、B+ 树怎么组织数据、RR 隔离级别到底靠什么防幻读——这些直接决定你上面写的 SQL 快不快。
