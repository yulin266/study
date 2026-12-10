# 第 12 课：管理端订单管理 + 来单提醒（手把手）

> 订单到了管理端，要走完：待接单 → 已接单 → 派送中 → 已完成，中间还能拒单、取消。新订单要能实时"叮"一声。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：四个状态数量统计正确；接单/派送/完成能把状态推下去；拒单会把已付款订单标成退款；新订单付款后 WebSocket 能收到一条消息。

---

## 0. 开课前

1. 11 课全部打勾（能下单、能支付）。
2. 后端已 `Ctrl + C` 停。

---

## 1. `sky-server/pom.xml` 加 WebSocket 依赖

```xml
        <!-- WebSocket：来单提醒 -->
        <dependency>
            <groupId>org.springframework.boot</groupId>
            <artifactId>spring-boot-starter-websocket</artifactId>
        </dependency>
```

保存 → `Load Maven Project`。

> Spring Boot 2.7 用的是 `javax.websocket`，依赖版本由父 pom 统一管，不用写 version。

---

## 2. 建 WebSocket 服务端

### 2.1 `WebSocketServer`（com.sky.websocket）

```java
package com.sky.websocket;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.websocket.OnClose;
import javax.websocket.OnMessage;
import javax.websocket.OnOpen;
import javax.websocket.Session;
import javax.websocket.server.PathParam;
import javax.websocket.server.ServerEndpoint;
import java.util.Collection;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * WebSocket 服务端：管理端连上后，新订单实时推过来
 */
@Component
@ServerEndpoint("/ws/{sid}")
@Slf4j
public class WebSocketServer {

    /** 所有客户端会话。必须用 ConcurrentHashMap，多个请求线程会同时读写 */
    private static final Map<String, Session> SESSION_MAP = new ConcurrentHashMap<>();

    @OnOpen
    public void onOpen(Session session, @PathParam("sid") String sid) {
        log.info("客户端建立连接：{}", sid);
        SESSION_MAP.put(sid, session);
    }

    @OnMessage
    public void onMessage(String message, @PathParam("sid") String sid) {
        log.info("收到客户端 {} 的消息：{}", sid, message);
    }

    @OnClose
    public void onClose(@PathParam("sid") String sid) {
        log.info("客户端断开连接：{}", sid);
        SESSION_MAP.remove(sid);
    }

    /**
     * 群发（管理端可能开了多个窗口）
     */
    public void sendToAllClient(String message) {
        Collection<Session> sessions = SESSION_MAP.values();
        for (Session session : sessions) {
            try {
                session.getBasicRemote().sendText(message);
            } catch (Exception e) {
                log.error("websocket 消息发送失败", e);
            }
        }
    }
}
```

### 2.2 `WebSocketConfiguration`（com.sky.config）

```java
package com.sky.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.server.standard.ServerEndpointExporter;

/**
 * 注册 ServerEndpointExporter，否则 @ServerEndpoint 不会被扫描
 */
@Configuration
public class WebSocketConfiguration {

    @Bean
    public ServerEndpointExporter serverEndpointExporter() {
        return new ServerEndpointExporter();
    }
}
```

**判断标准**：启动日志里有 `客户端建立连接：xxx` 才说明有客户端连上了；没有客户端时这里是空的，正常。

> 如果打包成 war 部署到外部 Tomcat，这个 Bean 要注释掉（由容器自己管）；这里用内嵌 Tomcat，必须保留。

---

## 3. `sky-pojo`：三个 DTO + 一个 VO

### 3.1 `OrdersConfirmDTO`（com.sky.dto）

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class OrdersConfirmDTO implements Serializable {

    private Long id;

    private Integer status;
}
```

### 3.2 `OrdersRejectionDTO`

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class OrdersRejectionDTO implements Serializable {

    private Long id;

    private String rejectionReason;
}
```

### 3.3 `OrdersCancelDTO`

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class OrdersCancelDTO implements Serializable {

    private Long id;

    private String cancelReason;
}
```

### 3.4 `OrderStatisticsVO`（com.sky.vo）

```java
package com.sky.vo;

import lombok.Data;

import java.io.Serializable;

@Data
public class OrderStatisticsVO implements Serializable {

    // 待接单
    private Integer toBeConfirmed;

    // 待派送（已接单）
    private Integer confirmed;

