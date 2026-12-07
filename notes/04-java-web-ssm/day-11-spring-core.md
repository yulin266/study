# Day11：Spring 核心（IoC、DI、AOP）

> 主线：Day11 / 14 · 从"自己 new 对象"切换到"容器管对象"，为 Day13 的 SSM 整合打地基 → 上一篇 Day10 MyBatis 进阶 / 下一篇 Day12 Spring MVC
> 本篇解决：IoC 到底反转了什么、Bean 从哪来又活多久、`@Autowired` 为什么有时报"找到 2 个"、AOP 的代理是怎么套上去的、循环依赖为什么能靠"三级缓存"绕过去。

## 一、Spring 是什么

一句话：**一个管理对象生命周期 + 帮你把对象连起来 + 顺手在连接处插入公共逻辑的容器**。

| 能力 | 解决的问题 | 本项目里的用处 |
|---|---|---|
| IoC 容器 | 对象由谁创建、由谁持有 | `UserService`、`UserDao`、`DataSource` 都交给它 |
| DI 依赖注入 | 对象之间怎么互相拿到 | Service 里不写 `new UserDaoImpl()` |
| AOP 面向切面 | 日志/事务/权限这类"横切"逻辑不侵入业务 | 声明式事务、日志切面 |
| 事务管理 | 一组 SQL 要么全成功要么全回滚 | Day13 的 `@Transactional` |
| MVC | 请求怎么进到 Controller | Day12 |
| 与 MyBatis 集成 | `SqlSessionFactory` 交给容器管 | Day13 |

三个核心词的关系：**IoC 是设计原则（控制权反转），DI 是实现手段（把依赖注入进去），AOP 是另一条独立的增强线**。前两个是一件事的两面，第三个是"在方法调用前后插一层"。

## 二、IoC 与 DI

### 1. 从 `new` 到注入

不用 Spring 时的写法：

```java
public class UserServiceImpl {
    // 自己 new：编译期就把 Service 焊死在 DaoImpl 上
    private UserDao userDao = new UserDaoImpl();
}
```

三个具体痛点，不是"代码不好看"这种虚话：

1. **换实现要改源码**：想换成 `UserDaoMyBatisImpl` 或者给测试塞一个假实现，必须改这一行并重新编译。
2. **依赖链一长就爆炸**：`UserDaoImpl` 需要 `DataSource`，`DataSource` 需要读配置……构造函数里一路 `new` 下去，谁创建谁就要负责整条链。
3. **没法共享**：两个 Service 各自 `new` 一个 `DataSource`，就是两个连接池、两份连接、两倍资源。

> **💡 深挖：IoC 反转的到底是什么"控制权"，DI 的三种方式怎么选**
> 反转的不是"调用方向"，而是**对象创建与依赖装配的控制权**：原来由 `UserServiceImpl` 自己在构造函数/字段初始化时决定"我要一个 `UserDaoImpl`"，现在这个决定权交给容器——容器读配置（注解/XML/Java Config）知道"`UserDao` 这个类型该用哪个实现、该活多久"，然后在合适的时机把对象塞进去。所以调用方向没变（Service 仍然调 Dao），变的是**谁掌握"用哪个实现、什么时候创建"**。这就是为什么 IoC 也叫"好莱坞原则"：*Don't call us, we'll call you*。
> DI 的三种写法，取舍差别很大：
> | 方式 | 代码 | 优点 | 缺点 |
> |---|---|---|---|
> | 构造器注入 | `public UserServiceImpl(UserDao dao) { this.dao = dao; }` | 依赖可用 `final`（不可变、线程安全）；对象创建完成即"就绪"，不会有半成品状态；缺依赖启动期就报错；**测试时直接 `new` 传入假对象**，不需要 Spring | 依赖多时构造器参数很长；字段不能是可选依赖 |
> | Setter 注入 | `@Autowired public void setDao(UserDao dao)` | 适合**可选**依赖、可重新配置 | 对象创建后可能处于"依赖还没注入"的中间态，调用方拿到的可能是半成品；字段不能 final |
> | 字段注入 | `@Autowired private UserDao dao;` | 写得最短，教程里到处都是 | **不可变性和可测性双输**：字段不能 final，脱离容器无法 `new` 出来测试（只能反射塞）；隐藏依赖关系——构造器一眼看清依赖，字段散落在类里；还容易写出循环依赖（本来构造器注入会在启动时报错暴露出来） |
> Spring 官方文档从 4.x 起明确推荐**构造器注入**，理由正是前三条：**不可变、非空保证、便于单元测试**。第四条隐含收益：**它会主动暴露循环依赖**——两个类互相构造器依赖时，容器启动即失败，而不是靠字段注入"悄悄跑起来、某天线上才炸"。所以"字段注入能容忍循环依赖"不是优点，是掩盖问题。**本项目统一用构造器注入**：依赖为 `final`，`@Autowired` 甚至可以省略（Spring 4.3 起单构造器自动注入）。

### 2. 最小可跑示例

依赖（`pom.xml`，Spring 6 要求 JDK 17+，且全面改用 `jakarta.*`）：

```xml
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-context</artifactId>
    <version>6.1.6</version>
</dependency>
<dependency>
    <groupId>jakarta.annotation</groupId>
    <artifactId>jakarta.annotation-api</artifactId>
    <version>2.1.1</version>
</dependency>
```

```java
public interface UserDao {
    User findById(Long id);
}

@Repository
public class UserDaoImpl implements UserDao {
    private final JdbcTemplate jdbc;          // 同样由容器注入

    public UserDaoImpl(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Override
    public User findById(Long id) {
        return jdbc.queryForObject(
                "SELECT id, username, nickname FROM sys_user WHERE id = ?",
                (rs, i) -> new User(rs.getLong("id"), rs.getString("username"), rs.getString("nickname")),
                id);
    }
}

@Service
public class UserServiceImpl {
    private final UserDao userDao;             // final：依赖不可变

    public UserServiceImpl(UserDao userDao) {  // 单构造器，@Autowired 可省
        this.userDao = userDao;
    }

    public String describe(Long id) {
        User u = userDao.findById(id);
        return u == null ? "无此用户" : u.getNickname() + "(" + u.getUsername() + ")";
    }
}
```

