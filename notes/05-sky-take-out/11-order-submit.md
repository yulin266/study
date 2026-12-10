# 第 11 课：下单与支付（手把手）

> 用户点"去支付"这一下，后端要做五件事：校验地址、校验购物车、算单、写订单主表 + 明细表、清空购物车。全在一个事务里。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：下单一单能拿到订单号；支付后状态从"待付款"变"待接单"；购物车被清空；订单历史里能查到。

---

## 0. 开课前

1. 10 课全部打勾。
2. 后端已 `Ctrl + C` 停。

---

## 1. 建两张表

新建 `database\07-order.sql`：

```sql
USE `sky_take_out_rebuild`;

DROP TABLE IF EXISTS `orders`;

CREATE TABLE `orders`
(
    `id`                    bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `number`                varchar(50)    DEFAULT NULL COMMENT '订单号',
    `status`                int            NOT NULL DEFAULT '1' COMMENT '1待付款 2待接单 3已接单 4派送中 5已完成 6已取消',
    `user_id`               bigint         NOT NULL COMMENT '下单用户',
    `address_book_id`       bigint         NOT NULL COMMENT '地址id',
    `order_time`            datetime       NOT NULL COMMENT '下单时间',
    `checkout_time`         datetime       DEFAULT NULL COMMENT '结账时间',
    `pay_method`            int            NOT NULL DEFAULT '1' COMMENT '1微信 2支付宝',
    `pay_status`            tinyint        NOT NULL DEFAULT '0' COMMENT '0未支付 1已支付 2退款',
    `amount`                decimal(10, 2) NOT NULL COMMENT '实收金额',
    `remark`                varchar(100)   DEFAULT NULL COMMENT '备注',
    `phone`                 varchar(11)    DEFAULT NULL COMMENT '手机号',
    `address`               varchar(255)   DEFAULT NULL COMMENT '地址',
    `user_name`             varchar(32)    DEFAULT NULL COMMENT '用户名称',
    `consignee`             varchar(32)    DEFAULT NULL COMMENT '收货人',
    `cancel_reason`         varchar(255)   DEFAULT NULL COMMENT '取消原因',
    `rejection_reason`      varchar(255)   DEFAULT NULL COMMENT '拒单原因',
    `cancel_time`           datetime       DEFAULT NULL COMMENT '取消时间',
    `estimated_delivery_time` datetime     DEFAULT NULL COMMENT '预计送达时间',
    `delivery_status`       tinyint(1)     NOT NULL DEFAULT '1' COMMENT '1立即送出 0选择时间',
    `delivery_time`         datetime       DEFAULT NULL COMMENT '送达时间',
    `pack_amount`           int            DEFAULT NULL COMMENT '打包费',
    `tableware_number`      int            DEFAULT NULL COMMENT '餐具数量',
    `tableware_status`      tinyint(1)     NOT NULL DEFAULT '1' COMMENT '1按餐量提供 0具体数量',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '订单表';

DROP TABLE IF EXISTS `order_detail`;

CREATE TABLE `order_detail`
(
    `id`          bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        varchar(32)    DEFAULT NULL COMMENT '名称',
    `image`       varchar(255)   DEFAULT NULL COMMENT '图片',
    `order_id`    bigint         NOT NULL COMMENT '订单id',
    `dish_id`     bigint         DEFAULT NULL COMMENT '菜品id',
    `setmeal_id`  bigint         DEFAULT NULL COMMENT '套餐id',
    `dish_flavor` varchar(50)    DEFAULT NULL COMMENT '口味',
    `number`      int            NOT NULL DEFAULT '1' COMMENT '数量',
    `amount`      decimal(10, 2) NOT NULL COMMENT '金额',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '订单明细表';
```

执行：

```powershell
mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source D:/study-demo/sky-take-out-rebuild/database/07-order.sql"
```

---

## 2. `sky-pojo`：实体和 DTO/VO（8 个类）

