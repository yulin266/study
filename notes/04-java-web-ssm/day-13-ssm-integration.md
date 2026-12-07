# Day 13：Spring + MyBatis 整合（SSM）

> 主线：Day 12 解决了「请求怎么进方法」 → 本篇把 Service/DAO 真正接上数据库，让 Spring 统一管 Bean、MyBatis 只管 SQL ｜ 上一篇：Day 12 Spring MVC · 下一篇：Day 14 博客系统实战

> 本篇解决：三个框架怎么装配到一起、事务为什么时灵时不灵。这两件事搞不清，Day 14 的项目一定卡住。

## 一、整合的三件事

### 1. 分工

| 框架 | 管什么 | 你写什么 |
|---|---|---|
| Spring | Bean 的生命周期、DI、AOP、**事务** | `@Service` / `@Configuration` |
| MyBatis | SQL 映射、结果集 → 对象 | Mapper 接口 + XML |
| Spring MVC | URL → 方法、参数绑定、响应 | `@Controller` |

整合的目标只有一句：**把 SqlSession 的开、提交、回滚、关闭全部交给 Spring**，代码里再也看不到 `openSession()` / `commit()` / `rollback()`。

### 2. 装配关系（一条链看懂）

> **💡 深挖：`@MapperScan` 和 `SqlSessionFactoryBean` 各自干了什么**
>
> ```text
> @MapperScan("com.example.dao")
>   └─ 元注解 @Import(MapperScannerRegistrar.class)
>        └─ 注册 MapperScannerConfigurer（一个 BeanDefinitionRegistryPostProcessor）
>             └─ 扫描包下所有接口，为每个接口注册一个 MapperFactoryBean 的 BeanDefinition
>                  └─ MapperFactoryBean.getObject() 用 JDK 动态代理生成 UserMapper 的代理对象
>                       └─ 代理内部持有 SqlSessionTemplate（线程安全，可单例）
>                            └─ SqlSessionTemplate 从 SqlSessionFactory 取 SqlSession
>                                 └─ SqlSessionFactoryBean.getObject() → DefaultSqlSessionFactory
>                                      └─ 依赖 DataSource + MapperLocations + Configuration + Plugins
> ```
>
> 三句话记住：**`SqlSessionFactoryBean` 造工厂，`@MapperScan` 造代理，`SqlSessionTemplate` 把「当前线程的 SqlSession」和「Spring 事务」绑在一起**。`SqlSessionTemplate` 是 MyBatis-Spring 的核心：它每次操作都去 `TransactionSynchronizationManager` 里找当前线程绑定的事务性 `SqlSession`，找到就复用（同一事务同一连接），找不到就新开一个用完即关。这也解释了为什么事务失效时代码照样能跑 —— 只是每条 SQL 各开各的连接、各自提交。
>
> `@Mapper` 与 `@MapperScan` **二选一**：`@Mapper` 是让「MyBatis-Spring 的默认扫描器」或 IDE 认识这个接口，仍需要某种扫描机制；`@MapperScan` 是显式批量扫描，**推荐只用它，写在 RootConfig 上**。两边都写不会报错，但很容易在 WebConfig 里再扫一遍，导致同一个 Mapper 在父子容器各存在一份。

### 3. 依赖

```xml
<properties>
    <spring.version>6.1.6</spring.version>
    <mybatis.version>3.5.16</mybatis.version>
    <mybatis-spring.version>3.0.3</mybatis-spring.version>
    <mysql.version>8.3.0</mysql.version>
    <hikari.version>5.1.0</hikari.version>
    <pagehelper.version>6.1.0</pagehelper.version>
</properties>
```

```xml
<!-- Spring：webmvc 只给 WebConfig 用；jdbc + tx 是整合必需 -->
<dependency><groupId>org.springframework</groupId><artifactId>spring-webmvc</artifactId><version>${spring.version}</version></dependency>
<dependency><groupId>org.springframework</groupId><artifactId>spring-jdbc</artifactId><version>${spring.version}</version></dependency>
<dependency><groupId>org.springframework</groupId><artifactId>spring-tx</artifactId><version>${spring.version}</version></dependency>
<!-- AOP 代理：只用注解事务时 spring-tx 已带，用 XML 切面或 @Aspect 才需要 -->
<dependency><groupId>org.springframework</groupId><artifactId>spring-aspects</artifactId><version>${spring.version}</version></dependency>

<dependency><groupId>org.mybatis</groupId><artifactId>mybatis</artifactId><version>${mybatis.version}</version></dependency>
<dependency><groupId>org.mybatis</groupId><artifactId>mybatis-spring</artifactId><version>${mybatis-spring.version}</version></dependency>

<dependency><groupId>com.mysql</groupId><artifactId>mysql-connector-j</artifactId><version>${mysql.version}</version></dependency>
<dependency><groupId>com.zaxxer</groupId><artifactId>HikariCP</artifactId><version>${hikari.version}</version></dependency>
<dependency><groupId>com.github.pagehelper</groupId><artifactId>pagehelper</artifactId><version>${pagehelper.version}</version></dependency>

<!-- 容器提供 -->
<dependency><groupId>jakarta.servlet</groupId><artifactId>jakarta.servlet-api</artifactId><version>6.0.0</version><scope>provided</scope></dependency>
<!-- 日志：MyBatis 用它打 SQL -->
<dependency><groupId>org.slf4j</groupId><artifactId>slf4j-simple</artifactId><version>2.0.13</version></dependency>
```

