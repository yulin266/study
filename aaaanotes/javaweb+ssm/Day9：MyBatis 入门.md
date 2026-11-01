# Day9：MyBatis 入门

> 主线：Day9 / 14 · 持久层从「手写 JDBC」换成「MyBatis」 → 上一篇 Day8 Maven 与项目分层 / 下一篇 Day10 MyBatis 进阶
> 本篇解决：用 `mybatis-config.xml` + Mapper XML 跑通 CRUD，并把 `#{}`/`${}`、参数包装、Mapper 代理、结果映射这四件"能跑但说不清原理"的事讲透。

## 一、ORM 与 MyBatis 的定位

### 1. 手写 JDBC 到底苦在哪

| 苦差事 | 手写 JDBC（Day5/Day8） | MyBatis |
|---|---|---|
| 资源管理 | `Connection`/`PreparedStatement`/`ResultSet` 三层关闭 | 框架管，Session 用完即关 |
| 参数绑定 | `ps.setLong(1, id)`，下标错一位就绑错列 | `#{id}` 按名绑定 |
| 结果映射 | 每行手写 `u.setId(rs.getLong("id"))` | 按列名自动填属性 |
| 条件 SQL | `StringBuilder` 拼 `WHERE` 与逗号 | `<if>` `<where>` 标签 |
| 主键回填 | `getGeneratedKeys()` 手动取 | `useGeneratedKeys="true"` |

ORM（Object-Relational Mapping，对象关系映射）就是把这套"表的一行 ↔ 一个对象"的搬运工作交给框架。

### 2. 半自动 ORM：SQL 还是你写

| 对比项 | MyBatis（半自动） | Hibernate / JPA（全自动） |
|---|---|---|
| SQL 谁写 | 开发者写，完全可控 | 框架按对象模型生成 |
| 慢查询调优 | 直接改 SQL、看执行计划 | 要猜框架生成了什么 |
| 上手成本 | 低（会 SQL 就会用） | 高（要学对象模型、级联、懒加载语义） |
| 擅长场景 | 复杂查询、互联网业务 | 传统企业 CRUD、领域模型驱动 |

> 💡 国内互联网项目基本是 MyBatis / MyBatis-Plus 的天下，核心原因只有一个：**SQL 在自己手里**。

### 3. 四个核心对象与生命周期

```
SqlSessionFactoryBuilder → SqlSessionFactory → SqlSession → Executor → MappedStatement → DB
   （读配置，一次性）        （单例，全局唯一）   （请求级，线程不安全）
```

| 对象 | 职责 | 生命周期 |
|---|---|---|
| `SqlSessionFactoryBuilder` | 解析 `mybatis-config.xml` 构建工厂 | 方法级，用完即弃 |
| `SqlSessionFactory` | 生产 `SqlSession` | 应用级单例，**不要每次 new** |
| `SqlSession` | 执行 SQL、持有事务与一级缓存 | 请求级，**非线程安全** |
| Mapper 接口实例 | `SqlSession` 的动态代理，本身无状态 | 与 `SqlSession` 同生共死 |

> 💡 记住这张表，后面所有"为什么报错"都能对上号：Session 关了，之前拿到的 Mapper 也会一起失效。

## 二、最小可运行工程

### 1. 依赖（`pom.xml`）

```xml
<dependency>
    <groupId>org.mybatis</groupId>
    <artifactId>mybatis</artifactId>
    <version>3.5.16</version>
</dependency>
<dependency>
    <groupId>com.mysql</groupId>
    <artifactId>mysql-connector-j</artifactId>
    <version>8.3.0</version>
</dependency>
<dependency>
    <groupId>org.slf4j</groupId>
    <artifactId>slf4j-simple</artifactId>   <!-- 只为看 SQL 日志 -->
    <version>2.0.13</version>
</dependency>
<dependency>
    <groupId>org.junit.jupiter</groupId>
    <artifactId>junit-jupiter</artifactId>
    <version>5.10.2</version>
    <scope>test</scope>
</dependency>
```

### 2. 建表（沿用 Day7 的 `sys_user`）

