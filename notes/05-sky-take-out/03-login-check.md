# 第 03 课：登录校验（手把手）

> 02 课的 token 发出去就没人管：谁都能直接调接口。本课加一道门：除了登录，`/admin/**` 下所有请求都要带 token。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：不带 token 访问受保护接口返回 **401**；带 token 能通，并且后端日志打印出"当前员工 id"。

---

## 0. 开课前

1. 02 课全部打勾，最后一次 `java -jar` 已经 `Ctrl + C` 停掉。
2. 记住 02 课 yml 里配的 `admin-token-name: token`——**请求头名字就叫 `token`**，不是 `Authorization`。

---

## 1. `sky-common`：建 `BaseContext`（ThreadLocal）

为什么要有它：Controller 解析出 `empId` 后，Service 层（比如"新增员工要写 create_user"）也需要知道当前是谁在操作。不能靠一层层传参，于是放进 ThreadLocal。

1. 右键 `sky-common` 的 `java` → `New` → `Package` → `com.sky.context`。
2. 右键 `com.sky.context` → `New` → `Java Class` → `BaseContext`。
3. 内容整段照抄：

```java
package com.sky.context;

public class BaseContext {

    public static ThreadLocal<Long> threadLocal = new ThreadLocal<>();

    public static void setCurrentId(Long id) {
        threadLocal.set(id);
    }

    public static Long getCurrentId() {
        return threadLocal.get();
    }

    public static void removeCurrentId() {
        threadLocal.remove();
    }
}
```

**期望结果**：不标红，三个静态方法都在。

> `removeCurrentId()` 不是可选的。Tomcat 的线程是复用的，一个请求处理完没清理，下一个请求可能拿到上一个用户的 id——这是生产事故级别的坑。

---

## 2. `sky-server`：建拦截器

1. 右键 `sky-server` 的 `java` → `New` → `Package` → `com.sky.interceptor`。
2. 右键 `com.sky.interceptor` → `New` → `Java Class` → `JwtTokenAdminInterceptor`。
3. 内容：

```java
package com.sky.interceptor;

import com.sky.constant.JwtClaimsConstant;
import com.sky.context.BaseContext;
import com.sky.properties.JwtProperties;
import com.sky.utils.JwtUtil;
import io.jsonwebtoken.Claims;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 管理端 jwt 令牌校验拦截器
 */
@Component
@Slf4j
public class JwtTokenAdminInterceptor implements HandlerInterceptor {

    @Autowired
    private JwtProperties jwtProperties;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 只拦截 Controller 方法，静态资源等直接放行
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }

        // 1. 从请求头里取令牌（头名来自 yml 的 admin-token-name）
        String token = request.getHeader(jwtProperties.getAdminTokenName());

        try {
            // 2. 验签 + 解析
            log.info("jwt校验:{}", token);
            Claims claims = JwtUtil.parseJWT(jwtProperties.getAdminSecretKey(), token);
            Long empId = Long.valueOf(claims.get(JwtClaimsConstant.EMP_ID).toString());
            log.info("当前员工id：{}", empId);

            // 3. 放进 ThreadLocal，Service 层随时可取
            BaseContext.setCurrentId(empId);
            return true;
        } catch (Exception ex) {
            // 4. 校验不通过：返回 401，不再往下走
            response.setStatus(401);
            return false;
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 请求结束一定要清理，防止线程复用时串数据
        BaseContext.removeCurrentId();
    }
}
```

**期望结果**：`javax.servlet` 不标红（Spring Boot 2.7 用的是 `javax`，不是 `jakarta`；标红说明你用的是 Spring Boot 3 的依赖，回 00 课核对父 pom 是 `2.7.3`）。

**三个判断点**：

| 看哪 | 作用 | 改错会怎样 |
| --- | --- | --- |
| `handler instanceof HandlerMethod` | 只拦 Controller，静态资源放行 | 删掉这行，访问图片、首页都会被 401 |
| `response.setStatus(401)` + `return false` | 拦住请求，不返回 JSON | 只 `return false` 不设状态码，前端收到 200 空响应，无从判断 |
| `afterCompletion` 里的 remove | 清理 ThreadLocal | 漏了就出现"上一秒是张三，下一秒变成李四"的串号 |