> ⚠️ `mybatis-spring` 的版本必须和 Spring 6 对齐：**3.0.x 才是 jakarta + Spring 6**，2.x 只支持 Spring 5。用错版本报 `NoClassDefFoundError: javax/...` 或 `NoSuchMethodError`。

### 4. 项目结构

```text
ssm-demo/
├── pom.xml
└── src/main/
    ├── java/com/example/
    │   ├── config/       WebAppInitializer / RootConfig / WebConfig
    │   ├── entity/       User
    │   ├── dao/          UserMapper（接口）
    │   ├── service/      UserService + impl/UserServiceImpl
    │   ├── controller/   UserController(JSP) / UserApiController(JSON) / LoginController
    │   ├── common/       Result / PageResult
    │   ├── exception/    BusinessException
    │   ├── handler/      GlobalExceptionHandler
    │   └── interceptor/  LoginInterceptor
    ├── resources/
    │   ├── db.properties
    │   └── mapper/UserMapper.xml
    └── webapp/WEB-INF/views/  login.jsp / user-list.jsp / user-form.jsp
```

### 5. 整合前后：同一个功能差多少

| 环节 | 只有 JDBC/MyBatis（Day 7） | SSM |
|---|---|---|
| 拿连接 | `DriverManager.getConnection(...)` 或工具类 | 容器注入 `DataSource` |
| 开 Session | `sqlSessionFactory.openSession()` | 不存在，`SqlSessionTemplate` 内部按线程取 |
| 提交/回滚 | 每个方法手动 `commit()` / `rollback()` | `@Transactional` 一处声明 |
| 关连接 | `finally { close() }` | 容器管，`try-with-resources` 都不用写 |
| 换库 | 改工具类 | 改 `db.properties` 一行 |
| 单元测试 | 起 Tomcat 才能测 Service | `new UserServiceImpl(mockMapper)` 直接测 |

这就是「Spring 管 Bean、MyBatis 管 SQL」的实际收益：**你只写 SQL 和业务判断，资源的生命周期不归你管。**

## 二、父子容器：为什么必须拆两个配置类

> **💡 深挖：为什么必须拆成父容器和子容器**
>
> `AbstractAnnotationConfigDispatcherServletInitializer` 会创建**两个** `ApplicationContext`：
> - `RootConfig` → **根容器**（`AnnotationConfigWebApplicationContext`），由 `WebAppInitializer.onStartup` 创建后注册进 `ContextLoaderListener`，不绑 Servlet。
> - `WebConfig` → **Servlet 子容器**（同样是 `AnnotationConfigWebApplicationContext`），`DispatcherServlet` 初始化时 `setParent(rootContext)`；**它能看见父容器的 Bean，父容器看不见它。**
>
> 所以：Controller 注入 Service ✅（子查父）；Service 注入 Controller ❌（父看不到子，直接 `NoSuchBeanDefinitionException`）；AOP 事务代理对 Service 生效 ✅（Service 在父容器，事务管理器也在父容器，同容器内代理）。
>
> 生命周期也不同：父容器随应用启停，子容器随 Servlet 启停（多个 `DispatcherServlet` 可以共享一个父容器）。**结论：`@Transactional`、数据源、Mapper 全部放父容器；`@EnableWebMvc`、视图解析器、拦截器放子容器。** 这也是为什么 `RootConfig` 的 `@ComponentScan` 必须 `excludeFilters` 掉 `@Controller` —— 否则 Controller 在父容器里被创建一次、子容器里又一次，你以为注入的是同一个，其实拦截器和事务都作用在另一份上。

### 1. RootConfig（数据源 + MyBatis + 事务）

```java
@Configuration
@ComponentScan(basePackages = "com.example",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ANNOTATION,
                classes = org.springframework.stereotype.Controller.class))
@MapperScan("com.example.dao")          // 只写这里，别在 WebConfig 再写一遍
@EnableTransactionManagement            // 开启 @Transactional 的代理支持
@PropertySource("classpath:db.properties")
public class RootConfig {

    @Value("${jdbc.driver}")    private String driver;
    @Value("${jdbc.url}")       private String url;
    @Value("${jdbc.username}")  private String username;
    @Value("${jdbc.password}")  private String password;

    /** 解析 ${} 占位符，必须 static，否则过早实例化导致 @Value 拿不到值 */
    @Bean
    public static PropertySourcesPlaceholderConfigurer propertyConfigurer() {
        return new PropertySourcesPlaceholderConfigurer();
    }

    @Bean(destroyMethod = "close")
    public DataSource dataSource() {
        HikariConfig c = new HikariConfig();
        c.setDriverClassName(driver);
        c.setJdbcUrl(url);
        c.setUsername(username);
        c.setPassword(password);
        c.setMaximumPoolSize(10);
        c.setMinimumIdle(5);
        c.setConnectionTimeout(30000);
        c.setPoolName("SSMPool");
        return new HikariDataSource(c);
    }

    @Bean
    public SqlSessionFactory sqlSessionFactory(DataSource dataSource) throws Exception {
        SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
        factory.setDataSource(dataSource);
        factory.setTypeAliasesPackage("com.example.entity");
        // XML 与接口同包同名时可以省掉，但显式配置最省心
        factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                .getResources("classpath:mapper/*.xml"));

        org.apache.ibatis.session.Configuration cfg = new org.apache.ibatis.session.Configuration();
        cfg.setMapUnderscoreToCamelCase(true);   // create_time → createTime
        cfg.setCacheEnabled(false);              // 二级缓存默认关，先别开
        cfg.setLogImpl(StdOutImpl.class);        // 控制台看 SQL
        factory.setConfiguration(cfg);

        PageInterceptor page = new PageInterceptor();
        Properties p = new Properties();
        p.setProperty("helperDialect", "mysql");
        p.setProperty("reasonable", "true");
        page.setProperties(p);
        factory.setPlugins(new Interceptor[]{page});

        return factory.getObject();              // FactoryBean：必须显式 getObject()
    }

    @Bean
    public PlatformTransactionManager transactionManager(DataSource dataSource) {
        return new DataSourceTransactionManager(dataSource);
    }
}
```