```sql
CREATE TABLE `sys_user` (
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `username`    VARCHAR(50) NOT NULL,
    `password`    VARCHAR(64) NOT NULL,
    `nickname`    VARCHAR(50),
    `age`         INT,
    `email`       VARCHAR(100),
    `status`      TINYINT DEFAULT 1,
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 3. `db.properties`（`src/main/resources`）

```properties
jdbc.driver=com.mysql.cj.jdbc.Driver
jdbc.url=jdbc:mysql://localhost:3306/user_mgmt?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true
jdbc.username=root
jdbc.password=123456
```

> 💡 `serverTimezone` 不写会报 `The server time zone value '?D1ú±ê×?ê±??' is unrecognized`；`characterEncoding=utf8` 不写，中文写入变 `???`。

### 4. 实体类

```java
public class User {
    private Long id;
    private String username;
    private String password;
    private String nickname;
    private Integer age;
    private String email;
    private Integer status;
    private LocalDateTime createTime;   // 对应 create_time，靠驼峰映射
    // 省略 getter/setter/toString
}
```

### 5. `mybatis-config.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE configuration
  PUBLIC "-//mybatis.org//DTD Config 3.0//EN"
  "http://mybatis.org/dtd/mybatis-3-config.dtd">
<configuration>
    <properties resource="db.properties"/>

    <settings>
        <!-- 下划线转驼峰：create_time → createTime，不开就得手写 resultMap -->
        <setting name="mapUnderscoreToCamelCase" value="true"/>
        <!-- 把 SQL 和参数打到控制台，入门阶段必开 -->
        <setting name="logImpl" value="STDOUT_LOGGING"/>
        <!-- 语句级超时（秒），防止一条慢 SQL 拖死连接池 -->
        <setting name="defaultStatementTimeout" value="30"/>
    </settings>

    <!-- 别名：com.example.entity.User 简写成 User -->
    <typeAliases>
        <package name="com.example.entity"/>
    </typeAliases>

    <environments default="development">
        <environment id="development">
            <transactionManager type="JDBC"/>
            <dataSource type="POOLED">
                <property name="driver"   value="${jdbc.driver}"/>
                <property name="url"      value="${jdbc.url}"/>
                <property name="username" value="${jdbc.username}"/>
                <property name="password" value="${jdbc.password}"/>
                <property name="poolMaximumActiveConnections" value="10"/>
            </dataSource>
        </environment>
    </environments>

    <mappers>
        <mapper resource="mapper/UserMapper.xml"/>
    </mappers>
</configuration>
```

> 💡 这里的 `POOLED` 是 MyBatis 自带连接池，只够跑 Demo；生产用 Druid / Hikari，并且由 Spring 管理（Day13）。

### 6. Mapper 接口（只有方法签名，没有实现类）

```java
public interface UserMapper {

    User findById(Long id);

    List<User> findByPage(@Param("keyword") String keyword,
                          @Param("status") Integer status,
                          @Param("offset") int offset,
                          @Param("size") int size);

    long countByCondition(@Param("keyword") String keyword,
                          @Param("status") Integer status);

    boolean existsUsername(@Param("username") String username,
                           @Param("excludeId") Long excludeId);

    int insert(User user);

    int update(User user);

