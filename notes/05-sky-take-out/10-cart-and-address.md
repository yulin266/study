# 第 10 课：购物车与地址簿（手把手）

> 用户点菜加购、改数量、清空；下单前要选地址。这两块都是 `/user/**` 接口，必须带用户 token。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：加购同一道菜两次，购物车里是 1 条记录、`number = 2`；地址簿能新增、能设默认（旧的默认自动取消）。

---

## 0. 开课前

1. 09 课全部打勾（用户 token 能访问 `/user/**`）。
2. 后端已 `Ctrl + C` 停。

---

## 1. 建两张表

新建 `database\06-cart-address.sql`：

```sql
USE `sky_take_out_rebuild`;

DROP TABLE IF EXISTS `shopping_cart`;

CREATE TABLE `shopping_cart`
(
    `id`          bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        varchar(32)    DEFAULT NULL COMMENT '商品名称',
    `image`       varchar(255)   DEFAULT NULL COMMENT '图片',
    `user_id`     bigint         NOT NULL COMMENT '用户id',
    `dish_id`     bigint         DEFAULT NULL COMMENT '菜品id',
    `setmeal_id`  bigint         DEFAULT NULL COMMENT '套餐id',
    `dish_flavor` varchar(50)    DEFAULT NULL COMMENT '口味',
    `number`      int            NOT NULL DEFAULT '1' COMMENT '数量',
    `amount`      decimal(10, 2) NOT NULL COMMENT '金额',
    `create_time` datetime       DEFAULT NULL COMMENT '创建时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '购物车';

DROP TABLE IF EXISTS `address_book`;

CREATE TABLE `address_book`
(
    `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`       bigint       NOT NULL COMMENT '用户id',
    `consignee`     varchar(50)  DEFAULT NULL COMMENT '收货人',
    `sex`           varchar(2)   DEFAULT NULL COMMENT '性别',
    `phone`         varchar(11)  NOT NULL COMMENT '手机号',
    `province_code` varchar(12)  DEFAULT NULL COMMENT '省级区划编号',
    `province_name` varchar(32)  DEFAULT NULL COMMENT '省级名称',
    `city_code`     varchar(12)  DEFAULT NULL COMMENT '市级区划编号',
    `city_name`     varchar(32)  DEFAULT NULL COMMENT '市级名称',
    `district_code` varchar(12)  DEFAULT NULL COMMENT '区级区划编号',
    `district_name` varchar(32)  DEFAULT NULL COMMENT '区级名称',
    `detail`        varchar(200) DEFAULT NULL COMMENT '详细地址',
    `label`         varchar(100) DEFAULT NULL COMMENT '标签',
    `is_default`    tinyint(2)   NOT NULL DEFAULT '0' COMMENT '默认地址 0否 1是',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '地址簿';
```

执行：

```powershell
mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source D:/study-demo/sky-take-out-rebuild/database/06-cart-address.sql"
```

---

## 2. `sky-pojo`：`ShoppingCart`、`ShoppingCartDTO`、`AddressBook`

### 2.1 `ShoppingCart`（com.sky.entity）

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
public class ShoppingCart implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String name;

    private Long userId;

    // 菜品和套餐只会有一个不为空
    private Long dishId;

    private Long setmealId;

    // 口味，如 "微辣"
    private String dishFlavor;

    private Integer number;

    private BigDecimal amount;

    private String image;

    private LocalDateTime createTime;
}
```

### 2.2 `ShoppingCartDTO`（com.sky.dto）

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class ShoppingCartDTO implements Serializable {

    private Long dishId;

    private Long setmealId;

    private String dishFlavor;
}
```

### 2.3 `AddressBook`（com.sky.entity）

```java
package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AddressBook implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long userId;

    private String consignee;

    private String phone;

    private String sex;

    private String provinceCode;

    private String provinceName;

    private String cityCode;

    private String cityName;

    private String districtCode;

    private String districtName;

    private String detail;

    private String label;

    // 0 否 1 是
    private Integer isDefault;
}
```

---