> ⚠️ `setConfiguration()` 和 `setConfigLocation()` **互斥**，同时设置抛 `Property 'configuration' and 'configLocation' can not specified with together`。用 Java Config 就只用 `setConfiguration`，别再放 `mybatis-config.xml`。
> ⚠️ `SqlSessionFactoryBean` 是 `FactoryBean<SqlSessionFactory>`，返回类型写 `SqlSessionFactory` 时 Spring 会自动调 `getObject()`；但如果你在别处手动 `new` 它，记得自己 `getObject()`，否则注入进来的是工厂 Bean 本身。

### 2. WebConfig（Spring MVC）

```java
@Configuration
@EnableWebMvc
@ComponentScan("com.example.controller")
public class WebConfig implements WebMvcConfigurer {

    @Bean
    public InternalResourceViewResolver viewResolver() {
        InternalResourceViewResolver r = new InternalResourceViewResolver();
        r.setPrefix("/WEB-INF/views/");
        r.setSuffix(".jsp");
        return r;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/static/**").addResourceLocations("/static/");
    }

    @Override   // 追加，不是替换（Day 12 踩过的坑）
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        ObjectMapper om = Jackson2ObjectMapperBuilder.json()
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS).build();
        converters.add(0, new MappingJackson2HttpMessageConverter(om));
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns("/login", "/logout", "/static/**", "/api/public/**");
    }
}
```

### 3. WebAppInitializer（替代 web.xml）

```java
public class WebAppInitializer
        extends AbstractAnnotationConfigDispatcherServletInitializer {

    @Override protected Class<?>[] getRootConfigClasses()   { return new Class[]{RootConfig.class}; }
    @Override protected Class<?>[] getServletConfigClasses(){ return new Class[]{WebConfig.class}; }
    @Override protected String[] getServletMappings()       { return new String[]{"/"}; }

    @Override
    protected Filter[] getServletFilters() {
        return new Filter[]{new CharacterEncodingFilter("UTF-8", true)};
    }
}
```

### 4. db.properties

```properties
jdbc.driver=com.mysql.cj.jdbc.Driver
jdbc.url=jdbc:mysql://localhost:3306/user_mgmt?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true
jdbc.username=root
jdbc.password=123456
```

## 三、Mapper 层

### 1. 接口

```java
public interface UserMapper {
    User findById(Long id);
    User findByUsername(String username);
    List<User> search(@Param("keyword") String keyword, @Param("status") Integer status);
    long countByCondition(@Param("keyword") String keyword, @Param("status") Integer status);
    int insert(User user);
    int update(User user);
    int deleteById(Long id);
    int deleteBatch(@Param("ids") List<Long> ids);
}
```

> 💡 两个以上参数**必须** `@Param`，否则 XML 里只能写 `#{arg0}` / `#{param1}`，改名就炸。

### 2. XML（核心片段）

```xml
<mapper namespace="com.example.dao.UserMapper">

    <sql id="baseColumns">id, username, nickname, age, email, status, create_time</sql>

    <select id="search" resultType="User">
        SELECT <include refid="baseColumns"/> FROM sys_user
        <where>
            <if test="keyword != null and keyword != ''">
                AND (username LIKE CONCAT('%', #{keyword}, '%')
                     OR nickname LIKE CONCAT('%', #{keyword}, '%'))
            </if>
            <if test="status != null">AND status = #{status}</if>
        </where>
        ORDER BY id DESC
    </select>

    <insert id="insert" useGeneratedKeys="true" keyProperty="id">
        INSERT INTO sys_user(username, nickname, age, email, status)
        VALUES(#{username}, #{nickname}, #{age}, #{email}, #{status})
    </insert>

    <update id="update">
        UPDATE sys_user
        <set>
            <if test="nickname != null">nickname = #{nickname},</if>
            <if test="age != null">age = #{age},</if>
            <if test="status != null">status = #{status},</if>
        </set>
        WHERE id = #{id}
    </update>

    <delete id="deleteBatch">
        DELETE FROM sys_user WHERE id IN
        <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
    </delete>
</mapper>
```

| 标签 | 解决什么 |
|---|---|
| `<where>` | 自动去掉开头多余的 `AND`/`OR`，全空则不生成 `WHERE` |
| `<set>` | 自动去掉结尾多余的逗号 |
| `<foreach>` | `IN (...)` 批量，注意 `collection` 名字 |
| `<if test>` | 条件拼接，`test` 里是 OGNL，`and` 不能写成 `&&` |
| `<choose>/<when>/<otherwise>` | SQL 版 if-else |

> ⚠️ `resultType="User"` 能省包名，是因为 `setTypeAliasesPackage`；不配就写全限定名。
> ⚠️ `mapUnderscoreToCamelCase` 只对 `resultType` 自动映射生效，一旦你写了 `<resultMap>` 就按你写的来，别再指望驼峰。