    int deleteBatch(@Param("ids") List<Long> ids);
}
```

### 7. `mapper/UserMapper.xml`

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE mapper
  PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
  "http://mybatis.org/dtd/mybatis-3-mapper.dtd">
<!-- namespace 必须 = 接口全限定名，这是"接口 ↔ SQL"唯一的绑定线索 -->
<mapper namespace="com.example.dao.UserMapper">

    <sql id="baseColumns">
        id, username, password, nickname, age, email, status, create_time
    </sql>

    <select id="findById" resultType="User">
        SELECT <include refid="baseColumns"/> FROM sys_user WHERE id = #{id}
    </select>

    <select id="findByPage" resultType="User">
        SELECT <include refid="baseColumns"/> FROM sys_user
        <where>
            <if test="keyword != null and keyword != ''">
                AND (username LIKE CONCAT('%', #{keyword}, '%')
                     OR nickname LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="status != null">
                AND status = #{status}
            </if>
        </where>
        ORDER BY id DESC
        LIMIT #{size} OFFSET #{offset}
    </select>

    <select id="countByCondition" resultType="long">
        SELECT COUNT(*) FROM sys_user
        <where>
            <if test="keyword != null and keyword != ''">
                AND (username LIKE CONCAT('%', #{keyword}, '%')
                     OR nickname LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="status != null">AND status = #{status}</if>
        </where>
    </select>

    <!-- 返回 boolean：SQL 给 0/1，MyBatis 按方法返回类型转换 -->
    <select id="existsUsername" resultType="boolean">
        SELECT COUNT(*) > 0 FROM sys_user
        WHERE username = #{username}
        <if test="excludeId != null">AND id != #{excludeId}</if>
    </select>

    <!-- 回填自增主键到 user.id -->
    <insert id="insert" useGeneratedKeys="true" keyProperty="id">
        INSERT INTO sys_user(username, password, nickname, age, email, status)
        VALUES(#{username}, #{password}, #{nickname}, #{age}, #{email}, #{status})
    </insert>

    <update id="update">
        UPDATE sys_user
        <set>
            <if test="nickname != null">nickname = #{nickname},</if>
            <if test="age != null">age = #{age},</if>
            <if test="email != null">email = #{email},</if>
        </set>
        WHERE id = #{id}
    </update>

    <delete id="deleteBatch">
        DELETE FROM sys_user WHERE id IN
        <foreach collection="ids" item="id" open="(" separator="," close=")">
            #{id}
        </foreach>
    </delete>
</mapper>
```

### 8. `MyBatisUtil`（工厂只建一次）

```java
public class MyBatisUtil {

    private static final SqlSessionFactory FACTORY;

    static {
        try (InputStream is = Resources.getResourceAsStream("mybatis-config.xml")) {
            FACTORY = new SqlSessionFactoryBuilder().build(is);   // 解析 XML，开销大，只做一次
        } catch (IOException e) {
            throw new ExceptionInInitializerError("MyBatis 初始化失败：" + e.getMessage());
        }
    }

    /** 手动提交：写操作后必须 session.commit() */
    public static SqlSession openSession() {
        return FACTORY.openSession();
    }

    /** 自动提交：只建议在只读或测试里用 */
    public static SqlSession openSession(boolean autoCommit) {
        return FACTORY.openSession(autoCommit);
    }
}
```

### 9. 跑一遍 CRUD

```java
@Test
void testCrud() {
    try (SqlSession session = MyBatisUtil.openSession(true)) {   // 自动提交
        UserMapper mapper = session.getMapper(UserMapper.class);

        User u = new User();
        u.setUsername("test01");
        u.setPassword("123456");
        u.setNickname("测试用户");
        mapper.insert(u);
        System.out.println("回填主键 = " + u.getId());

        User found = mapper.findById(u.getId());
        found.setNickname("测试用户-改");
        mapper.update(found);                        // 只更新非 null 字段

        mapper.findByPage("测试", null, 0, 10).forEach(System.out::println);
        System.out.println("总数 = " + mapper.countByCondition(null, null));
        mapper.deleteBatch(List.of(u.getId()));
    }
}
```

开了 `logImpl=STDOUT_LOGGING` 后控制台会打印（这是排查问题的第一手证据，永远先看它）：

```
==>  Preparing: SELECT id, username, ... FROM sys_user WHERE id = ?
==> Parameters: 1(Long)
<==      Total: 1
```

## 三、`#{}` 与 `${}`：占位符还是拼串

| 维度 | `#{}` | `${}` |
|---|---|---|
| 编译结果 | 变成 `?` 占位符 | 值直接拼进 SQL 文本 |
| 执行方式 | `PreparedStatement` 预编译 | `Statement` 字符串执行 |
| SQL 注入 | 免疫 | **可被注入** |
| 能用在哪 | 值（WHERE 条件、VALUES） | 标识符（表名、列名、`ORDER BY`） |
| 需要的引号 | 不用手写，驱动按类型处理 | 字符串要自己加 `'` |

> **💡 深挖：`#{}` 和 `${}` 差在"协议层"**
> `#{}` 走的是 `SqlSource` → `ParameterMapping` → `DefaultParameterHandler`：SQL 文本里的 `#{id}` 被替换成 `?`，参数值单独塞进 `PreparedStatement`，通过 MySQL 的 **二进制协议** 传，服务端只收到 `SQL 模板 + 参数数组`，参数永远无法改变语法结构。
> `${}` 走 `TextSqlNode` + `OgnlCache`：在 SQL 解析期就用 OGNL 取出字符串 **直接拼进 SQL 文本**，最终交给服务端的是完整 SQL，用户输入天然成为语法的一部分。
> 所以安全边界不是"用哪个符号"，而是"这段字符串能不能成为 SQL 语法"。

