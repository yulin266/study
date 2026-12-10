# 第 08 课：套餐管理（手把手）

> 套餐 = 多个菜品 + 份数。所以又是两张表，还要额外管一条规则：**套餐里只要有停售的菜品，这个套餐不许启售**。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：新增套餐能带 3 个菜品和份数；套餐里有一道停售菜品时启售失败；套餐起售中删不掉；顺便把 06、07 课欠的"删除前校验"补上。

---

## 0. 开课前

1. 07 课全部打勾。
2. 后端已 `Ctrl + C` 停。

---

## 1. 建 `setmeal`、`setmeal_dish` 表

新建 `database\04-setmeal.sql`：

```sql
USE `sky_take_out_rebuild`;

DROP TABLE IF EXISTS `setmeal`;

CREATE TABLE `setmeal`
(
    `id`          bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `category_id` bigint         NOT NULL COMMENT '菜品分类id',
    `name`        varchar(32)    NOT NULL COMMENT '套餐名称',
    `price`       decimal(10, 2) NOT NULL COMMENT '套餐价格',
    `status`      int            DEFAULT '1' COMMENT '售卖状态 0:停售 1:起售',
    `description` varchar(255)   DEFAULT NULL COMMENT '描述信息',
    `image`       varchar(255)   DEFAULT NULL COMMENT '图片',
    `create_time` datetime       DEFAULT NULL COMMENT '创建时间',
    `update_time` datetime       DEFAULT NULL COMMENT '更新时间',
    `create_user` bigint         DEFAULT NULL COMMENT '创建人',
    `update_user` bigint         DEFAULT NULL COMMENT '修改人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `idx_setmeal_name` (`name`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '套餐';

DROP TABLE IF EXISTS `setmeal_dish`;

CREATE TABLE `setmeal_dish`
(
    `id`         bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `setmeal_id` bigint         DEFAULT NULL COMMENT '套餐id',
    `dish_id`    bigint         DEFAULT NULL COMMENT '菜品id',
    `name`       varchar(32)    DEFAULT NULL COMMENT '菜品名称（冗余字段）',
    `price`      decimal(10, 2) DEFAULT NULL COMMENT '菜品单价（冗余字段）',
    `copies`     int            DEFAULT NULL COMMENT '菜品份数',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '套餐菜品关系';
```

执行：

```powershell
mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source D:/study-demo/sky-take-out-rebuild/database/04-setmeal.sql"
```

> 为什么 `setmeal_dish` 里要冗余存 `name`、`price`：套餐详情页要显示"菜品名 + 份数"，加冗余能少一次 join；价格是**下单那一刻**的价，菜品后来涨价不能影响已配好的套餐。

---

## 2. `sky-pojo`：实体、DTO、VO

### 2.1 `Setmeal`、`SetmealDish`（com.sky.entity）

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
public class Setmeal implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long categoryId;

    private String name;

    private BigDecimal price;

    // 0 停售 1 起售
    private Integer status;

    private String description;

    private String image;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;
}
```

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
public class SetmealDish implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long setmealId;

    private Long dishId;

    // 冗余：菜品名
    private String name;

    // 冗余：菜品原价
    private BigDecimal price;

    // 份数
    private Integer copies;
}
```

### 2.2 `SetmealDTO`、`SetmealPageQueryDTO`（com.sky.dto）

```java
package com.sky.dto;

import com.sky.entity.SetmealDish;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
public class SetmealDTO implements Serializable {

    private Long id;

    private Long categoryId;

    private String name;

    private BigDecimal price;

    private Integer status;

    private String description;

    private String image;

    // 套餐里选了哪些菜、各几份
    private List<SetmealDish> setmealDishes = new ArrayList<>();
}
```

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class SetmealPageQueryDTO implements Serializable {

    private int page;

    private int pageSize;

    private String name;

    private Integer categoryId;

    private Integer status;
}
```

### 2.3 `SetmealVO`、`DishItemVO`（com.sky.vo）

```java
package com.sky.vo;