## 3. `sky-server`：`ShoppingCartMapper`

```java
package com.sky.mapper;

import com.sky.entity.ShoppingCart;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface ShoppingCartMapper {

    /**
     * 条件查询：传什么查什么，不传的字段不过滤
     */
    @Select("<script>select * from shopping_cart where user_id = #{userId}" +
            "<if test=\"dishId != null\"> and dish_id = #{dishId}</if>" +
            "<if test=\"setmealId != null\"> and setmeal_id = #{setmealId}</if>" +
            "<if test=\"dishFlavor != null\"> and dish_flavor = #{dishFlavor}</if>" +
            "</script>")
    List<ShoppingCart> list(ShoppingCart shoppingCart);

    @Insert("insert into shopping_cart (name, image, user_id, dish_id, setmeal_id, dish_flavor, number, amount, create_time) " +
            "values (#{name}, #{image}, #{userId}, #{dishId}, #{setmealId}, #{dishFlavor}, #{number}, #{amount}, #{createTime})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(ShoppingCart shoppingCart);

    @Update("update shopping_cart set number = #{number} where id = #{id}")
    void updateNumberById(ShoppingCart shoppingCart);

    @Delete("delete from shopping_cart where user_id = #{userId}")
    void deleteByUserId(Long userId);

    @Select("select * from shopping_cart where id = #{id}")
    ShoppingCart getById(Long id);

    @Delete("delete from shopping_cart where id = #{id}")
    void deleteById(Long id);
}
```

---

## 4. `sky-server`：购物车 Service

### 4.1 接口 `ShoppingCartService`

```java
package com.sky.service;

import com.sky.dto.ShoppingCartDTO;
import com.sky.entity.ShoppingCart;

import java.util.List;

public interface ShoppingCartService {

    void add(ShoppingCartDTO shoppingCartDTO);

    List<ShoppingCart> list();

    void sub(ShoppingCartDTO shoppingCartDTO);

    void clean();
}
```

### 4.2 实现 `ShoppingCartServiceImpl`

```java
package com.sky.service.impl;

import com.sky.context.BaseContext;
import com.sky.dto.ShoppingCartDTO;
import com.sky.entity.Dish;
import com.sky.entity.Setmeal;
import com.sky.entity.ShoppingCart;
import com.sky.mapper.DishMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.mapper.ShoppingCartMapper;
import com.sky.service.ShoppingCartService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class ShoppingCartServiceImpl implements ShoppingCartService {

    private final ShoppingCartMapper shoppingCartMapper;
    private final DishMapper dishMapper;
    private final SetmealMapper setmealMapper;

    @Override
    public void add(ShoppingCartDTO shoppingCartDTO) {
        Long userId = BaseContext.getCurrentId();

        ShoppingCart shoppingCart = new ShoppingCart();
        BeanUtils.copyProperties(shoppingCartDTO, shoppingCart);
        shoppingCart.setUserId(userId);

        // 1. 先查同款（同菜/套餐 + 同口味）是否已在购物车
        List<ShoppingCart> list = shoppingCartMapper.list(shoppingCart);
        if (list != null && !list.isEmpty()) {
            ShoppingCart cart = list.get(0);
            cart.setNumber(cart.getNumber() + 1);
            shoppingCartMapper.updateNumberById(cart);
            return;
        }

        // 2. 不在购物车，才去查菜品/套餐，拿名字、图片、单价
        Long dishId = shoppingCartDTO.getDishId();
        if (dishId != null) {
            Dish dish = dishMapper.getById(dishId);
            shoppingCart.setName(dish.getName());
            shoppingCart.setImage(dish.getImage());
            shoppingCart.setAmount(dish.getPrice());
        } else {
            Setmeal setmeal = setmealMapper.getById(shoppingCartDTO.getSetmealId());
            shoppingCart.setName(setmeal.getName());
            shoppingCart.setImage(setmeal.getImage());
            shoppingCart.setAmount(setmeal.getPrice());
        }

        shoppingCart.setNumber(1);
        shoppingCart.setCreateTime(LocalDateTime.now());
        shoppingCartMapper.insert(shoppingCart);
    }

    @Override
    public List<ShoppingCart> list() {
        ShoppingCart query = ShoppingCart.builder()
                .userId(BaseContext.getCurrentId())
                .build();
        return shoppingCartMapper.list(query);
    }

    @Override
    public void sub(ShoppingCartDTO shoppingCartDTO) {
        ShoppingCart query = new ShoppingCart();
        BeanUtils.copyProperties(shoppingCartDTO, query);
        query.setUserId(BaseContext.getCurrentId());

        List<ShoppingCart> list = shoppingCartMapper.list(query);
        if (list == null || list.isEmpty()) {
            return;
        }

        ShoppingCart cart = list.get(0);
        // 数量已经是 1，再减就整条删掉
        if (cart.getNumber() == 1) {
            shoppingCartMapper.deleteById(cart.getId());
        } else {
            cart.setNumber(cart.getNumber() - 1);
            shoppingCartMapper.updateNumberById(cart);
        }
    }

    @Override
    public void clean() {
        shoppingCartMapper.deleteByUserId(BaseContext.getCurrentId());
    }
}
```