---

## 3. `sky-server`：建配置类，把拦截器挂上去

1. 右键 `java` → `New` → `Package` → `com.sky.config`。
2. 右键 `com.sky.config` → `New` → `Java Class` → `WebMvcConfiguration`。
3. 内容：

```java
package com.sky.config;

import com.sky.interceptor.JwtTokenAdminInterceptor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurationSupport;

/**
 * 配置类：注册 web 层相关组件
 */
@Configuration
@Slf4j
public class WebMvcConfiguration extends WebMvcConfigurationSupport {

    @Autowired
    private JwtTokenAdminInterceptor jwtTokenAdminInterceptor;

    @Override
    protected void addInterceptors(InterceptorRegistry registry) {
        log.info("开始注册自定义拦截器...");
        // 管理端：拦 /admin/** 全部，只放行登录
        registry.addInterceptor(jwtTokenAdminInterceptor)
                .addPathPatterns("/admin/**")
                .excludePathPatterns("/admin/employee/login");
    }
}
```

**期望结果**：启动日志里出现 `开始注册自定义拦截器...` 这一行，就说明配置类被加载了。

**这里用了 `extends WebMvcConfigurationSupport`**，而不是网上更常见的 `implements WebMvcConfigurer`。课程原版就是 Support。两者的区别只在"会不会接管 Spring Boot 的默认 MVC 配置"：

- 用 `WebMvcConfigurationSupport`：Spring Boot 的默认配置全部失效，静态资源、默认消息转换器都要自己重新加。本课暂时没有影响，但 07 课要访问上传的图片、05 课要自定义日期格式时，都得在这里补（这两处后面会写）。
- 用 `WebMvcConfigurer`：保留默认配置，更省事。

**跟着本教程就走 Support**，后面的补救代码都会给全。中途别换成 `implements`，否则 05、07 课的写法对不上。

---

## 4. 加一个"门口试一下"的接口

03 课除了登录还没有别的管理端接口，没法验证 401。先在 `EmployeeController` 里加一个临时探针：

1. 打开 `EmployeeController`。
2. 在 `login` 方法下面加：

```java
    /**
     * 临时探针：确认拦截器是否生效、ThreadLocal 里拿到了谁
     * 05 课有了正式接口后可以删掉
     */
    @GetMapping("/ping")
    public Result<String> ping() {
        Long currentId = BaseContext.getCurrentId();
        return Result.success("pong, currentId=" + currentId);
    }
```

3. 补两个 import（`Ctrl + Alt + O` 会自动整理，也可以手动加）：

```java
import com.sky.context.BaseContext;
import org.springframework.web.bind.annotation.GetMapping;
```

**期望结果**：`@GetMapping` 不标红。

---

## 5. 重新构建 + 启动

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

**期望日志**：

```text
开始注册自定义拦截器...
Tomcat started on port(s): 8080 (http)
Started SkyApplication in 2.6 seconds
server started
```

**另开一个 PowerShell 窗口**做验证。

---

## 6. 三条验证

### 6.1 不带 token 打受保护接口 → 401

```powershell
curl.exe -i http://localhost:8080/admin/employee/ping
```

**期望结果**：

```text
HTTP/1.1 401
```

没有任何 JSON，只有状态码。这就是被拦截器挡住了。

### 6.2 登录接口仍然通（说明排除规则生效）

```powershell
$body = '{"username":"admin","password":"123456"}'
curl.exe -i -X POST "http://localhost:8080/admin/employee/login" -H "Content-Type: application/json" -d $body
```

**期望结果**：`HTTP/1.1 200`，`{"code":1,...,"token":"eyJ..."}`。

如果这里返回 401，说明 `excludePathPatterns` 写错了（注意路径必须完全一致 `/admin/employee/login`）。

### 6.3 带 token → 通过，并且日志打印出员工 id

```powershell
$login = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" `
    -ContentType 'application/json' -Body '{"username":"admin","password":"123456"}'
