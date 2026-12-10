# 第 14 课：工作台、定时任务与全项目验收（手把手）

> 最后一课。管理端一进来看到的"今日数据 + 订单/菜品/套餐总览"就是工作台；另外两个后台任务让系统自己会干活：超时未付自动取消、派送中的单每天凌晨归档。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：工作台四个接口有数；定时任务日志能打出来并真的改了库；最后把全项目 14 课的接口全部跑一遍。

---

## 0. 开课前

1. 13 课全部打勾。
2. 后端已停。

---

## 1. `sky-pojo`：三个总览 VO

### 1.1 `DishOverViewVO`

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
public class DishOverViewVO implements Serializable {

    private Integer sold;          // 已启售

    private Integer discontinued;  // 已停售
}
```

### 1.2 `SetmealOverViewVO`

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
public class SetmealOverViewVO implements Serializable {

    private Integer sold;

    private Integer discontinued;
}
```

### 1.3 `OrderOverViewVO`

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
public class OrderOverViewVO implements Serializable {

    private Integer waitingOrders;     // 待接单（含待付款）

    private Integer deliveredOrders;   // 待派送（已接单）

    private Integer completedOrders;   // 已完成

    private Integer cancelledOrders;   // 已取消

    private Integer allOrders;         // 全部
}
```

---

## 2. 补两个 Mapper 的计数方法

### 2.1 `DishMapper` 追加

```java
    @Select("select count(*) from dish where status = #{status}")
    Integer countByStatus(Integer status);
```

### 2.2 `SetmealMapper` 追加

```java
    @Select("select count(*) from setmeal where status = #{status}")
    Integer countByStatus(Integer status);
```

> 如果 07、08 课已经加过，`Grep` 一下 `countByStatus` 确认，别重复写（重复写会编译报"已在类中定义"）。

---

## 3. `WorkspaceService` 补三个方法

### 3.1 接口追加

```java
    OrderOverViewVO getOrderOverView();

    DishOverViewVO getDishOverView();

    SetmealOverViewVO getSetmealOverView();
```

import：

```java
import com.sky.vo.DishOverViewVO;
import com.sky.vo.OrderOverViewVO;
import com.sky.vo.SetmealOverViewVO;
```

### 3.2 实现追加（并补依赖）

字段补两个：

```java
    private final DishMapper dishMapper;
    private final SetmealMapper setmealMapper;
```

import：

```java
import com.sky.mapper.DishMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.vo.DishOverViewVO;
import com.sky.vo.OrderOverViewVO;
import com.sky.vo.SetmealOverViewVO;
```

方法：

```java
    @Override
    public OrderOverViewVO getOrderOverView() {
        return OrderOverViewVO.builder()
                .waitingOrders(orderMapper.countByStatus(1) + orderMapper.countByStatus(2))
                .deliveredOrders(orderMapper.countByStatus(3))
                .completedOrders(orderMapper.countByStatus(5))
                .cancelledOrders(orderMapper.countByStatus(6))
                .allOrders(orderMapper.countByStatus(1) + orderMapper.countByStatus(2)
                        + orderMapper.countByStatus(3) + orderMapper.countByStatus(4)
                        + orderMapper.countByStatus(5) + orderMapper.countByStatus(6))
                .build();
    }

    @Override
    public DishOverViewVO getDishOverView() {
        return DishOverViewVO.builder()
                .sold(dishMapper.countByStatus(1))
                .discontinued(dishMapper.countByStatus(0))
                .build();
    }

    @Override
    public SetmealOverViewVO getSetmealOverView() {
        return SetmealOverViewVO.builder()
                .sold(setmealMapper.countByStatus(1))
                .discontinued(setmealMapper.countByStatus(0))
                .build();
    }
```

> 这里"待派送"取的是 `status=3`（已接单、还没点派送）。如果你更习惯把 3、4 都算待派送，就把 `deliveredOrders` 改成 `3 + 4`，两种口径都能对上页面，选一种写死即可，别半途改。

---

## 4. `WorkspaceController`（管理端）

```java
package com.sky.controller.admin;

import com.sky.result.Result;
import com.sky.service.WorkspaceService;
import com.sky.vo.BusinessDataVO;
import com.sky.vo.DishOverViewVO;
import com.sky.vo.OrderOverViewVO;
import com.sky.vo.SetmealOverViewVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalDateTime;

@RestController
@RequestMapping("/admin/workspace")
@Slf4j
@RequiredArgsConstructor
public class WorkspaceController {

    private final WorkspaceService workspaceService;