**注入长什么样：**

```xml
<!-- 危险写法 -->
<select id="login" resultType="User">
    SELECT * FROM sys_user WHERE username = '${username}' AND password = '${password}'
</select>
```

传入 `username = ' OR '1'='1` 后，最终发给服务端的是：

```sql
SELECT * FROM sys_user WHERE username = '' OR '1'='1' AND password = ''
```

`'1'='1'` 恒真，整表被拖走。换成 `#{username}` 则是 `username = ?`，参数 `' OR '1'='1` 只能是被比较的字符串本身。

**`order by ${col}` 为什么没法用 `#{}`：** 预编译后的语句是 `ORDER BY ?`，`?` 在服务端的语义是**一个值**，不是一个列标识符，MySQL 会把它当常量表达式，`ORDER BY 常量` 等于不排序——**不报错，但排序静默失效**。列名属于 SQL 语法（标识符），注定只能拼串，所以只能用 `${}` + 白名单兜住：

```java
private static final Set<String> COLUMNS = Set.of("id", "username", "age", "create_time");
private static final Set<String> DIRECTIONS = Set.of("ASC", "DESC");

public List<User> findByOrder(String column, String direction) {
    if (!COLUMNS.contains(column)) {
        throw new IllegalArgumentException("非法排序字段：" + column);
    }
    if (!DIRECTIONS.contains(direction.toUpperCase())) {
        throw new IllegalArgumentException("非法排序方向：" + direction);
    }
    try (SqlSession s = MyBatisUtil.openSession()) {
        return s.getMapper(UserMapper.class).findByOrder(column, direction.toUpperCase());
    }
}
```

> ⚠️ 白名单必须写在 **Service 层**并抛异常，不要指望前端传参干净；直接 `String.format` 拼 `ORDER BY` 而不校验，等于把 `order by` 变成注入入口。

## 四、参数是怎么传进 `#{}` 的

### 1. 单参数：随便写名字都能取到

```java
User findById(Long id);
```

```xml
<select id="findById" resultType="User">
    SELECT * FROM sys_user WHERE id = #{whatever}   <!-- 也能取到 -->
</select>
```

原因见下面的深挖：单参数且没有 `@Param` 时，MyBatis 直接把参数对象本身当成 `parameterObject`，没有"名字"这一层。

### 2. 多参数：`@Param` 是硬要求

```java
List<User> findByPage(@Param("keyword") String keyword,
                      @Param("status") Integer status,
                      @Param("offset") int offset,
                      @Param("size") int size);
```

```xml
<if test="keyword != null and keyword != ''"> AND nickname LIKE CONCAT('%', #{keyword}, '%') </if>
<if test="status != null"> AND status = #{status} </if>
LIMIT #{size} OFFSET #{offset}
```

不写 `@Param` 时只能用 `#{arg0}/#{param1}` 这类默认名，代码一改参数顺序就静默绑错值——这是入门期最隐蔽的 Bug。

### 3. 对象 / Map / 集合

| 参数类型 | XML 里怎么写 | 说明 |
|---|---|---|
| 实体对象 | `#{nickname}` | 直接写属性名，走 `MetaObject` 反射取值 |
| `Map<String,Object>` | `#{nickname}` | key 即名字 |
| `List` / 数组 + `@Param` | `#{ids}` + `collection="ids"` | 名字由 `@Param` 决定 |
| `List` / 数组无 `@Param` | `collection="list"` / `collection="array"` | 单参数集合会被自动包装 |

