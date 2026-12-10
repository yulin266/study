# 第 05 课：员工管理（手把手）

> 04 课只能"新增"。本课把管理端员工页面要用的接口补齐：分页查询、启用/禁用、查询回显、编辑、修改密码，顺便把"用户名重复"的报错改成人话。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：五个接口分别能返回正确结果，分页返回的 `createTime` 是 `2026-12-10 15:32` 这种格式，不是数组。

---

## 0. 开课前

1. 04 课全部打勾（新增员工成功、`create_user` 自动填成 1）。
2. 后端已 `Ctrl + C` 停掉。

---

## 1. `sky-common`：补 `PageResult`

分页返回要两个东西：总记录数 + 当前页数据。建一个类装它们。

右键 `sky-common` 的 `java` → `New` → `Package` → `com.sky.result`（已有）→ `New` → `Java Class` → `PageResult`：

```java
package com.sky.result;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

/**
 * 封装分页查询结果
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class PageResult implements Serializable {

    // 总记录数
    private long total;

    // 当前页数据集合
    private List records;
}
```

**期望结果**：两个构造器（无参 + 全参）都能用，`new PageResult(2, list)` 不报错。

---

## 2. `sky-server`：加 PageHelper 依赖和一行配置

### 2.1 加依赖

打开 `sky-server/pom.xml`，在 `<dependencies>` 里加（版本父 pom 已经管了，这里不写 version）：

```xml
        <!-- 分页插件 -->
        <dependency>
            <groupId>com.github.pagehelper</groupId>
            <artifactId>pagehelper-spring-boot-starter</artifactId>
        </dependency>
```

保存 → 右下角 `Load Maven Project`。

### 2.2 yml 加一行

打开 `application.yml`，在 `spring:` 下面加：

```yaml
spring:
  main:
    allow-circular-references: true
  # ... 下面原来的内容不动
```

**为什么必须加**：PageHelper 1.3.0 和 Spring Boot 2.6+ 存在循环依赖，不加这行启动会直接失败，报 `The dependencies of some of the beans in the application context form a cycle`。这不是你写错了，是这两个版本的已知冲突。

**期望结果**：启动时没有循环依赖报错。

---

## 3. `sky-pojo`：两个 DTO

### 3.1 `EmployeePageQueryDTO`

右键 `com.sky.dto` → `New` → `Java Class` → `EmployeePageQueryDTO`：

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class EmployeePageQueryDTO implements Serializable {

    // 员工姓名（模糊查询，可为空）
    private String name;

    // 页码
    private int page;

    // 每页显示记录数
    private int pageSize;
}
```

### 3.2 `PasswordEditDTO`

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class PasswordEditDTO implements Serializable {

    // 员工 id
    private Long empId;

    // 旧密码
    private String oldPassword;

    // 新密码
    private String newPassword;
}
```

---

## 4. `sky-server`：Mapper 补三个方法

打开 `EmployeeMapper`，在 `insert` 下面加：

```java
    @Select("<script>select * from employee " +
            "<where><if test=\"name != null and name != ''\"> and name like concat('%', #{name}, '%')</if></where>" +
            " order by create_time desc</script>")
    List<Employee> pageQuery(EmployeePageQueryDTO employeePageQueryDTO);

    @Select("select * from employee where id = #{id}")
    Employee getById(Long id);

    @AutoFill(OperationType.UPDATE)
    @Update("<script>update employee <set>" +
            "<if test=\"name != null\">name = #{name},</if>" +
            "<if test=\"username != null\">username = #{username},</if>" +
            "<if test=\"password != null\">password = #{password},</if>" +
            "<if test=\"phone != null\">phone = #{phone},</if>" +
            "<if test=\"sex != null\">sex = #{sex},</if>" +
            "<if test=\"idNumber != null\">id_number = #{idNumber},</if>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "update_time = #{updateTime}, update_user = #{updateUser}" +
            "</set> where id = #{id}</script>")
    void update(Employee employee);
```

补 import：

```java
import com.sky.dto.EmployeePageQueryDTO;
import org.apache.ibatis.annotations.Update;
import java.util.List;
```

**三个写法要点**：

