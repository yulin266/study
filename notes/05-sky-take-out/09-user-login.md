# 第 09 课：用户端登录（手把手）

> 管理端是"员工登录"，用户端是"微信小程序登录"。离线环境没有外网调不了微信接口，本课用 `code` 的 MD5 模拟一个稳定的 `openid`，接口形态和真实流程一模一样。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：第一次用某个 code 登录会注册新用户，同一个 code 再登录还是同一个用户；登录后拿到的 token 能访问 `/user/**`，不带 token 返回 401。

---

## 0. 开课前

1. 08 课全部打勾。
2. 后端已 `Ctrl + C` 停。

---

## 1. 建 `user` 表

新建 `database\05-user.sql`：

```sql
USE `sky_take_out_rebuild`;

DROP TABLE IF EXISTS `user`;

CREATE TABLE `user`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `openid`      varchar(45)  DEFAULT NULL COMMENT '微信用户唯一标识',
    `name`        varchar(32)  DEFAULT NULL COMMENT '姓名',
    `phone`       varchar(11)  DEFAULT NULL COMMENT '手机号',
    `sex`         varchar(2)   DEFAULT NULL COMMENT '性别',
    `id_number`   varchar(18)  DEFAULT NULL COMMENT '身份证号',
    `avatar`      varchar(500) DEFAULT NULL COMMENT '头像',
    `create_time` datetime     DEFAULT NULL COMMENT '注册时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `idx_openid` (`openid`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '用户信息';
```

执行：

```powershell
mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source D:/study-demo/sky-take-out-rebuild/database/05-user.sql"
```

> `openid` 建唯一索引：一个微信号只能对应一条用户记录，重复插入会直接被数据库拦住。

---

## 2. `sky-pojo`：实体和两个 DTO/VO

### 2.1 `User`（com.sky.entity）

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
public class User implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    // 微信用户唯一标识
    private String openid;

    private String name;

    private String phone;

    // 0 女 1 男
    private String sex;

    private String idNumber;

    private String avatar;

    private LocalDateTime createTime;
}
```

### 2.2 `UserLoginDTO`（com.sky.dto）

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

/**
 * C 端用户登录：只从前端拿一个 code
 */
@Data
public class UserLoginDTO implements Serializable {

    private String code;
}
```

### 2.3 `UserLoginVO`（com.sky.vo）

```java
package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserLoginVO implements Serializable {

    private Long id;

    private String openid;

    private String token;
}
```

---

## 3. `sky-server`：`UserMapper`

```java
package com.sky.mapper;

import com.sky.entity.User;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface UserMapper {

    @Select("select * from user where openid = #{openid}")
    User getByOpenid(String openid);

    @Insert("insert into user (openid, name, phone, sex, id_number, avatar, create_time) " +
            "values (#{openid}, #{name}, #{phone}, #{sex}, #{idNumber}, #{avatar}, #{createTime})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(User user);

    @Select("select * from user where id = #{id}")
    User getById(Long id);
}
```

---

## 4. `sky-server`：Service

### 4.1 接口 `UserService`

```java
package com.sky.service;

import com.sky.dto.UserLoginDTO;
import com.sky.entity.User;

public interface UserService {

    User wxLogin(UserLoginDTO userLoginDTO);
}
```

### 4.2 实现 `UserServiceImpl`

```java
package com.sky.service.impl;

import com.sky.constant.MessageConstant;
import com.sky.dto.UserLoginDTO;
import com.sky.entity.User;
import com.sky.exception.LoginFailedException;
import com.sky.mapper.UserMapper;
import com.sky.service.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.DigestUtils;

import java.time.LocalDateTime;

@Service
@Slf4j
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {

    private final UserMapper userMapper;

    /**
     * 微信小程序登录。
     *
     * 真实流程：前端 wx.login 拿 code → 后端用 code + appid + secret 调微信接口换 openid → 查库/注册 → 发 JWT。
     * 离线环境：用 code 的 MD5 当成 openid，同一个 code 永远映射到同一个用户，方便反复测。
     */
    @Override
    public User wxLogin(UserLoginDTO userLoginDTO) {
        String code = userLoginDTO.getCode();
        if (code == null || code.isEmpty()) {
            throw new LoginFailedException(MessageConstant.LOGIN_FAILED);
        }

        // 模拟"code 换 openid"
        String openid = "mock-" + DigestUtils.md5DigestAsHex(code.getBytes());

        // 查库：老用户直接返回，新用户注册
        User user = userMapper.getByOpenid(openid);
        if (user == null) {
            user = new User();
            user.setOpenid(openid);
            user.setName("微信用户-" + code);
            user.setCreateTime(LocalDateTime.now());
            userMapper.insert(user);
            log.info("新用户注册成功，id={}", user.getId());
        }
        return user;
    }
}
```

