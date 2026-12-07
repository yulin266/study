# Day 12：Spring MVC

> 主线：Day 11 让 Bean 归 Spring 管 → 本篇让「请求」也归 Spring 管，把 Servlet 换成 Controller ｜ 上一篇：Day 11 Spring 核心（IoC/DI/AOP） · 下一篇：Day 13 SSM 整合

> 本篇解决：一个 HTTP 请求怎么落到方法参数上，返回值又怎么变成响应；以及这套东西出问题时去哪儿找。

## 一、Spring MVC 是什么

### 1. 一句话定位

Spring MVC 是 Spring 的 Web 层模块：**整个应用只注册一个 Servlet（`DispatcherServlet`）**，它按 URL 把请求分发给若干个 `@Controller` 方法。M = Service/DAO 返回的数据，V = JSP 或 JSON，C = 你写的方法。

### 2. 与手写 Servlet 的对照

| 方面 | 手写 Servlet（Day 3 / Day 7） | Spring MVC |
|---|---|---|
| 接收请求 | 继承 `HttpServlet`，重写 `doGet/doPost` | 注解方法 |
| URL 映射 | `@WebServlet("/users/*")` | `@RequestMapping` |
| 取参数 | `req.getParameter()` + 手写 `parseInt` | `@RequestParam` / `@PathVariable` + 自动转换 |
| 返回 | 手写 `forward` / `sendRedirect` | 返回 `String` 视图名或对象 |
| JSON | 手拼字符串 | `@ResponseBody` 自动序列化 |
| 异常 | 每个 Servlet 各自 try-catch | `@ControllerAdvice` 一处兜底 |
| 拦截 | Filter（拿不到 Spring Bean） | Interceptor（可注入 Bean、能拿 `HandlerMethod`） |
| 对象管理 | `new` | 容器注入 |

### 3. 核心组件

| 组件 | 作用 | 你要不要管它 |
|---|---|---|
| `DispatcherServlet` | 前端控制器，唯一入口 | 只在初始化类里注册 |
| `HandlerMapping` | 路径 + 方法 + params + headers → `HandlerExecutionChain` | 不用管 |
| `HandlerAdapter` | 反射调用你的方法，负责参数解析和返回值处理 | 不用管 |
| `HandlerExceptionResolver` | 异常 → 响应 | 通过 `@ExceptionHandler` 间接用 |
| `ViewResolver` | 视图名 → 真实 `View` | 配 `prefix` / `suffix` |
| `HandlerInterceptor` | 方法前后插逻辑 | 自己写、自己注册 |
| `HttpMessageConverter` | 请求体 / 响应体 ↔ 对象 | Jackson 就是它 |
| `MultipartResolver` | 文件上传 | 上传时才配 |

> 💡 你写代码时只碰三样：Controller、Interceptor、`WebMvcConfigurer`。

### 4. 一次请求的完整链路

> **💡 深挖：`DispatcherServlet.doDispatch` 的 9 步**
>
> ```text
> ① 启动：WebAppInitializer 注册 DispatcherServlet → initStrategies() 装配 9 大组件
> ② 请求：Tomcat FilterChain → DispatcherServlet.service → doDispatch
> ③ getHandler(req)：遍历 HandlerMapping（默认 RequestMappingHandlerMapping），
>    用 RequestMappingInfo 匹配 路径 + HTTP 方法 + params + headers + consumes/produces
>    命中 → HandlerExecutionChain = HandlerMethod + 该路径匹配到的一串 Interceptor
> ④ getHandlerAdapter(handler)：按 handler 类型挑适配器 → RequestMappingHandlerAdapter
> ⑤ applyPreHandle：按 order 正序跑 preHandle，任一返回 false
>    → triggerAfterCompletion(已成功的那些) 并直接 return（不进方法、不渲染视图）
> ⑥ ha.handle()：
>    - HandlerMethodArgumentResolver 逐个解析形参（@RequestParam / @PathVariable / @RequestBody …）
>    - 反射 invoke 目标方法
>    - 返回值交给 HandlerMethodReturnValueHandler
>      （加了 @ResponseBody → RequestResponseBodyMethodProcessor，直接写响应体，跳过视图）
> ⑦ applyPostHandle：倒序跑 postHandle，此时还能改 ModelAndView
> ⑧ processDispatchResult：
>    - 有异常 → HandlerExceptionResolver（@ExceptionHandler → @ControllerAdvice → 默认 500）
>    - 有 ModelAndView → ViewResolver.resolveViewName(prefix + name + suffix) → View
>    - view.render(model, req, resp) 把响应写出去
> ⑨ triggerAfterCompletion：倒序跑 afterCompletion，无论成败都跑
> ```
>
> 记住三个「跳过点」：`preHandle` 返回 false 跳过 ⑥⑦⑧；`@ResponseBody` 跳过 ViewResolver，只走 ⑧ 的异常部分；抛异常跳过 ⑦，直接进 ⑧ 的异常分支。