| 写法 | 作用 | 改错会怎样 |
| --- | --- | --- |
| `<script>...</script>` | 让注解里能用 `<if>`、`<where>` 这些动态标签 | 不加会当成纯字符串，SQL 直接报语法错误 |
| `<set>` | 自动去掉最后一个逗号 | 只写 `set`，最后一个 `<if>` 后面多一个逗号就报错 |
| `update_time = #{updateTime}, update_user = #{updateUser}` 放在 `<set>` 内、`<if>` 外 | 每次更新都刷这两个字段（切面刚填过） | 漏了就永远不更新修改时间 |

---

## 5. `sky-server`：Service 补方法

### 5.1 接口 `EmployeeService` 加五行声明

```java
    PageResult pageQuery(EmployeePageQueryDTO employeePageQueryDTO);

    void startOrStop(Integer status, Long id);

    Employee getById(Long id);

    void update(EmployeeDTO employeeDTO);

    void editPassword(PasswordEditDTO passwordEditDTO);
```

补 import：

```java
import com.sky.dto.EmployeePageQueryDTO;
import com.sky.dto.PasswordEditDTO;
import com.sky.result.PageResult;
```

### 5.2 实现类 `EmployeeServiceImpl` 加五个方法

```java
    @Override
    public PageResult pageQuery(EmployeePageQueryDTO employeePageQueryDTO) {
        // PageHelper 会在这行之后自动改写下一条 SQL，加 limit
        PageHelper.startPage(employeePageQueryDTO.getPage(), employeePageQueryDTO.getPageSize());
        List<Employee> list = employeeMapper.pageQuery(employeePageQueryDTO);
        Page<Employee> page = (Page<Employee>) list;
        return new PageResult(page.getTotal(), page.getResult());
    }

    @Override
    public void startOrStop(Integer status, Long id) {
        Employee employee = Employee.builder().id(id).status(status).build();
        employeeMapper.update(employee);
    }

    @Override
    public Employee getById(Long id) {
        return employeeMapper.getById(id);
    }

    @Override
    public void update(EmployeeDTO employeeDTO) {
        Employee employee = new Employee();
        employee.setId(employeeDTO.getId());
        employee.setName(employeeDTO.getName());
        employee.setUsername(employeeDTO.getUsername());
        employee.setPhone(employeeDTO.getPhone());
        employee.setSex(employeeDTO.getSex());
        employee.setIdNumber(employeeDTO.getIdNumber());
        employeeMapper.update(employee);
    }

    @Override
    public void editPassword(PasswordEditDTO passwordEditDTO) {
        Employee employee = employeeMapper.getById(passwordEditDTO.getEmpId());
        String oldPassword = DigestUtils.md5DigestAsHex(passwordEditDTO.getOldPassword().getBytes());

        if (employee == null || !oldPassword.equals(employee.getPassword())) {
            throw new PasswordEditFailedException(MessageConstant.PASSWORD_EDIT_FAILED);
        }

        Employee update = Employee.builder()
                .id(passwordEditDTO.getEmpId())
                .password(DigestUtils.md5DigestAsHex(passwordEditDTO.getNewPassword().getBytes()))
                .build();
        employeeMapper.update(update);
    }
```

补 import：

```java
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.result.PageResult;
import com.sky.exception.PasswordEditFailedException;
import java.util.List;
```

**还需要两个小东西**：

1. `MessageConstant` 里补一条：

```java
    public static final String PASSWORD_EDIT_FAILED = "密码修改失败";
```

2. 新建异常类 `PasswordEditFailedException`（包 `com.sky.exception`，照 `PasswordErrorException` 的样子写）：

```java
package com.sky.exception;

/**
 * 密码修改失败异常
 */
public class PasswordEditFailedException extends BaseException {

    public PasswordEditFailedException() {
    }

    public PasswordEditFailedException(String msg) {
        super(msg);
    }
}
```

**两个关键点**：

| 看哪 | 说明 |
| --- | --- |
| `PageHelper.startPage(...)` 紧跟着查询 | 只对**下一行**的查询生效，中间插了别的代码就失效 |
| `(Page<Employee>) list` 强转 | `startPage` 之后返回的 list 实际是 `Page` 类型，强转才能拿 `getTotal()` |

---

## 6. `sky-server`：Controller 补五个方法

在 `EmployeeController` 里加：