**新建两样东西**：

`MessageConstant` 补一条：

```java
    public static final String LOGIN_FAILED = "登录失败";
```

新建 `LoginFailedException`（com.sky.exception）：

```java
package com.sky.exception;

public class LoginFailedException extends BaseException {

    public LoginFailedException() {
    }

    public LoginFailedException(String msg) {
        super(msg);
    }
}
```

---

## 5. `sky-server`：Controller

`com.sky.controller.user.UserController`：

```java
package com.sky.controller.user;

import com.sky.constant.JwtClaimsConstant;
import com.sky.dto.UserLoginDTO;
import com.sky.entity.User;
import com.sky.properties.JwtProperties;
import com.sky.result.Result;
import com.sky.service.UserService;
import com.sky.utils.JwtUtil;
import com.sky.vo.UserLoginVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/user/user")
@Slf4j
@RequiredArgsConstructor
public class UserController {

    private final UserService userService;
    private final JwtProperties jwtProperties;

    /**
     * 微信登录
     */
    @PostMapping("/login")
    public Result<UserLoginVO> login(@RequestBody UserLoginDTO userLoginDTO) {
        log.info("微信用户登录：{}", userLoginDTO.getCode());

        User user = userService.wxLogin(userLoginDTO);

        Map<String, Object> claims = new HashMap<>();
        claims.put(JwtClaimsConstant.USER_ID, user.getId());
        String token = JwtUtil.createJWT(
                jwtProperties.getUserSecretKey(),
                jwtProperties.getUserTtl(),
                claims);

        return Result.success(UserLoginVO.builder()
                .id(user.getId())
                .openid(user.getOpenid())
                .token(token)
                .build());
    }
}
```

**还要给 `JwtClaimsConstant` 补一行**：

```java
    public static final String USER_ID = "userId";
```

---

## 6. 配用户端 JWT（yml + `JwtProperties`）

### 6.1 yml

在 `sky.jwt` 下面补三行（和 admin 那三行平级）：

```yaml
sky:
  jwt:
    admin-secret-key: ${JWT_ADMIN_SECRET:sky-take-out-rebuild-admin-secret-2026}
    admin-ttl: 7200000
    admin-token-name: token
    # 新增
    user-secret-key: ${JWT_USER_SECRET:sky-take-out-rebuild-user-secret-2026}
    user-ttl: 7200000
    user-token-name: authentication
```

> 用户端的请求头叫 `authentication`，管理端叫 `token`。两边名字不一样，是为了让同一台机器上"员工"和"顾客"的令牌不会互相冒用。

### 6.2 `JwtProperties` 补三个字段

```java
    /**
     * 用户端微信用户生成 jwt 令牌相关配置
     */
    private String userSecretKey;
    private long userTtl;
    private String userTokenName;
```

---

## 7. 建用户端拦截器，并挂到 `/user/**`

### 7.1 `JwtTokenUserInterceptor`（com.sky.interceptor）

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
 * 用户端 jwt 令牌校验拦截器
 */
@Component
@Slf4j
public class JwtTokenUserInterceptor implements HandlerInterceptor {

    @Autowired
    private JwtProperties jwtProperties;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }

        String token = request.getHeader(jwtProperties.getUserTokenName());

        try {
            log.info("用户jwt校验:{}", token);
            Claims claims = JwtUtil.parseJWT(jwtProperties.getUserSecretKey(), token);
            Long userId = Long.valueOf(claims.get(JwtClaimsConstant.USER_ID).toString());
            log.info("当前用户id：{}", userId);

            BaseContext.setCurrentId(userId);
            return true;
        } catch (Exception ex) {
            response.setStatus(401);
            return false;
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        BaseContext.removeCurrentId();
    }
}
```

### 7.2 `WebMvcConfiguration` 注册

1. 注入：

```java
    @Autowired
    private JwtTokenUserInterceptor jwtTokenUserInterceptor;