## 二、Java Config 搭建（无 web.xml）

### 1. 依赖

```xml
<properties>
    <spring.version>6.1.6</spring.version>
    <servlet.version>6.0.0</servlet.version>
    <jackson.version>2.17.0</jackson.version>
</properties>

<dependencies>
    <dependency>
        <groupId>org.springframework</groupId>
        <artifactId>spring-webmvc</artifactId>
        <version>${spring.version}</version>
    </dependency>
    <!-- 容器提供，必须 provided，否则和 Tomcat 的实现类冲突 -->
    <dependency>
        <groupId>jakarta.servlet</groupId>
        <artifactId>jakarta.servlet-api</artifactId>
        <version>${servlet.version}</version>
        <scope>provided</scope>
    </dependency>
    <!-- JSON：Jackson（databind 已传递依赖 core/annotations） -->
    <dependency>
        <groupId>com.fasterxml.jackson.core</groupId>
        <artifactId>jackson-databind</artifactId>
        <version>${jackson.version}</version>
    </dependency>
    <!-- LocalDate / LocalDateTime 序列化必需 -->
    <dependency>
        <groupId>com.fasterxml.jackson.datatype</groupId>
        <artifactId>jackson-datatype-jsr310</artifactId>
        <version>${jackson.version}</version>
    </dependency>
    <!-- 参数校验 -->
    <dependency>
        <groupId>org.hibernate.validator</groupId>
        <artifactId>hibernate-validator</artifactId>
        <version>8.0.1.Final</version>
    </dependency>
    <!-- 只有用 JSP 视图才需要（打 war 部署到 Tomcat） -->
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
</dependencies>
```

> ⚠️ Tomcat 10.1 自带 EL 5.0，容器里跑校验没问题；但**在 JUnit 里直接 `new` 校验器**会报 `Unable to initialize 'jakarta.el.ExpressionFactory'`，此时补 `org.glassfish.expressly:expressly`（5.x）。

### 2. 三个配置类

**① `WebAppInitializer`**：替代 `web.xml`，Servlet 3.0+ 容器启动时自动发现（`spring-web` 里的 `SpringServletContainerInitializer` 通过 SPI 调用它）。

```java
public class WebAppInitializer
        extends AbstractAnnotationConfigDispatcherServletInitializer {

    @Override   // 父容器：Service、DAO、事务
    protected Class<?>[] getRootConfigClasses() { return new Class[]{RootConfig.class}; }

    @Override   // 子容器：Controller、视图解析器、拦截器
    protected Class<?>[] getServletConfigClasses() { return new Class[]{WebConfig.class}; }

    @Override
    protected String[] getServletMappings() { return new String[]{"/"}; }

    @Override   // 中文编码过滤器，纯 Spring MVC 没有自动配置，不加就是乱码
    protected Filter[] getServletFilters() {
        return new Filter[]{new CharacterEncodingFilter("UTF-8", true)};
    }
}
```

**② `RootConfig`**：扫 Service/DAO，必须排除 `@Controller`，否则 Controller 在父容器里也建一份，拦截器与事务都错位。

```java
@Configuration
@ComponentScan(
        basePackages = "com.example",
        excludeFilters = @ComponentScan.Filter(
                type = FilterType.ANNOTATION,
                classes = org.springframework.stereotype.Controller.class))
public class RootConfig { }
```

**③ `WebConfig`**：`@EnableWebMvc` 不能漏（它才是注册 `RequestMappingHandlerMapping` / `RequestMappingHandlerAdapter` 的开关）。

```java
@Configuration
@EnableWebMvc                                   // 漏了 → 所有请求 404
@ComponentScan("com.example.controller")
public class WebConfig implements WebMvcConfigurer {

    @Bean   // "user-list" → /WEB-INF/views/user-list.jsp
    public InternalResourceViewResolver viewResolver() {
        InternalResourceViewResolver r = new InternalResourceViewResolver();
        r.setPrefix("/WEB-INF/views/");
        r.setSuffix(".jsp");
        return r;
    }

    @Override   // 静态资源：DispatcherServlet 映射了 "/"，不放行就是 404
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/static/**").addResourceLocations("/static/");
    }

    @Override   // 追加转换器：注意是 extend，不是 configure
    public void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        ObjectMapper om = Jackson2ObjectMapperBuilder.json()
                .serializationInclusion(JsonInclude.Include.NON_NULL)
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .build();
        converters.add(0, new MappingJackson2HttpMessageConverter(om));
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(new LoginInterceptor())
                .addPathPatterns("/**")
                .excludePathPatterns("/login", "/static/**", "/api/public/**")
                .order(1);
    }
}
```

> ⚠️ `configureMessageConverters()` 是**替换**默认列表（String / byte[] / Resource 转换器全没了，`@ResponseBody String` 直接 500）；`extendMessageConverters()` 才是**追加**。要改 Jackson 行为，用 `extend`。