### 2.1 `Orders`（com.sky.entity）

```java
package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Orders implements Serializable {

    private static final long serialVersionUID = 1L;

    // 订单状态
    public static final Integer PENDING_PAYMENT = 1;
    public static final Integer TO_BE_CONFIRMED = 2;
    public static final Integer CONFIRMED = 3;
    public static final Integer DELIVERY_IN_PROGRESS = 4;
    public static final Integer COMPLETED = 5;
    public static final Integer CANCELLED = 6;

    // 支付状态
    public static final Integer UN_PAID = 0;
    public static final Integer PAID = 1;
    public static final Integer REFUND = 2;

    private Long id;

    private String number;

    private Integer status;

    private Long userId;

    private Long addressBookId;

    private LocalDateTime orderTime;

    private LocalDateTime checkoutTime;

    private Integer payMethod;

    private Integer payStatus;

    private BigDecimal amount;

    private String remark;

    private String userName;

    private String phone;

    private String address;

    private String consignee;

    private String cancelReason;

    private String rejectionReason;

    private LocalDateTime cancelTime;

    private LocalDateTime estimatedDeliveryTime;

    private Integer deliveryStatus;

    private LocalDateTime deliveryTime;

    private int packAmount;

    private int tablewareNumber;

    private Integer tablewareStatus;
}
```

### 2.2 `OrderDetail`（com.sky.entity）

```java
package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderDetail implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String name;

    private Long orderId;

    private Long dishId;

    private Long setmealId;

    private String dishFlavor;

    private Integer number;

    private BigDecimal amount;

    private String image;
}
```

### 2.3 三个 DTO

`OrdersSubmitDTO`（com.sky.dto）：

```java
package com.sky.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class OrdersSubmitDTO implements Serializable {

    private Long addressBookId;

    private int payMethod;

    private String remark;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime estimatedDeliveryTime;

    private Integer deliveryStatus;

    private Integer tablewareNumber;

    private Integer tablewareStatus;

    private Integer packAmount;

    private BigDecimal amount;
}
```

`OrdersPaymentDTO`：

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class OrdersPaymentDTO implements Serializable {

    private String orderNumber;

    private Integer payMethod;
}
```

`OrdersPageQueryDTO`：

```java
package com.sky.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
public class OrdersPageQueryDTO implements Serializable {

    private int page;

    private int pageSize;

    private String number;

    private String phone;

    private Integer status;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime beginTime;

    @DateTimeFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private LocalDateTime endTime;

    private Long userId;
}
```

### 2.4 三个 VO

`OrderSubmitVO`（com.sky.vo）：

```java
package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderSubmitVO implements Serializable {

    private Long id;

    private String orderNumber;

    private BigDecimal orderAmount;

    private LocalDateTime orderTime;
}
```

`OrderPaymentVO`：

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
public class OrderPaymentVO implements Serializable {

    private String nonceStr;

    private String paySign;

    private String timeStamp;

    private String signType;

    private String packageStr;
}
```

`OrderVO`（继承 `Orders`，多带明细和"菜品摘要"）：

```java
package com.sky.vo;

import com.sky.entity.OrderDetail;
import com.sky.entity.Orders;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderVO extends Orders implements Serializable {

    // "宫保鸡丁*2;米饭*1" 这种给列表页看的摘要
    private String orderDishes;

    private List<OrderDetail> orderDetailList;
}
```

---

## 3. `sky-server`：两个 Mapper

### 3.1 `OrderMapper`（com.sky.mapper）