**一个关键设计**：`ShoppinCartDTO` 里 `dishId`、`setmealId` 只会有一个有值。用"哪个不为空"判断是菜品还是套餐，不要写成 `if (dishId == null) 报错`。

---

## 5. `sky-server`：`ShoppingCartController`

```java
package com.sky.controller.user;

import com.sky.dto.ShoppingCartDTO;
import com.sky.entity.ShoppingCart;
import com.sky.result.Result;
import com.sky.service.ShoppingCartService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/user/shoppingCart")
@RequiredArgsConstructor
public class ShoppingCartController {

    private final ShoppingCartService shoppingCartService;

    @PostMapping("/add")
    public Result<String> add(@RequestBody ShoppingCartDTO shoppingCartDTO) {
        shoppingCartService.add(shoppingCartDTO);
        return Result.success();
    }

    @GetMapping("/list")
    public Result<List<ShoppingCart>> list() {
        return Result.success(shoppingCartService.list());
    }

    @PostMapping("/sub")
    public Result<String> sub(@RequestBody ShoppingCartDTO shoppingCartDTO) {
        shoppingCartService.sub(shoppingCartDTO);
        return Result.success();
    }

    @DeleteMapping("/clean")
    public Result<String> clean() {
        shoppingCartService.clean();
        return Result.success();
    }
}
```

---

## 6. `sky-server`：地址簿 Mapper / Service / Controller

### 6.1 `AddressBookMapper`

```java
package com.sky.mapper;

import com.sky.entity.AddressBook;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface AddressBookMapper {

    @Select("select * from address_book where user_id = #{userId} order by is_default desc, id desc")
    List<AddressBook> listByUserId(Long userId);

    @Insert("insert into address_book (user_id, consignee, phone, sex, province_code, province_name, city_code, city_name, " +
            "district_code, district_name, detail, label, is_default) " +
            "values (#{userId}, #{consignee}, #{phone}, #{sex}, #{provinceCode}, #{provinceName}, #{cityCode}, #{cityName}, " +
            "#{districtCode}, #{districtName}, #{detail}, #{label}, #{isDefault})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(AddressBook addressBook);

    @Select("select * from address_book where id = #{id}")
    AddressBook getById(Long id);

    @Update("<script>update address_book <set>" +
            "<if test=\"consignee != null\">consignee = #{consignee},</if>" +
            "<if test=\"phone != null\">phone = #{phone},</if>" +
            "<if test=\"sex != null\">sex = #{sex},</if>" +
            "<if test=\"provinceCode != null\">province_code = #{provinceCode},</if>" +
            "<if test=\"provinceName != null\">province_name = #{provinceName},</if>" +
            "<if test=\"cityCode != null\">city_code = #{cityCode},</if>" +
            "<if test=\"cityName != null\">city_name = #{cityName},</if>" +
            "<if test=\"districtCode != null\">district_code = #{districtCode},</if>" +
            "<if test=\"districtName != null\">district_name = #{districtName},</if>" +
            "<if test=\"detail != null\">detail = #{detail},</if>" +
            "<if test=\"label != null\">label = #{label},</if>" +
            "<if test=\"isDefault != null\">is_default = #{isDefault},</if>" +
            "id = #{id}" +
            "</set> where id = #{id}</script>")
    void update(AddressBook addressBook);

    @Delete("delete from address_book where id = #{id}")
    void deleteById(Long id);

    @Select("select * from address_book where user_id = #{userId} and is_default = 1 limit 1")
    AddressBook getDefaultByUserId(Long userId);

    @Update("update address_book set is_default = 0 where user_id = #{userId}")
    void updateIsDefaultToZeroByUserId(Long userId);
}
```