import com.sky.entity.SetmealDish;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SetmealVO implements Serializable {

    private Long id;

    private Long categoryId;

    private String name;

    private BigDecimal price;

    private Integer status;

    private String description;

    private String image;

    private LocalDateTime updateTime;

    // join 出来的分类名
    private String categoryName;

    private List<SetmealDish> setmealDishes = new ArrayList<>();
}
```

```java
package com.sky.vo;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 用户端套餐详情里的一道菜
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DishItemVO implements Serializable {

    private String name;

    private String image;

    private String description;

    // 份数
    private Integer copies;
}
```

---

## 3. `sky-server`：两个 Mapper

### 3.1 `SetmealMapper`（com.sky.mapper）

```java
package com.sky.mapper;

import com.sky.annotation.AutoFill;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.entity.Setmeal;
import com.sky.enumeration.OperationType;
import com.sky.vo.DishItemVO;
import com.sky.vo.SetmealVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface SetmealMapper {

    @AutoFill(OperationType.INSERT)
    @Insert("insert into setmeal (category_id, name, price, status, description, image, create_time, update_time, create_user, update_user) " +
            "values (#{categoryId}, #{name}, #{price}, #{status}, #{description}, #{image}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Setmeal setmeal);

    @Select("<script>select s.*, c.name as category_name from setmeal s left join category c on s.category_id = c.id " +
            "<where>" +
            "<if test=\"name != null and name != ''\"> and s.name like concat('%', #{name}, '%')</if>" +
            "<if test=\"categoryId != null\"> and s.category_id = #{categoryId}</if>" +
            "<if test=\"status != null\"> and s.status = #{status}</if>" +
            "</where> order by s.create_time desc</script>")
    List<SetmealVO> pageQuery(SetmealPageQueryDTO setmealPageQueryDTO);

    @Select("select * from setmeal where id = #{id}")
    Setmeal getById(Long id);

    @AutoFill(OperationType.UPDATE)
    @Update("<script>update setmeal <set>" +
            "<if test=\"categoryId != null\">category_id = #{categoryId},</if>" +
            "<if test=\"name != null\">name = #{name},</if>" +
            "<if test=\"price != null\">price = #{price},</if>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "<if test=\"description != null\">description = #{description},</if>" +
            "<if test=\"image != null\">image = #{image},</if>" +
            "update_time = #{updateTime}, update_user = #{updateUser}" +
            "</set> where id = #{id}</script>")
    void update(Setmeal setmeal);

    @Delete("<script>delete from setmeal where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    void deleteByIds(@Param("ids") List<Long> ids);

    @Select("<script>select * from setmeal " +
            "<where>" +
            "<if test=\"categoryId != null\"> and category_id = #{categoryId}</if>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "</where> order by create_time desc</script>")
    List<Setmeal> list(Setmeal setmeal);

    @Select("select count(*) from setmeal where category_id = #{categoryId}")
    Integer countByCategoryId(Long categoryId);

    @Select("select d.name, d.image, d.description, sd.copies from setmeal_dish sd " +
            "left join dish d on sd.dish_id = d.id where sd.setmeal_id = #{setmealId}")
    List<DishItemVO> getDishItemBySetmealId(Long setmealId);
}
```

### 3.2 `SetmealDishMapper`（com.sky.mapper）

```java
package com.sky.mapper;

import com.sky.entity.SetmealDish;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SetmealDishMapper {

    @Insert("<script>insert into setmeal_dish (setmeal_id, dish_id, name, price, copies) values " +
            "<foreach collection='setmealDishes' item='sd' separator=','>(#{sd.setmealId}, #{sd.dishId}, #{sd.name}, #{sd.price}, #{sd.copies})</foreach></script>")
    void insertBatch(@Param("setmealDishes") List<SetmealDish> setmealDishes);

    @Select("select * from setmeal_dish where setmeal_id = #{setmealId}")
    List<SetmealDish> getBySetmealId(Long setmealId);

    @Delete("<script>delete from setmeal_dish where setmeal_id in " +
            "<foreach collection='setmealIds' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    void deleteBySetmealIds(@Param("setmealIds") List<Long> setmealIds);

    /**
     * 这些菜品被多少个套餐引用（07 课删除校验要用）
     */
    @Select("<script>select count(*) from setmeal_dish where dish_id in " +
            "<foreach collection='dishIds' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    Integer countByDishIds(@Param("dishIds") List<Long> dishIds);
}
```

---

## 4. `sky-server`：Service

### 4.1 接口 `SetmealService`

```java
package com.sky.service;

import com.sky.dto.SetmealDTO;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.entity.Setmeal;
import com.sky.result.PageResult;
import com.sky.vo.DishItemVO;
import com.sky.vo.SetmealVO;

import java.util.List;

public interface SetmealService {

    void saveWithDish(SetmealDTO setmealDTO);

    PageResult pageQuery(SetmealPageQueryDTO setmealPageQueryDTO);

    SetmealVO getByIdWithDish(Long id);

    void update(SetmealDTO setmealDTO);

    void deleteBatch(List<Long> ids);

    List<Setmeal> list(Long categoryId);

    List<SetmealVO> listWithCategory(Long categoryId);

    void startOrStop(Integer status, Long id);

    List<DishItemVO> getDishItemById(Long id);
}
```

### 4.2 实现 `SetmealServiceImpl`

```java
package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.dto.SetmealDTO;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.entity.Setmeal;
import com.sky.entity.SetmealDish;
import com.sky.exception.DeletionNotAllowedException;
import com.sky.exception.SetmealEnableFailedException;
import com.sky.mapper.DishMapper;
import com.sky.mapper.SetmealDishMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.result.PageResult;
import com.sky.service.SetmealService;
import com.sky.vo.DishItemVO;
import com.sky.vo.SetmealVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class SetmealServiceImpl implements SetmealService {

    private final SetmealMapper setmealMapper;
    private final SetmealDishMapper setmealDishMapper;
    private final DishMapper dishMapper;

    @Override
    @Transactional
    public void saveWithDish(SetmealDTO setmealDTO) {
        Setmeal setmeal = new Setmeal();
        BeanUtils.copyProperties(setmealDTO, setmeal);
        setmealMapper.insert(setmeal);

        List<SetmealDish> setmealDishes = setmealDTO.getSetmealDishes();
        if (setmealDishes != null && !setmealDishes.isEmpty()) {
            setmealDishes.forEach(sd -> sd.setSetmealId(setmeal.getId()));
            setmealDishMapper.insertBatch(setmealDishes);
        }
    }

    @Override
    public PageResult pageQuery(SetmealPageQueryDTO setmealPageQueryDTO) {
        PageHelper.startPage(setmealPageQueryDTO.getPage(), setmealPageQueryDTO.getPageSize());
        List<SetmealVO> list = setmealMapper.pageQuery(setmealPageQueryDTO);
        Page<SetmealVO> page = (Page<SetmealVO>) list;
        return new PageResult(page.getTotal(), page.getResult());
    }

    @Override
    public SetmealVO getByIdWithDish(Long id) {
        Setmeal setmeal = setmealMapper.getById(id);
        List<SetmealDish> setmealDishes = setmealDishMapper.getBySetmealId(id);

        SetmealVO setmealVO = new SetmealVO();
        BeanUtils.copyProperties(setmeal, setmealVO);
        setmealVO.setSetmealDishes(setmealDishes);
        return setmealVO;
    }

    @Override
    @Transactional
    public void update(SetmealDTO setmealDTO) {
        Setmeal setmeal = new Setmeal();
        BeanUtils.copyProperties(setmealDTO, setmeal);
        setmealMapper.update(setmeal);

        // 套餐菜品先删后加
        setmealDishMapper.deleteBySetmealIds(List.of(setmealDTO.getId()));
        List<SetmealDish> setmealDishes = setmealDTO.getSetmealDishes();
        if (setmealDishes != null && !setmealDishes.isEmpty()) {
            setmealDishes.forEach(sd -> sd.setSetmealId(setmealDTO.getId()));
            setmealDishMapper.insertBatch(setmealDishes);
        }
    }

    @Override
    @Transactional
    public void deleteBatch(List<Long> ids) {
        // 起售中的套餐不能删
        for (Long id : ids) {
            Setmeal setmeal = setmealMapper.getById(id);
            if (setmeal != null && StatusConstant.ENABLE.equals(setmeal.getStatus())) {
                throw new DeletionNotAllowedException(MessageConstant.SETMEAL_ON_SALE);
            }
        }
        setmealMapper.deleteByIds(ids);
        setmealDishMapper.deleteBySetmealIds(ids);
    }

    @Override
    public List<Setmeal> list(Long categoryId) {
        Setmeal setmeal = new Setmeal();
        setmeal.setCategoryId(categoryId);
        setmeal.setStatus(StatusConstant.ENABLE);
        return setmealMapper.list(setmeal);
    }

    @Override
    public List<SetmealVO> listWithCategory(Long categoryId) {
        List<Setmeal> setmeals = list(categoryId);
        List<SetmealVO> result = new ArrayList<>();
        for (Setmeal setmeal : setmeals) {
            SetmealVO vo = new SetmealVO();
            BeanUtils.copyProperties(setmeal, vo);
            result.add(vo);
        }
        return result;
    }

    /**
     * 启售前必须检查套餐里的菜品是否都在起售
     */
    @Override
    public void startOrStop(Integer status, Long id) {
        if (StatusConstant.ENABLE.equals(status)) {
            List<SetmealDish> setmealDishes = setmealDishMapper.getBySetmealId(id);
            if (setmealDishes != null) {
                for (SetmealDish sd : setmealDishes) {
                    Dish dish = dishMapper.getById(sd.getDishId());
                    if (dish != null && StatusConstant.DISABLE.equals(dish.getStatus())) {
                        throw new SetmealEnableFailedException(MessageConstant.SETMEAL_ENABLE_FAILED);
                    }
                }
            }
        }
        Setmeal setmeal = Setmeal.builder().id(id).status(status).build();
        setmealMapper.update(setmeal);
    }

    @Override
    public List<DishItemVO> getDishItemById(Long id) {
        return setmealMapper.getDishItemBySetmealId(id);
    }
}
```

### 4.3 补常量、异常

`MessageConstant` 追加：

```java
    public static final String SETMEAL_ON_SALE = "起售中的套餐不能删除";
    public static final String SETMEAL_ENABLE_FAILED = "套餐内包含未启售菜品，无法启售";
    public static final String CATEGORY_BE_RELATED_BY_SETMEAL = "当前分类关联了套餐,不能删除";
    public static final String CATEGORY_BE_RELATED_BY_DISH = "当前分类关联了菜品,不能删除";
```

新建 `SetmealEnableFailedException`（com.sky.exception）：

```java
package com.sky.exception;

public class SetmealEnableFailedException extends BaseException {

    public SetmealEnableFailedException() {
    }

    public SetmealEnableFailedException(String msg) {
        super(msg);
    }
}
```

---

## 5. 把 06、07 课欠的删除校验补上

这两处不补，后面删分类/删菜品会留下孤儿数据。

### 5.1 分类删除校验（改 `CategoryServiceImpl`）

1. 注入两个 Mapper：

```java
    private final DishMapper dishMapper;
    private final SetmealMapper setmealMapper;
```

补 import：`com.sky.mapper.DishMapper`、`com.sky.mapper.SetmealMapper`。

2. 把 `deleteById` 改成：

```java
    @Override
    public void deleteById(Long id) {
        // 分类下有菜品，不能删
        Integer dishCount = dishMapper.countByCategoryId(id);
        if (dishCount != null && dishCount > 0) {
            throw new DeletionNotAllowedException(MessageConstant.CATEGORY_BE_RELATED_BY_DISH);
        }
        // 分类下有套餐，不能删
        Integer setmealCount = setmealMapper.countByCategoryId(id);
        if (setmealCount != null && setmealCount > 0) {
            throw new DeletionNotAllowedException(MessageConstant.CATEGORY_BE_RELATED_BY_SETMEAL);
        }
        categoryMapper.deleteById(id);
    }
```

补 import：`com.sky.exception.DeletionNotAllowedException`、`com.sky.constant.MessageConstant`。

### 5.2 菜品删除校验（改 `DishServiceImpl`）

1. 注入：

```java
    private final SetmealDishMapper setmealDishMapper;
```

补 import：`com.sky.mapper.SetmealDishMapper`。

2. 在 `deleteBatch` 的"起售中不能删"之后，加：

```java
        // 被套餐关联的菜品不能删
        Integer count = setmealDishMapper.countByDishIds(ids);
        if (count != null && count > 0) {
            throw new DeletionNotAllowedException(MessageConstant.DISH_BE_RELATED_BY_SETMEAL);
        }
```

---

## 6. Controller

### 6.1 管理端 `com.sky.controller.admin.SetmealController`

```java
package com.sky.controller.admin;

import com.sky.dto.SetmealDTO;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.entity.Setmeal;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.SetmealService;
import com.sky.vo.DishItemVO;
import com.sky.vo.SetmealVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController("adminSetmealController")
@RequestMapping("/admin/setmeal")
@Slf4j
@RequiredArgsConstructor
public class SetmealController {

    private final SetmealService setmealService;

    @PostMapping("/save")
    public Result<String> save(@RequestBody SetmealDTO setmealDTO) {
        log.info("新增套餐：{}", setmealDTO);
        setmealService.saveWithDish(setmealDTO);
        return Result.success();
    }

    @GetMapping("/page")
    public Result<PageResult> page(SetmealPageQueryDTO setmealPageQueryDTO) {
        return Result.success(setmealService.pageQuery(setmealPageQueryDTO));
    }

    @DeleteMapping
    public Result<String> delete(@RequestParam List<Long> ids) {
        setmealService.deleteBatch(ids);
        return Result.success();
    }

    @GetMapping("/{id}")
    public Result<SetmealVO> getById(@PathVariable Long id) {
        return Result.success(setmealService.getByIdWithDish(id));
    }

    @PutMapping
    public Result<String> update(@RequestBody SetmealDTO setmealDTO) {
        setmealService.update(setmealDTO);
        return Result.success();
    }

    @PostMapping("/status/{status}")
    public Result<String> startOrStop(@PathVariable Integer status, Long id) {
        setmealService.startOrStop(status, id);
        return Result.success();
    }

    @GetMapping("/list")
    public Result<List<Setmeal>> list(Long categoryId) {
        return Result.success(setmealService.list(categoryId));
    }

    @GetMapping("/dish/{id}")
    public Result<List<DishItemVO>> dishList(@PathVariable Long id) {
        return Result.success(setmealService.getDishItemById(id));
    }
}
```

### 6.2 用户端 `com.sky.controller.user.SetmealController`

```java
package com.sky.controller.user;

import com.sky.result.Result;
import com.sky.service.SetmealService;
import com.sky.vo.DishItemVO;
import com.sky.vo.SetmealVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController("userSetmealController")
@RequestMapping("/user/setmeal")
@RequiredArgsConstructor
public class SetmealController {

    private final SetmealService setmealService;

    @GetMapping("/list")
    public Result<List<SetmealVO>> list(Long categoryId) {
        return Result.success(setmealService.listWithCategory(categoryId));
    }

    @GetMapping("/dish/{id}")
    public Result<List<DishItemVO>> dishList(@PathVariable Long id) {
        return Result.success(setmealService.getDishItemById(id));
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
$login = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" `
    -ContentType 'application/json' -Body '{"username":"admin","password":"123456"}'
$token = $login.data.token
```

### 7.1 先造两道菜（07 课删掉的话要重建）

```powershell
$body = @{
    name = '鱼香肉丝'; categoryId = 12; price = 28.00
    image = '/upload/x.jpg'; description = '酸甜微辣'; status = 1
    flavors = @(@{ name = '辣度'; value = '["微辣","中辣"]' })
} | ConvertTo-Json -Depth 4
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/dish/save" -Headers @{ token = $token } -ContentType 'application/json' -Body $body

$body = @{
    name = '米饭'; categoryId = 12; price = 3.00
    image = '/upload/y.jpg'; description = '东北大米'; status = 1
} | ConvertTo-Json -Depth 4
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/dish/save" -Headers @{ token = $token } -ContentType 'application/json' -Body $body
```

查一下 id：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id,name,price,status from dish;"
```

假设鱼香肉丝 id=3、米饭 id=4、套餐分类 id=13（人气套餐）。

### 7.2 新增套餐

```powershell
$body = @{
    categoryId = 13
    name = '双人套餐'
    price = 58.00
    status = 0
    description = '一荤一主食'
    image = '/upload/z.jpg'
    setmealDishes = @(
        @{ dishId = 3; name = '鱼香肉丝'; price = 28.00; copies = 1 },
        @{ dishId = 4; name = '米饭'; price = 3.00; copies = 2 }
    )
} | ConvertTo-Json -Depth 4

Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/setmeal/save" `
    -Headers @{ token = $token } -ContentType 'application/json' -Body $body
```

**期望结果**：`code = 1`。查库：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id,name,price,status from setmeal; select setmeal_id,dish_id,name,copies from setmeal_dish;"
```

`setmeal_dish` 应该有 2 行，`setmeal_id` 都等于刚新增套餐的 id。

### 7.3 启售校验

**先把米饭停售**：

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/dish/status/0?id=4" -Headers @{ token = $token }
```

**再启售套餐**：

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/setmeal/status/1?id=1" -Headers @{ token = $token }
```

**期望结果**：`{"code":0,"msg":"套餐内包含未启售菜品，无法启售"}`。

**把米饭恢复起售**，再启售套餐：

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/dish/status/1?id=4" -Headers @{ token = $token }
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/setmeal/status/1?id=1" -Headers @{ token = $token }
```

**期望结果**：`code = 1`。

### 7.4 起售中删除 → 拒绝

```powershell
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/admin/setmeal?ids=1" -Headers @{ token = $token }
```

**期望结果**：`{"code":0,"msg":"起售中的套餐不能删除"}`。

### 7.5 菜品被套餐关联 → 删不掉（验证第 5.2 步）

先停售鱼香肉丝，再删：

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/dish/status/0?id=3" -Headers @{ token = $token }
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/admin/dish?ids=3" -Headers @{ token = $token }
```

**期望结果**：`{"code":0,"msg":"当前菜品关联了套餐,不能删除"}`。

### 7.6 分类被关联 → 删不掉（验证第 5.1 步）

```powershell
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/admin/category?id=12" -Headers @{ token = $token }
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/admin/category?id=13" -Headers @{ token = $token }
```

**期望结果**：12 返回"当前分类关联了菜品,不能删除"，13 返回"当前分类关联了套餐,不能删除"。

### 7.7 用户端

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/user/setmeal/list?categoryId=13"
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/user/setmeal/dish/1"
```

**期望结果**：第一条返回起售中的套餐；第二条返回套餐里的菜品名和份数。

---

## 8. 卡住了看这里

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| 新增报 `Duplicate entry` | 套餐名唯一 | 换名 |
| `setmeal_dish` 没数据 | `setSetmealId` 没做 | Service 里 `forEach(sd -> sd.setSetmealId(...))` |
| 报 `ClassCastException` | `pageQuery` 返回 `SetmealVO`，强转要用 `Page<SetmealVO>` | 类型对上 |
| 启售校验不生效 | `dishMapper` 没注入，或状态判断反了 | 看 `StatusConstant.DISABLE.equals(dish.getStatus())` |
| 删分类报 `Unknown column` | 关联查询用了不存在的表 | 确认 07 课的 `dish`、本课的 `setmeal` 都建了 |
| 用户端套餐列表为空 | 套餐 `status` 还是 0 | 先启售 |
| 套餐详情少字段 | `SetmealVO` 缺 `categoryName` | `pageQuery` 的 SQL 里要 join 分类（详情接口不强求） |

---

## 9. 本课交付清单

- [ ] `setmeal`、`setmeal_dish` 表
- [ ] pojo 五个类（Setmeal、SetmealDish、SetmealDTO、SetmealPageQueryDTO、SetmealVO、DishItemVO）
- [ ] 两个 Mapper
- [ ] `SetmealService` + 实现，`saveWithDish`/`update`/`deleteBatch` 有 `@Transactional`
- [ ] 启售校验能拦住停售菜品
- [ ] 两个 Controller，bean 名不冲突
- [ ] 06 课分类删除校验、07 课菜品删除校验都补回来了
- [ ] 用户端 `/user/setmeal/list`、`/user/setmeal/dish/{id}` 可用

---

## 10. 下一课

09 做用户端登录：`user` 表、微信登录的本地模拟（用 code 换 openid）、用户端 JWT、以及**给 `/user/**` 也挂上拦截器**（这次要放行登录和查营业状态两个接口）。