```java
package com.sky.mapper;

import com.sky.dto.OrdersPageQueryDTO;
import com.sky.entity.Orders;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface OrderMapper {

    @Insert("insert into orders (number, status, user_id, address_book_id, order_time, checkout_time, pay_method, pay_status, " +
            "amount, remark, phone, address, user_name, consignee, cancel_reason, rejection_reason, cancel_time, " +
            "estimated_delivery_time, delivery_status, delivery_time, pack_amount, tableware_number, tableware_status) " +
            "values (#{number}, #{status}, #{userId}, #{addressBookId}, #{orderTime}, #{checkoutTime}, #{payMethod}, #{payStatus}, " +
            "#{amount}, #{remark}, #{phone}, #{address}, #{userName}, #{consignee}, #{cancelReason}, #{rejectionReason}, #{cancelTime}, " +
            "#{estimatedDeliveryTime}, #{deliveryStatus}, #{deliveryTime}, #{packAmount}, #{tablewareNumber}, #{tablewareStatus})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Orders orders);

    @Update("<script>update orders <set>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "<if test=\"payStatus != null\">pay_status = #{payStatus},</if>" +
            "<if test=\"checkoutTime != null\">checkout_time = #{checkoutTime},</if>" +
            "<if test=\"cancelReason != null\">cancel_reason = #{cancelReason},</if>" +
            "<if test=\"rejectionReason != null\">rejection_reason = #{rejectionReason},</if>" +
            "<if test=\"cancelTime != null\">cancel_time = #{cancelTime},</if>" +
            "<if test=\"estimatedDeliveryTime != null\">estimated_delivery_time = #{estimatedDeliveryTime},</if>" +
            "<if test=\"deliveryTime != null\">delivery_time = #{deliveryTime},</if>" +
            "id = #{id}" +
            "</set> where id = #{id}</script>")
    void update(Orders orders);

    @Select("select * from orders where number = #{number}")
    Orders getByNumber(String number);

    @Select("select * from orders where id = #{id}")
    Orders getById(Long id);

    @Select("<script>select * from orders " +
            "<where>" +
            "<if test=\"number != null and number != ''\"> and number like concat('%', #{number}, '%')</if>" +
            "<if test=\"phone != null and phone != ''\"> and phone like concat('%', #{phone}, '%')</if>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "<if test=\"userId != null\"> and user_id = #{userId}</if>" +
            "<if test=\"beginTime != null\"> and order_time &gt;= #{beginTime}</if>" +
            "<if test=\"endTime != null\"> and order_time &lt;= #{endTime}</if>" +
            "</where> order by order_time desc</script>")
    List<Orders> pageQuery(OrdersPageQueryDTO ordersPageQueryDTO);

    @Select("select count(*) from orders where status = #{status}")
    Integer countByStatus(Integer status);
}
```

> SQL 里的 `&gt;=` / `&lt;=` 是 XML 转义，写成 `>=` 会解析失败。

### 3.2 `OrderDetailMapper`

```java
package com.sky.mapper;

import com.sky.entity.OrderDetail;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface OrderDetailMapper {

    @Insert("<script>insert into order_detail (name, image, order_id, dish_id, setmeal_id, dish_flavor, number, amount) values " +
            "<foreach collection='orderDetailList' item='od' separator=','>" +
            "(#{od.name}, #{od.image}, #{od.orderId}, #{od.dishId}, #{od.setmealId}, #{od.dishFlavor}, #{od.number}, #{od.amount})" +
            "</foreach></script>")
    void insertBatch(@Param("orderDetailList") List<OrderDetail> orderDetailList);

    @Select("select * from order_detail where order_id = #{orderId}")
    List<OrderDetail> getByOrderId(Long orderId);
}
```

---

## 4. 补异常与常量

`MessageConstant` 追加：

```java
    public static final String ADDRESS_BOOK_IS_NULL = "用户地址为空，不能下单";
    public static final String SHOPPING_CART_IS_NULL = "购物车数据为空，不能下单";
    public static final String ORDER_STATUS_ERROR = "订单状态错误";
    public static final String ORDER_NOT_FOUND = "订单不存在";
```

新建三个异常（com.sky.exception，结构都一样）：