    // 派送中
    private Integer deliveryInProgress;
}
```

---

## 4. `OrderService` 补管理端方法

接口里追加：

```java
    PageResult conditionSearch(OrdersPageQueryDTO ordersPageQueryDTO);

    OrderStatisticsVO statistics();

    void confirm(OrdersConfirmDTO ordersConfirmDTO);

    void rejection(OrdersRejectionDTO ordersRejectionDTO);

    void adminCancel(OrdersCancelDTO ordersCancelDTO);

    void delivery(Long id);

    void complete(Long id);
```

补 import：

```java
import com.sky.dto.OrdersCancelDTO;
import com.sky.dto.OrdersConfirmDTO;
import com.sky.dto.OrdersPageQueryDTO;
import com.sky.dto.OrdersRejectionDTO;
import com.sky.vo.OrderStatisticsVO;
```

---

## 5. `OrderServiceImpl` 补实现

先注入 WebSocket：

```java
    private final WebSocketServer webSocketServer;
```

补 import：`com.sky.websocket.WebSocketServer;`

追加方法：

```java
    @Override
    public PageResult conditionSearch(OrdersPageQueryDTO ordersPageQueryDTO) {
        PageHelper.startPage(ordersPageQueryDTO.getPage(), ordersPageQueryDTO.getPageSize());
        List<Orders> ordersList = orderMapper.pageQuery(ordersPageQueryDTO);
        Page<Orders> p = (Page<Orders>) ordersList;
        List<OrderVO> voList = ordersList.stream().map(this::toOrderVO).collect(Collectors.toList());
        return new PageResult(p.getTotal(), voList);
    }

    @Override
    public OrderStatisticsVO statistics() {
        OrderStatisticsVO vo = new OrderStatisticsVO();
        vo.setToBeConfirmed(orderMapper.countByStatus(Orders.TO_BE_CONFIRMED));
        vo.setConfirmed(orderMapper.countByStatus(Orders.CONFIRMED));
        vo.setDeliveryInProgress(orderMapper.countByStatus(Orders.DELIVERY_IN_PROGRESS));
        return vo;
    }

    @Override
    public void confirm(OrdersConfirmDTO ordersConfirmDTO) {
        Orders orders = orderMapper.getById(ordersConfirmDTO.getId());
        if (orders == null || !Orders.TO_BE_CONFIRMED.equals(orders.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders update = new Orders();
        update.setId(ordersConfirmDTO.getId());
        update.setStatus(Orders.CONFIRMED);
        orderMapper.update(update);
    }

    @Override
    public void rejection(OrdersRejectionDTO ordersRejectionDTO) {
        Orders orders = orderMapper.getById(ordersRejectionDTO.getId());
        if (orders == null || !Orders.TO_BE_CONFIRMED.equals(orders.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders update = new Orders();
        update.setId(ordersRejectionDTO.getId());
        update.setStatus(Orders.CANCELLED);
        update.setRejectionReason(ordersRejectionDTO.getRejectionReason());
        update.setCancelTime(LocalDateTime.now());
        // 用户已经付过钱，拒单就得退款
        if (Orders.PAID.equals(orders.getPayStatus())) {
            update.setPayStatus(Orders.REFUND);
        }
        orderMapper.update(update);
    }

    @Override
    public void adminCancel(OrdersCancelDTO ordersCancelDTO) {
        Orders orders = orderMapper.getById(ordersCancelDTO.getId());
        if (orders == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        Orders update = new Orders();
        update.setId(ordersCancelDTO.getId());
        update.setStatus(Orders.CANCELLED);
        update.setCancelReason(ordersCancelDTO.getCancelReason());
        update.setCancelTime(LocalDateTime.now());
        if (Orders.PAID.equals(orders.getPayStatus())) {
            update.setPayStatus(Orders.REFUND);
        }
        orderMapper.update(update);
    }

    @Override
    public void delivery(Long id) {
        Orders orders = orderMapper.getById(id);
        if (orders == null || !Orders.CONFIRMED.equals(orders.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders update = new Orders();
        update.setId(id);
        update.setStatus(Orders.DELIVERY_IN_PROGRESS);
        orderMapper.update(update);
    }

    @Override
    public void complete(Long id) {
        Orders orders = orderMapper.getById(id);
        if (orders == null || !Orders.DELIVERY_IN_PROGRESS.equals(orders.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }
        Orders update = new Orders();
        update.setId(id);
        update.setStatus(Orders.COMPLETED);
        update.setDeliveryTime(LocalDateTime.now());
        orderMapper.update(update);
    }
```

**再改一处**：把 11 课的 `payment` 方法里"支付成功之后"补一行推送：

```java
        orderMapper.update(orders);

        // 通知管理端：来新订单了
        webSocketServer.sendToAllClient(
                "{\"type\":1,\"orderId\":" + ordersDB.getId() + ",\"content\":\"来新订单了\"}");
```

**状态机自查**（写在纸上更清楚）：

```text
1 待付款 ──支付──▶ 2 待接单 ──接单──▶ 3 已接单 ──派送──▶ 4 派送中 ──完成──▶ 5 已完成
                     │
                     └──拒单/取消──▶ 6 已取消（已付款则 pay_status 变 2 退款）
```

> 每个管理端方法开头都先校验"当前状态对不对"。少了这道校验，已完成的订单还能被再次接单，数据会乱。

---

## 6. `OrderController`（管理端）

`com.sky.controller.admin.OrderController`：

```java
package com.sky.controller.admin;

import com.sky.dto.OrdersCancelDTO;
import com.sky.dto.OrdersConfirmDTO;
import com.sky.dto.OrdersPageQueryDTO;
import com.sky.dto.OrdersRejectionDTO;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.OrderService;
import com.sky.vo.OrderStatisticsVO;
import com.sky.vo.OrderVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController("adminOrderController")
@RequestMapping("/admin/order")
@Slf4j
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    /**
     * 条件搜索（订单号、手机号、状态、时间段）
     */
    @GetMapping("/conditionSearch")
    public Result<PageResult> conditionSearch(OrdersPageQueryDTO ordersPageQueryDTO) {
        return Result.success(orderService.conditionSearch(ordersPageQueryDTO));
    }

    /**
     * 各状态订单数量（管理端左上角那三个数字）
     */
    @GetMapping("/statistics")
    public Result<OrderStatisticsVO> statistics() {
        return Result.success(orderService.statistics());
    }

    @GetMapping("/{id}")
    public Result<OrderVO> detail(@PathVariable Long id) {
        return Result.success(orderService.detail(id));
    }

    @PutMapping("/confirm")
    public Result<String> confirm(@RequestBody OrdersConfirmDTO ordersConfirmDTO) {
        orderService.confirm(ordersConfirmDTO);
        return Result.success();
    }

    @PutMapping("/rejection")
    public Result<String> rejection(@RequestBody OrdersRejectionDTO ordersRejectionDTO) {
        orderService.rejection(ordersRejectionDTO);
        return Result.success();
    }

    @PutMapping("/cancel")
    public Result<String> cancel(@RequestBody OrdersCancelDTO ordersCancelDTO) {
        orderService.adminCancel(ordersCancelDTO);
        return Result.success();
    }

    @PutMapping("/delivery/{id}")
    public Result<String> delivery(@PathVariable Long id) {
        orderService.delivery(id);
        return Result.success();
    }

    @PutMapping("/complete/{id}")
    public Result<String> complete(@PathVariable Long id) {
        orderService.complete(id);
        return Result.success();
    }
}
```

> 两个 `OrderController`（用户端 `/user/order`、管理端 `/admin/order`）类名相同，所以两边都要写 `@RestController("userOrderController")` / `@RestController("adminOrderController")`。

---

## 7. 构建 + 启动 + 验证

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

```powershell
$admin = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" `
    -ContentType 'application/json' -Body '{"username":"admin","password":"123456"}'
$adminToken = $admin.data.token

$user = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/user/login" `
    -ContentType 'application/json' -Body '{"code":"test123"}'
$userToken = $user.data.token
```

### 7.1 造一单并支付（沿用 11 课流程）

```powershell
# 加购
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/shoppingCart/add" -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body '{"dishId":3,"dishFlavor":"微辣"}'

# 下单
$body = @{ addressBookId=1; payMethod=1; remark='少辣'; estimatedDeliveryTime='2026-12-10 20:00:00'; deliveryStatus=1; tablewareNumber=2; tablewareStatus=0; packAmount=2; amount=45.00 } | ConvertTo-Json
$order = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/order/submit" -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body

# 支付
$body = @{ orderNumber = $order.data.orderNumber; payMethod = 1 } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/user/order/payment" -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
```

### 7.2 统计

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/order/statistics" -Headers @{ token = $adminToken }
```

**期望结果**：`toBeConfirmed = 1`，另外两个是 0。

### 7.3 条件搜

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/order/conditionSearch?page=1&pageSize=10&status=2" -Headers @{ token = $adminToken }
```

**期望结果**：`total=1`，条目里有 `orderDishes`。

### 7.4 接单 → 派送 → 完成

```powershell
$orderId = $order.data.id

# 接单
$body = @{ id = $orderId } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/admin/order/confirm" -Headers @{ token = $adminToken } -ContentType 'application/json' -Body $body

# 派送
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/admin/order/delivery/$orderId" -Headers @{ token = $adminToken }

# 完成
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/admin/order/complete/$orderId" -Headers @{ token = $adminToken }
```

**期望结果**：三次都是 `code=1`，查库 `status` 依次 3 → 4 → 5，最后 `delivery_time` 有值。

### 7.5 状态校验是否生效

对已完成的单再点一次接单：

```powershell
$body = @{ id = $orderId } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/admin/order/confirm" -Headers @{ token = $adminToken } -ContentType 'application/json' -Body $body
```

**期望结果**：`{"code":0,"msg":"订单状态错误"}`。

### 7.6 拒单退款（新造一单验证）

再按 7.1 造一单并支付，然后：

```powershell
$body = @{ id = 新订单id; rejectionReason = '菜品已售完' } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/admin/order/rejection" -Headers @{ token = $adminToken } -ContentType 'application/json' -Body $body
```

**期望结果**：`code=1`，查库 `status=6`、`pay_status=2`（退款）、`rejection_reason=菜品已售完`。

### 7.7 来单提醒（WebSocket）

管理端页面会连 `ws://localhost:8080/ws/{sid}`。没有前端时，用浏览器控制台验证：

1. 打开任意网页，按 `F12` → Console。
2. 粘贴：

```javascript
let ws = new WebSocket('ws://localhost:8080/ws/test');
ws.onmessage = e => console.log('收到：', e.data);
ws.onopen = () => console.log('已连接');
```

3. 再用 PowerShell 造一单并支付（7.1）。
4. 浏览器 Console 应该打印 `收到： {"type":1,"orderId":N,"content":"来新订单了"}`，后端日志同时出现 `客户端建立连接：test`。

> 如果 Console 报 `WebSocket connection failed`，检查：pom 有没有 `spring-boot-starter-websocket`、配置类有没有 `ServerEndpointExporter`、`@ServerEndpoint("/ws/{sid}")` 路径是否被拦截器挡住（WebSocket 不走 Spring MVC 拦截器，一般不影响）。

---

## 8. 卡住了看这里

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| 启动报 `ServerEndpointExporter` 找不到 | 缺 websocket 依赖 | pom 加 `spring-boot-starter-websocket` |
| WS 连不上 | 配置类没建，或路径写错 | 必须有 `WebSocketConfiguration` + `/ws/{sid}` |
| 推送收不到 | `webSocketServer` 注入失败 / `payment` 没调用 | 确认字段有 `private final`，且方法里调了 `sendToAllClient` |
| 接单报状态错误 | 订单还是待付款 | 先支付，把状态推到 2 |
| 拒单没退款 | 判断写成了 `TO_BE_CONFIRMED` | 要看 `payStatus` 是否为 `PAID` |
| `statistics` 三个都是 null | `countByStatus` 返回 null | SQL `count(*)` 不会为 null，检查 Mapper 方法 |
| 两个 OrderController 启动冲突 | bean 名相同 | 分别写 `@RestController("userOrderController")`、`("adminOrderController")` |
| 条件搜索时间查不到 | 参数格式不对 | `beginTime` 传 `2026-12-10 00:00:00` 这种带秒的格式 |

---

## 9. 本课交付清单

- [ ] pom 有 `spring-boot-starter-websocket`
- [ ] `WebSocketServer`（`/ws/{sid}`）+ `WebSocketConfiguration`
- [ ] 三个 DTO + `OrderStatisticsVO`
- [ ] `OrderService` 七个管理端方法 + 实现
- [ ] `payment` 里补上了 WS 推送
- [ ] 管理端 8 个接口
- [ ] 统计数量对、状态流转 2→3→4→5、已完成再操作被拒、拒单退款、WS 收到消息

---

## 10. 下一课

13 做统计报表：营业额、用户量、订单量、销量 Top10，外加用 POI 导出 Excel。