### 3. 批量插入：`useGeneratedKeys` 与 `ExecutorType.BATCH`

| 方式 | 写法 | 能拿回自增 id | 适用 |
|---|---|---|---|
| `foreach` 一条多值 INSERT | `INSERT ... VALUES (a),(b),(c)` | ✅（MySQL 驱动会回填，`keyProperty="id"`） | 几十~几千行，要 id |
| `ExecutorType.BATCH` | `SqlSessionTemplate(BATCH)` | ❌（批量模式下 id 不回填） | 上万行、不要 id |
| 循环单条 insert | 最慢，N 次网络往返 | ✅ | 别用 |

```java
// 要 id 的批量：一条 SQL 多值插入
@Insert({"<script>",
  "INSERT INTO article_tag(article_id, tag_id) VALUES",
  "<foreach collection='tagIds' item='tid' separator=','>(#{articleId}, #{tid})</foreach>",
  "</script>"})
int batchInsertRelation(@Param("articleId") Long articleId, @Param("tagIds") List<Long> tagIds);
```

```java
// 不要 id 的大批量：BATCH executor
@Bean
public SqlSessionTemplate batchSqlSessionTemplate(SqlSessionFactory f) {
    return new SqlSessionTemplate(f, ExecutorType.BATCH);
}
```

> ⚠️ `ExecutorType.BATCH` 在**已有事务**的连接上切换会抛 `Cannot change the ExecutorType when there is an existing transaction`。要么整个方法都用 BATCH 模板，要么别在事务里换。

### 4. resultMap：一对一与一对多

`resultType` 只能平铺映射一张表。多表联查要「把 A 塞进 B 的属性里」时用 `resultMap` + `association` / `collection` —— Day 14 的「文章带作者和标签」全靠这一段。

```xml
<resultMap id="articleWithAuthor" type="Article" autoMapping="true">
    <id column="id" property="id"/>
    <association property="author" javaType="User" columnPrefix="u_">
        <id column="id" property="id"/>
        <result column="username" property="username"/>
    </association>
    <collection property="tags" ofType="Tag" columnPrefix="t_">
        <id column="id" property="id"/>
        <result column="name" property="name"/>
    </collection>
</resultMap>

<select id="findDetail" resultMap="articleWithAuthor">
    SELECT a.id, a.title, a.content, a.create_time,
           u.id AS u_id, u.username AS u_username,
           t.id AS t_id, t.name AS t_name
    FROM article a
    LEFT JOIN sys_user u    ON u.id = a.user_id
    LEFT JOIN article_tag r ON r.article_id = a.id
    LEFT JOIN tag t         ON t.id = r.tag_id
    WHERE a.id = #{id}
</select>
```

| 要素 | 作用 |
|---|---|
| `autoMapping="true"` | 没声明的同名列自动映射，少写一堆 `<result>` |
| `columnPrefix` | 关联表的列统一加前缀（`u_`、`t_`），避免 `id` 撞名 —— **不写前缀，JOIN 多张表时 `id` 必然互相覆盖** |
| `<id>` | 不只映射主键，还决定「哪些行合并成同一个对象」，一对多必须写 |

> ⚠️ 一对多 + 分页是经典陷阱：`LEFT JOIN` 出来的是笛卡尔积行数，PageHelper 按「行」分页，于是「每页 10 条」变成「每页 10 行、实际 3 篇文章」。**做法：先分页查主表，再按 id 批量查关联表**，别在一条 SQL 里既 JOIN 一对多又分页。

## 四、Service 层与事务

### 1. 基本写法

```java
@Service
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;
    public UserServiceImpl(UserMapper userMapper) { this.userMapper = userMapper; }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void save(User user) {
        if (userMapper.findByUsername(user.getUsername()) != null) {
            throw new BusinessException("用户名已存在");
        }
        user.setPassword(MD5Util.encrypt(user.getPassword()));
        if (user.getStatus() == null) user.setStatus(1);
        userMapper.insert(user);
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<User> findByPage(String keyword, Integer status, int page, int size) {
        PageHelper.startPage(page, size);              // 必须紧跟目标查询
        List<User> list = userMapper.search(keyword, status);
        return PageResult.of(new PageInfo<>(list));
    }
}
```

> 事务**只加在 Service 的 public 方法**上：Controller 加事务 = 把 HTTP 边界拖进数据库连接，一个慢请求占一条连接；Mapper 接口上加事务没意义（它本身就是 SQL 的最外层）。

### 2. `@Transactional` 的六个失效场景