```java
package com.sky.exception;

public class AddressBookBusinessException extends BaseException {
    public AddressBookBusinessException() {
    }

    public AddressBookBusinessException(String msg) {
        super(msg);
    }
}
```

```java
package com.sky.exception;

public class ShoppingCartBusinessException extends BaseException {
    public ShoppingCartBusinessException() {
    }

    public ShoppingCartBusinessException(String msg) {
        super(msg);
    }
}
```

```java
package com.sky.exception;

public class OrderBusinessException extends BaseException {
    public OrderBusinessException() {
    }

    public OrderBusinessException(String msg) {
        super(msg);
    }
}
```

---

## 5. `sky-server`：Service

### 5.1 接口 `OrderService`

```java
package com.sky.service;

import com.sky.dto.OrdersPaymentDTO;
import com.sky.dto.OrdersSubmitDTO;
import com.sky.result.PageResult;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.vo.OrderVO;

public interface OrderService {

    OrderSubmitVO submit(OrdersSubmitDTO ordersSubmitDTO);

    OrderPaymentVO payment(OrdersPaymentDTO ordersPaymentDTO);

    PageResult pageQueryUser(int page, int pageSize, Integer status);

    OrderVO detail(Long id);

    void cancel(Long id);

    void repetition(Long id);
}
```

### 5.2 实现 `OrderServiceImpl`