> `id = #{id}` 那句看起来多余，作用是"保证 `<set>` 里永远至少有一项"，避免某个字段都没传时生成 `update address_book set where ...` 这种非法 SQL。保留它。

### 6.2 `AddressBookService` + 实现

```java
package com.sky.service;

import com.sky.entity.AddressBook;

import java.util.List;

public interface AddressBookService {

    List<AddressBook> list();

    void save(AddressBook addressBook);

    AddressBook getById(Long id);

    void update(AddressBook addressBook);

    void deleteById(Long id);

    AddressBook getDefault();
}
```

```java
package com.sky.service.impl;

import com.sky.context.BaseContext;
import com.sky.entity.AddressBook;
import com.sky.mapper.AddressBookMapper;
import com.sky.service.AddressBookService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class AddressBookServiceImpl implements AddressBookService {

    private final AddressBookMapper addressBookMapper;

    @Override
    public List<AddressBook> list() {
        return addressBookMapper.listByUserId(BaseContext.getCurrentId());
    }

    @Override
    @Transactional
    public void save(AddressBook addressBook) {
        Long userId = BaseContext.getCurrentId();
        addressBook.setUserId(userId);

        // 设成默认地址前，先把旧的默认全清掉
        if (addressBook.getIsDefault() != null && addressBook.getIsDefault() == 1) {
            addressBookMapper.updateIsDefaultToZeroByUserId(userId);
        }
        addressBookMapper.insert(addressBook);
    }

    @Override
    public AddressBook getById(Long id) {
        return addressBookMapper.getById(id);
    }

    @Override
    @Transactional
    public void update(AddressBook addressBook) {
        if (addressBook.getIsDefault() != null && addressBook.getIsDefault() == 1) {
            addressBookMapper.updateIsDefaultToZeroByUserId(BaseContext.getCurrentId());
        }
        addressBookMapper.update(addressBook);
    }

    @Override
    public void deleteById(Long id) {
        addressBookMapper.deleteById(id);
    }

    @Override
    public AddressBook getDefault() {
        return addressBookMapper.getDefaultByUserId(BaseContext.getCurrentId());
    }
}
```

**为什么"先清零再插入"要用事务**：两步中间失败，会出现"一个默认都没有"或"两个都是默认"，前端选地址直接错乱。

### 6.3 `AddressBookController`

```java
package com.sky.controller.user;

import com.sky.entity.AddressBook;
import com.sky.result.Result;
import com.sky.service.AddressBookService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/user/addressBook")
@RequiredArgsConstructor
public class AddressBookController {

    private final AddressBookService addressBookService;

    @PostMapping
    public Result<String> save(@RequestBody AddressBook addressBook) {
        addressBookService.save(addressBook);
        return Result.success();
    }

    @GetMapping("/list")
    public Result<List<AddressBook>> list() {
        return Result.success(addressBookService.list());
    }

    @GetMapping("/default")
    public Result<AddressBook> getDefault() {
        return Result.success(addressBookService.getDefault());
    }

    @GetMapping("/{id}")
    public Result<AddressBook> getById(@PathVariable Long id) {
        return Result.success(addressBookService.getById(id));
    }

    @PutMapping
    public Result<String> update(@RequestBody AddressBook addressBook) {
        addressBookService.update(addressBook);
        return Result.success();
    }

    @DeleteMapping
    public Result<String> deleteById(Long id) {
        addressBookService.deleteById(id);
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

先拿用户 token：

```powershell
$login = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/user/login" `
    -ContentType 'application/json' -Body '{"code":"test123"}'