```java
@Configuration
@ComponentScan("com.example")
public class AppConfig {

    @Bean(destroyMethod = "close")
    public HikariDataSource dataSource() {
        HikariDataSource ds = new HikariDataSource();
        ds.setJdbcUrl("jdbc:mysql://localhost:3306/blog?serverTimezone=Asia/Shanghai");
        ds.setUsername("root");
        ds.setPassword("123456");
        ds.setMaximumPoolSize(10);
        return ds;
    }

    @Bean
    public JdbcTemplate jdbcTemplate(HikariDataSource ds) {   // 参数即依赖，容器自动找
        return new JdbcTemplate(ds);
    }
}

public class Main {
    public static void main(String[] args) {
        try (AnnotationConfigApplicationContext ctx =
                     new AnnotationConfigApplicationContext(AppConfig.class)) {
            UserServiceImpl service = ctx.getBean(UserServiceImpl.class);
            System.out.println(service.describe(1L));
        }
    }
}
```

这里能看出 DI 的实际形态：`UserServiceImpl` 从头到尾没有出现过 `new UserDaoImpl()`，也没有出现过 `DataSource`——**它只声明"我需要什么类型"，剩下的由容器装配**。

### 3. `@Configuration` 的 `proxyBeanMethods` 是干什么的

上面 `AppConfig` 里 `sqlSessionFactory(DataSource ds)`、`dataSource()` 这类方法，如果你在另一个 `@Bean` 方法里**直接调用**它（`dataSource()` 而不是注入），会拿到同一个对象还是新对象？这取决于配置类的模式：

```java
@Configuration(proxyBeanMethods = true)      // full 模式（默认）：CGLIB 代理配置类
public class FullConfig {
    @Bean public DataSource ds() { return build(); }
    @Bean public JdbcTemplate jdbc() {
        return new JdbcTemplate(ds());        // 走代理 → 返回容器里的那个单例
    }
}

@Configuration(proxyBeanMethods = false)     // lite 模式：不代理，普通类
public class LiteConfig {
    @Bean public DataSource ds() { return build(); }
    @Bean public JdbcTemplate jdbc() {
        return new JdbcTemplate(ds());        // 直接调用 → 又 new 了一个 DataSource！
    }
}
```

| 模式 | `proxyBeanMethods` | 对 `@Bean` 方法的内部调用 | 代价 |
|---|---|---|---|
| full | `true`（Spring `@Configuration` 默认） | 被拦截，**返回容器里的单例**，`@Bean` 语义完整 | 需要 CGLIB 生成子类，启动稍慢 |
| lite | `false` | 真实方法调用，**每调一次 new 一个**，等于丢掉单例语义 | 无代理开销 |

> ⚠️ 两个坑：① full 模式下 **`@Configuration` 类不能是 `final`**，CGLIB 生成不了子类，启动直接失败；② Spring Boot 2.x 起 `@SpringBootApplication` 默认 `proxyBeanMethods = false`（lite），所以**在 Boot 里不要在一个 `@Bean` 方法里直接调另一个 `@Bean` 方法**，必须用参数注入——很多"连接池建了两个"的怪现象就是这么来的。SSM 用 `@Configuration`（默认 full）时没有这个问题，但把 `@Bean` 方法改成靠参数注入，是两种环境都安全的写法。

## 三、容器与启动流程

### 1. `BeanFactory` vs `ApplicationContext`

| 维度 | `BeanFactory` | `ApplicationContext` |
|---|---|---|
| 定位 | 最底层的 IoC 容器接口 | 在它之上的"企业级"容器（组合了 `ListableBeanFactory` 等） |
| Bean 何时创建 | **首次 `getBean` 才创建**（懒） | 启动时预实例化所有非懒单例（默认） |
| AOP 自动代理 | 需手动注册 `AnnotationAwareAspectJAutoProxyCreator` | 自动（`@EnableAspectJAutoProxy` 注册后即生效） |
| 国际化 / 事件 / 资源加载 | 无 | 有（`MessageSource`、`ApplicationEvent`、`ResourceLoader`） |
| 实际使用 | 几乎不用（资源受限环境） | **一律用它**：`AnnotationConfigApplicationContext`（注解配置）、`ClassPathXmlApplicationContext`（XML） |

我们全程用 `AnnotationConfigApplicationContext`。Web 环境里由 `ContextLoaderListener` / `DispatcherServlet` 帮你创建（Day12、Day13）。

### 2. `refresh()` 的十二步

`new AnnotationConfigApplicationContext(AppConfig.class)` 内部几乎只是调了 `refresh()`。这是**整篇笔记里最值得背下来的一段**，因为所有"Bean 什么时候被创建""为什么 `@PostConstruct` 还没执行""`${}` 什么时候被解析"的问题都能在这里找到答案：

| 步骤 | 方法 | 干了什么 |
|---|---|---|
| 1 | `prepareRefresh()` | 记录启动时间、校验必需属性、初始化占位符环境 |
| 2 | `obtainFreshBeanFactory()` | 创建 `DefaultListableBeanFactory`，把 XML/注解的 `BeanDefinition` 加载进来 |
| 3 | `prepareBeanFactory()` | 注册内置组件：`ApplicationContextAwareProcessor`、`BeanPostProcessor` 检测器、可解析依赖（`BeanFactory`、`ResourceLoader` 等） |
| 4 | `postProcessBeanFactory()` | 留给子类扩展（Web 容器在这里注册 `ServletContext` 相关 scope） |
| 5 | **`invokeBeanFactoryPostProcessors()`** | 执行所有 `BeanFactoryPostProcessor`。**`ConfigurationClassPostProcessor` 在这解析 `@Configuration`/`@ComponentScan`/`@Bean`**，`PropertySourcesPlaceholderConfigurer` 在这解析 `${...}`。扫描出来的 `BeanDefinition` 此刻才进容器 |
| 6 | **`registerBeanPostProcessors()`** | 实例化并注册所有 `BeanPostProcessor`（`AutowiredAnnotationBeanPostProcessor`、`CommonAnnotationBeanPostProcessor` 负责 `@PostConstruct`/`@Resource`、`AnnotationAwareAspectJAutoProxyCreator` 负责 AOP） |
| 7 | `initMessageSource()` | 国际化 |
| 8 | `initApplicationEventMulticaster()` | 事件广播器 |
| 9 | `onRefresh()` | 子类扩展点（Spring Boot 在这里创建内嵌 Tomcat） |
| 10 | `registerListeners()` | 注册事件监听器 |
| 11 | **`finishBeanFactoryInitialization()`** | 调 `beanFactory.preInstantiateSingletons()`，**逐个 `getBean` 实例化所有非懒加载单例**（构造 → 注入 → 初始化 → AOP 代理） |
| 12 | `finishRefresh()` | 清缓存、发布 `ContextRefreshedEvent`、启动 `Lifecycle` Bean |