```java
    /**
     * 员工分页查询
     */
    @GetMapping("/page")
    public Result<PageResult> page(EmployeePageQueryDTO employeePageQueryDTO) {
        log.info("员工分页查询：{}", employeePageQueryDTO);
        PageResult pageResult = employeeService.pageQuery(employeePageQueryDTO);
        return Result.success(pageResult);
    }

    /**
     * 启用 / 禁用员工
     */
    @PostMapping("/status/{status}")
    public Result<String> startOrStop(@PathVariable Integer status, Long id) {
        log.info("启用禁用员工：status={}, id={}", status, id);
        employeeService.startOrStop(status, id);
        return Result.success();
    }

    /**
     * 根据 id 查询员工（编辑前的回显）
     */
    @GetMapping("/{id}")
    public Result<Employee> getById(@PathVariable Long id) {
        return Result.success(employeeService.getById(id));
    }

    /**
     * 编辑员工
     */
    @PutMapping
    public Result<String> update(@RequestBody EmployeeDTO employeeDTO) {
        log.info("修改员工：{}", employeeDTO);
        employeeService.update(employeeDTO);
        return Result.success();
    }

    /**
     * 修改密码
     */
    @PutMapping("/editPassword")
    public Result<String> editPassword(@RequestBody PasswordEditDTO passwordEditDTO) {
        employeeService.editPassword(passwordEditDTO);
        return Result.success();
    }
```

补 import：

```java
import com.sky.dto.EmployeePageQueryDTO;
import com.sky.dto.PasswordEditDTO;
import com.sky.result.PageResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
```

**两个路由细节**：

| 写法 | 为什么 |
| --- | --- |
| `@PostMapping("/status/{status}")` | 状态在 URL 里，`{status}` 必须和 `@PathVariable Integer status` 同名 |
| `@GetMapping("/{id}")` 放在 `page` **之后** | 都是 GET，`/page` 是固定路径优先级更高；但保持这个顺序更直观 |

---

## 7. `sky-server`：全局异常补"用户名重复"

打开 `GlobalExceptionHandler`，加一个方法（放在 `BaseException` 处理方法下面）：

```java
    /**
     * 唯一索引冲突：例如新增员工时用户名重复
     */
    @ExceptionHandler
    public Result exceptionHandler(SQLIntegrityConstraintViolationException ex) {
        String message = ex.getMessage();
        if (message.contains("Duplicate entry")) {
            // 消息形如：Duplicate entry 'zhangsan' for key 'employee.idx_username'
            String[] split = message.split(" ");
            String username = split[2];
            return Result.error(username + " 已存在");
        }
        return Result.error(MessageConstant.UNKNOWN_ERROR);
    }
```

补 import：`import java.sql.SQLIntegrityConstraintViolationException;`

**期望结果**：以后重名新增返回 `{"code":0,"msg":"'zhangsan' 已存在"}`（引号是 MySQL 消息里带的，可以再 `replace("'","")` 去掉）。

---

## 8. `sky-common`：日期格式，别让前端看到数组

默认情况下 `LocalDateTime` 会被 Jackson 序列化成 `[2026,12,10,15,32,10]` 这种数组，前端没法用。自己指定格式。

### 8.1 建 `JacksonObjectMapper`（包 `com.sky.json`）

右键 `java` → `New` → `Package` → `com.sky.json` → `New` → `Java Class` → `JacksonObjectMapper`：

