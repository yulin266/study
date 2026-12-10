# 第 3 课：Redis 与“外网”怎么装、怎么配（手把手，你自己操作）

> 这一课只讲“你自己怎么装、怎么配”，我不会替你装任何软件。
> 装完用本文末尾的清单逐项打勾，就能确认成功。

---

## 一、Redis 是什么，苍穹外卖哪里用它

Redis 是内存数据库，读写比 MySQL 快得多，课程里主要干两件事：

1. **营业状态**：管理端点“营业/打烊”，用户端首页要立刻感知。状态就一个 0/1，
   放 MySQL 太重，放 Redis 的 `SHOP_STATUS` 键里最合适。
2. （进阶）**缓存**：菜品、套餐、分类列表缓存到 Redis，减少数据库压力。

我们的实验工程里已经写好了两套实现：

| 实现 | 触发条件 | 数据放哪 |
| --- | --- | --- |
| `MemoryShopStatusServiceImpl` | 默认（不激活 profile） | JVM 内存（重启丢失） |
| `RedisShopStatusServiceImpl` | 启动加 `--spring.profiles.active=redis` | Redis 的 `SHOP_STATUS` 键 |

所以 Redis 装不装都能跑，装好之后“一条启动参数”切换。

---

## 二、Windows 上安装 Redis 的 4 种方式（选一种）

> 官方 Redis 不提供 Windows 版。下面四种任选其一，**推荐 2 或 3**。

### 方式 1：Docker（最省事，如果你有 Docker Desktop）

```powershell
docker run -d --name sky-redis -p 6379:6379 redis:7 redis-server --requirepass "123456"
docker ps            # 看到 sky-redis 在运行
docker exec -it sky-redis redis-cli -a 123456 ping   # 输出 PONG
```

不想要密码就去掉 `--requirepass "123456"` 这一段。

### 方式 2：WSL2（Windows 自带 Linux，推荐给学习用）

```powershell
wsl --install -d Ubuntu        # 第一次用才需要，装完重启
wsl                            # 进入 Ubuntu
```

在 Ubuntu 里：

```bash
sudo apt update
sudo apt install -y redis-server
sudo service redis-server start
redis-cli ping                 # 输出 PONG
```

想设密码就编辑 `/etc/redis/redis.conf`，找到 `# requirepass foobared` 这行，
改成 `requirepass 123456`，然后 `sudo service redis-server restart`。

### 方式 3：Memurai（Windows 原生服务，Redis 兼容）

1. 打开 https://www.memurai.com/get-memurai 下载 Developer 版（免费）；
2. 双击安装，一路下一步，它会自动注册成 Windows 服务并开机自启；
3. 验证：

```powershell
memurai-cli ping               # 输出 PONG
```

Memurai 默认端口 6379，配置文件在 `C:\Program Files\Memurai\memurai.conf`，
设置密码同样找 `requirepass` 改。

### 方式 4：微软旧版 Redis 3.2 ZIP（不推荐，仅演示）

1. 下载 `Redis-x64-3.2.100.zip`（GitHub microsoftarchive/redis 的 release）；
2. 解压到 `D:\soft\redis`；
3. 开一个 PowerShell 窗口启动（这个窗口不能关）：

```powershell
cd D:\soft\redis
.\redis-server.exe redis.windows.conf
```

4. 另开一个窗口验证：

```powershell
.\redis-cli.exe ping           # PONG
```

想注册成服务（开机自启）：

```powershell
.\redis-server.exe --service-install redis.windows.conf --loglevel verbose
.\redis-server.exe --service-start
```

---

## 三、装完先验收（3 条命令）

```powershell
# 1. 端口是否在听
netstat -ano | findstr :6379

# 2. 能否 ping 通（没密码）
redis-cli ping                 # 期望 PONG

# 3. 有密码的情况
redis-cli -a 123456 ping       # 期望 PONG；警告可忽略
```

`Could not connect to Redis` 就回看第二节，确认服务在跑、端口对、防火墙没拦。

---

## 四、把项目切到 Redis（改配置 + 启动参数）

### 4.1 配置文件已经写好了

`sky-take-out-lab/sky-server/src/main/resources/application.yml`：

```yaml
spring:
  redis:
    host: ${REDIS_HOST:127.0.0.1}
    port: ${REDIS_PORT:6379}
    password: ${REDIS_PASSWORD:}      # 没密码就留空
    database: 0
    timeout: 3000ms
```

> `:` 后面是默认值。不改文件也能用环境变量覆盖：
> `set REDIS_HOST=127.0.0.1`、`set REDIS_PASSWORD=123456`（PowerShell 用 `$env:REDIS_PASSWORD="123456"`）。

### 4.2 启动时激活 redis profile

```powershell
cd D:\study-demo\sky-take-out-lab
mvn -o -q -pl sky-server -am package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar --spring.profiles.active=redis
```

看到日志 `营业状态已写入 Redis` 就说明走的是 Redis 实现。

### 4.3 验证数据真的进了 Redis

```powershell
# 管理端先登录拿 token
curl -X POST http://localhost:8080/admin/employee/login -H "Content-Type: application/json" -d "{\"username\":\"admin\",\"password\":\"123456\"}"

# 把营业状态设为 1
curl -X PUT "http://localhost:8080/admin/shop/1" -H "token: 上一步的token"

# 去 Redis 里看一眼
redis-cli get SHOP_STATUS        # 输出 "1"
redis-cli -a 123456 get SHOP_STATUS   # 有密码时
```

