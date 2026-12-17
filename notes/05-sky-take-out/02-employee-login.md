# 第 02 课：员工登录（手把手）

> 本课从"空数据库 + 只有 Result 的空工程"开始，一路建到接口能返回三种结果。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：`POST /admin/employee/login` 分别返回 **登录成功 / 密码错误 / 账号不存在**。
>
> 全课不解释底层原理，只讲"点哪里、贴什么、跑出来该是什么、不对怎么办"。原理放在最后自查。

---

## 0. 开课前：三件事先确认

1. 01 课全部打勾（`mvn -o -B package -DskipTests` 成功过、8080 返回 404 过）。
2. 数据库 `sky_take_out_rebuild` 已经建好（00 课第 7 步）。
3. 后端的 `java -jar` 已经停掉（那个窗口按 `Ctrl + C`）。写代码时端口被占，启动会报 `Port 8080 was already in use`。

顺手在 PowerShell 确认一下库还在：

```powershell
mysql -uroot -p123456 -e "show databases like 'sky_take_out_rebuild';"
```

**期望结果**：打印一行 `sky_take_out_rebuild`。

---

## 1. 建 `employee` 表

### 1.1 准备 SQL

新建一个文本文件（放 `D:\study-demo\sky-take-out-rebuild\database\` 下，没有 `database` 目录就自己建一个），命名 `01-employee.sql`，内容整段照抄：

```sql
-- 第 02 课：员工表
USE `sky_take_out_rebuild`;

DROP TABLE IF EXISTS `employee`;