### 3. 项目结构

```text
spring-mvc-demo/
├── pom.xml
└── src/main/
    ├── java/com/example/
    │   ├── config/      WebAppInitializer / RootConfig / WebConfig
    │   ├── controller/  UserController(JSP) / UserApiController(JSON)
    │   ├── service/     UserService + impl
    │   ├── dao/         UserMapper
    │   ├── entity/      User
    │   ├── common/      Result / PageResult
    │   ├── exception/   BusinessException
    │   ├── interceptor/ LoginInterceptor
    │   └── handler/     GlobalExceptionHandler
    └── webapp/WEB-INF/views/   user-list.jsp / user-form.jsp / login.jsp
```

### 4. 编译参数（拿不到参数名就是 400）

`@RequestParam String keyword` 不带 `value` 时靠**形参名**匹配，前提是编译保留了参数名：

```xml
<plugin>
    <groupId>org.apache.maven.plugins</groupId>
    <artifactId>maven-compiler-plugin</artifactId>
    <configuration>
        <parameters>true</parameters>
        <release>17</release>
    </configuration>
</plugin>
```

## 三、控制器与映射

### 1. `@Controller` vs `@RestController`

| 注解 | 返回什么 | 走视图解析 |
|---|---|---|
| `@Controller` | 视图名（`String`）/ `ModelAndView` | 是 |
| `@RestController` | 对象 → JSON | 否（= `@Controller` + 类上 `@ResponseBody`） |

```java
@Controller
@RequestMapping("/users")
public class UserController {
    @GetMapping
    public String list(Model model) {
        model.addAttribute("users", userService.findAll());
        return "user-list";          // → /WEB-INF/views/user-list.jsp
    }
}

@RestController
@RequestMapping("/api/users")
public class UserApiController {
    @GetMapping
    public List<User> list() { return userService.findAll(); }   // 自动 JSON
}
```

### 2. `@RequestMapping` 家族

`@GetMapping` = `@RequestMapping(method = GET)`，`@PostMapping` / `@PutMapping` / `@DeleteMapping` / `@PatchMapping` 同理。

```java
@RestController
@RequestMapping("/api/users")               // 类级别前缀
public class UserApiController {

    @GetMapping                             // GET    /api/users
    public List<User> list() { ... }

    @GetMapping("/{id}")                    // GET    /api/users/1
    public User detail(@PathVariable Long id) { ... }

    @PostMapping                            // POST   /api/users
    public User create(@RequestBody User user) { ... }

    @PutMapping("/{id}")                    // PUT    /api/users/1
    public User update(@PathVariable Long id, @RequestBody User user) { ... }

    @DeleteMapping("/{id}")                 // DELETE /api/users/1
    public void delete(@PathVariable Long id) { ... }
}
```

| 属性 | 用途 |
|---|---|
| `value` / `path` | 路径，可数组 `{"/a","/b"}` |
| `method` | HTTP 方法 |
| `params` | 限定参数，如 `params = "type=admin"` |
| `headers` | 限定请求头 |
| `consumes` | 限定请求 `Content-Type` |
| `produces` | 限定响应 `Content-Type` |

```java
@RequestMapping(value = "/search", method = RequestMethod.GET,
        params = "type=admin", produces = "application/json;charset=UTF-8")
```

### 3. 路径匹配

```java
@GetMapping("/users/{id}")              // 路径变量
@GetMapping("/users/*")                 // 单层通配
@GetMapping("/users/**")                // 多层通配
@GetMapping("/users/{id:\\d+}")         // 正则：只吃数字
@GetMapping({"/list", "/all"})          // 一个方法多个路径
```

> 💡 优先级：精确路径 > 带变量路径 > `/**`。两个方法映射到同一 pattern，启动就抛 `Ambiguous mapping`，不会拖到运行时。

## 四、参数绑定

> **💡 深挖：形参到底从哪儿取值（顺序很关键）**
>
> 1. `@RequestParam` → 只从 `request.getParameter()`（query string + 表单体）取；
> 2. **简单类型无注解**（`int` / `Long` / `String` / `LocalDate`…）→ 按**形参名**去 `getParameter()` 取，所以必须有 `-parameters`，否则名字变成 `arg0`，取到 `null` 或 400；
> 3. **POJO 无注解** → 按**属性名**逐字段取，支持 `user.address.city` 这种嵌套写法；
> 4. `@ModelAttribute` 比 3 多做两件事：先把对象放进 Model（`model.addAttribute("user", obj)`），再从 Model 里**取已有的那个**做绑定；
> 5. `@RequestBody` 完全不走 `getParameter()`，它读的是**请求体字节流**，交给 `HttpMessageConverter`；所以表单（`x-www-form-urlencoded`）配 `@RequestBody` 拿不到值；
> 6. `@PathVariable` 从 URI 模板取，路径里必须真有这一段。
>
> **"复用还是新建"这个差别会咬人**：若 Model 里已有同名对象（来自 `@ModelAttribute` 方法、`@SessionAttributes`，或上一次渲染时 `model.addAttribute("user", ...)`），绑定会**复用并覆盖**它，而不是 `new` 一个。于是"编辑页只提交了昵称，保存后年龄变 null" —— 因为复用的那个对象带着旧值，没提交的字段被当成 null 写进去了。
>
> **日期有两条完全不同的路**：表单 / query / `@PathVariable` 用 `@DateTimeFormat(pattern = "yyyy-MM-dd")`（走 `ConversionService`）；`@RequestBody` 的 JSON 字段用 `@JsonFormat`（走 Jackson，或全局注册 `JavaTimeModule`）。混用就是 400 或 `InvalidFormatException`。