$token = $login.data.token

Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/employee/ping" `
    -Headers @{ token = $token }
```

**期望结果**：

```text
pong, currentId=1
```

同时后端那个窗口里会出现两行日志：

```text
jwt校验:eyJhbGciOiJIUzI1NiJ9...
当前员工id：1
```

到这里三件事全通了：拦截生效、排除生效、解析出的 id 正确。

### 6.4 顺手验证一下"篡改 token 会怎样"

```powershell
$fake = $token.Substring(0, $token.Length - 3) + "abc"
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/employee/ping" -Headers @{ token = $fake }
```

**期望结果**：报 401（PowerShell 会抛 `远程服务器返回错误: (401) 未经授权`）。这就是"验签"的作用：payload 没变，签名不对照样拒绝。

---

## 7. 卡住了看这里

| 现象 | 真实原因 | 怎么改 |
| --- | --- | --- |
| 所有请求（包括登录）都 401 | `excludePathPatterns` 路径写错 | 必须是 `/admin/employee/login`，别写成 `/admin/login` |
| 带 token 也 401 | yml 的 `admin-secret-key` 与签发时不一致，或请求头名不是 `token` | 核对 yml；`-Headers @{token=$token}` 的键名要和 `admin-token-name` 一致 |
| 启动报 `javax.servlet` 找不到 | 依赖是 Spring Boot 3 的 | 父 pom 必须是 `spring-boot-starter-parent:2.7.3` |
| 静态资源、图片访问 401 | 拦截器拦了非 Controller | 保留 `handler instanceof HandlerMethod` 判断 |
| `currentId` 是 null | 拦截器的 `setCurrentId` 没执行 | 看日志里有没有 `当前员工id`；没有说明拦截器没生效 |
| 第一次请求正常、第二次变成别人 | 没清理 ThreadLocal | `afterCompletion` 里必须有 `removeCurrentId()` |
| 配置类没加载（日志没打印） | 包路径不对，没被扫描到 | 必须在 `com.sky` 或子包下 |
| 启动报 `No qualifying bean of type JwtTokenAdminInterceptor` | 拦截器类漏了 `@Component` | 补上 |

---

## 8. 本课交付清单

- [ ] `BaseContext` 在 `com.sky.context`
- [ ] `JwtTokenAdminInterceptor` 有 `@Component`、`preHandle`、`afterCompletion`
- [ ] `WebMvcConfiguration` 在 `com.sky.config`，启动日志打印 `开始注册自定义拦截器...`
- [ ] `/admin/employee/ping` 不带 token 返回 401
- [ ] 登录接口不受影响，返回 200
- [ ] 带 token 访问 ping 能拿到 `currentId`
- [ ] 篡改 token 后返回 401

---

## 9. 自查 4 问

1. 为什么用 ThreadLocal 存 empId，而不是给 Service 方法加一个参数？
2. 拦截器里为什么先判断 `handler instanceof HandlerMethod`？
3. 为什么 `afterCompletion` 必须清理 ThreadLocal？
4. 401 为什么是 `response.setStatus(401)` 加 `return false`，而不是 `throw` 一个异常？

**答案**

1. 因为调用链很深（Controller → Service → Mapper），一层层传参会污染所有方法签名；ThreadLocal 让"当前用户"在当前线程内随处可取，且各请求线程之间互不影响。
2. 因为 Spring MVC 里静态资源、错误页也会走拦截器，它们不是 `HandlerMethod`，不该被 token 校验。
3. Tomcat 线程池会复用线程，不清理的话下一个请求会读到上一个请求的 id，出现越权（张三的 token 却按李四的身份写数据）。
4. `throw` 异常需要全局异常处理器配合，且默认返回 200 状态码；直接设置 401 才能让前端、网关、Nginx 都识别为"未认证"，也符合 HTTP 语义。

---

## 10. 下一课

04 课做"新增员工 + 公共字段自动填充"：`POST /admin/employee` 建员工时，`create_time`、`create_user` 不用手写，由 AOP 切面统一补上。