> **💡 深挖：每种失效的「为什么」**
>
> 前提：`@Transactional` 靠**代理**生效 —— Spring 给你的 Service 注入的是代理对象，代理在方法外层开事务、提交、回滚。
>
> | 场景 | 表现 | 为什么会失效 |
> |---|---|---|
> | **① 同类自调用** | `this.b()` 里 `b()` 的注解完全不生效 | 调用发生在**目标对象内部**，`this` 是原始对象不是代理，代理根本没被经过，AOP 拦截器不会执行 |
> | **② 方法非 public** | `private` / `protected` / 包级方法加了注解无效 | CGLIB 只能重写可继承的方法，Spring 的 `AbstractFallbackTransactionAttributeSource` 对非 public 方法直接返回 null 属性；Spring 6 也不再支持它 |
> | **③ 异常被 catch** | 方法里 `try{...}catch{ log }` 后正常返回 | 代理靠**异常向外抛出**来判断失败。异常被吞掉，代理看到的是「正常返回」，于是 commit |
> | **④ 抛检查异常** | `throw new IOException()` 后数据仍落库 | 默认 `rollbackFor` 只有 `RuntimeException` 和 `Error`（`DefaultTransactionAttribute.rollbackOn` 的判断），检查异常走 commit 分支 |
> | **⑤ 多线程** | 方法里 `new Thread` / 线程池里操作数据库，主线程回滚了子线程没回滚 | 事务上下文存在 `TransactionSynchronizationManager` 的 **ThreadLocal** 里，子线程拿不到，等于新开一个独立事务 |
> | **⑥ 数据源/事务管理器不匹配** | 多数据源时，A 库的操作被 B 库的事务管理器管，或 Mapper 用的是另一个 `SqlSessionFactory` | `@Transactional` 默认找容器里唯一的 `PlatformTransactionManager`；Manager 绑的是 `DataSourceX`，而你的 Mapper 走的是 `DataSourceY`，两者不是一个连接，回滚对 Y 无效 |
>
> 附赠两个「假失效」：MySQL 表用了 **MyISAM** 引擎（引擎本身不支持事务，建表 SQL 忘了 `ENGINE=InnoDB`）；根本没加 `@EnableTransactionManagement`（没有代理，注解纯装饰）。
>
> 修法排序：`rollbackFor = Exception.class` 先补上 → 自调用改注入 `self` 或拆类 → 别 catch 或 catch 后 `TransactionAspectSupport.currentTransactionStatus().setRollbackOnly()` → 检查是不是在异步线程里。

### 3. 七种传播行为

> **💡 深挖：传播行为到底在决定什么**
>
> 它回答一个问题：**当前方法被调用时，如果外层已经有事务了，我怎么办？**（`@Transactional` 只对「跨 Bean 的代理调用」有意义，自调用看第 ②条）
>
> | 传播 | 外层有事务 | 外层无事务 | 典型用途 |
> |---|---|---|---|
> | `REQUIRED`（默认） | 加入，同一个物理事务 | 新建 | 99% 的 Service 方法 |
> | `REQUIRES_NEW` | **挂起**外层，自己新开一个独立事务 | 新建 | 记日志、发消息，主流程回滚也要留痕 |
> | `NESTED` | 建**保存点**（savepoint），可单独回滚到保存点 | 等价 REQUIRED | 子步骤失败但主流程要继续 |
> | `SUPPORTS` | 加入 | 以非事务方式执行 | 查询方法 |
> | `NOT_SUPPORTED` | 挂起外层，非事务执行 | 非事务执行 | 耗时统计、调用不支持事务的外部接口 |
> | `MANDATORY` | 加入 | **抛异常** | 强制「必须在事务里被调用」 |
> | `NEVER` | **抛异常** | 非事务执行 | 强制「不许在事务里调用」 |
>
> 三个容易混的点：`REQUIRES_NEW` 与 `NESTED` 的区别是**物理连接**——前者要第二条连接（连接池里多占一条，嵌套深了会耗尽），后者复用同一条连接靠 savepoint；`NESTED` 只对 `DataSourceTransactionManager`（JDBC）有效，JTA 不支持；`REQUIRES_NEW` 挂起时，内层事务提交后**外层再回滚也带不走它**，这就是「日志一定要留下」的实现方式。

```java
@Service
public class LogService {
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void saveLog(String msg) { logMapper.insert(new Log(msg)); }
}
```

### 4. 隔离级别、`readOnly`、`rollbackFor`

```java
@Transactional(
    propagation = Propagation.REQUIRED,
    isolation   = Isolation.REPEATABLE_READ,
    timeout     = 30,                    // 秒，超时抛 TransactionTimedOutException
    readOnly    = true,
    rollbackFor = Exception.class,
    noRollbackFor = BusinessException.class
)
public List<User> findAll() { ... }
```

| 属性 | 默认 | 要点 |
|---|---|---|
| `isolation` | `DEFAULT`（MySQL = REPEATABLE_READ） | 只有跨库/跨表一致性敏感时才显式指定 |
| `readOnly` | `false` | 给数据库「只读」提示：MySQL 可省掉事务 ID 分配、某些驱动禁掉写；**也能防手滑写库**（Hibernate 会校验，MyBatis 只是提示，不拦） |
| `rollbackFor` | `RuntimeException` + `Error` | 生产环境统一写 `Exception.class`，别指望每个开发记得只抛运行时异常 |
| `timeout` | -1 | 事务级超时，秒 |

| 隔离级别 | 脏读 | 不可重复读 | 幻读 |
|---|---|---|---|
| `READ_UNCOMMITTED` | ✅ 会 | ✅ 会 | ✅ 会 |
| `READ_COMMITTED` | ❌ | ✅ 会 | ✅ 会 |
| `REPEATABLE_READ`（MySQL 默认） | ❌ | ❌ | InnoDB 靠间隙锁基本挡住 |
| `SERIALIZABLE` | ❌ | ❌ | ❌ |

### 5. 一级缓存：为什么同一事务里查两次只发一条 SQL

`DefaultSqlSession` 内部有个 `localCache`（本质是 `HashMap`）。**同一个 `SqlSession`** 内，`statement + 参数 + SQL` 完全相同，第二次直接命中缓存。

- 一个 `SqlSessionTemplate` 操作 = 复用当前事务的 `SqlSession`，所以在**同一个 `@Transactional` 方法里**查两次同一个 id，只发一条 SQL。
- 出了事务，每次操作都是新 `SqlSession`，一级缓存立即失效 —— 这就解释了「测试时缓存命中、线上每次都是新数据」。
- 同一事务里做过 `INSERT/UPDATE/DELETE`（哪怕改的是别的表），MyBatis 会 `clearCache()`，缓存全清。