### 1. `@RequestParam`

```java
// GET /search?keyword=java&page=1
@GetMapping("/search")
public String search(
        @RequestParam("keyword") String keyword,
        @RequestParam(defaultValue = "1") int page,                 // 有默认值即 required=false
        @RequestParam(required = false, defaultValue = "10") int size) { ... }

// GET /ids?ids=1&ids=2&ids=3
@GetMapping("/ids")
public String byIds(@RequestParam List<Long> ids) { ... }

// 全部参数一锅端
@GetMapping("/all")
public String all(@RequestParam Map<String, String> params) { ... }
```

| 属性 | 说明 |
|---|---|
| `value` / `name` | 参数名，与形参同名可省 |
| `required` | 默认 `true`，缺了抛 `MissingServletRequestParameterException` → 400 |
| `defaultValue` | 给了它，`required` 自动变 `false` |

### 2. `@PathVariable`

```java
@GetMapping("/api/users/{id}")
public User detail(@PathVariable("id") Long userId) { ... }   // 与形参同名可省 value

@GetMapping("/api/users/{userId}/articles/{articleId}")
public Article article(@PathVariable Long userId, @PathVariable Long articleId) { ... }
```

### 3. `@RequestBody`

```java
// POST /api/users   Content-Type: application/json
// {"username":"tom","age":25}
@PostMapping
public User create(@RequestBody User user) {
    userService.save(user);
    return user;
}
```

> **💡 深挖：`@RequestBody` 背后是 `HttpMessageConverter`，415 就是这么来的**
>
> `@RequestBody` 由 `RequestResponseBodyMethodProcessor` 处理，它遍历转换器列表，找第一个 `canRead(目标类型, 请求的 MediaType)` 为真的。POJO + JSON 命中的是 `MappingJackson2HttpMessageConverter`。
>
> - **`Content-Type` 缺失** → Spring 按 `application/octet-stream` 处理，Jackson 只声明支持 `application/json`（及 `application/*+json`），`canRead` 为 false → 无人能读 → 抛 `HttpMediaTypeNotSupportedException` → **415**。Postman 里选 Body → raw → JSON 才会自动带上这个头。
> - `Content-Type: text/plain` 同样 415；反过来 `Accept` 不匹配是 **406**。
> - 转换器列表被你改坏（上一节 `configureMessageConverters` 那个坑）同样 415 或 500。
> - 头对了但 JSON 语法错、`"age":"abc"` 转不了 `Integer` → 抛 `HttpMessageNotReadableException` → **400**，不是 415。
> - 形参是 `String` / `byte[]` 时**不需要** `Content-Type`，因为 `StringHttpMessageConverter` 声明支持 `*/*` —— 这就是"有人不写头也能通"的原因。

### 4. `@ModelAttribute`

```java
// 表单：POST /users   Body: username=tom&age=25
@PostMapping("/users")
public String create(User user) { ... }                            // 省略注解即隐式 @ModelAttribute

@PostMapping("/users2")
public String create2(@ModelAttribute("user") User user) { ... }   // 显式指定 Model 里的 key

// 方法级：本 Controller 每个 handler 执行前都会跑，用来预填下拉框
@ModelAttribute
public void init(Model model) {
    model.addAttribute("categories", categoryService.findAll());
}
```

### 5. `@RequestHeader` / `@CookieValue`

```java
@GetMapping("/info")
public String info(
        @RequestHeader("User-Agent") String ua,
        @RequestHeader(value = "X-Token", required = false) String token,
        @CookieValue(value = "JSESSIONID", required = false) String sid) { ... }
```

### 6. 类型转换

内置：`String` → 基本类型 / 包装类 / `BigDecimal` / `enum`（按名字）/ `LocalDate`（需 `@DateTimeFormat`）。

```java
@GetMapping("/date")
public String date(@RequestParam @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate date) { ... }

// 自定义：String → 对象
public class StringToUserConverter implements Converter<String, User> {
    @Override public User convert(String src) {
        User u = new User();
        u.setId(Long.parseLong(src));
        return u;
    }
}

// 注册（WebConfig 里）
@Override
public void addFormatters(FormatterRegistry registry) {
    registry.addConverter(new StringToUserConverter());
}
```

