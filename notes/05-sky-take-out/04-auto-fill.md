# 第 04 课：新增员工 + 公共字段自动填充（手把手）

> 每个实体都有 `create_time / update_time / create_user / update_user` 四个字段。手写四遍太蠢，本课用 AOP 切面统一填。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：`POST /admin/employee` 建一个员工，数据库里 `create_time`、`create_user` **自动**有值，而且新员工能用默认密码 123456 登录。

---

## 0. 开课前

1. 03 课全部打勾（拦截器生效、`/ping` 401 验证过）。
2. 后端已 `Ctrl + C` 停掉。

---

## 1. `sky-pojo`：建 `EmployeeDTO`

新增员工时前端传的是"姓名/账号/手机号/性别/身份证"，不含密码（密码由后端定）。所以需要一个专门的 DTO。

1. `sky-pojo` 的 `java` 下右键 → `New` → `Package` → `com.sky.dto`（02 课已建过，直接打开）。
2. 右键 `com.sky.dto` → `New` → `Java Class` → `EmployeeDTO`。
3. 内容：

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class EmployeeDTO implements Serializable {

    private Long id;

    private String username;

    private String name;

    private String phone;

    private String sex;

    private String idNumber;
}
```

> 注意没有 `password`、`status`、`createTime`。DTO 里出现这些字段，就等于允许前端自己设密码、自己改状态。

---

## 2. `sky-common`：注解、枚

### 2.1 枚举 `OperationType`（包 `com.sky.enumeration`）

1. 右键 `java` → `New` → `Package` → `com.sky.enumeration`。
2. 右键这个包 → `New` → **`Java Class`**，名字填 `OperationType`。
3. 建好后**手动把 `class` 改成 `enum`**（IDEA 没有"新建枚举"的菜单项），内容：

```java
package com.sky.enumeration;

/**
 * 数据库操作类型
 */
public enum OperationType {

    /**
     * 更新操作
     */
    UPDATE,

    /**
     * 插入操作
     */
    INSERT
}
```

**期望结果**：名字左边图标变成 `E`（枚举）。还是 `C` 说明没改成功，看文件里是不是还写着 `public class`。

### 2.2 注解 `AutoFill`（包 `com.sky.annotation`）

1. 右键 `java` → `New` → `Package` → `com.sky.annotation`。
2. 右键这个包 → `New` → **`Java Class`** → 名 `AutoFill`。
3. 把 `class` 改成 `@interface`，内容：

```java
package com.sky.annotation;

import com.sky.enumeration.OperationType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 自定义注解，标识某个方法需要自动填充字段
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface AutoFill {

    // 数据库操作类型：INSERT / UPDATE
    OperationType value();
}
```

**期望结果**：图标变成 `@`。四个元注解一个都不能少：

| 元注解 | 少了会怎样 |
| --- | --- |
| `@Target(ElementType.METHOD)` | 注解只能标在类/字段上，标到方法上编译报错 |
| `@Retention(RetentionPolicy.RUNTIME)` | 运行时读不到注解，切面拿不到 `INSERT/UPDATE`，直接报 `NullPointerException` |

### 2.3 常量类 `AutoFillConstant`（包 `com.sky.constant`）

右键 `com.sky.constant` → `New` → `Java Class` → `AutoFillConstant`：

```java
package com.sky.constant;

/**
 * 公共字段自动填充相关常量
 */
public class AutoFillConstant {

    /**
     * 实体类中的 setter 方法名
     */
    public static final String SET_CREATE_TIME = "setCreateTime";
    public static final String SET_UPDATE_TIME = "setUpdateTime";
    public static final String SET_CREATE_USER = "setCreateUser";
    public static final String SET_UPDATE_USER = "setUpdateUser";
}
```

> 为什么把方法名写成常量：反射要靠字符串找方法，写错一个字母就 `NoSuchMethodException`，而且编译期不报错。常量至少能全局搜。

---

## 3. `sky-server`：加 AOP 依赖

打开 `sky-server/pom.xml`，在 `<dependencies>` 里加：

```xml
        <!-- AOP：@Aspect 切面所需 -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-aop</artifactId>
        </dependency>