```java
package com.sky.json;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalDateTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.deser.LocalTimeDeserializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalTimeSerializer;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import static com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES;

/**
 * 对象映射器：统一日期时间格式
 */
public class JacksonObjectMapper extends ObjectMapper {

    public static final String DEFAULT_DATE_FORMAT = "yyyy-MM-dd";
    public static final String DEFAULT_DATE_TIME_FORMAT = "yyyy-MM-dd HH:mm";
    public static final String DEFAULT_TIME_FORMAT = "HH:mm:ss";

    public JacksonObjectMapper() {
        super();

        // 收到未知属性不报异常
        this.configure(FAIL_ON_UNKNOWN_PROPERTIES, false);
        this.getDeserializationConfig().withoutFeatures(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);

        SimpleModule simpleModule = new SimpleModule()
                .addDeserializer(LocalDateTime.class, new LocalDateTimeDeserializer(DateTimeFormatter.ofPattern(DEFAULT_DATE_TIME_FORMAT)))
                .addDeserializer(LocalDate.class, new LocalDateDeserializer(DateTimeFormatter.ofPattern(DEFAULT_DATE_FORMAT)))
                .addDeserializer(LocalTime.class, new LocalTimeDeserializer(DateTimeFormatter.ofPattern(DEFAULT_TIME_FORMAT)))
                .addSerializer(LocalDateTime.class, new LocalDateTimeSerializer(DateTimeFormatter.ofPattern(DEFAULT_DATE_TIME_FORMAT)))
                .addSerializer(LocalDate.class, new LocalDateSerializer(DateTimeFormatter.ofPattern(DEFAULT_DATE_FORMAT)))
                .addSerializer(LocalTime.class, new LocalTimeSerializer(DateTimeFormatter.ofPattern(DEFAULT_TIME_FORMAT)));

        this.registerModule(simpleModule);
    }
}
```

### 8.2 挂到 MVC 上

打开 `WebMvcConfiguration`，加一个 `@Override` 方法（放在 `addInterceptors` 下面）：

```java
    /**
     * 扩展消息转换器：统一日期时间格式
     */
    @Override
    protected void extendMessageConverters(List<HttpMessageConverter<?>> converters) {
        MappingJackson2HttpMessageConverter converter = new MappingJackson2HttpMessageConverter();
        converter.setObjectMapper(new JacksonObjectMapper());
        converters.add(0, converter);
    }
```

补 import：

```java
import com.sky.json.JacksonObjectMapper;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import java.util.List;
```

**为什么 `converters.add(0, ...)`**：加在**最前面**才会优先被使用。加到末尾会被默认的 Jackson 转换器抢先，日期还是数组。

**这也能解释 03 课为什么用 `extends WebMvcConfigurationSupport`**：`extendMessageConverters` 是这个类提供的方法，用 `implements WebMvcConfigurer` 时要换另一种写法（`configureMessageConverters` 覆盖行为不同）。跟着教程别换。

---

## 9. 构建 + 启动

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

**期望日志**：`Started SkyApplication`、`server started`，没有 bean 循环依赖报错。

---

## 10. 五个接口逐个验证

先拿 token：

```powershell
$login = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" `
    -ContentType 'application/json' -Body '{"username":"admin","password":"123456"}'
$token = $login.data.token
```

### 10.1 分页查询

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/employee/page?page=1&pageSize=10" `
    -Headers @{ token = $token }
```

**期望结果**：

```text
total records
----- -------
    2 @{...}, @{...}
```

展开看 `records` 里每一项的 `createTime`，应该是 **`2026-12-10 15:32`** 这种字符串，不是 `[2026,12,10,...]`。

**带姓名模糊查询**：

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/employee/page?page=1&pageSize=10&name=张" `
    -Headers @{ token = $token }
```

**期望结果**：`total` 变成 1，只剩张三。

### 10.2 启用/禁用

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/status/0?id=2" `
    -Headers @{ token = $token }
```

**期望结果**：`code = 1`。查库确认 `status` 变成 0：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id, username, status, update_time, update_user from employee where id=2;"
```

`update_time`、`update_user` 应该刚刷新过（切面的 UPDATE 分支生效）。

### 10.3 查询回显

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/employee/2" -Headers @{ token = $token }
```

**期望结果**：返回张三的完整信息（密码是 MD5，别奇怪）。

### 10.4 编辑

```powershell
$body = @{ id = 2; username = 'zhangsan'; name = '张三丰'; phone = '13800000002'; sex = '1'; idNumber = '110101199001011235' } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/admin/employee" `
    -Headers @{ token = $token } -ContentType 'application/json' -Body $body
```

**期望结果**：`code = 1`，再查库确认 `name` 变成"张三丰"。

### 10.5 修改密码

```powershell
$body = @{ empId = 2; oldPassword = '123456'; newPassword = '654321' } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/admin/employee/editPassword" `
    -Headers @{ token = $token } -ContentType 'application/json' -Body $body