### 7. 参数校验（JSR-380）

```java
public class User {
    private Long id;

    @NotBlank(message = "用户名不能为空")
    @Size(min = 3, max = 20, message = "用户名长度 3-20")
    private String username;

    @Min(value = 1, message = "年龄最小 1")
    @Email(message = "邮箱格式错误")
    private String email;
}
```

```java
@PostMapping
public Result<User> create(@RequestBody @Valid User user, BindingResult br) {
    if (br.hasErrors()) {
        return Result.error(400, br.getFieldError().getDefaultMessage());
    }
    userService.save(user);
    return Result.success(user);
}
```

| 注解 | 说明 |
|---|---|
| `@NotNull` | 不能为 `null` |
| `@NotBlank` | 字符串非 null 且去空格后非空 |
| `@NotEmpty` | 字符串 / 集合 / 数组非空 |
| `@Size(min,max)` | 长度 / 元素个数 |
| `@Min` / `@Max` | 数值范围 |
| `@Email` / `@Pattern` | 格式 / 正则 |
| `@Past` / `@Future` | 日期范围 |

> ⚠️ `BindingResult` 必须**紧跟**在 `@Valid` 参数后。隔一个参数就抛 `MethodArgumentNotValidException`；干脆不写 `BindingResult` 也抛，交给全局异常处理（见第七节）。
>
> ⚠️ `@Valid` 默认只校验**一层**。嵌套对象要在字段上加 `@Valid`，集合元素同理由字段上的 `@Valid` 级联，否则内层注解全是摆设。

## 五、返回值与统一响应

### 1. 返回视图名

```java
@GetMapping
public String list(Model model) { ... return "user-list"; }        // /WEB-INF/views/user-list.jsp

@PostMapping
public String create(User user) { ... return "redirect:/users"; }  // 重定向：302，URL 变

@GetMapping("/fwd")
public String fwd() { return "forward:/users"; }                   // 转发：URL 不变
```

| 类型 | 用途 |
|---|---|
| `Model` | 接口，最常用，`addAttribute` |
| `ModelMap` | 实现类，可链式 |
| `ModelAndView` | 数据 + 视图名打包 |

```java
@GetMapping("/mv")
public ModelAndView mv() {
    ModelAndView mav = new ModelAndView();
    mav.addObject("msg", "hello");
    mav.setViewName("result");
    return mav;
}
```

### 2. 返回 JSON

`@RestController` 整个类生效；`@Controller` 里给单个方法加 `@ResponseBody` 也行。

### 3. `ResponseEntity`：要控制状态码和响应头时

```java
@GetMapping("/{id}")
public ResponseEntity<User> detail(@PathVariable Long id) {
    User user = userService.findById(id);
    if (user == null) return ResponseEntity.notFound().build();          // 404
    return ResponseEntity.ok(user);                                      // 200 + body
}

@PostMapping
public ResponseEntity<User> create(@RequestBody User user) {
    userService.save(user);
    return ResponseEntity.status(HttpStatus.CREATED)                     // 201
            .header("Location", "/api/users/" + user.getId())
            .body(user);
}

@DeleteMapping("/{id}")
public ResponseEntity<Void> delete(@PathVariable Long id) {
    userService.delete(id);
    return ResponseEntity.noContent().build();                           // 204
}
```

`@ResponseStatus` 是它的简化版，只能定状态码、改不了 body 和头：

```java
@ResponseStatus(HttpStatus.CREATED)
@PostMapping
public User create(@RequestBody User user) { ... }
```

### 4. `Result<T>`：HTTP 状态码 vs 业务码

```java
public class Result<T> {
    private int code;
    private String msg;
    private T data;

    public static <T> Result<T> success(T data) { ... }     // code=200
    public static <T> Result<T> success() { return success(null); }
    public static <T> Result<T> error(int code, String msg) { ... }
    public static <T> Result<T> error(String msg) { return error(500, msg); }
    // 省略 getter/setter
}
```

| 方案 | 优点 | 缺点 |
|---|---|---|
| 只用 HTTP 状态码 | 语义标准，网关 / 监控 / 缓存能直接识别 | 业务错误类型表达不够（"余额不足"只能是 400） |
| 恒返 200 + `Result.code` | 前端一处判断，错误码随便定义 | 监控看不出错误率，网关把错误当成功 |
| **两者都用**（推荐） | 传输层用真状态码（401/403/404/500），业务层用 `Result.code` 细分 | 得先约定"哪些错误用状态码" |

```java
@RestController
@RequestMapping("/api/users")
public class UserApiController {

    @GetMapping
    public Result<List<User>> list() { return Result.success(userService.findAll()); }

    @GetMapping("/{id}")
    public Result<User> detail(@PathVariable Long id) {
        User u = userService.findById(id);
        return u != null ? Result.success(u) : Result.error(404, "用户不存在");
    }
}
```