$userToken = $login.data.token
```

### 7.1 加购同一道菜两次

```powershell
$body = '{"dishId":3,"dishFlavor":"微辣"}'
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/shoppingCart/add" `
    -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/shoppingCart/add" `
    -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
```

**期望结果**：两次都 `code = 1`。查购物车：

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/user/shoppingCart/list" -Headers @{ authentication = $userToken }
```

**期望结果**：只有 1 条记录，`number = 2`，`name` 是菜品名。

### 7.2 减数量

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/shoppingCart/sub" `
    -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
```

`number` 变成 1；再减一次，整条记录消失（`list` 返回空）。

### 7.3 加购套餐

```powershell
$body = '{"setmealId":2}'
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/shoppingCart/add" `
    -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
```

**期望结果**：购物车多一条，`setmealId = 2`、`dishId` 为空。

### 7.4 清空

```powershell
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/user/shoppingCart/clean" -Headers @{ authentication = $userToken }
```

**期望结果**：`list` 返回空数组。

### 7.5 新增两个地址，第二个设为默认

```powershell
$body = @{ consignee='张三'; phone='13800000001'; sex='1'; provinceName='江苏省'; cityName='常州市'; districtName='武进区'; detail='大学城 1 号'; label='公司'; isDefault=0 } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/addressBook" `
    -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body

$body = @{ consignee='李四'; phone='13800000002'; sex='0'; provinceName='江苏省'; cityName='常州市'; districtName='钟楼区'; detail='吾悦广场 2 号'; label='家'; isDefault=1 } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/user/addressBook" `
    -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
```

**查默认地址**：

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/user/addressBook/default" -Headers @{ authentication = $userToken }
```

**期望结果**：返回李四那条。

**查列表**：默认地址排在第一（SQL 里 `order by is_default desc`）。

### 7.6 把张三改成默认

```powershell
$body = @{ id=1; isDefault=1 } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/user/addressBook" `
    -Headers @{ authentication = $userToken } -ContentType 'application/json' -Body $body
```

**期望结果**：`code = 1`，再查默认，返回张三；李四的 `isDefault` 变成 0。

---

## 8. 卡住了看这里

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| 所有接口 401 | 没带 `authentication` 头 | 用户端头名是 `authentication` |
| 加购报 `NullPointerException` | `dishId` 传了但菜品不存在 | 先确认菜品 id 存在 |
| 加购数量不叠加、出现多条 | `list` 条件没带 `dishFlavor` | 口味不同应算不同条目，检查 SQL |
| 减数量报错 | `cart.getNumber()` 是 null | 库里 `number` 必须有默认值 1 |
| 默认地址出现两个 | 忘了 `updateIsDefaultToZeroByUserId` | 补上，并加 `@Transactional` |
| 地址新增 400 | `phone` 是 NOT NULL，没传 | 必填字段要传 |
| 列表顺序不对 | SQL 没写 `order by is_default desc` | 补上 |
| 清空后再加购还是旧数据 | 用了错误的 token（两个用户） | 检查 token 对应用户 |

---

## 9. 本课交付清单

- [ ] `shopping_cart`、`address_book` 两张表
- [ ] `ShoppingCart`、`ShoppingCartDTO`、`AddressBook`
- [ ] 购物车 Mapper / Service / Controller（加购、列表、减、清空）
- [ ] 地址簿 Mapper / Service / Controller（增删改查 + 默认）
- [ ] 加购两次变 `number=2`
- [ ] 减到 0 自动删除
- [ ] 设新默认时旧默认自动清零

---

## 10. 下一课

11 做下单与支付：`orders`、`order_detail` 两张表，提交订单（校验地址和购物车、算金额、写两张表、清空购物车），以及模拟支付回调改订单状态。