| 缓存 | 作用域 | 默认 | 风险 |
|---|---|---|---|
| 一级缓存 | 一次 `SqlSession`（≈ 一个事务） | 开 | 事务内读到自己的旧结果，跨方法调试时很迷惑 |
| 二级缓存 | 一个 `namespace`，跨 `SqlSession` | 关（`cacheEnabled=false`） | 多表联查脏读，分布式下必须换 Redis |

> 💡 二级缓存不是「开了就快」：key 只按 `namespace + statement + 参数` 算，别的 Mapper 改了同一张表它不感知。生产上关掉，用 Redis 自己控制失效。

### 6. 怎么验证事务真的生效

```java
// 临时加在 Service 里，确认当前线程真的处在事务中
System.out.println("inTx = " + TransactionSynchronizationManager.isActualTransactionActive());
```

| 手段 | 看到什么 |
|---|---|
| 上面那一行 | `inTx = false` 就是没进事务，直接查 `@EnableTransactionManagement` 与代理问题 |
| 打开事务日志 | `Creating new transaction` / `Participating in existing transaction` / `Initiating transaction rollback` 一路可见 |
| 在 `save` 里看调用栈 | 栈里有 `TransactionInterceptor.invoke` → 走了代理；只有 `UserServiceImpl.save` → 自调用 |
| 断点看 `this` | `this` 是 `UserServiceImpl` → 没代理；是 `UserServiceImpl$$SpringCGLIB$$0` → 有代理 |

```properties
# 只开事务与 Mapper 的日志，别整体开 DEBUG
logging.level.org.springframework.transaction.interceptor=TRACE
logging.level.com.example.dao=DEBUG
```

## 五、Controller 层

### 1. JSON 版：`@RestController` + `Result<T>`

三层代码各留一份完整示例即可，其余按同样形状写。

```java
@RestController
@RequestMapping("/api/users")
public class UserApiController {

    private final UserService userService;
    public UserApiController(UserService userService) { this.userService = userService; }

    @GetMapping
    public Result<PageResult<User>> list(@RequestParam(required = false) String keyword,
                                        @RequestParam(defaultValue = "1") int page,
                                        @RequestParam(defaultValue = "10") int size) {
        return Result.success(userService.findByPage(keyword, null, page, size));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Result<User> create(@RequestBody @Valid User user) {
        userService.save(user);
        return Result.success(user);
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.success();
    }
}
```

### 2. JSP 版控制器：与 JSON 版只差一个返回值

```java
@Controller
@RequestMapping("/users")
public class UserController {

    private final UserService userService;
    public UserController(UserService userService) { this.userService = userService; }

    @GetMapping
    public String list(@RequestParam(required = false) String keyword,
                       @RequestParam(defaultValue = "1") int page,
                       Model model) {
        model.addAttribute("pageResult", userService.findByPage(keyword, null, page, 10));
        model.addAttribute("keyword", keyword);        // 回显搜索框，翻页不丢条件
        return "user-list";
    }

    @GetMapping("/add")
    public String addForm() { return "user-form"; }

    @GetMapping("/edit")
    public String editForm(@RequestParam Long id, Model model) {
        model.addAttribute("user", userService.findById(id));
        return "user-form";
    }

    @PostMapping("/save")
    public String save(User user, Model model) {
        try {
            userService.save(user);
            return "redirect:/users";                   // PRG：防刷新重复提交
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            model.addAttribute("user", user);           // 回填输入，别让人重打一遍
            return "user-form";
        }
    }

    @GetMapping("/delete")
    public String delete(@RequestParam Long id) {
        userService.delete(id);
        return "redirect:/users";
    }
}
```

> 💡 保存后为什么用 `redirect:` 而不是 `forward`：`forward` 之后浏览器地址还停在 `/users/save`，用户按 F5 就再提交一次；`redirect` 让浏览器重新 GET `/users`，刷新安全。这叫 **PRG（Post-Redirect-Get）**。
> 💡 表单里的业务异常必须在本方法 `try-catch`：`@RestControllerAdvice` 只对 `@RestController` 生效，普通 `@Controller` 抛出去就是 Tomcat 的 500 错误页。

### 3. 登录

```java
@Controller
public class LoginController {

    private final UserService userService;
    public LoginController(UserService userService) { this.userService = userService; }

    @GetMapping("/login")
    public String page() { return "login"; }

    @PostMapping("/login")
    public String login(@RequestParam String username, @RequestParam String password,
                        HttpSession session, Model model) {
        User user = userService.login(username, password);
        if (user == null) {
            model.addAttribute("error", "用户名或密码错误");
            model.addAttribute("username", username);
            return "login";                              // 回显，不能 redirect，否则提示会丢
        }
        session.setAttribute("loginUser", user);
        return "redirect:/users";
    }

    @GetMapping("/logout")
    public String logout(HttpSession session) {
        session.invalidate();
        return "redirect:/login";
    }
}
```

`userService.login()` 里做三件事：按用户名查、校验 `status`（禁用则抛 `BusinessException("账号已被禁用")`）、MD5 加盐比对密码。**比对密码不进 Controller。**

### 4. 视图层速查（JSP + JSTL）