## 六、拦截器（Interceptor）

### 1. 定义

```java
public class LoginInterceptor implements HandlerInterceptor {

    /** Controller 方法执行前；返回 false 即中断 */
    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler)
            throws Exception {
        HttpSession session = req.getSession(false);
        if (session == null || session.getAttribute("loginUser") == null) {
            if (isAjax(req)) {
                resp.setStatus(401);
                resp.setContentType("application/json;charset=UTF-8");
                resp.getWriter().write("{\"code\":401,\"msg\":\"未登录\"}");
            } else {
                resp.sendRedirect(req.getContextPath() + "/login");
            }
            return false;
        }
        return true;
    }

    /** 方法执行后、视图渲染前；能改 ModelAndView */
    @Override
    public void postHandle(HttpServletRequest req, HttpServletResponse resp,
                           Object handler, ModelAndView mv) throws Exception { }

    /** 视图渲染后（或异常后）；做清理、算耗时 */
    @Override
    public void afterCompletion(HttpServletRequest req, HttpServletResponse resp,
                                Object handler, Exception ex) throws Exception { }

    private boolean isAjax(HttpServletRequest req) {
        return "XMLHttpRequest".equals(req.getHeader("X-Requested-With"))
                || String.valueOf(req.getHeader("Accept")).contains("application/json");
    }
}
```

### 2. 注册

```java
@Override
public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(new LoginInterceptor())
            .addPathPatterns("/**")
            .excludePathPatterns("/login", "/logout", "/static/**", "/api/public/**")
            .order(1);                                  // 数字小的先执行
    registry.addInterceptor(new LogInterceptor()).addPathPatterns("/api/**").order(2);
}
```

> 💡 拦截器要给 Spring 管理（需要注入 Service/Mapper）时，别 `new`：改成 `@Component` 的 Bean 注入进 `WebConfig`，否则拦截器里的 `@Autowired` 全是 null。

### 3. Filter 与 Interceptor 的区别

> **💡 深挖：Filter 和 Interceptor 差在哪，`preHandle` 返回 false 之后发生了什么**
>
> **执行位置**：`Filter` 在 `DispatcherServlet` **之外**（Tomcat 的 `FilterChain` 里），只能看到 `HttpServletRequest/Response`，拿不到"哪个方法"；`Interceptor` 在 `DispatcherServlet` **之内**、`HandlerAdapter` 调用前后，`preHandle` 的第三个参数 `handler` 就是 `HandlerMethod`，可以反射拿到方法上的注解、参数、`@RequestMapping` 信息。
>
> ```text
> Filter1.doFilter
>   Filter2.doFilter
>     DispatcherServlet.doDispatch
>       Interceptor1.preHandle  →  Interceptor2.preHandle
>         Controller 方法
>       Interceptor2.postHandle →  Interceptor1.postHandle
>         View.render
>       Interceptor2.afterCompletion →  Interceptor1.afterCompletion
>   Filter2 后置代码
> Filter1 后置代码
> ```
> Filter 是「包住整条链」，Interceptor 是「夹住 handler + 视图」。
>
> **`preHandle` 返回 false 的后果**：`applyPreHandle` 立刻对已成功的拦截器执行 `afterCompletion`，然后 `doDispatch` 直接 `return` —— **不执行 Controller、不执行 `postHandle`、不渲染视图**。响应必须由你自己在 `preHandle` 里写完（`sendRedirect` / `getWriter().write`），否则浏览器收到空白响应。
>
> **怎么选**：编码 / CORS / 包装请求体（需要 `HttpServletRequestWrapper`）→ Filter；登录校验、权限、日志、接口耗时 → Interceptor。

| 特性 | Filter | Interceptor |
|---|---|---|
| 规范 | Servlet | Spring MVC |
| 作用范围 | 所有请求（含静态资源、非 MVC 路径） | 只到 `DispatcherServlet` 命中的 handler |
| 能否拿 Spring Bean | 手动从 `WebApplicationContextUtils` 取 | 构造注入即可 |
| 能否拿 `HandlerMethod` | ❌ | ✅ |
| 典型用途 | 编码、跨域、XSS 包体、压缩 | 登录、权限、日志、耗时 |

## 七、全局异常处理

### 1. 类内 `@ExceptionHandler`（只对本类生效）

```java
@ExceptionHandler(BusinessException.class)
public Result<Void> handleBusiness(BusinessException e) {
    return Result.error(e.getCode(), e.getMessage());
}
```