> **💡 深挖：为什么第 5、6、11 步的顺序不能换**
> 第 5 步（`invokeBeanFactoryPostProcessors`）改的是**元数据**：`@ComponentScan` 扫出哪些类、`@Bean` 方法产出哪些定义、`${jdbc.url}` 替换成什么字符串。它不创建业务 Bean。
> 第 6 步（`registerBeanPostProcessors`）必须早于第 11 步，因为**业务 Bean 在 11 步实例化时，需要 6 步注册的那些后置处理器已经就位**——`@Autowired` 靠 `AutowiredAnnotationBeanPostProcessor` 才能完成属性注入，`@PostConstruct` 靠 `CommonAnnotationBeanPostProcessor` 才会被调用，AOP 代理靠 `AnnotationAwareAspectJAutoProxyCreator` 才会在 `postProcessAfterInitialization` 阶段套上去。如果顺序反过来，所有注解注入全部失效。
> 第 11 步内部是**逐个**处理的，关键调用链：`preInstantiateSingletons()` → `getBean(name)` → `doGetBean` → `createBean` → `doCreateBean`：
> ① `createBeanInstance()` 反射调构造器 → ② `populateBean()` 属性注入（`@Autowired` 在这生效）→ ③ `initializeBean()`：`Aware` 回调 → `postProcessBeforeInitialization`（`@PostConstruct`）→ `afterPropertiesSet()` → `init-method` → `postProcessAfterInitialization`（**AOP 代理在这生成**）。
> 记住这条链，就能自己回答"为什么在构造器里拿到的 `@Autowired` 字段是 null"——因为属性注入发生在构造器**之后**。

## 四、循环依赖与三级缓存

两个 Bean 互相依赖时，谁先创建都会卡住。Spring 用"提前暴露半成品"解决：

```java
@Service
public class AService {
    private final BService b;
    public AService(BService b) { this.b = b; }   // 构造器循环依赖 → 启动即失败
}

@Service
public class BService {
    @Autowired private AService a;                // 字段循环依赖 → 三级缓存能救
}
```

> **💡 深挖：三级缓存到底缓存了什么，为什么非要第三级**
> `DefaultSingletonBeanRegistry` 里有三个 Map：
> | 级别 | 字段 | 存什么 |
> |---|---|---|
> | 一级 | `singletonObjects` | **成品**：属性注入、初始化、AOP 代理全部完成的 Bean |
> | 二级 | `earlySingletonObjects` | **半成品**：已实例化、但属性还没填完的 Bean 的早期引用（可能是代理对象） |
> | 三级 | `singletonFactories` | `ObjectFactory` lambda：调用它才能拿到早期引用 |
> 以"A 字段注入 B、B 字段注入 A"为例：创建 A → `createBeanInstance` 得到原始 A → **`addSingletonFactory(a, () -> getEarlyBeanReference(a))` 把工厂塞进三级缓存** → `populateBean` 要注入 B → 去创建 B → B 注入 A 时调 `getSingleton("a")`：一级没有 → 二级没有 → **三级有，执行工厂拿到 A 的早期引用**，放入二级缓存（并从三级移除）→ B 创建完成进一级 → 回到 A，属性注入成功，进一级。
> 那为什么不能在 `addSingletonFactory` 时**直接把早期引用放进二级缓存**、省掉第三级？因为 A 最终要不要变成代理对象，取决于 `postProcessAfterInitialization`（AOP 在**初始化之后**才决策）。如果提前把原始 A 放进二级缓存，而 A 后来被 AOP 包成了代理，B 手里拿到的就是**原始对象**，注入的就不是最终那个单例——造成同一个 Bean 在容器里存在两个版本（一个代理、一个裸对象），AOP 对 B 的调用彻底失效。
> 前两级的 key 都是 beanName，无法表达"要不要代理"；第三级存的是**工厂**，把"是否代理"这个决策**推迟到真正有人来取早期引用那一刻**（`getEarlyBeanReference` → `SmartInstantiationAwareBeanPostProcessor.getEarlyBeanReference`，需要代理就生成代理，并保证只生成一次，之后复用二级缓存里的那个）。一句话：**第三级缓存是"延迟决策代理"的占位符，不是多余的一层**。
> 而构造器注入解决不了，是因为对象**还没 new 出来**就没有引用可提前暴露——`addSingletonFactory` 在 `createBeanInstance` 之后才执行，构造阶段就已经死循环，容器直接抛 `BeanCurrentlyInCreationException`（提示 `Is there an unresolvable circular reference?`）。Spring Boot 2.6 起默认 `spring.main.allow-circular-references=false`，连字段循环依赖也会直接报错——**正解是拆依赖/引入第三个类/改 `@Lazy` 打破环，而不是开开关**。

## 五、Bean 管理

### 1. 声明 Bean 的两种方式

| 注解 | 位置 | 用途 |
|---|---|---|
| `@Component` | 类 | 通用组件，配合 `@ComponentScan` 使用 |
| `@Controller` / `@RestController` | 类 | 表现层（Day12） |
| `@Service` | 类 | 业务层，语义化 |
| `@Repository` | 类 | 持久层，额外把 `SQLException` 转成 `DataAccessException` |
| `@Configuration` + `@Bean` | 类 / 方法 | 装配**第三方类**（`DataSource`、`SqlSessionFactoryBean`）或需要自定义构建逻辑的对象 |