> **💡 深挖：`@Param` 之后其实是一个 `ParamMap`**
> `ParamNameResolver.getNamedParams()` 的规则是：只有 **1 个参数且没有 `@Param` 注解** 时，直接返回该参数对象（所以简单类型能"随便写名"）；否则新建一个 `ParamMap`（继承 `HashMap`），把 `@Param` 的名字作为 key 放进去了，**并且无条件**再塞一份 `param1/param2…`（按下标顺序）。
> `arg0/arg1` 不是 MyBatis 起的名字，而是 `java.lang.reflect.Parameter.getName()` 在编译时**没加 `-parameters`** 的兜底返回值。所以 `#{arg0}` 只在没开 `-parameters` 时可用，一开编译参数就变成真实参数名，代码直接 `BindingException`。结论：**永远用 `@Param`，别记 `arg0`/`param1`。**
> 集合还会被 `wrapCollection()` 包一层：`list` 参数变成 `ParamMap{collection=list, list=list}`，这就是 `collection="list"` 能用的原因。

## 五、Mapper 接口没有实现类，为什么能调

```java
UserMapper mapper = session.getMapper(UserMapper.class);
User u = mapper.findById(1L);     // 没有 UserMapperImpl，这行却真的执行了 SQL
```

> **💡 深挖：`MapperProxy` 把方法调用翻译成 `SqlSession` 调用**
> 1. `Configuration.getMapper()` → `MapperRegistry.getMapper()` 拿到 `MapperProxyFactory`；
> 2. 工厂用 `Proxy.newProxyInstance(cl, new Class[]{UserMapper.class}, new MapperProxy(...))` 生成 **JDK 动态代理**对象（所以 Mapper 必须是接口）；
> 3. 调用任意方法都会进入 `MapperProxy.invoke()` → 取出/创建 `MapperMethod`（带缓存）→ `MapperMethod.execute()`；
> 4. `execute()` 按 `SqlCommandType` 分派：`SELECT` 且返回单对象 → `sqlSession.selectOne("com.example.dao.UserMapper.findById", arg)`；返回 `List` → `selectList(...)`；`INSERT/UPDATE/DELETE` → `update(...)`，再把 `int` 结果转成方法返回类型（`int` 原样返回，`boolean` 转成 `rowCount > 0`，`void` 丢弃）。
>
> 这解释了两条硬性约定：**`namespace` = 接口全限定名**、**`<select id>` = 方法名**，因为拼出来的字符串就是 `namespace + "." + id`，拼不上就是 `Invalid bound statement (not found)`。也解释了为什么方法不能重载——Map 的 key 只有字符串，同名方法会撞车。

## 六、结果映射：`resultType` 还是 `resultMap`

### 1. `resultType` 的自动映射规则

- 默认 `autoMappingBehavior=PARTIAL`：**只自动映射"没有嵌套结果集"的列**，遇到 `association`/`collection` 就停手；`FULL` 连嵌套也自动映射，`NONE` 全关。
- 匹配方式：拿结果集的**列名**去 `MetaObject.findProperty(column, mapUnderscoreToCamelCase)`，大小写不敏感。
- `mapUnderscoreToCamelCase=true` 只影响这一步：`create_time` → `createTime`。它**不影响** `<resultMap>` 里显式写的 `column`。

```xml
<!-- 开了驼峰，直接 resultType 就够 -->
<select id="findById" resultType="User">
    SELECT id, username, create_time FROM sys_user WHERE id = #{id}
</select>

<!-- 不想开全局驼峰，也可以靠别名，等价写法 -->
<select id="findById2" resultType="User">
    SELECT id, username, create_time AS createTime FROM sys_user WHERE id = #{id}
</select>
```

返回值是标量或 Map 时同样用 `resultType`：

```xml
<select id="count" resultType="long">SELECT COUNT(*) FROM sys_user</select>
<select id="findMap" resultType="map">SELECT id, username FROM sys_user WHERE id = #{id}</select>
```

### 2. 什么时候 `resultMap` 是必须的

| 场景 | 光靠 `resultType` 行不行 | 说明 |
|---|---|---|
| 列名 `user_name` → 属性 `username`（无规律） | ❌ | 驼峰规则救不了，只能显式映射或写别名 |
| 一对多 / 多对一 / 多对多 | ❌ | 必须 `<association>` / `<collection>` |
| JOIN 后需要按主键合并多行 | ❌ | 必须有 `<id>` 标出主键，否则每行都是新对象 |
| 需要 `TypeHandler`（枚举、JSON、加密字段） | ❌ | 在 `<result>` 上指定 `typeHandler` |
| 只想屏蔽 password 字段 | ✅（用别名 + `resultType`） | 或用 VO |