```jsp
<%@ page contentType="text/html;charset=UTF-8" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<table>
  <c:forEach items="${pageResult.list}" var="u">
    <tr>
      <td>${u.id}</td>
      <td><c:out value="${u.username}"/></td>   <%-- 转义，防 XSS --%>
      <td>${u.status == 1 ? '正常' : '禁用'}</td>
      <td><a href="${pageContext.request.contextPath}/users/edit?id=${u.id}">编辑</a></td>
    </tr>
  </c:forEach>
</table>

<c:if test="${pageResult.pageNum > 1}">
  <a href="?page=${pageResult.pageNum - 1}&keyword=${keyword}">上一页</a>
</c:if>
<span>${pageResult.pageNum} / ${pageResult.pages} 页，共 ${pageResult.total} 条</span>
<c:if test="${pageResult.pageNum < pageResult.pages}">
  <a href="?page=${pageResult.pageNum + 1}&keyword=${keyword}">下一页</a>
</c:if>
```

- `jakarta.tags.core` 是 JSTL 3.0 的新 URI（旧的 `http://java.sun.com/jsp/jstl/core` 在 Tomcat 10.1 下已废弃）。
- `${pageContext.request.contextPath}` 拼绝对路径，否则应用部署在 `/ssm-demo` 上下文时相对链接全 404。
- 翻页链接要**带上当前筛选条件**（`keyword`、`status`），否则一翻页搜索就失效——这是最常见的「功能看起来是好的」类 bug。
- 表单回显用 `${user.username}`，密码框永远不回显。

## 六、统一返回与全局异常