```

**期望结果**：`code = 1`。然后用新密码登录：

```powershell
$body = '{"username":"zhangsan","password":"654321"}'
curl.exe -i -X POST "http://localhost:8080/admin/employee/login" -H "Content-Type: application/json" -d $body
```

**期望结果**：`code:1`。

**再用旧密码登录**：应该返回 `{"code":0,"msg":"密码错误"}`。

### 10.6 重名提示（验证第 7 步）

```powershell
$body = @{ username = 'zhangsan'; name = '李四'; phone = '13800000003'; sex = '0'; idNumber = '110101199001011236' } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee" `
    -Headers @{ token = $token } -ContentType 'application/json' -Body $body
```

**期望结果**：`{"code":0,"msg":"'zhangsan' 已存在"}`（或者没有引号，取决于是否加了 replace）。

---

## 11. 卡住了看这里

| 现象 | 真实原因 | 怎么改 |
| --- | --- | --- |
| 启动报 bean 循环依赖 | yml 没加 `allow-circular-references: true` | 第 2 步补上 |
| 分页返回 `records` 为空、`total` 是 0 | `PageHelper.startPage` 没紧贴查询 | 中间不能插别的语句 |
| 报 `java.lang.ClassCastException: ArrayList cannot be cast to Page` | 少了 `startPage` 或 Mapper 返回的不是 list | 确认 `startPage` 在查询前一行 |
| `createTime` 还是数组 | `extendMessageConverters` 没写或 `add(0, ...)` 写成了 `add(...)` | 改到索引 0 |
| `createTime` 显示 `2026-12-10T15:32:10` | 转换器没生效 | 同上 |
| 全部接口 401 | 忘了带 token | 每个请求都要 `-Headers @{token=$token}` |
| `/page` 返回 404 | Controller 里 `@GetMapping("/page")` 漏了，或类上 `@RequestMapping` 不对 | 完整路径是 `/admin/employee/page` |
| 编辑后 `update_time` 不变 | Mapper 的 `<set>` 里漏了 `update_time = #{updateTime}` | 补到 `<set>` 内、`<if>` 外 |
| 禁用后列表看不出变化 | 前端按 status 过滤 | 查库确认 `status=0` 即可 |
| 改密码报 `Unknown column 'password'` | 表结构不对 | 回 02 课核对 `password` 列 |
| 重名报 `未知错误` | 第 7 步的 `SQLIntegrityConstraintViolationException` 处理器没加 | 检查方法签名，参数类型必须是这个 |

---

## 12. 本课交付清单

- [ ] `PageResult` 在 `com.sky.result`
- [ ] `sky-server/pom.xml` 有 `pagehelper-spring-boot-starter`，yml 有 `allow-circular-references: true`
- [ ] Mapper 有 `pageQuery`、`getById`、`update`（update 带 `@AutoFill(UPDATE)`）
- [ ] Service 五个方法齐
- [ ] Controller 五个接口齐
- [ ] `GlobalExceptionHandler` 能返回"已存在"
- [ ] `JacksonObjectMapper` + `extendMessageConverters` 生效，日期是 `yyyy-MM-dd HH:mm`
- [ ] 五个接口逐个验证通过，改密码后新旧密码行为正确

---

## 13. 自查 4 问

1. `PageHelper.startPage` 为什么必须紧贴查询语句？
2. 编辑员工为什么也走"先 build 一个只有部分字段的 Employee 再 update"，而不是先查再改？
3. `<if test="name != null">` 这种动态 SQL 解决了什么问题？
4. 为什么日期格式要在消息转换器里改，而不是给每个字段加 `@JsonFormat`？

**答案**

1. 它通过拦截下一次 MyBatis 查询、在 SQL 后拼 `limit` 实现分页；中间只要执行了别的查询，limit 就加到了那条语句上。
2. 因为动态 SQL 只更新非 null 字段，传多少改多少；先查再改则需要额外一次查询，还会把不该改的字段一起带过去。
3. 解决"部分字段更新"：不传的字段保持原值，不用为每种组合写一条 SQL。
4. 字段多、实体多，逐个加注解容易漏；在转换器里统一处理一次，全项目生效，也便于以后改格式只改一处。

---

## 14. 下一课

06 做分类管理：`category` 表、分类的增删改查、分页，以及"分类下还有菜品/套餐时不能删"的校验。管理端和用户端会各有一套分类接口。