```xml
<resultMap id="userMap" type="User">
    <id     column="id"          property="id"/>       <!-- 主键：决定"这几行是不是同一个对象" -->
    <result column="user_name"   property="username"/>
    <result column="create_time" property="createTime"/>
</resultMap>

<select id="findById" resultMap="userMap">
    SELECT id, user_name, create_time FROM sys_user WHERE id = #{id}
</select>
```

子标签：`<id>` 主键、`<result>` 普通列、`<association>` 一对一、`<collection>` 一对多、`<discriminator>` 鉴别器（几乎不用）。

### 3. 主键回填：`useGeneratedKeys` vs `selectKey`

| 方式 | 写法 | 开销 | 适用 |
|---|---|---|---|
| `useGeneratedKeys` | `<insert useGeneratedKeys="true" keyProperty="id">` | 0 次额外往返，走 JDBC `getGeneratedKeys()` | MySQL / SQL Server 自增主键 |
| `<selectKey>` | `<selectKey keyProperty="id" resultType="long" order="BEFORE">` | 多一条 SQL | Oracle 序列、UUID 等无自增场景 |

```xml
<!-- Oracle 序列：先取号再插入 -->
<insert id="insert">
    <selectKey keyProperty="id" resultType="long" order="BEFORE">
        SELECT SEQ_USER.NEXTVAL FROM DUAL
    </selectKey>
    INSERT INTO sys_user(id, username) VALUES(#{id}, #{username})
</insert>
```

> ⚠️ `<selectKey order="AFTER">` 在 MySQL 上常用于 `SELECT LAST_INSERT_ID()`，但它**依赖同一个连接**；连接池 + 事务没配对时会取到别人的 id。自增主键优先用 `useGeneratedKeys`。

## 七、用 MyBatis 替换手写 JDBC

### 1. 同样的 `findById`，代码量对比

```java
// Day5 手写 JDBC
public User findById(Long id) throws SQLException {
    String sql = "SELECT * FROM sys_user WHERE id = ?";
    try (Connection conn = DBUtil.getConnection();
         PreparedStatement ps = conn.prepareStatement(sql)) {
        ps.setLong(1, id);
        try (ResultSet rs = ps.executeQuery()) {
            if (rs.next()) return mapRow(rs);     // mapRow 又是十几行
        }
    }
    return null;
}
```

```java
// MyBatis：接口一行 + XML 一行
User findById(Long id);
// SELECT <include refid="baseColumns"/> FROM sys_user WHERE id = #{id}
```

### 2. Service 层：这一阶段的样板代码

```java
public class UserServiceImpl implements UserService {

    @Override
    public void save(User user) {
        try (SqlSession session = MyBatisUtil.openSession()) {     // 手动提交
            try {
                UserMapper mapper = session.getMapper(UserMapper.class);
                if (mapper.existsUsername(user.getUsername(), user.getId())) {
                    throw new BusinessException("用户名已存在");
                }
                mapper.insert(user);
                session.commit();                                   // 不写这句，库里查不到
            } catch (RuntimeException e) {
                session.rollback();
                throw e;
            }
        }
    }

    @Override
    public PageResult<User> findByPage(String keyword, Integer status, int page, int size) {
        try (SqlSession session = MyBatisUtil.openSession()) {
            UserMapper mapper = session.getMapper(UserMapper.class);
            List<User> list = mapper.findByPage(keyword, status, (page - 1) * size, size);
            long total = mapper.countByCondition(keyword, status);
            return new PageResult<>(list, total, page, size);
        }
    }
}
```

> 💡 每个方法都 `openSession` + `commit` + `rollback`，这就是"没有容器"的代价。Day13 引入 Spring 后，`SqlSession` 与事务由 `SqlSessionTemplate` 和 `@Transactional` 接管，这部分样板会整个消失。

### 3. 这一阶段的事务边界

```java
public void transfer(Long fromId, Long toId, BigDecimal amount) {
    try (SqlSession session = MyBatisUtil.openSession()) {
        try {
            UserMapper mapper = session.getMapper(UserMapper.class);
            mapper.deduct(fromId, amount);
            mapper.add(toId, amount);
            session.commit();          // 两个 UPDATE 在同一个 Session 里才是一个事务
        } catch (RuntimeException e) {
            session.rollback();
            throw e;
        }
    }
}
```