```java
@Configuration
@ComponentScan(basePackages = "com.example")
public class AppConfig {

    @Bean
    public SqlSessionFactoryBean sqlSessionFactory(DataSource ds) throws Exception {
        SqlSessionFactoryBean factory = new SqlSessionFactoryBean();
        factory.setDataSource(ds);
        factory.setConfigLocation(new ClassPathResource("mybatis-config.xml"));
        factory.setMapperLocations(new PathMatchingResourcePatternResolver()
                .getResources("classpath*:mapper/*.xml"));
        return factory;
    }
}
```

`@Component` 能不能替代 `@Bean`？不能：`@Component` 只能用在**自己写的类**上，而 `HikariDataSource`、`SqlSessionFactoryBean` 是别人的类，你没法给它们加注解，只能靠 `@Bean` 方法手工构造。

> ⚠️ 自己写的类优先用 `@Component`（少写配置），只有"第三方类"或"需要一段构建逻辑"时才用 `@Bean`。别为了方便把所有类都塞进 `@Configuration`，那样配置类会变成巨型工厂。

**Bean 名字**：`@Component` 默认是类名首字母小写（`UserServiceImpl` → `userServiceImpl`）；`@Bean` 默认是方法名；都能显式指定（`@Service("userService")`）。`getBean("userService")` 用的就是这个名，按类型或按名取都行：`getBean(UserService.class)`、`getBean("userService", UserService.class)`。

### 2. 作用域与 `@Lazy`

| 作用域 | 含义 | 注意 |
|---|---|---|
| `singleton`（默认） | 容器内**一个实例** | 必须线程安全：不要往单例里存"当前用户"这类可变状态 |
| `prototype` | 每次 `getBean` 都新建 | Spring **不管理它的销毁**（`@PreDestroy` 不执行），用完自己关 |
| `request` | 每个 HTTP 请求一个实例 | 只在 Web 环境有效 |
| `session` | 每个会话一个实例 | 同上 |
| `application` | `ServletContext` 级 | 少用 |

```java
@Service
@Scope("prototype")
public class ReportGenerator { }

@Service
public class SlowService {
    @Lazy                       // 注入一个代理，真正调用时才去容器拿（顺带打破循环依赖）
    private final HeavyService heavy;
}
```

> 💡 `@Lazy` 注入的其实是**代理对象**，第一次调用方法时才触发目标实例创建。用它绕循环依赖是"能跑但设计没改"的权宜之计——它的代价是把启动期的错误推迟到运行期。

### 3. 生命周期回调

三种写法，推荐第一种（不侵入、不依赖 Spring 接口）：

```java
@Component
public class CacheWarmer implements InitializingBean, DisposableBean {
    private final Map<String, String> cache = new HashMap<>();

    @PostConstruct                    // ① jakarta.annotation：推荐
    public void warmUp() { cache.put("sys", "系统设置"); }

    @Override
    public void afterPropertiesSet() { /* ② Spring 接口，属性注入完成之后 */ }

    @PreDestroy                       // ③ jakarta.annotation：容器关闭前
    public void flush() { cache.clear(); }

    public void initByXml() { }       // ④ init-method（XML/@Bean(initMethod=...)）
}
```

完整执行顺序（单例，按 `refresh()` 第 11 步那条链）：

```text
构造器
  → 属性注入（@Autowired / @Value）
  → Aware 回调（BeanNameAware → BeanFactoryAware → ApplicationContextAware）
  → @PostConstruct
  → InitializingBean.afterPropertiesSet()
  → 自定义 init-method（@Bean(initMethod="...")）
  → BeanPostProcessor.postProcessAfterInitialization  ← AOP 代理在这里生成
  → 【使用中】
  → 容器关闭：@PreDestroy
  → DisposableBean.destroy()
  → 自定义 destroy-method（@Bean(destroyMethod="close")）
```

> ⚠️ **Spring 6 必须用 `jakarta.annotation.PostConstruct`**。写 `javax.annotation.PostConstruct` 不报错、也不执行——因为 `javax` 那套在 Jakarta EE 9 已经整体改名，`CommonAnnotationBeanPostProcessor` 只认 `jakarta.*`。这个坑极隐蔽：日志里一切正常，就是缓存没预热。同理 `@Resource` 也要 `jakarta.annotation.Resource`。

## 六、依赖注入注解

### 1. `@Autowired` 的解析顺序

> **💡 深挖：`@Autowired` 找到多个候选时的四道筛选**
> `AutowiredAnnotationBeanPostProcessor` 在 `populateBean` 阶段被调用，最终交给 `DefaultListableBeanFactory.doResolveDependency` → `findAutowireCandidates()`：**先按类型找全部候选**（含泛型匹配、`List<T>`/`Map<String,T>` 注入集合）。候选多于一个时按以下顺序筛：
> | 顺序 | 机制 | 说明 |
> |---|---|---|
> | ① | `@Qualifier("name")` | **优先级最高**，直接按"限定符/bean 名"过滤，筛完仍多个继续往下 |
> | ② | `@Primary` | 候选里有且仅有一个标了 `@Primary` 的直接胜出 |
> | ③ | 字段名 / 参数名 fallback | 没写 `@Qualifier` 时，Spring 会拿**字段名或构造器参数名**去匹配 bean 名（编译需带 `-parameters`，否则参数名退化成 `arg0`，这一步失效） |
> | ④ | `@Priority`（`jakarta.annotation.Priority`） | 排序再取最优；仍然歧义就抛 `NoUniqueBeanDefinitionException` |
> 注意 ① 和 ② 的**优先级关系**：`@Qualifier` 高于 `@Primary`。`@Primary` 只是"默认赢家"，显式点名可以覆盖它。
> `@Resource`（`jakarta.annotation.Resource`，JSR-250）走的是 `CommonAnnotationBeanPostProcessor`，规则完全不同：**先按名字**（`@Resource` 的 `name` 属性，或没写就用字段名/`setter` 名）去容器里找，找不到才**退回按类型**。所以它天然按名优先，**不认识 `@Primary`**。
> 对比结论：`@Autowired` = 类型优先 + `@Qualifier` 点名；`@Resource` = 名字优先 + 类型兜底。多实现类场景下，`@Autowired + @Qualifier` 或 `@Resource(name=...)` 都行，**但团队里只用一种**。