```java
package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MessageConstant;
import com.sky.context.BaseContext;
import com.sky.dto.OrdersPageQueryDTO;
import com.sky.dto.OrdersPaymentDTO;
import com.sky.dto.OrdersSubmitDTO;
import com.sky.entity.AddressBook;
import com.sky.entity.OrderDetail;
import com.sky.entity.Orders;
import com.sky.entity.ShoppingCart;
import com.sky.entity.User;
import com.sky.exception.AddressBookBusinessException;
import com.sky.exception.OrderBusinessException;
import com.sky.exception.ShoppingCartBusinessException;
import com.sky.mapper.AddressBookMapper;
import com.sky.mapper.OrderDetailMapper;
import com.sky.mapper.OrderMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.mapper.UserMapper;
import com.sky.result.PageResult;
import com.sky.service.OrderService;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.vo.OrderVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class OrderServiceImpl implements OrderService {

    private final OrderMapper orderMapper;
    private final OrderDetailMapper orderDetailMapper;
    private final AddressBookMapper addressBookMapper;
    private final ShoppingCartMapper shoppingCartMapper;
    private final UserMapper userMapper;

    @Override
    @Transactional
    public OrderSubmitVO submit(OrdersSubmitDTO ordersSubmitDTO) {
        Long userId = BaseContext.getCurrentId();

        // 1. 地址必须存在
        AddressBook addressBook = addressBookMapper.getById(ordersSubmitDTO.getAddressBookId());
        if (addressBook == null) {
            throw new AddressBookBusinessException(MessageConstant.ADDRESS_BOOK_IS_NULL);
        }

        // 2. 购物车不能为空
        List<ShoppingCart> cartList = shoppingCartMapper.list(ShoppingCart.builder().userId(userId).build());
        if (cartList == null || cartList.isEmpty()) {
            throw new ShoppingCartBusinessException(MessageConstant.SHOPPING_CART_IS_NULL);
        }

        // 3. 组装订单主表
        Orders orders = new Orders();
        BeanUtils.copyProperties(ordersSubmitDTO, orders);
        orders.setNumber(String.valueOf(System.currentTimeMillis()));
        orders.setStatus(Orders.PENDING_PAYMENT);
        orders.setUserId(userId);
        orders.setOrderTime(LocalDateTime.now());
        orders.setPayStatus(Orders.UN_PAID);
        orders.setPhone(addressBook.getPhone());
        orders.setConsignee(addressBook.getConsignee());
        orders.setAddress(buildAddress(addressBook));

        User user = userMapper.getById(userId);
        orders.setUserName(user == null ? "微信用户" : user.getName());
        orderMapper.insert(orders);

        // 4. 购物车 → 订单明细
        List<OrderDetail> details = new ArrayList<>();
        for (ShoppingCart cart : cartList) {
            OrderDetail detail = new OrderDetail();
            BeanUtils.copyProperties(cart, detail);
            detail.setId(null);
            detail.setOrderId(orders.getId());
            details.add(detail);
        }
        orderDetailMapper.insertBatch(details);

        // 5. 清空购物车
        shoppingCartMapper.deleteByUserId(userId);

        return OrderSubmitVO.builder()
                .id(orders.getId())
                .orderNumber(orders.getNumber())
                .orderAmount(orders.getAmount())
                .orderTime(orders.getOrderTime())
                .build();
    }

    private String buildAddress(AddressBook addressBook) {
        StringBuilder sb = new StringBuilder();
        if (addressBook.getProvinceName() != null) sb.append(addressBook.getProvinceName());
        if (addressBook.getCityName() != null) sb.append(addressBook.getCityName());
        if (addressBook.getDistrictName() != null) sb.append(addressBook.getDistrictName());
        if (addressBook.getDetail() != null) sb.append(addressBook.getDetail());
        return sb.toString();
    }

    /**
     * 模拟支付：真实项目要调微信统一下单，离线直接标记支付成功
     */
    @Override
    @Transactional
    public OrderPaymentVO payment(OrdersPaymentDTO ordersPaymentDTO) {
        Long userId = BaseContext.getCurrentId();
        Orders ordersDB = orderMapper.getByNumber(ordersPaymentDTO.getOrderNumber());

        // 订单必须存在，而且是自己那一单（防止拿别人订单号"代付"）
        if (ordersDB == null || !ordersDB.getUserId().equals(userId)) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        if (!Orders.PENDING_PAYMENT.equals(ordersDB.getStatus())) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }

        Orders orders = new Orders();
        orders.setId(ordersDB.getId());
        orders.setStatus(Orders.TO_BE_CONFIRMED);
        orders.setPayStatus(Orders.PAID);
        orders.setCheckoutTime(LocalDateTime.now());
        orderMapper.update(orders);

        OrderPaymentVO vo = new OrderPaymentVO();
        vo.setNonceStr(UUID.randomUUID().toString().replace("-", ""));
        vo.setPaySign("MOCK_PAY_SUCCESS");
        vo.setTimeStamp(String.valueOf(System.currentTimeMillis() / 1000));
        vo.setSignType("RSA");
        vo.setPackageStr("prepay_id=mock-" + ordersDB.getNumber());
        return vo;
    }

    @Override
    public PageResult pageQueryUser(int page, int pageSize, Integer status) {
        PageHelper.startPage(page, pageSize);
        OrdersPageQueryDTO dto = new OrdersPageQueryDTO();
        dto.setUserId(BaseContext.getCurrentId());
        dto.setStatus(status);

        List<Orders> ordersList = orderMapper.pageQuery(dto);
        Page<Orders> p = (Page<Orders>) ordersList;
        List<OrderVO> voList = ordersList.stream().map(this::toOrderVO).collect(Collectors.toList());
        return new PageResult(p.getTotal(), voList);
    }

    private OrderVO toOrderVO(Orders orders) {
        OrderVO orderVO = new OrderVO();
        BeanUtils.copyProperties(orders, orderVO);
        List<OrderDetail> details = orderDetailMapper.getByOrderId(orders.getId());
        orderVO.setOrderDetailList(details);
        orderVO.setOrderDishes(buildOrderDishes(details));
        return orderVO;
    }

    private String buildOrderDishes(List<OrderDetail> details) {
        if (details == null) {
            return "";
        }
        return details.stream()
                .map(d -> d.getName() + "*" + d.getNumber())
                .collect(Collectors.joining(";"));
    }

    @Override
    public OrderVO detail(Long id) {
        Orders orders = orderMapper.getById(id);
        if (orders == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        return toOrderVO(orders);
    }

    @Override
    public void cancel(Long id) {
        Orders orders = orderMapper.getById(id);
        if (orders == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }
        // 已接单之后不允许用户自己取消
        if (orders.getStatus() > Orders.TO_BE_CONFIRMED) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }

        Orders update = new Orders();
        update.setId(id);
        update.setStatus(Orders.CANCELLED);
        update.setCancelReason("用户取消");
        update.setCancelTime(LocalDateTime.now());
        orderMapper.update(update);
    }

    /**
     * 再来一单：把历史订单的明细塞回购物车
     */
    @Override
    @Transactional
    public void repetition(Long id) {
        Long userId = BaseContext.getCurrentId();
        List<OrderDetail> details = orderDetailMapper.getByOrderId(id);

        shoppingCartMapper.deleteByUserId(userId);
        for (OrderDetail detail : details) {
            ShoppingCart cart = new ShoppingCart();
            BeanUtils.copyProperties(detail, cart);
            cart.setId(null);
            cart.setUserId(userId);
            cart.setCreateTime(LocalDateTime.now());
            shoppingCartMapper.insert(cart);
        }
    }
}
```