### 2. `@RestControllerAdvice`（全局，推荐）

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    /** 参数校验失败：@Valid + @RequestBody */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValid(MethodArgumentNotValidException e) {
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(f -> f.getField() + ": " + f.getDefaultMessage())
                .collect(Collectors.joining("; "));
        return Result.error(400, msg);
    }

    /** 表单 / POJO 绑定失败（MethodArgumentNotValidException 是它的子类，一并接住） */
    @ExceptionHandler(BindException.class)
    public Result<Void> handleBind(BindException e) {
        return Result.error(400, e.getBindingResult().getFieldError().getDefaultMessage());
    }

    /** 参数类型转换 / 缺参 */
    @ExceptionHandler({MissingServletRequestParameterException.class,
                       MethodArgumentTypeMismatchException.class})
    public Result<Void> handleParam(Exception e) {
        return Result.error(400, "参数不合法：" + e.getMessage());
    }

    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException e) {
        return Result.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(Exception.class)      // 兜底：日志留堆栈，响应不给堆栈
    public Result<Void> handleOther(Exception e) {
        log.error("未捕获异常", e);
        return Result.error(500, "系统异常，请联系管理员");
    }
}
```

| 注解 | 返回 |
|---|---|
| `@ControllerAdvice` | 视图名或响应体（要 JSON 得在方法上加 `@ResponseBody`） |
| `@RestControllerAdvice` | = `@ControllerAdvice` + `@ResponseBody` |

> ⚠️ `@ControllerAdvice` 只能接住 `DispatcherServlet` 里抛出的异常。Filter 里、`static` 块里、另一个线程里抛的，它管不着。
> ⚠️ Spring 6 中 `MethodArgumentNotValidException` 是 `BindException` 的**子类**，同时注册两个 handler 时更具体的那个优先，不用手动排顺序。

## 八、RESTful 实战：一次写完 CRUD

### 1. 接口设计

| 方法 + 路径 | 语义 | 成功码 |
|---|---|---|
| `GET /api/users?page=1&size=10&keyword=x` | 分页 + 条件 | 200 |
| `GET /api/users/{id}` | 详情 | 200 / 404 |
| `POST /api/users` | 新增 | 201 |
| `PUT /api/users/{id}` | 全量更新 | 200 |
| `DELETE /api/users/{id}` | 删除 | 204 |

### 2. Controller

```java
@RestController
@RequestMapping("/api/users")
public class UserApiController {

    private final UserService userService;
    public UserApiController(UserService userService) { this.userService = userService; }

    @GetMapping
    public Result<PageResult<User>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return Result.success(userService.findByPage(keyword, page, size));
    }

    @GetMapping("/{id}")
    public Result<User> detail(@PathVariable Long id) {
        User u = userService.findById(id);
        if (u == null) throw new BusinessException(404, "用户不存在");   // 交给全局处理
        return Result.success(u);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Result<User> create(@RequestBody @Valid User user) {
        userService.save(user);
        return Result.success(user);
    }

    @PutMapping("/{id}")
    public Result<User> update(@PathVariable Long id, @RequestBody @Valid User user) {
        user.setId(id);
        userService.update(user);
        return Result.success(user);
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return Result.success();
    }
}
```

### 3. 用 curl 自测（比 Postman 好复制、能进脚本）

```bash
curl -s 'http://localhost:8080/api/users?page=1&size=5'
curl -s -X POST http://localhost:8080/api/users \
     -H 'Content-Type: application/json' \
     -d '{"username":"newuser","email":"new@example.com"}'
curl -s -o /dev/null -w '%{http_code}\n' -X DELETE http://localhost:8080/api/users/1
```

```json
{ "code": 200, "msg": "success",
  "data": { "list": [{"id":1,"username":"admin"}], "total":5, "pageNum":1, "pageSize":5, "pages":1 } }