    /**
     * 今日运营数据
     */
    @GetMapping("/businessData")
    public Result<BusinessDataVO> businessData() {
        LocalDateTime begin = LocalDate.now().atStartOfDay();
        LocalDateTime end = begin.plusDays(1).minusSeconds(1);
        return Result.success(workspaceService.getBusinessData(begin, end));
    }

    @GetMapping("/overviewOrders")
    public Result<OrderOverViewVO> overviewOrders() {
        return Result.success(workspaceService.getOrderOverView());
    }

    @GetMapping("/overviewDishes")
    public Result<DishOverViewVO> overviewDishes() {
        return Result.success(workspaceService.getDishOverView());
    }

    @GetMapping("/overviewSetmeals")
    public Result<SetmealOverViewVO> overviewSetmeals() {
        return Result.success(workspaceService.getSetmealOverView());
    }
}
```

---

## 5. 定时任务

### 5.1 启动类打开定时任务开关

`SkyApplication` 加一行注解：

```java
@SpringBootApplication
@EnableTransactionManagement
@Slf4j
@EnableScheduling          // ← 加这行，不加则 @Scheduled 完全不执行
public class SkyApplication {
```

import：`import org.springframework.scheduling.annotation.EnableScheduling;`

### 5.2 `OrderTask`（com.sky.task）

```java
package com.sky.task;

import com.sky.entity.Orders;
import com.sky.mapper.OrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 订单相关定时任务
 */
@Component
@Slf4j
@RequiredArgsConstructor
public class OrderTask {

    private final OrderMapper orderMapper;

    /**
     * 每分钟跑一次：超过 15 分钟没付款的订单自动取消
     * cron: 秒 分 时 日 月 周
     */
    @Scheduled(cron = "0 * * * * ?")
    public void processTimeoutOrder() {
        log.info("定时处理超时订单：{}", LocalDateTime.now());

        LocalDateTime time = LocalDateTime.now().minusMinutes(15);
        List<Orders> ordersList = orderMapper.getByStatusAndOrderTimeLT(Orders.PENDING_PAYMENT, time);

        if (ordersList != null) {
            for (Orders orders : ordersList) {
                Orders update = new Orders();
                update.setId(orders.getId());
                update.setStatus(Orders.CANCELLED);
                update.setCancelReason("订单超时，自动取消");
                update.setCancelTime(LocalDateTime.now());
                orderMapper.update(update);
                log.info("已取消超时订单：{}", orders.getNumber());
            }
        }
    }