```java
public interface PayService { void pay(BigDecimal amount); }

@Service("alipay") @Primary
public class AlipayService implements PayService { }

@Service("wechat")
public class WechatService implements PayService { }

@Service
public class OrderService {
    private final PayService defaultPay;   // 有 @Primary → 注入 alipay
    private final PayService wechatPay;    // @Qualifier 点名，覆盖 @Primary

    public OrderService(PayService defaultPay,
                        @Qualifier("wechat") PayService wechatPay) {
        this.defaultPay = defaultPay;
        this.wechatPay = wechatPay;
    }
}
```

其余两件小事：`@Autowired(required = false)` 让依赖可缺省（缺省时为 `null`，慎用——比启动报错更难查）；可选依赖更推荐 `ObjectProvider<PayService>` 或 `Optional<PayService>`。

### 2. 注入"同一类型的所有实现"

策略模式在 SSM 里很常见（多种支付、多种导出格式、多种消息通道），不需要手工维护 `Map`，直接注入集合即可：

```java
@Service
public class PayDispatcher {
    private final Map<String, PayService> services;   // key = bean 名

    public PayDispatcher(Map<String, PayService> services) { this.services = services; }

    public void pay(String type, BigDecimal amount) {
        PayService s = services.get(type);            // type 传 "alipay" / "wechat"
        if (s == null) throw new IllegalArgumentException("不支持的支付方式: " + type);
        s.pay(amount);
    }
}
```

| 注入类型 | 得到什么 | 用途 |
|---|---|---|
| `List<PayService>` | 所有实现，按 `@Order` 排序 | 责任链、依次尝试 |
| `Map<String, PayService>` | bean 名为 key，实现为 value | **策略分发**，最常用 |
| `ObjectProvider<PayService>` | 可延迟获取、可遍历 | 破解循环依赖、避免启动期强依赖 |
| `Optional<PayService>` | 0 或 1 个 | 可选插件 |

> ⚠️ 空集合不会报错：一个实现都没有时，`List` 注入的是空列表，`Map` 是空 Map。所以"忘了给实现类加 `@Service`"不会在启动期暴露，只会运行时 `get` 返回 `null`——用 `Map` 分发时务必判空。

### 3. `@Value` 与 `@PropertySource`

```java
@Configuration
@PropertySource("classpath:app.properties")
public class AppConfig {
    // app.properties: app.name=Demo
}

@Service
public class HelloService {
    @Value("${app.name:默认名}")     // 冒号后是默认值
    private String appName;

    @Value("${app.timeout:3000}")
    private int timeout;             // 自动转 int
}
```

`${}` 的解析发生在 `refresh()` **第 5 步**（`PropertySourcesPlaceholderConfigurer` 是 `BeanFactoryPostProcessor`），所以 `@Value` 里可以写 `${}`，但**不要在 `@Bean` 方法的 `static` 字段或 `@ComponentScan` 的包名里用**——那时占位符还没解析。

> ⚠️ `@PropertySource` 只加载 `.properties`（Spring 6 也支持 YAML 但需额外 `YamlPropertySourceLoader`），且**必须**有 `PropertySourcesPlaceholderConfigurer`（`@Configuration` 类里会由 `AnnotationConfigApplicationContext` 自动注册；如果你手工 `new AnnotationConfigApplicationContext()` 后自己注册 `ConfigurationClassPostProcessor`，可能就漏了，表现为 `${app.name}` 原样被当字符串注入）。

## 七、AOP

### 1. 为什么需要

日志、事务、权限、耗时统计，都是"每个方法都要、但和业务无关"的逻辑。不用 AOP 就得在每个方法里复制粘贴：

```java
public User findById(Long id) {
    long t = System.currentTimeMillis();
    log.info("调用 findById, 参数={}", id);          // ← 重复
    try { return userDao.findById(id); }
    finally { log.info("findById 耗时 {}ms", System.currentTimeMillis() - t); }  // ← 重复
}
```

AOP 的做法：业务方法保持干净，把公共逻辑写在一个"切面"里，由容器在运行时生成**代理对象**，调用时先走代理 → 代理执行通知 → 再调目标方法。

| 术语 | 含义 | 对应注解 |
|---|---|---|
| 切面 Aspect | 公共逻辑的封装类 | `@Aspect` |
| 连接点 JoinPoint | 可以被拦截的点（方法调用、异常抛出…） | — |
| 切点 Pointcut | 用表达式选中哪些连接点 | `@Pointcut` / `execution(...)` |
| 通知 Advice | 拦截后干什么 | `@Before` / `@AfterReturning` / `@AfterThrowing` / `@After` / `@Around` |
| 织入 Weaving | 把切面套到目标对象上的过程 | 运行期由代理完成 |

### 2. 五种通知

| 注解 | 执行时机 | 关键属性 |
|---|---|---|
| `@Before` | 目标方法**前** | — |
| `@AfterReturning` | 正常返回**后** | `returning = "ret"` 拿到返回值（可读取，但改它不影响调用方拿到的值） |
| `@AfterThrowing` | 抛异常**后** | `throwing = "ex"` 拿到异常 |
| `@After` | **finally** 语义，有异常也执行 | — |
| `@Around` | 前后都包住，**唯一能控制目标方法是否执行** | 必须调 `ProceedingJoinPoint.proceed()` |

### 3. 快速开始

```xml
<dependency>
    <groupId>org.springframework</groupId>
    <artifactId>spring-aspects</artifactId>
    <version>6.1.6</version>
</dependency>
<dependency>
    <groupId>org.aspectj</groupId>
    <artifactId>aspectjweaver</artifactId>
    <version>1.9.21</version>
</dependency>
```

```java
@Configuration
@ComponentScan("com.example")
@EnableAspectJAutoProxy          // 不开这个，@Aspect 就是个普通类，不会生效
public class AppConfig { }
```