关键点：**同一个 `SqlSession` = 同一个 `Connection` = 同一个事务**。把两次调用分别放进两个 `openSession()`，事务就没了。

### 4. 要不要改用注解

注解版写起来短，但拼动态 SQL 只能靠字符串拼接，超三行就没法看：

```java
public interface UserMapper {

    @Select("SELECT id, username, create_time AS createTime FROM sys_user WHERE id = #{id}")
    User findById(Long id);

    @Insert("INSERT INTO sys_user(username, password) VALUES(#{username}, #{password})")
    @Options(useGeneratedKeys = true, keyProperty = "id")   // 等价于 XML 的 useGeneratedKeys
    int insert(User user);
}
```

| 场景 | 推荐 |
|---|---|
| 单表简单 CRUD、SQL 一两行 | 注解（省掉 XML 与接口同步的麻烦） |
| 带 `<if>`/`<foreach>` 的动态 SQL | XML |
| 关联映射（association/collection） | XML（注解要用 `@Results` 嵌套，可读性极差） |

> 💡 实际项目一般是"XML 为主"，因为 SQL 改动频繁，放 XML 里改完不用重新编译接口，也方便 DBA 审 SQL。

## 八、常见坑与排错

| 现象 | 根因 | 排查/修复 |
|---|---|---|
| `BindingException: Invalid bound statement (not found): com.example.dao.UserMapper.findById` | `namespace` 与接口全限定名不一致，或 `<select id>` 与方法名不一致，或 XML 没被加载 | 先把 `logImpl` 打开看是否打印 SQL；核对 `namespace`+`id`；确认 `resources/mapper/` 被打进 `target/classes` |
| `Could not find resource mybatis-config.xml` | 文件放在了 `src/main/java` 下，Maven 不拷贝 | 移到 `src/main/resources`，或配 `<resources>` |
| `TypeException: Could not resolve type alias 'User'` | `typeAliases` 没配或包名写错 | 加 `<package name="com.example.entity"/>`，或直接写全限定名 |
| `BindingException: Parameter 'keyword' not found. Available parameters are [arg0, arg1, param1, param2]` | 多参数没用 `@Param` | 每个参数加 `@Param("name")`，XML 用 `#{name}` |
| `createTime` 永远是 `null`，其他字段正常 | 列名 `create_time` 没映射上 | 开 `mapUnderscoreToCamelCase`，或写 `resultMap`，或用别名 `AS createTime` |
| `java.sql.SQLException: The server time zone value '?D1ú±ê×?ê±??' is unrecognized` | URL 缺 `serverTimezone` | 加 `serverTimezone=Asia/Shanghai` |
| 中文写进库变成 `???` | URL 缺 `characterEncoding` | 加 `characterEncoding=utf8`（表也要 `utf8mb4`） |
| `mapper.insert()` 返回 1，但刷新数据库没有数据 | 没 `commit()` | 用 `openSession()` 就显式 `session.commit()`，测试里可 `openSession(true)` |
| `user.getId()` 回填后还是 `null` | 漏了 `useGeneratedKeys`/`keyProperty`，或 `keyProperty` 写的不是属性名 | `<insert useGeneratedKeys="true" keyProperty="id">` |
| 控制台一条 SQL 都不打印 | 没配 `logImpl`，或 slf4j 绑定冲突 | 加 `logImpl=STDOUT_LOGGING`；检查是否同时引入了多个 slf4j 实现 |
| `IllegalArgumentException: Result Maps collection already contains value for com.example.dao.UserMapper.userMap` | 同一份 XML 被加载两次（`<mappers>` 里同时配了 `package` 和 `resource`） | 只保留一种注册方式 |

## 九、实战任务

### 任务 1（基础）：把 CRUD 跑通
按第二节搭好工程，完成 `UserMapper` 的六个方法，用 JUnit 断言：
- 插入后 `user.getId() != null`；
- `findById` 返回的 `createTime` 不为 `null`；
- `deleteBatch` 返回受影响行数等于传入 id 个数。
**验收**：控制台每个操作都能看到 `==> Preparing` 与 `==> Parameters` 两行，且参数值与你传的一致。