    /**
     * 每天凌晨 1 点：把长时间停在"派送中"的单归档为已完成
     * 真实项目要按 estimated_delivery_time 比对，这里用"1 小时前"简化
     */
    @Scheduled(cron = "0 0 1 * * ?")
    public void processDeliveryOrder() {
        log.info("定时处理派送中订单：{}", LocalDateTime.now());

        List<Orders> ordersList = orderMapper.getByStatusAndOrderTimeLT(
                Orders.DELIVERY_IN_PROGRESS, LocalDateTime.now().minusHours(1));

        if (ordersList != null) {
            for (Orders orders : ordersList) {
                Orders update = new Orders();
                update.setId(orders.getId());
                update.setStatus(Orders.COMPLETED);
                update.setDeliveryTime(LocalDateTime.now());
                orderMapper.update(update);
                log.info("已归档派送中订单：{}", orders.getNumber());
            }
        }
    }
}
```

### 5.3 `OrderMapper` 补这个查询（12 课没加的话现在加）

```java
    @Select("select * from orders where status = #{status} and order_time < #{time}")
    List<Orders> getByStatusAndOrderTimeLT(@Param("status") Integer status, @Param("time") LocalDateTime time);
```

**cron 写法速查**（要背下来的只有这几条）：

```text
0 * * * * ?      每分钟第 0 秒
0 0 1 * * ?      每天 01:00
0 0/5 * * * ?    每 5 分钟
0 0 12 * * ?     每天 12:00
```

六个字段依次是：秒、分、时、日、月、周。`?` 只能出现在"日"或"周"里，表示"不指定"。

---

## 6. 构建 + 启动

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

启动后**等 1 分钟**，日志里必须出现：

```text
定时处理超时订单：2026-12-10T19:30:00.123
```

有这行说明定时任务活了；没有就是 `@EnableScheduling` 漏了。

---

## 7. 验证

```powershell
$admin = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" `
    -ContentType 'application/json' -Body '{"username":"admin","password":"123456"}'
$adminToken = $admin.data.token
```

### 7.1 今日运营数据

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/workspace/businessData" -Headers @{ token = $adminToken }
```

**期望结果**：五个字段都有值（`turnover`、`validOrderCount`、`orderCompletionRate`、`unitPrice`、`newUsers`），今天没单时是 0，但**不能是 null**。

### 7.2 三个总览

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/workspace/overviewOrders" -Headers @{ token = $adminToken }
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/workspace/overviewDishes" -Headers @{ token = $adminToken }
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/workspace/overviewSetmeals" -Headers @{ token = $adminToken }
```

**期望结果**：`overviewOrders` 里 `allOrders` 等于 6 个状态数之和；`overviewDishes` 的 `sold + discontinued` 等于菜品总数。

### 7.3 超时订单自动取消（真验证）

造一单待付款订单，把下单时间改成 20 分钟前：

```powershell
# 先用用户端下单（不支付）
$user = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/user/login" -ContentType 'application/json' -Body '{"code":"test123"}'
$userToken = $user.data.token
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/shoppingCart/add" -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body '{"dishId":3}'
$body = @{ addressBookId=1; payMethod=1; amount=20.00; deliveryStatus=1; tablewareNumber=1; tablewareStatus=1; packAmount=1; estimatedDeliveryTime='2026-12-10 20:00:00' } | ConvertTo-Json
$o = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/order/submit" -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
mysql -uroot -p123456 -e "use sky_take_out_rebuild; update orders set order_time = date_sub(now(), interval 20 minute) where id = $($o.data.id);"
```

等最多 60 秒，然后查：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id,status,cancel_reason from orders where id=$($o.data.id);"
```

**期望结果**：`status=6`、`cancel_reason=订单超时，自动取消`，后端日志出现 `已取消超时订单：<单号>`。

### 7.4 派送中订单归档（不用等到凌晨的测法）

临时把 `processDeliveryOrder` 的 cron 改成每 30 秒：

```java
@Scheduled(cron = "0/30 * * * * ?")
```

重启后，先造一单推到派送中，并把 `order_time` 往前改 2 小时：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; update orders set order_time = date_sub(now(), interval 2 hour) where id = 11;"
```

等半分钟查库：`status` 变 5、`delivery_time` 有值。

**测完必须改回** `0 0 1 * * ?`，否则线上会每 30 秒乱归档。

---

## 8. 全项目验收（按顺序跑一遍，全绿才算做完）

### 8.1 管理端

```powershell
$h = @{ token = $adminToken }
$u = "http://localhost:8080/admin"

# 1 员工登录 → 2 新增员工 → 3 分页 → 4 启用禁用
Invoke-RestMethod -Method Get -Uri "$u/employee/page?page=1&pageSize=10" -Headers $h

# 5 分类
Invoke-RestMethod -Method Get -Uri "$u/category/page?page=1&pageSize=10" -Headers $h

# 6 菜品
Invoke-RestMethod -Method Get -Uri "$u/dish/page?page=1&pageSize=10" -Headers $h

# 7 套餐
Invoke-RestMethod -Method Get -Uri "$u/setmeal/page?page=1&pageSize=10" -Headers $h

# 8 订单管理
Invoke-RestMethod -Method Get -Uri "$u/order/conditionSearch?page=1&pageSize=10" -Headers $h
Invoke-RestMethod -Method Get -Uri "$u/order/statistics" -Headers $h

# 9 报表
Invoke-RestMethod -Method Get -Uri "$u/report/turnoverStatistics?begin=2026-12-01&end=2026-12-10" -Headers $h

# 10 工作台
Invoke-RestMethod -Method Get -Uri "$u/workspace/businessData" -Headers $h
```

### 8.2 用户端

```powershell
$uh = @{ authentication = $userToken }
$c = "http://localhost:8080/user"

Invoke-RestMethod -Method Get -Uri "$c/category/list?type=1" -Headers $uh
Invoke-RestMethod -Method Get -Uri "$c/dish/list?categoryId=11" -Headers $uh
Invoke-RestMethod -Method Get -Uri "$c/setmeal/list?categoryId=12" -Headers $uh
Invoke-RestMethod -Method Get -Uri "$c/shoppingCart/list" -Headers $uh
Invoke-RestMethod -Method Get -Uri "$c/addressBook/list" -Headers $uh
Invoke-RestMethod -Method Get -Uri "$c/order/historyOrders?page=1&pageSize=10" -Headers $uh
```

**每一行都必须 `code=1`**。出现 `code=0` 就回到对应那一课的"卡住了看这里"。

### 8.3 一次干净的端到端（建议整段复制执行）

```powershell
# 1) 用户登录
$user = Invoke-RestMethod -Method Post -Uri "$c/user/login" -ContentType 'application/json' -Body '{"code":"e2e-test"}'
$uh = @{ authentication = $user.data.token }

# 2) 清空购物车 → 加菜 → 加套餐
Invoke-RestMethod -Method Delete -Uri "$c/shoppingCart/clean" -Headers $uh
Invoke-RestMethod -Method Post -Uri "$c/shoppingCart/add" -Headers $uh -ContentType 'application/json' -Body '{"dishId":3,"dishFlavor":"微辣"}'
Invoke-RestMethod -Method Post -Uri "$c/shoppingCart/add" -Headers $uh -ContentType 'application/json' -Body '{"setmealId":1}'

# 3) 下单
$body = @{ addressBookId=1; payMethod=1; amount=45.00; deliveryStatus=1; tablewareNumber=2; tablewareStatus=1; packAmount=2; estimatedDeliveryTime='2026-12-10 20:00:00' } | ConvertTo-Json
$o = Invoke-RestMethod -Method Post -Uri "$c/order/submit" -Headers $uh -ContentType 'application/json' -Body $body

# 4) 支付
$body = @{ orderNumber = $o.data.orderNumber; payMethod = 1 } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "$c/order/payment" -Headers $uh -ContentType 'application/json' -Body $body

# 5) 管理端接单 → 派送 → 完成
$body = @{ id = $o.data.id } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "$u/order/confirm" -Headers $h -ContentType 'application/json' -Body $body
Invoke-RestMethod -Method Put -Uri "$u/order/delivery/$($o.data.id)" -Headers $h
Invoke-RestMethod -Method Put -Uri "$u/order/complete/$($o.data.id)" -Headers $h

# 6) 查库确认
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id,number,status,pay_status,amount from orders where id=$($o.data.id);"
```

**期望结果**：每一步 `code=1`，最后一行 `status=5`、`pay_status=1`。走到这里，整个后端的闭环就通了。

### 8.4 上线前自查五项

1. `application.yml` 里 `sky.jwt.admin-secret-key`、`user-secret-key` 换成自己的一长串随机值。
2. `allow-circular-references: true` 只是 PageHelper 的临时解药，生产可换新版 PageHelper，然后删掉这行。
3. 上传目录 `D:/study-demo/uploads` 换成服务器上的绝对路径。
4. 日志级别从 `debug` 调回 `info`，别把 SQL 打到生产日志里。
5. 数据库账号别再用 `root`，建个只有该库权限的账号。

---

## 9. 卡住了看这里

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| 定时任务一行日志都没有 | 启动类没 `@EnableScheduling` | 加注解，重启 |
| cron 写了但表达式报错 | 少写或多写一位 | 六位：秒分时日月周 |
| 超时订单不取消 | `order_time` 不是 15 分钟前 | 手动 `update` 改时间再等一分钟 |
| 归档把不该动的单改了 | 测试完没把 cron 改回来 | 立刻改回 `0 0 1 * * ?` |
| `businessData` 都是 0 | 今天确实没单 | 正常，用 13 课的导出看历史 |
| `allOrders` 对不上 | 只加了 1～5 没算 6 | 六种状态都要加 |
| `countByStatus` 编译报重复定义 | 07/08 课已加过 | 删掉重复那一段 |
| 工作台接口 404 | 路径少了 `/admin` 前缀 | `@RequestMapping("/admin/workspace")` |

---

## 10. 本课交付清单

- [ ] 三个总览 VO
- [ ] `DishMapper`、`SetmealMapper` 的 `countByStatus`
- [ ] `WorkspaceService` 三个总览方法 + 实现
- [ ] `WorkspaceController` 四个接口
- [ ] 启动类有 `@EnableScheduling`
- [ ] `OrderTask` 两个任务，日志能打出来
- [ ] 8.1/8.2 全绿，8.3 端到端跑通

---

## 11. 做完之后

14 课到这里，后端该有的都有了：登录鉴权、员工/分类/菜品/套餐、文件上传、用户端点餐、购物车、地址簿、下单支付、订单管理、来单提醒、报表导出、工作台、定时任务。

接下来三条路，按兴趣挑：

1. **补前端**：直接对接这套接口，页面调通才算"看得见"。
2. **补测试**：给 `OrderServiceImpl` 写单元测试，重点是 `submit` 的三道校验和 `cancel` 的状态判断。
3. **换真支付**：把 11 课的模拟支付换成微信支付 V3，签名、回调、退款三块是重点。

想继续深入底层（为什么这么设计、PageHelper 原理、JWT 无状态等），回到 `03-redis-and-network.md` 和 `05-学完之后怎么走.md`。