```java
@Aspect
@Component
public class LogAspect {

    @Pointcut("execution(* com.example.service..*.*(..))")
    public void serviceLayer() { }

    @Before("serviceLayer()")
    public void before(JoinPoint jp) {
        log.info("→ {}.{} 参数={}", jp.getTarget().getClass().getSimpleName(),
                jp.getSignature().getName(), Arrays.toString(jp.getArgs()));
    }

    @AfterReturning(pointcut = "serviceLayer()", returning = "ret")
    public void afterReturning(JoinPoint jp, Object ret) {
        log.info("← {} 返回 {}", jp.getSignature().getName(), ret);
    }

    @AfterThrowing(pointcut = "serviceLayer()", throwing = "ex")
    public void afterThrowing(JoinPoint jp, Exception ex) {
        log.error("× {} 异常 {}", jp.getSignature().getName(), ex.getMessage());
    }

    @After("serviceLayer()")
    public void after(JoinPoint jp) { log.info("… {} 结束", jp.getSignature().getName()); }

    @Around("serviceLayer()")
    public Object around(ProceedingJoinPoint pjp) throws Throwable {
        long start = System.nanoTime();
        try {
            return pjp.proceed();                      // ← 不写这行，目标方法根本不执行
        } finally {
            log.info("耗时 {}ms", (System.nanoTime() - start) / 1_000_000);
        }
    }
}
```

执行顺序（无异常）：`@Around 前半` → `@Before` → 目标方法 → `@AfterReturning` → `@After` → `@Around 后半`。

> ⚠️ 同一个切面里 `@Around` 和 `@Before` 同时匹配时，顺序由 `@Order` 决定，别依赖"看起来的书写顺序"。

### 4. 切点表达式逐段解释

`execution(* com.example.service..*.*(..))` 从前往后拆：

```text
execution( *   com.example.service  ..   *   .   *   (..)  )
          │    │                    │    │   │   │    │
          │    │                    │    │   │   │    └─ (..) 参数：任意个、任意类型
          │    │                    │    │   │   └────── 方法名：任意
          │    │                    │    │   └────────── 包与类之间的分隔符
          │    │                    │    └────────────── 类名：任意（含 *ServiceImpl）
          │    │                    └─────────────────── ..  当前包及其所有子包
          │    └──────────────────────────────────────── 包名
          └───────────────────────────────────────────── 返回值类型：任意（含 void）
```

| 想匹配 | 表达式 |
|---|---|
| `service` 包下所有类的所有方法 | `execution(* com.example.service.*.*(..))` |
| 含子包 | `execution(* com.example.service..*.*(..))` |
| 只匹配 `Service` 结尾的类 | `execution(* com.example.service..*Service.*(..))` |
| 只匹配 `find*`/`get*` 开头 | `execution(* com.example.service..*.find*(..))` |
| 无参数方法 | `execution(* com.example.service..*.*())` |
| 第一个参数是 `Long` | `execution(* com.example.service..*.*(Long, ..))` |
| 标了某个注解的方法 | `@annotation(com.example.annotation.Log)` |
| 某个注解的类的所有方法 | `@within(org.springframework.stereotype.Service)` |
| 指定 bean 名 | `bean(userServiceImpl)` |

> 💡 优先用 `@annotation(...)` 而不是包名匹配：包名一变切点就失效，还容易误伤；自定义注解是"显式声明要记录日志的方法"，意图清晰。

### 5. JDK 动态代理 vs CGLIB

> **💡 深挖：两种代理的边界，以及 `@Around` 为什么必须 `proceed()`**
> **JDK 动态代理**：`Proxy.newProxyInstance(classLoader, 接口数组, InvocationHandler)`。要求目标**至少实现一个接口**，生成的代理只实现那些接口，所以只能当接口用：
> ```java
> Object proxy = Proxy.newProxyInstance(
>         target.getClass().getClassLoader(),
>         target.getClass().getInterfaces(),
>         (p, method, args) -> {
>             System.out.println("before " + method.getName());
>             return method.invoke(target, args);      // 反射调用真实方法
>         });
> ```
> **CGLIB**：用 `Enhancer` 在运行期生成目标类的**子类**（所以叫"字节码增强"），重写非 final 方法。不需要接口，但**不能代理 `final` 类、`final` 方法、`private` 方法**（private 无法被重写，Spring 会静默跳过）。
> | 维度 | JDK 动态代理 | CGLIB |
> |---|---|---|
> | 前提 | 目标实现接口 | 目标不能是 `final` 类/方法 |
> | 生成方式 | 实现同一接口的 `$Proxy` 类 | 生成子类 |
> | 使用 `@Autowired XxxServiceImpl` 注入 | **会失败**：`$Proxy0 cannot be cast to XxxServiceImpl` | 成功（是子类，is-a 成立） |
> | 启动开销 | 小，无需额外依赖 | 首次生成字节码略慢，可用缓存缓解 |
> | Spring 默认 | `@EnableAspectJAutoProxy(proxyTargetClass=false)` | Spring Boot 2.x 起 `spring.aop.proxy-target-class=true`，**默认 CGLIB** |
> 那段 `cast` 报错是 AOP 最经典的坑：接口注入（`UserService`）永远安全；一旦有人按实现类注入（`UserServiceImpl`），JDK 代理就崩。**编码规范：注入一律用接口类型**。
> 那 `@Around` 为什么必须 `proceed()`？因为**整个代理调用的"后续链路"就是 `proceed()` 本身**：`ProceedingJoinPoint.proceed()` 里持有 `ReflectiveMethodInvocation`，它会去执行下一个拦截器/通知，最后才反射调用目标方法。不写 `proceed()`，切面就"吞掉"了调用——方法体一行没执行，调用方还收到 `null`（若返回值是 `void` 则毫无征兆）。同理必须 `return pjp.proceed()`，而不是调用了却丢掉返回值。
> 还有个高频现象：**同一个类内部 `this.methodA()` 调用 `methodB()`，`methodB` 上的 `@Transactional`/切点不生效**。因为 `this` 是原始对象，不是代理；只有"从外部经过代理"的调用才会被增强。这是 Day13 事务失效的第一大原因。

