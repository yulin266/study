# 第 02 课：员工登录

> 验收：三个请求分别返回成功、密码错误、账号不存在。

## 1. 建表

`database/01-employee.sql` 建 `employee` 表并插入管理员。

两个设计点：

1. **username 建唯一索引**，从数据库层面保证不会出现两个 admin。
2. **password 存 MD5 摘要，不存明文**。课程用 `e10adc3949ba59abbe56e057f20f883e`，就是 `123456` 的 MD5。

> MD5 已经不安全（可被彩虹表反查），真实项目应该用 BCrypt。这里保留课程做法，
> 是为了让你看懂“为什么数据库里存的不是 123456”，以及登录时为什么要先算一遍摘要再比较。

## 2. entity / DTO / VO 的区别

| 类型 | 用途 | 本课的类 |
| --- | --- | --- |
| entity | 和数据库表一一对应 | `Employee` |
| DTO | 接收前端参数 | `EmployeeLoginDTO`（username、password） |
| VO | 返回给前端的数据 | `EmployeeLoginVO`（id、userName、name、token） |

为什么不能直接用 `Employee` 接参数、返回结果？
接参数时前端能塞 `status=1`、`id=999`；返回结果时会把 `password`、`id_number` 泄露出去。
DTO/VO 是从“接口契约”角度切的边界。

## 3. MyBatis 只写接口

```java
@Mapper
public interface EmployeeMapper {
    @Select("select * from employee where username = #{username}")
    Employee getByUsername(String username);
}
```

`@Mapper` 让 MyBatis 在启动时生成代理实现；`#{username}` 是预编译占位符，最终变成 `?`，
所以 `username = 'a' or '1'='1'` 这类输入不会生效（`${}` 才会拼接字符串，千万不要用）。

## 4. 登录流程

`EmployeeServiceImpl.login()` 四步：

1. 按用户名查员工 → 查不到抛 `AccountNotFoundException`
2. `DigestUtils.md5DigestAsHex(明文)` 与库里摘要比较 → 不等抛 `PasswordErrorException`
3. 状态为 0（禁用）抛 `AccountLockedException`
4. 生成 JWT，装进 `EmployeeLoginVO` 返回

**注意**：不要先查“用户名+密码”再判断——那样无法区分“账号不存在”和“密码错误”，
用户体验差，也不利于排查问题。

## 5. JWT 是什么

一个 JWT 是 `header.payload.signature` 三段 Base64：

- header：`{"alg":"HS256"}`，声明签名算法；
- payload：`{"empId":1,"exp":1796739421}`，放业务数据和过期时间（**不加密，谁都能解出来**）；
- signature：用服务端密钥对前两段签名。

服务端不保存 session，只靠验签就能确认“这个 token 是我签发的、没被改过、没过期”。
所以 payload 里**绝不能放密码**。

## 6. 全局异常

Service 里只负责 `throw`，不负责“怎么返回给前端”。
`GlobalExceptionHandler` 用 `@RestControllerAdvice` 统一捕获：

- `BaseException` → `Result.error(异常里的提示语)`
- 其他异常 → 记日志，返回“服务器开小差了”，不泄露堆栈

这样 Controller 里没有一个 try-catch，业务代码干净。

## 自测

```bash
curl -X POST http://localhost:8080/admin/employee/login \
  -H "Content-Type: application/json" \
  -d '{"username":"admin","password":"123456"}'
# {"code":1,...,"data":{"id":1,"userName":"admin","name":"管理员","token":"eyJ..."}}

curl ... -d '{"username":"admin","password":"000000"}'
# {"code":0,"msg":"密码错误","data":null}

curl ... -d '{"username":"nobody","password":"123456"}'
# {"code":0,"msg":"账号不存在","data":null}
```

把返回的 token 粘到 [jwt.io](https://jwt.io) 可以看到 payload 里的 `empId`——
不过本机没有外网，直接 Base64 解码中间那段也能看到。

## 下一课要解决的问题

现在 token 发出去就没人管了：任何人直接请求接口都能拿到数据。
第 03 课写拦截器，校验请求头里的 token，并把 `empId` 放进 `ThreadLocal`，
这样 Service 层随时能拿到“当前登录的是谁”。