CREATE TABLE `employee`
(
    `id`          bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        varchar(32) NOT NULL COMMENT '姓名',
    `username`    varchar(32) NOT NULL COMMENT '用户名',
    `password`    varchar(64) NOT NULL COMMENT '密码（MD5 摘要）',
    `phone`       varchar(11) NOT NULL COMMENT '手机号',
    `sex`         varchar(2)  NOT NULL COMMENT '性别 0 女 1 男',
    `id_number`   varchar(18) NOT NULL COMMENT '身份证号',
    `status`      int         NOT NULL DEFAULT '1' COMMENT '状态 0 禁用 1 启用',
    `create_time` datetime DEFAULT NULL COMMENT '创建时间',
    `update_time` datetime DEFAULT NULL COMMENT '更新时间',
    `create_user` bigint   DEFAULT NULL COMMENT '创建人',
    `update_user` bigint   DEFAULT NULL COMMENT '修改人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `idx_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT ='员工信息';

-- 初始管理员：admin / 123456
-- 密码字段是 123456 的 MD5：e10adc3949ba59abbe56e057f20f883e
INSERT INTO `employee` (`name`, `username`, `password`, `phone`, `sex`, `id_number`,
                        `status`, `create_time`, `update_time`, `create_user`, `update_user`)
VALUES ('管理员', 'admin', 'e10adc3949ba59abbe56e057f20f883e', '13800000000', '1',
        '110101199001011234', 1, now(), now(), 1, 1);
```

> **为什么不带 `CREATE DATABASE`**：库是 00 课建的，这里只建表。库不存在会报 `Unknown database`，那就是 00 课第 7 步没做完。

### 1.2 执行，二选一

**方式 A：图形客户端（Navicat / SQLyog / 小皮面板）**

1. 连接 `127.0.0.1:3306`，用户名 `root`，密码 `123456`。
2. 双击打开 `sky_take_out_rebuild` 库。
3. 工具栏点 **新建查询**。
4. 把上面 SQL 从 `USE` 开始整段粘进去。
5. 点 **运行**（或者按 `F9` / `Ctrl+R`，不同工具不一样）。

**方式 B：命令行**

```powershell
cd D:\study-demo\sky-take-out-rebuild\database
mysql -uroot -p123456 --default-character-set=utf8mb4 < 01-employee.sql
```

`<` 是让 mysql 读取文件内容。这个符号只在 **cmd / PowerShell** 里有效，在别的工具里没有意义。

### 1.3 验证

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; show tables; select username, password from employee;"
```

**期望结果**：

```text
+---------------------+
| Tables_in_sky_take_out_rebuild |
+---------------------+
| employee            |
+---------------------+

+----------+----------------------------------+
| username | password                         |
+----------+----------------------------------+
| admin    | e10adc3949ba59abbe56e057f20f883e |
+----------+----------------------------------+
```

看到 `admin` 和那串 32 位字母数字，表就建对了。

**如果报 `ERROR 1046 (3D000): No database selected`**：`USE` 那行没执行成功，单独跑一次 `USE sky_take_out_rebuild;` 再建表。

---

## 2. `sky-pojo`：建 `Employee` 实体

`sky-pojo` 现在还是空的（只有 `pom.xml`），先给它建源码目录。

### 2.1 建 `src/main/java` 并确认是蓝色

1. 在 IDEA 项目树里右键 **`sky-pojo`** 这个模块（不是右键 `src`，现在还没有 `src`）。
2. `New` → **`Directory`** → 输入框里直接填 `src/main/java`（带斜杠，一次建三层）→ 回车。
3. 建完看 `java` 的颜色：**蓝色**就对了。

**如果是灰色**：右键 `java` → `Mark Directory as` → **`Sources Root`**。灰着的话后面右键没有 `Package`。

### 2.2 建 `com.sky.entity` 包和 `Employee` 类

1. 右键蓝色的 `java` → `New` → **`Package`** → 输入 `com.sky.entity` → 回车。
2. 右键 `com.sky.entity` → `New` → **`Java Class`** → 类名输 `Employee`（不带 `.java`）→ 回车。
3. 打开 `Employee.java`，`Ctrl + A` 全选删掉，粘贴：

```java
package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Employee implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String username;

    private String name;

    private String password;

    private String phone;

    private String sex;

    private String idNumber;

    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;
}
```

**期望结果**：`@Data`、`@Builder` 不标红（标红 = Lombok 依赖没下载完，点一下 IDEA 右下角的 `Reload All Maven Projects`）。

> 字段名和表字段对不上的地方只有一个：`id_number` → `idNumber`，`create_time` → `createTime`，靠 yml 里的 `map-underscore-to-camel-case: true` 自动转换。这就是 00 课反复强调那行必须开的原因。

---

## 3. `sky-pojo`：建 DTO 和 VO

### 3.1 `EmployeeLoginDTO`（接前端传的参数）

1. 右键 `java` → `New` → `Package` → 输 `com.sky.dto` → 回车。
2. 右键 `com.sky.dto` → `New` → `Java Class` → 输 `EmployeeLoginDTO`。
3. 内容换成：

```java
package com.sky.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

import java.io.Serializable;

@Data
@ApiModel(description = "员工登录时传递的数据模型")
public class EmployeeLoginDTO implements Serializable {

    @ApiModelProperty("用户名")
    private String username;

    @ApiModelProperty("密码")
    private String password;
}
```

**期望结果**：`io.swagger` 不标红（`sky-pojo/pom.xml` 里有 `swagger-annotations`）。

### 3.2 `EmployeeLoginVO`（返回给前端的结构）

1. 右键 `java` → `New` → `Package` → 输 `com.sky.vo` → 回车。
2. 右键 `com.sky.vo` → `New` → `Java Class` → 输 `EmployeeLoginVO`。
3. 内容换成：

```java
package com.sky.vo;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@ApiModel(description = "员工登录返回的数据格式")
public class EmployeeLoginVO implements Serializable {

    @ApiModelProperty("主键值")
    private Long id;

    @ApiModelProperty("用户名")
    private String userName;

    @ApiModelProperty("姓名")
    private String name;

    @ApiModelProperty("jwt令牌")
    private String token;
}
```

> **`userName` 这里是大写 N，不是 `username`**。前端页面读的是 `userName`，写成小写前端拿不到值，页面会显示空白——这种错不会报异常，只能靠对照前端代码发现。

**为什么不能直接用 `Employee` 接参数、返回结果**：接参数时前端能塞 `status=1`、`id=999`；返回时会把 `password`、`id_number` 一起吐出去。DTO/VO 是接口边界。

---

## 4. `sky-common`：常量、异常、JWT 工具

这一批都建在现有的 `sky-common/src/main/java` 下面。

### 4.1 常量类（包 `com.sky.constant`）

右键 `java` → `New` → `Package` → `com.sky.constant`。然后**逐个** `New` → `Java Class`，共 4 个，内容如下。

`MessageConstant`：

```java
package com.sky.constant;

/**
 * 提示信息常量
 */
public class MessageConstant {

    public static final String PASSWORD_ERROR = "密码错误";
    public static final String ACCOUNT_NOT_FOUND = "账号不存在";
    public static final String ACCOUNT_LOCKED = "账号被锁定";
    public static final String UNKNOWN_ERROR = "未知错误";
}
```

`PasswordConstant`：

```java
package com.sky.constant;

/**
 * 密码常量
 */
public class PasswordConstant {

    public static final String DEFAULT_PASSWORD = "123456";
}
```

`StatusConstant`：

```java
package com.sky.constant;

/**
 * 状态常量，启用或者禁用
 */
public class StatusConstant {

    // 启用
    public static final Integer ENABLE = 1;

    // 禁用
    public static final Integer DISABLE = 0;
}
```

`JwtClaimsConstant`：

```java
package com.sky.constant;

public class JwtClaimsConstant {

    public static final String EMP_ID = "empId";
}
```

### 4.2 异常类（包 `com.sky.exception`）

右键 `java` → `New` → `Package` → `com.sky.exception`。建 4 个类：

`BaseException`：

```java
package com.sky.exception;

/**
 * 业务异常
 */
public class BaseException extends RuntimeException {

    public BaseException() {
    }

    public BaseException(String msg) {
        super(msg);
    }
}
```

`AccountNotFoundException`：

```java
package com.sky.exception;

/**
 * 账号不存在异常
 */
public class AccountNotFoundException extends BaseException {

    public AccountNotFoundException() {
    }

    public AccountNotFoundException(String msg) {
        super(msg);
    }
}
```

`PasswordErrorException`：

```java
package com.sky.exception;

/**
 * 密码错误异常
 */
public class PasswordErrorException extends BaseException {

    public PasswordErrorException() {
    }

    public PasswordErrorException(String msg) {
        super(msg);
    }
}
```

`AccountLockedException`：

```java
package com.sky.exception;

/**
 * 账号被锁定异常
 */
public class AccountLockedException extends BaseException {

    public AccountLockedException() {
    }

    public AccountLockedException(String msg) {
        super(msg);
    }
}
```

> 四个异常都继承 `BaseException`，后面全局异常处理器只认 `BaseException` 一个父类就能把它们全抓住。

### 4.3 `JwtProperties`（包 `com.sky.properties`）

右键 `java` → `New` → `Package` → `com.sky.properties` → `New` → `Java Class` → `JwtProperties`：

```java
package com.sky.properties;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "sky.jwt")
@Data
public class JwtProperties {

    /**
     * 管理端员工生成 jwt 令牌相关配置
     */
    private String adminSecretKey;
    private long adminTtl;
    private String adminTokenName;
}
```

**期望结果**：`@ConfigurationProperties` 标红 = `sky-common/pom.xml` 少了 `spring-boot-starter`，回去补依赖。

> `prefix = "sky.jwt"` 意味着它会去 yml 里找 `sky.jwt.*`。第 7 步配 yml 时字段名必须能对上，否则启动时报"绑定失败"，或者拿到 null。

### 4.4 `JwtUtil`（包 `com.sky.utils`）

右键 `java` → `New` → `Package` → `com.sky.utils` → `New` → `Java Class` → `JwtUtil`：

```java
package com.sky.utils;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtBuilder;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.Map;

public class JwtUtil {

    /**
     * 生成 jwt
     *
     * @param secretKey  jwt 秘钥
     * @param ttlMillis  jwt 过期时间（毫秒）
     * @param claims     要带的信息
     */
    public static String createJWT(String secretKey, long ttlMillis, Map<String, Object> claims) {
        SignatureAlgorithm signatureAlgorithm = SignatureAlgorithm.HS256;

        long expMillis = System.currentTimeMillis() + ttlMillis;
        Date exp = new Date(expMillis);

        JwtBuilder builder = Jwts.builder()
                .setClaims(claims)
                .signWith(signatureAlgorithm, secretKey.getBytes(StandardCharsets.UTF_8))
                .setExpiration(exp);

        return builder.compact();
    }

    /**
     * 解析 jwt
     */
    public static Claims parseJWT(String secretKey, String token) {
        return Jwts.parser()
                .setSigningKey(secretKey.getBytes(StandardCharsets.UTF_8))
                .parseClaimsJws(token)
                .getBody();
    }
}
```

**期望结果**：`io.jsonwebtoken` 不标红。标红有两个原因：

| 原因 | 怎么改 |
| --- | --- |
| `jjwt` 依赖没下载 | Maven 面板点刷新 |
| 运行时报 `ClassNotFoundException: javax.xml.bind.DatatypeConverter` | `sky-common/pom.xml` 少 `jaxb-api`（JDK 11+ 移除了这个类，jjwt 0.9.x 还依赖它） |

---

## 5. `sky-server`：Mapper

1. 右键 `sky-server` 的 `java` → `New` → **`Interface`**（**不是 Class**）→ 名 `EmployeeMapper`。
2. 包选/填 `com.sky.mapper`。
3. 内容换成：

```java
package com.sky.mapper;

import com.sky.entity.Employee;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface EmployeeMapper {

    @Select("select * from employee where username = #{username}")
    Employee getByUsername(String username);
}
```

**期望结果**：接口左边有个 `I` 图标（接口标记），`@Mapper`、`@Select` 都不标红。

**常见错**：建成 Class 而不是 Interface，`interface` 关键字会报错，删掉重建一次即可。

> `#{username}` 是预编译占位符，最终变成 `?`。千万别写 `${username}`——那是字符串拼接，`username = 'a' or '1'='1'` 这种输入会直接绕过校验。

---

## 6. `sky-server`：Service 接口 + 实现

### 6.1 接口 `EmployeeService`

右键 `java` → `New` → `Package` → `com.sky.service` → `New` → `Interface` → `EmployeeService`：

```java
package com.sky.service;

import com.sky.dto.EmployeeLoginDTO;
import com.sky.entity.Employee;

public interface EmployeeService {

    Employee login(EmployeeLoginDTO employeeLoginDTO);
}
```

### 6.2 实现类 `EmployeeServiceImpl`

1. 右键 `java` → `New` → `Package` → `com.sky.service.impl`。
2. 右键 `com.sky.service.impl` → `New` → `Java Class` → `EmployeeServiceImpl`：

```java
package com.sky.service.impl;

import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.dto.EmployeeLoginDTO;
import com.sky.entity.Employee;
import com.sky.exception.AccountLockedException;
import com.sky.exception.AccountNotFoundException;
import com.sky.exception.PasswordErrorException;
import com.sky.mapper.EmployeeMapper;
import com.sky.service.EmployeeService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

@Service
@Slf4j
@RequiredArgsConstructor
public class EmployeeServiceImpl implements EmployeeService {

    private final EmployeeMapper employeeMapper;

    @Override
    public Employee login(EmployeeLoginDTO employeeLoginDTO) {
        String username = employeeLoginDTO.getUsername();
        String password = employeeLoginDTO.getPassword();

        // 1. 按用户名查库
        Employee employee = employeeMapper.getByUsername(username);

        // 2.1 账号不存在
        if (employee == null) {
            throw new AccountNotFoundException(MessageConstant.ACCOUNT_NOT_FOUND);
        }

        // 2.2 密码比对：前端传明文，先算 MD5 再和库里的摘要比
        password = DigestUtils.md5DigestAsHex(password.getBytes());
        if (!password.equals(employee.getPassword())) {
            throw new PasswordErrorException(MessageConstant.PASSWORD_ERROR);
        }

        // 2.3 账号被禁用
        if (StatusConstant.DISABLE.equals(employee.getStatus())) {
            throw new AccountLockedException(MessageConstant.ACCOUNT_LOCKED);
        }

        return employee;
    }
}
```

**期望结果**：类名左边 `I` 图标变成 `C`（实现类），`implements EmployeeService` 不标红，`employeeMapper` 上方有灰色 `final` 提示。

> `@RequiredArgsConstructor` 会自动生成"带 final 字段的构造器"，Spring 用它注入 Mapper。删掉这个注解，`employeeMapper` 就是 null，运行时 `NullPointerException`。

---

## 7. `sky-server`：Controller

1. 右键 `java` → `New` → `Package` → `com.sky.controller.admin`。
2. 右键这个包 → `New` → `Java Class` → `EmployeeController`：

```java
package com.sky.controller.admin;

import com.sky.constant.JwtClaimsConstant;
import com.sky.dto.EmployeeLoginDTO;
import com.sky.entity.Employee;
import com.sky.properties.JwtProperties;
import com.sky.result.Result;
import com.sky.service.EmployeeService;
import com.sky.utils.JwtUtil;
import com.sky.vo.EmployeeLoginVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/admin/employee")
@Slf4j
@RequiredArgsConstructor
public class EmployeeController {

    private final EmployeeService employeeService;
    private final JwtProperties jwtProperties;

    /**
     * 员工登录
     */
    @PostMapping("/login")
    public Result<EmployeeLoginVO> login(@RequestBody EmployeeLoginDTO employeeLoginDTO) {
        log.info("员工登录：{}", employeeLoginDTO.getUsername());

        Employee employee = employeeService.login(employeeLoginDTO);

        // 登录成功，生成 jwt 令牌
        Map<String, Object> claims = new HashMap<>();
        claims.put(JwtClaimsConstant.EMP_ID, employee.getId());
        String token = JwtUtil.createJWT(
                jwtProperties.getAdminSecretKey(),
                jwtProperties.getAdminTtl(),
                claims);

        EmployeeLoginVO employeeLoginVO = EmployeeLoginVO.builder()
                .id(employee.getId())
                .userName(employee.getUsername())
                .name(employee.getName())
                .token(token)
                .build();

        return Result.success(employeeLoginVO);
    }
}
```

**期望结果**：`@RestController` 不标红（说明 `spring-boot-starter-web` 在）。

**注意包名是 `com.sky.controller.admin`**，不是 `com.sky.controller`。后面用户端（09 课）会建 `com.sky.controller.user`，两边同名类（比如 `ShopController`）靠包区分。

---

## 8. `sky-server`：全局异常处理器

1. 右键 `java` → `New` → `Package` → `com.sky.handler`。
2. 右键这个包 → `New` → `Java Class` → `GlobalExceptionHandler`：

```java
package com.sky.handler;

import com.sky.constant.MessageConstant;
import com.sky.exception.BaseException;
import com.sky.result.Result;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器
 */
@RestControllerAdvice
@Slf4j
public class GlobalExceptionHandler {

    /**
     * 业务异常：把异常里的提示语原样返回前端
     */
    @ExceptionHandler
    public Result exceptionHandler(BaseException ex) {
        log.error("异常信息：{}", ex.getMessage());
        return Result.error(ex.getMessage());
    }

    /**
     * 兜底：其它没预料的异常，不往外泄露堆栈
     */
    @ExceptionHandler
    public Result exceptionHandler(Exception ex) {
        log.error("系统异常", ex);
        return Result.error(MessageConstant.UNKNOWN_ERROR);
    }
}
```

**期望结果**：两个方法签名长得一样但参数类型不同，IDEA 不报重定义（这是重载，不是重写）。

> 有了它，`EmployeeServiceImpl` 里只管 `throw`，不用写一个 try-catch。前端收到的永远是 `{"code":0,"msg":"..."}`。

---

## 9. 给 `application.yml` 补 JWT 配置

打开 `sky-server/src/main/resources/application.yml`，在文件**最末尾**加这一段（**顶格写 `sky:`**，下面两行缩进两个空格、四个空格，YAML 靠缩进分层）：

```yaml
sky:
  jwt:
    admin-secret-key: ${JWT_ADMIN_SECRET:sky-take-out-rebuild-admin-secret-2026}
    admin-ttl: 7200000
    admin-token-name: token
```

加完整个文件大概是这个形状（只贴结构，确认层级相对关系）：

```yaml
server:
  port: 8080

spring:
  application:
    name: sky-take-out-rebuild
  datasource:
    druid:
      # ...
  # ...

mybatis:
  configuration:
    map-underscore-to-camel-case: true
    log-impl: org.apache.ibatis.logging.stdout.StdOutImpl

logging:
  level:
    com.sky: info

sky:
  jwt:
    admin-secret-key: ${JWT_ADMIN_SECRET:sky-take-out-rebuild-admin-secret-2026}
    admin-ttl: 7200000
    admin-token-name: token
```

**字段对应关系**：

| yml 里 | `JwtProperties` 里 | 谁在用 |
| --- | --- | --- |
| `admin-secret-key` | `adminSecretKey` | 签名和验签的密钥 |
| `admin-ttl` | `adminTtl` | 令牌有效期，这里 7200000 毫秒 = 2 小时 |
| `admin-token-name` | `adminTokenName` | 03 课拦截器从哪个请求头取令牌 |

> `${JWT_ADMIN_SECRET:默认值}` 的意思是：有环境变量就用环境变量，没有就用冒号后的默认值。生产环境不能把密钥写死在文件里。

---

## 10. 构建 + 启动

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

**期望日志**（顺序可能略有不同，关键是这几行都在）：

```text
Tomcat started on port(s): 8080 (http)
Started SkyApplication in 2.5 seconds
server started
```

**启动阶段就该看到的 MyBatis 信息**：没有报 `Failed to configure a DataSource`，说明 yml 里的 Druid 前缀和库名都对。

如果一启动就退出，先看日志第一段 `APPLICATION FAILED TO START` 下面的 **Description**，直接对第 11 节的表。

---

## 11. 三种登录验证

**另开一个 PowerShell 窗口**运行（原来跑后端的窗口不要关）。

### 11.1 方式 A：`curl.exe`（看原始 JSON）

**① 登录成功**

```powershell
$body = '{"username":"admin","password":"123456"}'
curl.exe -i -X POST "http://localhost:8080/admin/employee/login" -H "Content-Type: application/json" -d $body
```

**期望结果**：

```text
HTTP/1.1 200
Content-Type: application/json

{"code":1,"msg":null,"data":{"id":1,"userName":"admin","name":"管理员","token":"eyJhbGciOiJIUzI1NiJ9..."}}
```

**② 密码错误**（把 password 改成 `000000`）

```powershell
$body = '{"username":"admin","password":"000000"}'
curl.exe -i -X POST "http://localhost:8080/admin/employee/login" -H "Content-Type: application/json" -d $body
```

**期望结果**：`{"code":0,"msg":"密码错误","data":null}`

**③ 账号不存在**

```powershell
$body = '{"username":"nobody","password":"123456"}'
curl.exe -i -X POST "http://localhost:8080/admin/employee/login" -H "Content-Type: application/json" -d $body
```

**期望结果**：`{"code":0,"msg":"账号不存在","data":null}`

> **为什么把 JSON 放进变量再 `-d $body`**：PowerShell 里直接写 `-d "{\"username\"...}"`，反斜杠不是 PowerShell 的转义符，参数会被拆坏，curl 收到的是半个 JSON。放变量里最稳。

### 11.2 方式 B：`Invoke-RestMethod`（PowerShell 原生，返回对象）

```powershell
$body = @{ username = 'admin'; password = '123456' } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" -ContentType 'application/json' -Body $body
```

**期望结果**：

```text
code msg  data
---- ---  ----
   1        @{id=1; userName=admin; name=管理员; token=eyJhbGciOiJIUzI1NiJ9...}
```

### 11.3 想看得更清楚：token 里到底有什么

```powershell
# 取上面返回的 token，把中间那断 Base64 解出来
$token = "上面返回的 token 粘这里"
$mid = $token.Split('.')[1]
$mid = $mid.Replace('-','+').Replace('_','/')
switch ($mid.Length % 4) { 2 { $mid += '==' } 3 { $mid += '=' } }
[Text.Encoding]::UTF8.GetString([Convert]::FromBase64String($mid))
```

**期望结果**：`{"empId":1,"exp":1796739421}`。`empId` 就是员工 id，03 课的拦截器会靠它识别"当前登录的是谁"。

---

## 12. 卡住了看这里

| 现象 / 报错 | 真实原因 | 怎么改 |
| --- | --- | --- |
| 启动报 `Failed to configure a DataSource` | yml 前缀不是 `druid`，或文件不在 `sky-server/resources` | 回 00 课核对 yml |
| 启动报 `Unknown database 'sky_take_out_rebuild'` | 库没建或名字不一致 | 第 1 步再执行一遍建库 |
| 启动报 `Access denied for user 'root'` | 密码不是 123456 | `$env:DB_PASSWORD='真实密码'` 后重启 |
| 启动报 `Port 8080 was already in use` | 上一个 `java -jar` 没停 | 原窗口 `Ctrl+C`，或 `Get-NetTCPConnection -LocalPort 8080` 找 PID 后结束 |
| 接口返回 404 | Controller 包不在 `com.sky` 下，或启动类不在 `com.sky` 根包 | 检查 `EmployeeController` 是 `com.sky.controller.admin` |
| 返回 `{"code":0,"msg":"未知错误"}` | Service 抛了未知异常，被兜底捕获 | 看后端控制台的 `系统异常` 堆栈，那才是真因 |
| 返回 `code:1` 但 `token` 是 null | yml 没加 `sky.jwt`，或 `JwtProperties` 的 `adminSecretKey` 绑不上 | 核对 yml 缩进；重启应用 |
| 报 `ClassNotFoundException: javax.xml.bind.DatatypeConverter` | JDK 21 没有 `javax.xml.bind`，jjwt 0.9.x 还依赖它 | `sky-common/pom.xml` 补 `jaxb-api` 依赖 |
| `employeeMapper` 为 null，空指针 | 实现类少了 `@RequiredArgsConstructor` 或少了 `@Service` | 补注解 |
| 查询结果 `createTime` 全是 null | yml 少了 `map-underscore-to-camel-case: true` | 补上 |
| 中文 `msg` 显示成 `??` | 控制台编码不是 UTF-8 | 接口本身没问题，浏览器/客户端看是正常的 |
| 报 `Duplicate entry 'admin' for key 'employee.idx_username'` | 表里已经有 admin，SQL 被执行了两次 | 不用管，或者先 `DROP TABLE` 再重建 |

---

## 13. 本课交付清单

- [ ] `employee` 表存在，里面有 `admin` / `e10adc39...`
- [ ] `sky-pojo` 有 `entity/Employee`、`dto/EmployeeLoginDTO`、`vo/EmployeeLoginVO`
- [ ] `sky-common` 有 4 个常量类、4 个异常类、`JwtProperties`、`JwtUtil`
- [ ] `sky-server` 有 `EmployeeMapper`、`EmployeeService`、`EmployeeServiceImpl`、`EmployeeController`、`GlobalExceptionHandler`
- [ ] `application.yml` 有 `sky.jwt` 三个键
- [ ] `mvn -o -B package -DskipTests` 成功
- [ ] 启动看到 `Started SkyApplication`
- [ ] 三种请求分别返回：成功（带 token）、密码错误、账号不存在

---

## 14. 自查 6 问

1. 数据库里为什么存的是 `e10adc39...` 而不是 `123456`？
2. 为什么不能直接用 `Employee` 当登录参数和返回值？
3. `@Mapper` 和 `@MapperScan` 的区别是什么？
4. 为什么登录要先"按用户名查"，再比密码，而不是直接查"用户名+密码"？
5. JWT 的 payload 能被别人看到，为什么还安全？
6. Controller 里为什么一个 try-catch 都没有，错误怎么变成 `{"code":0,"msg":"密码错误"}` 的？

**答案**

1. 因为登录时先对明文算 MD5 再和库里摘要比，库里永远不存明文；数据库泄露也拿不到原密码（但 MD5 可被彩虹表反查，真实项目用 BCrypt）。
2. 接参数时前端能塞 `status`、`id` 等不该由它决定的值；返回时会泄露 `password`、`id_number`。DTO/VO 是接口边界。
3. `@Mapper` 标在单个接口上，由 starter 自动扫描；`@MapperScan("com.sky.mapper")` 标在启动类上，一次扫一个包，适合 Mapper 很多时。本课只有几个接口，用 `@Mapper` 更省事。
4. 只有分开查才能区分"账号不存在"和"密码错误"；直接查组合条件时两种情况都返回 null，前端无法给出正确提示，排查也困难。
5. payload 不加密、谁都能解，但 signature 是用服务端密钥签的；别人改了 payload 就验签失败。所以 payload 里绝不能放密码。
6. Service 只 `throw`，`GlobalExceptionHandler` 上的 `@ExceptionHandler(BaseException)` 统一接住，转成 `Result.error(异常.getMessage())`。

---

## 15. 下一课要解决的问题

现在 token 发出去就没人管了：任何人直接请求接口都能拿到数据。
03 课写拦截器，校验请求头里的 token，并把 `empId` 放进 `ThreadLocal`，Service 层随时能拿到"当前登录的是谁"。

我想说的有点多，
首先第一点就是1. **MyBatis（M）—— 数据库层** 你写的 `EmployeeMapper`、`@Mapper`、`@Select` 注解，就是纯 MyBatis 的内容。 职责：和数据库交互，写 SQL、执行查询 / 增删改，和传统 SSM 里的 MyBatis 功能、用法完全一致。
2. **Spring MVC（第二个 S）—— Web 控制层** 你写的 `EmployeeController`、`@PostMapping`、`@RequestBody`、`Result` 统一返回，就是 Spring MVC 的内容。 职责：接收前端 HTTP 请求、参数封装、调用业务层、返回响应，和传统 SSM 里的 Spring MVC 职责完全一样。
3. **Spring（第一个 S）—— 容器管理层** 你代码里的 `@Service`、依赖注入（Controller 里注入 Service、Service 里注入 Mapper）、事务管理等，都是 Spring 的核心能力（IOC 控制反转、AOP 面向切面）。 职责：管理所有 Bean 对象的生命周期，负责各层之间的解耦和装配，是整个框架的 “容器底座”。
再一个就是# `Result.success(employeeLoginVO)` 的执行步骤

当代码执行到 `return Result.success(employeeLoginVO);` 时，内部按这个顺序跑：

1. **调用静态方法** 调用 `Result` 类的静态方法 `success`，把你组装好的 `employeeLoginVO` 对象作为参数传进去。
2. **创建空的 Result 对象** 方法内部 `new Result<>()`，在内存里生成一个新的 `Result` 对象，此时它的 `code、msg、data` 都是空的。
3. **填充状态信息** 给 `code` 赋值 `1`（代表成功），给 `msg` 赋值 `"success"`。
4. **核心：把业务数据装进 data** 执行 `result.data = data`，也就是把你传进来的 `employeeLoginVO` 对象，赋值给 `Result` 对象的 `data` 属性。 这一步就是你刚才问的「result.data = object」。
5. **返回 Result 对象** 把填充好的 `Result` 对象，作为方法返回值返回。
6. **Controller 方法结束**`login` 方法拿到这个 `Result` 对象，通过 `return` 把它返回给 Spring MVC 框架。


Controller 方法 return 之后，Spring MVC 接手：

1. 检测到返回值是 `Result` 对象，自动调用 JSON 序列化工具（Jackson）
2. 把 `Result` 对象里的 `code、msg、data` 全部转成 JSON 字符串
3. 通过 HTTP 响应，把 JSON 字符串返回给前端浏览器

最终前端收到的就是你之前看到的结构：
## 整体链路总览

前端发送登录请求 → Controller 接收请求 → Service 执行业务校验 → Mapper 查询数据库 → 结果逐层回传 → Controller 生成 JWT → 封装结果返回前端