### 6. "切面明明写了却没生效"的六种情况

| 情况 | 为什么失效 | 怎么确认 / 怎么修 |
|---|---|---|
| 没加 `@EnableAspectJAutoProxy` | 没有注册 `AnnotationAwareAspectJAutoProxyCreator`，容器根本不会造代理 | 看启动日志有无 `Creating implicit proxy`；加注解 |
| 切面类没被扫描到 | `@Aspect` 本身不带 `@Component` 语义，只加 `@Aspect` 不会成为 Bean | 补 `@Component`，确认在 `@ComponentScan` 包内 |
| 切点表达式没匹配 | 包名写错、`service.*` 漏了子包、方法名大小写不符 | 临时放宽成 `execution(* *(..))`，能生效就说明是表达式问题 |
| 目标对象不是 Bean | 自己 `new` 出来的对象永远没有代理 | 改成注入；测试时用 `AnnotationConfigApplicationContext` 取 |
| 方法是 `private` / `static` / `final` | 代理无法重写：JDK 代理只认接口方法，CGLIB 不能覆盖 `final`、`private` | 改成 `public`、非 `final`；`static` 无法被任何 AOP 增强 |
| 同类内部调用 | `this` 是裸对象，绕过了代理 | 把方法拆到另一个 Bean；或注入自身代理 `@Lazy self`/`AopContext.currentProxy()`（后者需 `exposeProxy=true`，不推荐） |

## 八、Spring 事务（概念引入，Day13 展开）

```java
@Configuration
@EnableTransactionManagement                 // 开启事务 AOP
public class TxConfig {
    @Bean
    public DataSourceTransactionManager transactionManager(DataSource ds) {
        return new DataSourceTransactionManager(ds);
    }
}

@Service
public class TransferService {
    @Transactional                           // 出异常全回滚
    public void transfer(Long from, Long to, BigDecimal amount) {
        accountDao.subtract(from, amount);
        accountDao.add(to, amount);
    }
}
```

原理一句话（**Day13 详解**）：`@EnableTransactionManagement` 注册一个基于 AOP 的环绕通知——进方法前 `setAutoCommit(false)`，正常走完 `commit`，捕获到 `RuntimeException` 就 `rollback`；数据源与事务管理器必须是**同一份** `DataSource`，否则拿不到同一个连接，事务形同虚设。

`@Transactional` 上真正要记住的只有三件事（其余 Day13 展开）：

| 属性 | 默认值 | 用不用改 |
|---|---|---|
| `rollbackFor` | 只对 `RuntimeException` 和 `Error` 回滚 | **要改**：受检异常（如 `IOException`）默认不回滚，业务代码里必须写 `rollbackFor = Exception.class` |
| `propagation` | `REQUIRED` | 单库业务基本不用改；调用第三方接口想"挂起当前事务"时才考虑 `REQUIRES_NEW` |
| `readOnly` | `false` | 纯查询方法标 `true`，提示驱动层优化，也防误写 |

再记两条"必然会踩"的：`@Transactional` 只对**从代理外部进入**的 `public` 方法生效；方法内部把异常 `catch` 掉，通知就认为"正常返回"，照样提交。

写两个你一定会问的问题，答案留给 Day13：① 为什么 `@Transactional` 加在 `private` 方法上无效（代理重写不到）；② 为什么 `try { ... } catch (Exception e) { }` 吞掉异常后不回滚（通知拿不到异常，只能当成功提交）。

## 九、常见坑与排错

| 现象 | 根因 | 排查/修复 |
|---|---|---|
| `NoSuchBeanDefinitionException: No qualifying bean of type 'X'` | 类没被扫描到（不在 `@ComponentScan` 包下）、没加 `@Component`/`@Bean`、或包名写错 | 打印 `ctx.getBeanDefinitionNames()` 看有没有它；检查启动类所在包是否覆盖目标类 |
| `NoUniqueBeanDefinitionException: expected single matching bean but found 2` | 同类型多个实现，没 `@Primary`/`@Qualifier` | 加 `@Primary`，或用 `@Qualifier("beanName")` 点名 |
| `@Autowired` 字段在构造器里是 `null` | 属性注入发生在构造器**之后** | 改用构造器注入；或在 `@PostConstruct` 里使用依赖 |
| `@PostConstruct` 方法不执行，无任何报错 | 用了 `javax.annotation.PostConstruct`（Spring 6 只认 `jakarta.*`） | 换成 `jakarta.annotation.PostConstruct`，确认依赖 `jakarta.annotation-api` |
| `@Aspect` 类不生效，日志里没有通知输出 | 忘了 `@EnableAspectJAutoProxy`；或切点表达式没匹配上 | 打开 `logging.level.org.springframework.aop=DEBUG`，看 `Creating implicit proxy` 是否出现 |
| `ClassCastException: $Proxy0 cannot be cast to com.example.service.UserServiceImpl` | 强制 `proxyTargetClass=false`（JDK 代理）却按实现类注入 | 注入改成接口类型；或 `@EnableAspectJAutoProxy(proxyTargetClass = true)` |
| `@Around` 里方法体没执行、返回 `null` | 没调用或没 `return pjp.proceed()` | 补 `return pjp.proceed();` |
| `BeanCurrentlyInCreationException: ... Is there an unresolvable circular reference?` | 构造器注入的循环依赖，或 Boot 2.6+ 关闭了循环引用 | 拆出第三个类、改 `@Lazy`、改用 setter；**不要靠开关掩盖** |
| `@Value("${xxx}")` 注入的是字面量 `${xxx}` | 没有 `PropertySourcesPlaceholderConfigurer`，或属性文件没加载 | 加 `@PropertySource`；确认配置类被 `@Configuration` 处理（走 `refresh()` 第 5 步） |
| 单例 Bean 里存了用户状态，串号 | `singleton` 是共享实例 | 状态放方法参数/`ThreadLocal`/`request` 作用域，别放字段 |
| `@Transactional` 方法加了但没回滚 | 方法内 `catch` 吞了异常、方法非 `public`、同类内部调用、数据源与事务管理器不是同一个 | Day13 详述；先确认是否"经过代理调用" |