```

保存后右边会弹出 Maven 同步提示，点 **`Load Maven Project`**（或点 Maven 面板的刷新图标）。

**判断标准**：加完之后，下一步写的 `@Aspect` 不标红。

---

## 4. `sky-server`：建切面

1. 右键 `java` → `New` → `Package` → `com.sky.aspect`。
2. 右键这个包 → `New` → `Java Class` → `AutoFillAspect`。
3. 内容：

```java
package com.sky.aspect;

import com.sky.annotation.AutoFill;
import com.sky.constant.AutoFillConstant;
import com.sky.context.BaseContext;
import com.sky.enumeration.OperationType;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.JoinPoint;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

/**
 * 公共字段自动填充切面
 * 拦截 Mapper 层加了 @AutoFill 的方法，统一填 create_time/update_time/create_user/update_user
 */
@Aspect
@Component
@Slf4j
public class AutoFillAspect {

    /**
     * 切点：com.sky.mapper 包下所有加了 @AutoFill 的方法
     */
    @Pointcut("execution(* com.sky.mapper.*.*(..)) && @annotation(com.sky.annotation.AutoFill)")
    public void autoFillPointCut() {
    }

    @Before("autoFillPointCut()")
    public void autoFill(JoinPoint joinPoint) {
        log.info("开始进行公共字段自动填充...");

        // 1. 拿到方法上的操作类型
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        AutoFill autoFill = signature.getMethod().getAnnotation(AutoFill.class);
        OperationType operationType = autoFill.value();

        // 2. 约定：方法的第一个参数是实体对象
        Object[] args = joinPoint.getArgs();
        if (args == null || args.length == 0) {
            return;
        }
        Object entity = args[0];

        // 3. 准备要填的值
        LocalDateTime now = LocalDateTime.now();
        Long currentId = BaseContext.getCurrentId();

        // 4. 按操作类型，反射调用 setter
        try {
            if (operationType == OperationType.INSERT) {
                Method setCreateTime = entity.getClass().getDeclaredMethod(AutoFillConstant.SET_CREATE_TIME, LocalDateTime.class);
                Method setCreateUser = entity.getClass().getDeclaredMethod(AutoFillConstant.SET_CREATE_USER, Long.class);
                Method setUpdateTime = entity.getClass().getDeclaredMethod(AutoFillConstant.SET_UPDATE_TIME, LocalDateTime.class);
                Method setUpdateUser = entity.getClass().getDeclaredMethod(AutoFillConstant.SET_UPDATE_USER, Long.class);

                setCreateTime.invoke(entity, now);
                setCreateUser.invoke(entity, currentId);
                setUpdateTime.invoke(entity, now);
                setUpdateUser.invoke(entity, currentId);
            } else if (operationType == OperationType.UPDATE) {
                Method setUpdateTime = entity.getClass().getDeclaredMethod(AutoFillConstant.SET_UPDATE_TIME, LocalDateTime.class);
                Method setUpdateUser = entity.getClass().getDeclaredMethod(AutoFillConstant.SET_UPDATE_USER, Long.class);

                setUpdateTime.invoke(entity, now);
                setUpdateUser.invoke(entity, currentId);
            }
        } catch (Exception e) {
            log.error("公共字段自动填充失败", e);
        }
    }
}
```

**期望结果**：`@Aspect`、`@Pointcut`、`JoinPoint` 都不标红。

**三处必须和你的代码对上**：

| 位置 | 必须一致的东西 |
| --- | --- |
| `@Pointcut` 里的 `com.sky.mapper.*` | Mapper 接口所在的包名 |
| `@annotation(com.sky.annotation.AutoFill)` | 注解的全限定名 |
| `args[0]` | Mapper 方法第一个参数就是实体，不能是 `id`、`status` 这种散参数 |

> 这条切点如果写成 `args[1]` 或实体在第二个位置，会抛 `NoSuchMethodException`，日志里只有"自动填充失败"，字段还是空的——排查时先看切面参数位置。

---

## 5. `sky-server`：Mapper 加 `insert`

打开 `EmployeeMapper`，在 `getByUsername` 下面加：

```java
    @Insert("insert into employee (name, username, password, phone, sex, id_number, status, create_time, update_time, create_user, update_user) " +
            "values (#{name}, #{username}, #{password}, #{phone}, #{sex}, #{idNumber}, #{status}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    @AutoFill(OperationType.INSERT)
    void insert(Employee employee);
```

补 import：

```java
import com.sky.annotation.AutoFill;
import com.sky.enumeration.OperationType;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
```

**期望结果**：`@AutoFill` 不标红（说明第 2、4 步的注解和切面都到位了）。

**三个注解各自的作用**：

| 注解 | 作用 | 漏了会怎样 |
| --- | --- | --- |
| `@Insert(...)` | SQL 写在这里，`#{createTime}` 对应实体字段 | 字段名对不上会插入 null |
| `@Options(useGeneratedKeys = true, keyProperty = "id")` | 插入后把自增主键回填到 `employee.id` | 新增完拿不到新 id |
| `@AutoFill(OperationType.INSERT)` | 告诉切面"这是插入，填四个字段" | 切面不生效，`create_time` 为 null |

---

## 6. `sky-server`：Service 加 `save`

### 6.1 接口 `EmployeeService` 加一行

```java
    void save(EmployeeDTO employeeDTO);
```

补 import：`import com.sky.dto.EmployeeDTO;`

### 6.2 实现类 `EmployeeServiceImpl` 加方法

```java
    @Override
    public void save(EmployeeDTO employeeDTO) {
        Employee employee = new Employee();

        // DTO → 实体
        employee.setName(employeeDTO.getName());
        employee.setUsername(employeeDTO.getUsername());
        employee.setPhone(employeeDTO.getPhone());
        employee.setSex(employeeDTO.getSex());
        employee.setIdNumber(employeeDTO.getIdNumber());

        // 新员工默认密码 123456，存 MD5
        employee.setPassword(DigestUtils.md5DigestAsHex(PasswordConstant.DEFAULT_PASSWORD.getBytes()));

        // 默认启用
        employee.setStatus(StatusConstant.ENABLE);

        // create_time / create_user 等由 @AutoFill 切面填充，这里不用管
        employeeMapper.insert(employee);
    }
```

补 import：

```java
import com.sky.dto.EmployeeDTO;
import com.sky.constant.PasswordConstant;
```

**期望结果**：`password`、`status` 赋值的地方不标红。

> 这几行就是"为什么用 DTO"的实际体现：密码、状态由后端决定，前端传什么都不会影响。

---

## 7. `sky-server`：Controller 加 `save`

在 `EmployeeController` 的 `login` 方法后面加：

```java
    /**
     * 新增员工
     */
    @PostMapping
    public Result<String> save(@RequestBody EmployeeDTO employeeDTO) {
        log.info("新增员工：{}", employeeDTO);
        employeeService.save(employeeDTO);
        return Result.success();
    }
```

补 import：

```java
import com.sky.dto.EmployeeDTO;
```

**注意**：`@PostMapping` 后面没有路径，它继承类上的 `@RequestMapping("/admin/employee")`，所以完整路径就是 `POST /admin/employee`。

---

## 8. 构建 + 启动

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

**期望日志**：`Started SkyApplication`、`server started`，没有 `APPLICATION FAILED TO START`。

---

## 9. 验证：新增一个员工，看四个字段是不是自动填的

**另开一个窗口**，先登录拿 token，再新增：

```powershell
$login = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" `
    -ContentType 'application/json' -Body '{"username":"admin","password":"123456"}'
$token = $login.data.token

$body = @{
    username = 'zhangsan'
    name     = '张三'
    phone    = '13800000001'
    sex      = '1'
    idNumber = '110101199001011235'
} | ConvertTo-Json

Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee" `
    -Headers @{ token = $token } -ContentType 'application/json' -Body $body
```

**期望结果**：返回 `code = 1`（`data` 为空）。

再看后端窗口日志，应该出现：

```text
新增员工：EmployeeDTO(id=null, username=zhangsan, ...)
开始进行公共字段自动填充...
```

**然后查库**：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id, username, status, create_time, create_user, update_user from employee;"
```

**期望结果**：

```text
+----+----------+--------+---------------------+-------------+-------------+
| id | username | status | create_time         | create_user | update_user |
+----+----------+--------+---------------------+-------------+-------------+
|  1 | admin    |      1 | 2026-12-10 11:00:00 |           1 |           1 |
|  2 | zhangsan |      1 | 2026-12-10 15:32:10 |           1 |           1 |
+----+----------+--------+---------------------+-------------+-------------+
```

`zhangsan` 那一行的 `create_time` 不是 null、`create_user` 是 1，就说明切面填成功了。

**再验证新员工能登录**（默认密码 123456）：

```powershell
$body = '{"username":"zhangsan","password":"123456"}'
curl.exe -i -X POST "http://localhost:8080/admin/employee/login" -H "Content-Type: application/json" -d $body
```

**期望结果**：`{"code":1,...,"name":"张三","token":"eyJ..."}`。

**顺便验证重名**：再执行一次上面的新增（同名 `zhangsan`）。

**期望结果**：这次会因为唯一索引冲突报错，返回 `{"code":0,"msg":"未知错误","data":null}`——因为全局异常处理器还没处理 SQL 冲突。05 课会把提示改成"zhangsan 已存在"。

---

## 10. 卡住了看这里

| 现象 | 真实原因 | 怎么改 |
| --- | --- | --- |
| `@Aspect` 标红 | 没加 `spring-boot-starter-aop` | 第 3 步加依赖并 reload |
| 切面没执行（日志没打印） | 切点包名写错，或 Mapper 方法没加 `@AutoFill` | 核对 `execution(* com.sky.mapper.*.*(..))` |
| 日志打印"自动填充失败" | 实体没有对应的 setter（漏 `@Data` 或字段名不对） | 检查 `Employee` 有 `@Data`，字段是 `createTime` 不是 `create_time` |
| `create_time` 还是 null | 切面在 `@Before` 执行前没拿到实体，或 `args[0]` 不是实体 | 确认 Mapper 方法第一个参数是 `Employee employee` |
| `create_user` 是 null | 请求没带 token，`BaseContext` 里没有 id | 新增接口在 `/admin/**` 下，必须带 token |
| 新增返回 200 但库里没数据 | `@Insert` 的字段名和表列名不一致 | 逐字核对 11 个列 |
| 报 `Field 'id' doesn't have a default value` | 表的主键自增没设对 | 检查建表 SQL 里 `id` 有 `AUTO_INCREMENT` |
| 报 `Duplicate entry` | 用户名重复 | 正常，05 课会处理提示文案 |
| 报 `Invalid bound statement (not found)` | MyBatis 没扫到 Mapper | `EmployeeMapper` 要有 `@Mapper` |

---

## 11. 本课交付清单

- [ ] `EmployeeDTO` 在 `com.sky.dto`，没有 password/status 字段
- [ ] `OperationType` 是 `enum`，`AutoFill` 是 `@interface` 且带 `@Retention(RUNTIME)`
- [ ] `AutoFillConstant` 四个 setter 名
- [ ] `sky-server/pom.xml` 有 `spring-boot-starter-aop`
- [ ] `AutoFillAspect` 的切点和 `com.sky.mapper` 对得上
- [ ] `insert` 有 `@AutoFill(OperationType.INSERT)` 和 `@Options`
- [ ] 新增员工成功，库里的 `create_time`、`create_user` 自动有值
- [ ] 新员工能用 `123456` 登录

---

## 12. 自查 4 问

1. 为什么不直接在 `ServiceImpl.save()` 里写 `employee.setCreateTime(LocalDateTime.now())`？
2. 切面为什么用 `@Before`，不用 `@After`？
3. `@Options(useGeneratedKeys = true)` 是干什么的？
4. 为什么切面要放在 Mapper 层，而不是 Service 层？

**答案**

1. 因为每个实体的每个 insert/update 都要写一遍，一处漏写就是脏数据；切面在一处统一处理，新增实体只加一个注解。
2. 必须在真正执行 SQL 之前把字段值填进实体，`@After` 时 SQL 已经执行完，填了也没用。
3. 告诉 MyBatis 把数据库生成的自增主键回填到实体的 `id` 属性，否则新增完拿不到 id。
4. Mapper 层是所有写库操作的必经之路，切在这里覆盖面最广；Service 层方法名不统一，很难用一个切点覆盖，且容易出现"某个 Service 方法偷偷绕过填充"。

---

## 13. 下一课

05 做员工管理的其余部分：分页查询（PageHelper）、启用/禁用、查询回显、编辑、修改密码，顺便把"用户名重复"的报错文案改成人话。