```java
public class Result<T> {
    private int code;
    private String msg;
    private T data;

    public static <T> Result<T> success(T data) { ... }        // code=200
    public static <T> Result<T> success() { return success(null); }
    public static <T> Result<T> error(int code, String msg) { ... }
    // 省略 getter/setter
}

public class BusinessException extends RuntimeException {
    private final int code;
    public BusinessException(String msg) { this(500, msg); }
    public BusinessException(int code, String msg) { super(msg); this.code = code; }
    public int getCode() { return code; }
}
```

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException e) {
        return Result.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValid(MethodArgumentNotValidException e) {
        return Result.error(400, e.getBindingResult().getFieldError().getDefaultMessage());
    }

    /** 数据库层异常单独接：把堆栈留在日志里，别透给前端 */
    @ExceptionHandler(DataAccessException.class)
    public Result<Void> handleDb(DataAccessException e) {
        log.error("DB error", e);
        return Result.error(500, "数据操作失败");
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {
        log.error("未捕获异常", e);
        return Result.error(500, "系统异常");
    }
}
```

> ⚠️ `@Transactional` 回滚发生在 Service 方法抛出时，`@ExceptionHandler` 在 Controller 之后才执行 —— **顺序是「事务先回滚，异常才被接住」**，所以用 `BusinessException` 表达业务失败、靠全局处理器转成响应，不会影响回滚（它是 `RuntimeException`，默认就回滚）。

## 七、常见坑与排错

| 现象 | 根因 | 修复 |
|---|---|---|
| `Invalid bound statement (not found): com.example.dao.UserMapper.findById` | XML 没被加载、`namespace` 写错、方法名与 `id` 不一致、XML 放在 `java/` 下没进 `target/classes` | 查 `setMapperLocations` 的 pattern；`mvn clean` 后看 `target/classes/mapper/` 有没有文件 |
| `NoSuchBeanDefinitionException: ...UserMapper` | 漏 `@MapperScan`，或扫描的包名不对 | 加注解；确认接口在 `com.example.dao` 下 |
| `Property 'sqlSessionFactory' or 'sqlSessionTemplate' are required` | `MapperFactoryBean` 没拿到工厂：`@MapperScan` 写在了子容器而工厂在父容器 | 把 `@MapperScan` 移到 RootConfig |
| 事务不回滚 | 六种失效场景之一 | 见第四节表格，先补 `rollbackFor` |
| `Cannot change the ExecutorType when there is an existing transaction` | 事务里切换了 BATCH 执行器 | 统一用 BATCH 模板，或移出事务 |
| `Mapped Statements collection already contains value for ...` | XML 被加载两次（`mapperLocations` 与 `mybatis-config.xml` 同时配） | 二选一 |
| `Access denied for user 'root'@'localhost'` | 密码错 / MySQL 8 要 `allowPublicKeyRetrieval=true` | 改 `db.properties` |
| `Unknown database 'user_mgmt'` | 库没建，或 URL 里库名拼错 | `CREATE DATABASE` |
| `Communications link failure` | MySQL 没启动 / 端口不对 / `serverTimezone` 缺失导致时区报错 | 先 `mysql -uroot -p` 验证连通 |
| PageHelper 分页不生效 | `startPage` 与查询之间隔了别的 SQL（包括 count 查询） | `startPage` 紧贴目标查询的上一行 |
| 分页 total 恒为 0 | 用了 `PageInfo` 但查询返回的是自定义 `List` 包装 | 直接用 `PageInfo<>(list)` |
| 中文乱码 | 无 `CharacterEncodingFilter` 或 JDBC URL 缺 `characterEncoding=utf8` | 两处都补 |
| 启动报 `javax/servlet/...` 找不到 | `mybatis-spring` 用了 2.x，或 servlet-api 没写 `provided` | 升到 3.0.x |
| `@Transactional` 有效但数据仍写进去了 | 表引擎是 MyISAM | `ALTER TABLE ... ENGINE=InnoDB` |

## 八、递进式练习

### 任务 1（基础）：跑通一条链路
配好三个配置类，写 `UserMapper.findById` + `UserService.findById` + `UserApiController`。
**验收**：`curl localhost:8080/api/users/1` 返回 `{"code":200,...}`；控制台能看到 MyBatis 打印的 SQL 和参数。

### 任务 2（综合）：验证事务
写 `transfer(fromId, toId, amount)`：扣款 → 故意 `throw new RuntimeException()` → 观察两边余额都没变；再把注解改成不带 `rollbackFor`、把异常换成 `IOException`，观察**没回滚**。
**验收**：能对着第四节的表说出每一次改动的失效原因。

### 任务 3（进阶）：让「记日志」活下来
`createOrder()` 里写业务表后调用 `logService.saveLog()`（`REQUIRES_NEW`），然后让 `createOrder` 抛异常。
**验收**：业务表回滚、日志表有新记录；把 `REQUIRES_NEW` 改成默认 `REQUIRED` 再跑一次，日志也回滚了 —— 一句话解释差别。

## 九、从零搭建：按序执行

每步都能独立验证，出错时立刻知道卡在哪一步，不要攒到最后一起调。

| # | 动作 | 验证方式 |
|---|---|---|
| 1 | 建库建表（`ENGINE=InnoDB`）、插一条测试数据 | `select * from sys_user;` 有结果 |
| 2 | `pom.xml` 加依赖，`packaging` 用 `war` | `mvn clean package` 输出 `BUILD SUCCESS` |
| 3 | 写 `db.properties` | 先用 `mysql -uroot -p` 连一次确认账号密码 |
| 4 | 写 `RootConfig`（数据源 → 工厂 → 事务管理器） | 启动 Tomcat 日志无异常即通过 |
| 5 | 写 `UserMapper` 接口 + XML | 临时用 `@PostConstruct` 调一次 `findById` 打结果 |
| 6 | 写 `WebConfig` + `WebAppInitializer` | `curl /api/users` 返回 200 |
| 7 | 加 `@Transactional` | 故意抛异常，看数据有没有回滚 |
| 8 | 加 `@RestControllerAdvice` | 抛 `BusinessException`，响应应为 `{"code":...}` |
| 9 | 加 `CharacterEncodingFilter` + 静态资源放行 | 中文表单不乱码、CSS 能加载 |
| 10 | 加 `LoginInterceptor` | 未登录访问 `/users` 被重定向 |
| 11 | 配视图解析器，写第一个 `user-list.jsp` | 页面能渲染出数据 |
| 12 | 打开 SQL 日志，整体回归一遍 | 控制台每条 SQL 与参数都对得上 |

> 💡 第 4、5 步是最容易卡住的地方。**先让 `SqlSessionFactory` 建出来**（哪怕一个 Mapper 都不写），再写第一个查询。工厂起不来时去写业务代码，等于在漏水的船上刷漆。

## 十、小结

### 一句话记住

- 三件事：`SqlSessionFactoryBean` 造工厂 → `@MapperScan` 造代理 → `SqlSessionTemplate` 把 SqlSession 绑到 Spring 事务上。
- 两个容器：父容器放 Service/Mapper/事务，子容器放 Controller；子能看父，父看不到子。
- 代理才管事：自调用不走代理、非 public 不代理、异常被吞等于成功、检查异常默认不回滚。
- 默认 `REQUIRED`；要「外层回滚也不影响我」用 `REQUIRES_NEW`（多占一条连接），要「只回滚到某一步」用 `NESTED`（savepoint）。
- 生产口诀：`rollbackFor = Exception.class`，事务只加 Service 的 public 方法。

### 高频面试题

1. **MyBatis 的 Mapper 接口没有实现类，为什么能注入？**
   `@MapperScan` 注册 `MapperScannerConfigurer`，为每个接口生成 `MapperFactoryBean`，`getObject()` 用 JDK 动态代理创建代理对象，代理里通过 `SqlSessionTemplate` 执行 `namespace + id` 对应的 SQL。
2. **`@Transactional` 加在 Controller 上会怎样？**
   语法上能生效（Controller 也在容器里），但事务边界会覆盖整个请求处理，把连接占满、把视图渲染也纳入事务，属于反模式；且加了 `@ResponseBody` 后异常已被转换，回滚判断会失真。
3. **`REQUIRES_NEW` 和 `NESTED` 的区别？**
   `REQUIRES_NEW` 挂起外层、另开物理事务（需要第二条连接，内层提交后外层回滚带不走）；`NESTED` 在同一连接上建 savepoint，可回滚到保存点，但只支持 JDBC 事务管理器。
4. **为什么自调用事务会失效？怎么修？**
   因为调用没经过代理对象。修法：注入自身（`@Autowired private UserService self`）、用 `AopContext.currentProxy()`（需 `@EnableAspectJAutoProxy(exposeProxy = true)`）、或把方法拆到另一个 Bean。
5. **父容器里的 Service 能注入子容器里的 Controller 吗？**
   不能。`ApplicationContext` 的 `getBean` 只向父级查找，不向子级查找；强行注入会 `NoSuchBeanDefinitionException`。

### 明日衔接

Day 14 用这套骨架写博客系统：文章 + 标签的多对多要在一个事务里完成（本篇的 `useGeneratedKeys` 拿 id 正好用上）、点赞靠唯一索引 + `DuplicateKeyException` 做幂等、PageHelper 在多表 JOIN 下会改写 count 语句（本篇的 `startPage` 紧贴查询在这里变成关键细节）。