```

## 九、常见坑与排错

| 现象 | 根因 | 排查 / 修复 |
|---|---|---|
| 所有请求都 404 | `WebConfig` 漏了 `@EnableWebMvc`，`RequestMappingHandlerMapping` 没注册 | 补注解；启动日志里应出现 `RequestMappingHandlerMapping` |
| 特定 URL 404 | `getServletMappings()` 不是 `"/"`，或类/方法前缀拼重 | 打印 `getRequestURI()` 与 `getContextPath()` 对比 |
| 405 Method Not Allowed | HTML 表单只会发 GET/POST，接口却写成 `@PutMapping` | 加 `<input type="hidden" name="_method" value="put">` + `HiddenHttpMethodFilter`，或改成 POST |
| 415 Unsupported Media Type | 缺 `Content-Type: application/json`，或转换器被 `configureMessageConverters` 清空 | 补请求头；改用 `extendMessageConverters` |
| 400 + `HttpMessageNotReadableException` | JSON 语法错 / 字段类型对不上 / `LocalDateTime` 没配 Jackson 时间模块 | 补 `jackson-datatype-jsr310`；字段加 `@JsonFormat` |
| 返回视图 500 或白页 | `prefix`/`suffix` 拼出的 JSP 不存在 | 断点看 `ViewResolver` 解析出的完整路径 |
| `Model` 里的数据在 JSP 取不到 | 类上是 `@RestController`，返回值被 `@ResponseBody` 接管，根本没走视图 | 切成 `@Controller` |
| `@RequestParam` 收到 `null` | 编译没加 `-parameters`，形参名变成 `arg0` | pom 里 `<parameters>true</parameters>` |
| 中文乱码 | 缺 `CharacterEncodingFilter`（纯 Spring MVC 不自带） | `getServletFilters()` 里注册，`forceEncoding=true` |
| 静态资源 404 | `DispatcherServlet` 映射了 `/`，把静态请求也吃了 | `addResourceHandlers` 放行，或 `configureDefaultServletHandling` |
| 拦截器不生效 | `new` 了但没注册；`excludePathPatterns` 写太宽 | 断点 `preHandle`；核对 `order` 与路径 |
| 拦截器里注入的 Bean 是 `null` | 拦截器是 `new` 出来的，不在容器里 | 改成 `@Component` 后注入 |
| 启动报 `Ambiguous mapping` | 两个方法映射同一 method + path | 改路径，或用 `params` 区分 |
| 校验注解完全不生效 | 只加了 `@Valid`，没引 `hibernate-validator` | `mvn dependency:tree` 查依赖 |

## 十、递进式练习

### 任务 1（基础）：把 Day 7 的登录 + 用户列表搬过来

三个配置类 + `login.jsp` / `user-list.jsp`。
**验收**：`/login` 能登录，登录后 `redirect:/users`；未登录直接访问 `/users` 被重定向回登录页。

### 任务 2（综合）：同一份 Service 上挂两套出口

`UserController`（JSP 视图）+ `UserApiController`（`Result<T>` JSON），共用 `UserService`。
**验收**：`curl /api/users` 返回 `{"code":200,...}`；`curl -X POST` 不带 `Content-Type` 返回 415，带上返回 201。

### 任务 3（进阶）：把错误出口收敛成一个

自定义 `BusinessException(code,msg)`；`@RestControllerAdvice` 接住校验异常、绑定异常、业务异常、兜底异常。
**验收**：传 `{"age":"abc"}` 得到 400 + 可读消息；后台日志有完整堆栈、前端响应里不含堆栈；业务 404 分别用"真 404"和"200 + `code:404`"各实现一遍，并在注释里写清你选哪个、为什么。

## 十一、小结

### 一句话记住

- 只有一个 Servlet：`DispatcherServlet`；一次请求 = `getHandler → getHandlerAdapter → preHandle → handle → postHandle → render → afterCompletion`。
- `@Controller` 返视图，`@RestController` 返 JSON；`@ResponseBody` 是分水岭，加了就跳过 `ViewResolver`。
- `@RequestBody` 靠 `HttpMessageConverter` 读**请求体**，必须有 `Content-Type: application/json`，否则 415。
- 拦截器能拿 `HandlerMethod`、能注入 Bean；Filter 只能看请求响应，且包在 `DispatcherServlet` 外面。
- 错误出口只留一处：`@RestControllerAdvice` + `@ExceptionHandler`；`BindingResult` 必须紧跟 `@Valid`。

### 高频面试题

1. **Spring MVC 一次请求经过哪些组件？**
   `DispatcherServlet` → `HandlerMapping`（得到 `HandlerExecutionChain`）→ `HandlerAdapter` → 参数解析器 + 反射调用 → 返回值处理器 → `ViewResolver` → `View.render`。
2. **`@RequestBody` 和 `@RequestParam` 能混用吗？**
   能，一个读请求体（JSON），一个读 `getParameter()`。但 `Content-Type: application/x-www-form-urlencoded` 时请求体已被解析成参数，`@RequestBody` 拿不到东西。
3. **为什么 `@RequestBody` 不写 `Content-Type` 会 415？**
   缺头时按 `application/octet-stream` 处理，Jackson 转换器不支持该类型，所有 `canRead` 都返回 false，抛 `HttpMediaTypeNotSupportedException`。
4. **Filter 和 Interceptor 的执行顺序？**
   Filter 前置 → `preHandle` → Controller → `postHandle` → 视图渲染 → `afterCompletion` → Filter 后置；按 `order` 正序进、倒序出。
5. **`preHandle` 返回 false 会怎样？**
   中断请求：不执行 Controller、不执行 `postHandle`、不渲染视图，对已通过的拦截器补跑 `afterCompletion`，响应要自己写。
6. **`@ControllerAdvice` 能捕获 404 吗？**
   默认不能 —— 无 handler 时抛 `NoHandlerFoundException`，需 `DispatcherServlet#setThrowExceptionIfNoHandlerFound(true)` 才会进来；否则由容器错误页处理。

### 明日衔接

Day 13 把 Service/DAO 真正接上数据库：`SqlSessionFactoryBean` 装配、`@MapperScan`、父子容器分工、`@Transactional` 的六个失效场景 —— 本篇的 `Result<T>`、全局异常、拦截器会原样带去博客系统。