### 4.4 不想用 Redis 时

直接 `java -jar ...`（不加 profile），走内存实现，功能一样，重启后状态归 0。

---

## 五、“外网”怎么弄

### 5.1 先判断到底有没有外网

```powershell
ping www.baidu.com
curl -I https://maven.aliyun.com
```

- 有响应 → 有外网，往下看 5.2；
- 全超时 / `curl: (7) Failed to connect` → 没有外网，看 5.3。

> 本机当前情况：`curl` 访问 maven 中央仓库、阿里云、百度全部返回 000（连不上），
> 所以之前所有构建才用 `mvn -o`（离线）跑。你恢复外网后可以去掉 `-o`。

### 5.2 有外网时，让 Maven 在线拉依赖

1. 检查 `D:\soft\maven\apache-maven-3.9.16\conf\settings.xml` 里有没有阿里云镜像
   （我们这台机器有，`<mirror><id>aliyunmaven</id>`）；
2. 去掉 `-o` 参数：

```powershell
mvn -pl sky-server -am package -DskipTests
```

3. 第一次会下载一堆 jar，耐心等；`-U` 可强制更新。

**公司/学校代理**：在 `settings.xml` 的 `<proxies>` 里加：

```xml
<proxy>
  <id>myproxy</id>
  <active>true</active>
  <protocol>http</protocol>
  <host>proxy.example.com</host>
  <port>8080</port>
  <username>你的账号</username>
  <password>你的密码</password>
  <nonProxyHosts>localhost|127.0.0.1</nonProxyHosts>
</proxy>
```

注意：`HTTP_PROXY` 环境变量对 Java 程序**不一定生效**，Java 要用
`-Dhttp.proxyHost=... -Dhttp.proxyPort=...` 启动参数。

### 5.3 没有外网怎么办

1. 找网管/开热点，先让 `curl -I https://maven.aliyun.com` 成功；
2. 只要求联网的组件（OSS、微信登录、微信支付）改用替代方案：
   - 图片上传：我们已用本地磁盘 `sky.upload.dir` 替代 OSS；
   - 微信登录：`UserServiceImpl` 已用 `code` 的 MD5 模拟 openid；
   - 支付：`OrderServiceImpl.payment` 返回 mock 支付成功；
3. 这些替代方案不影响你学业务逻辑，等有网了再换真接口。

### 5.4 有外网后，接真实的 OSS 和微信（选修）

**阿里云 OSS**（课程第 8 章左右）：

1. 阿里云控制台 → OSS → 创建 Bucket（读写权限选“公共读”）；
2. 右上角头像 → AccessKey 管理 → 创建 AccessKey，记下 ID 和 Secret；
3. 获取 Endpoint：Bucket 概览页的“访问域名”，形如 `oss-cn-hangzhou.aliyuncs.com`；
4. 项目里加依赖 `aliyun-sdk-oss:3.10.2`（本地仓库已有），配置：

```yaml
sky:
  alioss:
    endpoint: oss-cn-hangzhou.aliyuncs.com
    access-key-id: ${OSS_AK:你的AK}
    access-key-secret: ${OSS_SK:你的SK}
    bucket-name: your-bucket
```

5. 把 `CommonController.upload` 里的本地保存逻辑换成 `AliOssUtil.upload(...)`。

**微信小程序登录**：

1. 微信公众平台注册小程序 → 开发管理 → 开发设置，拿 AppID 和 AppSecret；
2. 请求 `https://api.weixin.qq.com/sns/jscode2session?appid=..&secret=..&js_code=..&grant_type=authorization_code`；
3. 把 `UserServiceImpl` 里模拟 openid 的三行换成这个 HTTP 调用（依赖 `fastjson` 解析返回）。

**安全提醒**：AccessKey、AppSecret 不要写进 git，用环境变量或配置中心。

---

## 六、验收清单（照着打勾）

- [ ] 服务跑起来了：`netstat -ano | findstr :6379` 有 LISTENING
- [ ] `redis-cli ping` 返回 PONG
- [ ] `java -jar ... --spring.profiles.active=redis` 启动成功
- [ ] 管理端设置营业状态后，`redis-cli get SHOP_STATUS` 能看到值
- [ ] 不带 profile 启动，营业状态也能用（内存实现）
- [ ] `curl -I https://maven.aliyun.com` 能通（想在线拉依赖时）

## 七、常见问题

| 现象 | 原因 | 解决 |
| --- | --- | --- |
| `Unable to connect to Redis` | 服务没启动 / 端口不对 | 先 `redis-cli ping` |
| `NOAUTH Authentication required` | Redis 设了密码但 yml 没填 | 填 `spring.redis.password` |
| `ERR Client sent AUTH, but no password is set` | yml 填了密码但 Redis 没设 | 清空 password 或给 Redis 加密码 |
| `mvn` 卡在 Downloading | 没外网 / 没配镜像 | 加 `-o` 离线，或配 settings.xml 镜像/代理 |
| 上传图片 404 | 上传目录不存在或没重启 | 确认 `sky.upload.dir` 目录可写、重启应用 |