## 十、实战任务

### 任务 1（基础）：手写一个可跑的 IoC 示例
用 `AnnotationConfigApplicationContext` + `@Configuration` 装配 `HikariDataSource` / `JdbcTemplate` / `UserDao` / `UserService`，跑通 `getBean(...).describe(1L)`。
**验收**：`UserService` 里没有 `new UserDaoImpl()`、没有 `new HikariDataSource()`；把 `UserDao` 换成第二个实现类（`@Primary` 切换）**不改 `UserService` 一行代码**也能跑。

### 任务 2（综合）：AOP 日志切面 + 自定义注解
实现 `@Log` 注解与 `LogAspect`，用 `@Around("@annotation(logAnno)")` 记录方法名、参数、耗时、返回值；异常时记录堆栈。
**验收**：给 `UserService` 的两个方法分别加/不加 `@Log`，日志只对加了的方法输出；临时删掉 `proceed()`，观察"方法体没执行但调用方拿到 null"，再恢复。

### 任务 3（进阶）：观察生命周期与循环依赖
1. 写一个 Bean，在构造器、`@PostConstruct`、`afterPropertiesSet`、`init-method`、`@PreDestroy` 里各打一行日志，记录完整执行顺序。
2. 故意写 A↔B 的**字段**循环依赖，启动成功并打印两边的引用（`a.getB().getA() == a`）。
3. 把两边都改成**构造器**循环依赖，记录报错全文；再用 `@Lazy` 修好。
**验收**：能默写 11 步 `refresh()` 中第 5、6、11 步各自负责什么，并能用三级缓存的三个 Map 解释第 2 步为什么成功、第 3 步为什么失败。

## 十一、小结

### 一句话记住
1. IoC 反转的是"**用哪个实现、何时创建**"的决定权；DI 只是把依赖送进去的手段。
2. 依赖用**构造器注入 + `final`**：不可变、好测试、编译期就能暴露循环依赖。
3. `refresh()` 记三步：第 5 步解析配置与 `${}`、第 6 步注册后置处理器、第 11 步逐一定例化单例。
4. 三级缓存的第三级是"**延迟决定要不要 AOP 代理**"的工厂，所以构造器循环依赖救不了。
5. `@Autowired` 按类型 → `@Qualifier` 点名（**高于** `@Primary`）→ 字段名兜底；`@Resource` 按名优先且不认 `@Primary`。
6. AOP 靠代理：有接口走 JDK、没接口或 `proxyTargetClass=true` 走 CGLIB（Boot 2.x 起默认）；`@Around` 必须 `return pjp.proceed()`；同类内部调用不走代理。

### 高频面试题

**Q1：什么是 IoC？IoC 和 DI 是什么关系？**
IoC（控制反转）是一种设计原则：对象的创建与依赖装配的控制权从业务代码交给容器，业务类只声明"我需要什么类型"。DI（依赖注入）是它的实现手段——容器在创建对象时把依赖注入进去（构造器/Setter/字段）。所以 IoC 是目标，DI 是达成方式；两者常被混用，但 `IoC 容器` 强调的是"容器"，`DI` 强调的是"注入动作"。

**Q2：为什么 Spring 推荐构造器注入？**
四个理由：依赖可用 `final` 保证不可变、线程安全；对象创建完成即处于完整就绪状态，不会出现半成品；缺依赖在**启动期**就报错，而不是运行期 NPE；单元测试可以直接 `new` 传入 mock，不需要 Spring 容器或反射。附带收益是执行 `new` 时就暴露循环依赖，逼着改设计。

**Q3：Spring 怎么解决循环依赖？为什么需要三级缓存？**
`DefaultSingletonBeanRegistry` 里三个 Map：`singletonObjects`（成品）、`earlySingletonObjects`（早期引用）、`singletonFactories`（`ObjectFactory`）。创建 A 时在属性注入**之前**把工厂放进三级缓存，注入 B 时 B 反查 A 就从三级缓存取出早期引用放入二级，于是 B 完成后 A 也能完成。第三级不可省：A 是否需要被 AOP 代理要到初始化之后才知道，若过早把原始对象放进二级缓存，B 拿到的会是裸对象，AOP 失效；用工厂把"是否代理"推迟到真正被取用的那一刻，才能保证容器里只有一个版本。

**Q4：构造器注入的循环依赖为什么解决不了？**
因为 `addSingletonFactory` 发生在 `createBeanInstance` **之后**——对象还没被 new 出来，就没有任何引用可以提前暴露。两个 Bean 互相要求对方在构造期就可用的实例，直接落入 `BeanCurrentlyInCreationException`。只能靠拆依赖、`@Lazy`（注入代理，延迟到首次调用）或改 setter/字段注入解决。

**Q5：JDK 动态代理和 CGLIB 的区别？Spring 默认用哪个？**
JDK 代理要求目标实现接口，生成实现同一接口的 `$Proxy` 类，通过 `InvocationHandler` 反射转发；CGLIB 通过生成子类重写方法，不需要接口，但不能代理 `final` 类/`final` 方法与 `private` 方法。传统 Spring AOP 默认"有接口用 JDK、无接口用 CGLIB"；**Spring Boot 2.x 起 `spring.aop.proxy-target-class=true` 成为默认，即一律 CGLIB**，以避免"按实现类注入时 `$Proxy` 转换失败"。

**Q6：`@Autowired` 和 `@Resource` 有什么区别？**
`@Autowired` 是 Spring 注解，**按类型**注入，多候选时靠 `@Qualifier`（最高）、`@Primary`、字段名兜底筛选，`required=false` 可缺省；`@Resource` 是 JSR-250（`jakarta.annotation`）注解，**先按名字**（`name` 属性或字段名）找，找不到再按类型，不识别 `@Primary`。构造器注入、集合注入只有 `@Autowired` 支持。

### 明日衔接
Day12 进 Spring MVC：`DispatcherServlet` 怎么把请求路由到 `@RequestMapping`、参数绑定与返回值处理，以及它如何复用今天这套 `refresh()`/`ApplicationContext` 机制——`DispatcherServlet` 自己的容器里就有下一套 IoC。