> 注意 `payment` 里少了一段"通知管理端有新订单"，那是 12 课的 WebSocket，现在先不加，12 课会回来补。

---

## 6. `sky-server`：`OrderController`（用户端）

```java
package com.sky.controller.user;

import com.sky.dto.OrdersPaymentDTO;
import com.sky.dto.OrdersSubmitDTO;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.OrderService;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.vo.OrderVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController("userOrderController")
@RequestMapping("/user/order")
@Slf4j
@RequiredArgsConstructor
public class OrderController {

    private final OrderService orderService;

    @PostMapping("/submit")
    public Result<OrderSubmitVO> submit(@RequestBody OrdersSubmitDTO ordersSubmitDTO) {
        log.info("用户下单：{}", ordersSubmitDTO);
        return Result.success(orderService.submit(ordersSubmitDTO));
    }

    @PutMapping("/payment")
    public Result<OrderPaymentVO> payment(@RequestBody OrdersPaymentDTO ordersPaymentDTO) {
        log.info("订单支付：{}", ordersPaymentDTO.getOrderNumber());
        return Result.success(orderService.payment(ordersPaymentDTO));
    }

    @GetMapping("/historyOrders")
    public Result<PageResult> historyOrders(int page, int pageSize, Integer status) {
        return Result.success(orderService.pageQueryUser(page, pageSize, status));
    }

    @GetMapping("/orderDetail/{id}")
    public Result<OrderVO> orderDetail(@PathVariable Long id) {
        return Result.success(orderService.detail(id));
    }

    @PutMapping("/cancel/{id}")
    public Result<String> cancel(@PathVariable Long id) {
        orderService.cancel(id);
        return Result.success();
    }

    @PostMapping("/repetition/{id}")
    public Result<String> repetition(@PathVariable Long id) {
        orderService.repetition(id);
        return Result.success();
    }
}
```

---

## 7. 构建 + 启动 + 验证

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

```powershell
$login = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/user/login" `
    -ContentType 'application/json' -Body '{"code":"test123"}'
$userToken = $login.data.token
```

### 7.1 加购两样东西

```powershell
$body = '{"dishId":3,"dishFlavor":"微辣"}'
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/shoppingCart/add" -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body

$body = '{"setmealId":1}'
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/shoppingCart/add" -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
```

### 7.2 下单

```powershell
$body = @{
    addressBookId = 1
    payMethod = 1
    remark = '少辣'
    estimatedDeliveryTime = '2026-12-10 20:00:00'
    deliveryStatus = 1
    tablewareNumber = 2
    tablewareStatus = 0
    packAmount = 2
    amount = 45.00
} | ConvertTo-Json

Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/order/submit" `
    -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