```

2. `addInterceptors` 里，在管理端那段下面加：

```java
        // 用户端：登录和查营业状态不需要 token
        registry.addInterceptor(jwtTokenUserInterceptor)
                .addPathPatterns("/user/**")
                .excludePathPatterns("/user/user/login", "/user/shop/status");
```

补 import：`com.sky.interceptor.JwtTokenUserInterceptor`。

> `/user/shop/status` 是 14 课"店铺营业状态"的接口，现在还没建，先放行不会有副作用（不存在的路径本来也进不了拦截器）。

---

## 8. 构建 + 启动 + 验证

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

### 8.1 第一次登录 → 注册新用户

```powershell
$body = '{"code":"test123"}'
curl.exe -i -X POST "http://localhost:8080/user/user/login" -H "Content-Type: application/json" -d $body
```

**期望结果**：

```json
{"code":1,"msg":null,"data":{"id":1,"openid":"mock-cc03e747a6afdbc8e6d0cbec0940e688","token":"eyJ..."}}
```

后端日志应出现 `新用户注册成功，id=1`。

### 8.2 同一个 code 再登录 → 复用同一用户

再执行一次，**期望结果**：`id`、`openid` 和第一次完全一样，日志里**没有**"新用户注册成功"。

### 8.3 换一个 code → 新用户

```powershell
$body = '{"code":"test456"}'
curl.exe -X POST "http://localhost:8080/user/user/login" -H "Content-Type: application/json" -d $body
```

**期望结果**：`id=2`，`openid` 不同。

### 8.4 查询库

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id,openid,name,create_time from user;"
```

**期望结果**：两条记录，`create_time` 有值。

### 8.5 用用户 token 访问 `/user/**`

```powershell
$login = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/user/login" `
    -ContentType 'application/json' -Body '{"code":"test123"}'
$userToken = $login.data.token

Invoke-RestMethod -Method Get -Uri "http://localhost:8080/user/category/list?type=1" `
    -Headers @{ authentication = $userToken }
```

**期望结果**：返回菜品类列表。

**注意请求头名是 `authentication`**，不是 `token`。用错就是 401。

### 8.6 不带 token 访问 → 401

```powershell
curl.exe -i "http://localhost:8080/user/category/list?type=1"
```

**期望结果**：`HTTP/1.1 401`。

### 8.7 管理端 token 不能当用户 token 用

```powershell
$adminLogin = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" `
    -ContentType 'application/json' -Body '{"username":"admin","password":"123456"}'
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/user/category/list" -Headers @{ authentication = $adminLogin.data.token }
```

**期望结果**：401。两边密钥不同，验签一定失败——这就是分开配密钥的意义。

---

## 9. 卡住了看这里

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| 登录返回 500，日志 `IllegalStateException` | Service 里抛的是通用异常 | 改成 `LoginFailedException` |
| 登录 401 | 拦截器放行路径没写对 | `excludePathPatterns("/user/user/login")` |
| 带 token 还是 401 | 头名用了 `token` | 用户端是 `authentication` |
| `openid` 是 null | code 为空或 Service 没算 MD5 | 检查 `code != null` |
| 两次同 code 生成两个用户 | `getByOpenid` 没查到，或 openid 算法不一致 | MD5 输入必须都是 `code` 原文 |
| 启动报两个 `UserController` 冲突 | 类名重复 | 本项目管理端叫 `EmployeeController`，不冲突；如果后面自己加了同名类，给 `@RestController("xxx")` 取名 |
| 用户端所有接口 401 | 注册拦截器时路径写成 `/user/*` | 必须是 `/user/**`（`**` 匹配多级） |

---

## 10. 本课交付清单

- [ ] `user` 表
- [ ] `User`、`UserLoginDTO`、`UserLoginVO`
- [ ] `UserMapper` 三个方法
- [ ] `UserService` + 实现（code → openid → 查/注册）
- [ ] `UserController` 的 `/user/user/login`
- [ ] yml 有 `user-secret-key`、`user-ttl`、`user-token-name`；`JwtProperties` 三个字段
- [ ] `JwtTokenUserInterceptor` + `WebMvcConfiguration` 注册，放行登录
- [ ] 同 code 复用用户、换 code 新用户、带 token 能访问、不带 401、管理端 token 不能混用

---

## 11. 下一课

10 做购物车和地址簿：加购、改数量、清空、查购物车；地址簿的增删改查和"默认地址只能有一个"。