### 任务 2（综合）：条件分页 + 唯一性校验
实现 `findByPage(keyword, status, offset, size)` 与 `countByCondition`，要求：
- keyword 同时匹配 `username`/`nickname`/`email`，且 keyword 为空时 SQL 里不出现 `AND`；
- 分页参数来自 Service，XML 里只出现 `LIMIT #{size} OFFSET #{offset}`；
- 新增用户时用 `existsUsername(username, excludeId)` 做唯一校验，编辑时排除自己。
**验收**：把 keyword 传 `null`、`""`、`"测试"` 三种情况各跑一次，观察日志里最终 SQL 的 `WHERE` 变化。

### 任务 3（进阶）：把 `order by` 做成安全接口
新增 `findByOrder(column, direction)`：
- XML 用 `${}`，Service 用 `Set.of` 白名单校验，非法值抛 `IllegalArgumentException`；
- 再写一个"错误示范"：把 `${column}` 换成 `#{column}`，观察排序是否失效（而不是报错），并想清楚为什么。
**验收**：传 `column="id; DROP TABLE sys_user"` 时被白名单拦下，数据库表还在；换成 `#{}` 时 SQL 正常执行但顺序不变。

## 十、小结

### 一句话记住
1. 写 MyBatis 只有三件事要对上：`namespace`=接口全限定名、`id`=方法名、`#{}` 里的名字=`@Param` 名。
2. 值用 `#{}`（变 `?`，防注入），标识符用 `${}`（拼串，必须白名单）。
3. Mapper 没有实现类，`MapperProxy` 用 JDK 动态代理把方法调用翻译成 `sqlSession.selectOne("namespace.id", param)`。
4. `mapUnderscoreToCamelCase=true` 能省掉 90% 的 `resultMap`；剩下 10% 是关联、主键合并和 TypeHandler。
5. `SqlSession` 非线程安全、一次请求一个、用完必关；不 `commit()` 写操作就等于没执行。

### 高频面试题

**Q1：`#{}` 和 `${}` 的区别？**
`#{}` 编译成 `?` 占位符，走 `PreparedStatement` 预编译，参数走二进制协议传输，不会被解析成 SQL 语法，天然防注入；`${}` 在解析期用 OGNL 取值后直接拼进 SQL 文本。所以 `${}` 只能用于表名、列名、`ORDER BY` 这类标识符，且必须白名单校验。

**Q2：为什么 `ORDER BY #{col}` 不行？**
预编译后 SQL 是 `ORDER BY ?`，`?` 的语义是"一个值"而非标识符，数据库把它当常量表达式，结果是**排序静默失效**（MySQL 不报错）。列名属于 SQL 语法，只能 `${}` + 白名单。

**Q3：Mapper 接口没有实现类，方法怎么执行的？**
`Configuration.getMapper()` 用 `MapperProxyFactory` 基于 JDK 动态代理生成代理对象；调用方法进 `MapperProxy.invoke()` → `MapperMethod.execute()`，按 `SqlCommandType` 调 `selectOne/selectList/update`，语句 id 是 `namespace + "." + 方法名`。所以接口方法不能重载。

**Q4：单参数为什么 `#{任意名}` 都能取到值？**
`ParamNameResolver.getNamedParams()` 在"只有 1 个参数且无 `@Param`"时直接返回参数对象本身，不包装成 Map；此时不存在属性名解析，名字写什么都不影响。多参数才会包 `ParamMap`。

**Q5：`resultType` 和 `resultMap` 怎么选？**
列名能靠"同名或下划线转驼峰"对上就用 `resultType`；出现无规律列名映射、关联对象、JOIN 多行需要按主键合并、自定义 `TypeHandler` 时必须 `resultMap`。

**Q6：一级缓存什么时候失效？**
`SqlSession` 关闭、执行 `commit()`/`rollback()`、执行任意增删改（会 `clearCache`）、手动 `session.clearCache()`、两次查询的 `Statement`/参数不同。默认开启，无需配置。

### 明日衔接
Day10 在此基础上补三件事：动态 SQL 的标签细节、`association`/`collection` 关联查询与 N+1、一级/二级缓存与 PageHelper 分页。