```

**期望结果**：

```text
id orderNumber     orderAmount orderTime
-- ---------       ----------- ---------
 1 1765345000123          45.00 2026-12-10 19:10
```

**查库**：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id,number,status,pay_status,amount,consignee,address from orders; select order_id,name,number,amount from order_detail;"
```

`orders` 里 `status=1`（待付款）、`pay_status=0`；`order_detail` 有两条，`order_id` 对上。

**再看购物车**：`/user/shoppingCart/list` 应该返回空——下单时清空了。

### 7.3 支付

```powershell
$body = @{ orderNumber = '上一步返回的 orderNumber'; payMethod = 1 } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/user/order/payment" `
    -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
```

**期望结果**：返回一串模拟支付参数（`paySign: MOCK_PAY_SUCCESS`）。

**查库**：`status` 变 2、`pay_status` 变 1、`checkout_time` 有值。

### 7.4 订单历史

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/user/order/historyOrders?page=1&pageSize=10" -Headers @{ authentication = $userToken }
```

**期望结果**：`total=1`，每条有 `orderDishes`（如 `宫保鸡丁*1;双人套餐*1`）和 `orderDetailList`。

### 7.5 订单详情

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/user/order/orderDetail/1" -Headers @{ authentication = $userToken }
```

### 7.6 取消（此时状态已是"待接单"，还能取消）

```powershell
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/user/order/cancel/1" -Headers @{ authentication = $userToken }
```

**期望结果**：`code=1`，查库 `status=6`、`cancel_reason=用户取消`。

### 7.7 再来一单

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/order/repetition/1" -Headers @{ authentication = $userToken }
```

**期望结果**：购物车里重新出现那两样东西。

### 7.8 空购物车下单 → 应该被拒

先清空：

```powershell
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/user/shoppingCart/clean" -Headers @{ authentication = $userToken }
```

再提交上面的下单请求。

**期望结果**：`{"code":0,"msg":"购物车数据为空，不能下单"}`。

---

## 8. 卡住了看这里

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| 下单报 `用户地址为空` | `addressBookId` 不存在或不是自己的 | 先在 10 课建地址 |
| 下单 500 | `amount` 没传（列是 NOT NULL） | 前端要传总金额 |
| `order_detail` 为空 | 购物车为空但没抛错，或明细没插 | 检查第 2 步校验与 `insertBatch` |
| 支付报 `订单状态错误` | 订单已是待接单，重复支付 | 正常保护，别重复点 |
| 支付报 `订单不存在` | 订单号打错，或不是本人订单 | 用返回的 `orderNumber` |
| 时间字段是数组 | 日期格式转换器没生效 | 05 课 `extendMessageConverters` |
| `historyOrders` 报 400 | `page`、`pageSize` 没传 | 两个必填 |
| 取消后状态没变 | 用了 `GET` 调 `@PutMapping` | PowerShell 用 `-Method Put` |
| 再来一单后购物车多出重复项 | 没先 `deleteByUserId` | 方法里先清空再塞 |

---

## 9. 本课交付清单

- [ ] `orders`、`order_detail` 表
- [ ] pojo 八个类（2 实体 + 3 DTO + 3 VO）
- [ ] `OrderMapper` 六个方法、`OrderDetailMapper` 两个方法
- [ ] 三个订单相关异常 + 四条常量
- [ ] `OrderService` + 实现，`submit`/`payment`/`repetition` 有 `@Transactional`
- [ ] 用户端 6 个接口
- [ ] 下单成功、购物车被清空、支付改状态、取消改状态、再来一单能回填

---

## 10. 下一课

12 做管理端订单管理：条件搜索、四个状态数量统计、接单、拒单、取消、派送、完成，以及 WebSocket 来单提醒（11 课欠的那句补回来）。
