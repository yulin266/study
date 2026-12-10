# 第 07 课：文件上传 + 菜品管理（手把手）

> 菜品要图片、要口味（辣度/忌口/温度），所以是两张表一起写，必须加事务。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：上传一张图能拿到 `/upload/xxx.jpg` 并能直接打开；新增菜品后 `dish` 和 `dish_flavor` 同时有数据；起售中的菜品删不掉。

---

## 0. 开课前

1. 06 课全部打勾。
2. 后端已 `Ctrl + C` 停。

---

## 1. 建 `dish` 和 `dish_flavor` 表

新建 `database\03-dish.sql`：

```sql
USE `sky_take_out_rebuild`;

DROP TABLE IF EXISTS `dish`;

CREATE TABLE `dish`
(
    `id`          bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        varchar(32)    NOT NULL COMMENT '菜品名称',
    `category_id` bigint         NOT NULL COMMENT '菜品分类id',
    `price`       decimal(10, 2) DEFAULT NULL COMMENT '菜品价格',
    `image`       varchar(255)   DEFAULT NULL COMMENT '图片',
    `description` varchar(255)   DEFAULT NULL COMMENT '描述信息',
    `status`      int            DEFAULT '1' COMMENT '0 停售 1 起售',
    `create_time` datetime       DEFAULT NULL COMMENT '创建时间',
    `update_time` datetime       DEFAULT NULL COMMENT '更新时间',
    `create_user` bigint         DEFAULT NULL COMMENT '创建人',
    `update_user` bigint         DEFAULT NULL COMMENT '修改人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `idx_dish_name` (`name`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '菜品';

DROP TABLE IF EXISTS `dish_flavor`;

CREATE TABLE `dish_flavor`
(
    `id`      bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `dish_id` bigint       DEFAULT NULL COMMENT '菜品id',
    `name`    varchar(32)  DEFAULT NULL COMMENT '口味名称',
    `value`   varchar(255) DEFAULT NULL COMMENT '口味数据list',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '菜品口味关系';
```

执行：

```powershell
mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source D:/study-demo/sky-take-out-rebuild/database/03-dish.sql"
```

**验证**：`show tables;` 里能看到 `dish`、`dish_flavor`。

---

## 2. `sky-pojo`：实体、DTO、VO

### 2.1 `Dish`（com.sky.entity）

```java
package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 菜品
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Dish implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private String name;

    private Long categoryId;

    // 金额一定用 BigDecimal，别用 double
    private BigDecimal price;

    private String image;

    private String description;

    // 0 停售 1 起售
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;
}
```

### 2.2 `DishFlavor`（com.sky.entity）

```java
package com.sky.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 菜品口味
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DishFlavor implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    private Long dishId;

    // 口味名称，如"辣度"
    private String name;

    // 口味值，如 ["不辣","微辣","中辣"]
    private String value;
}
```

### 2.3 `DishDTO`（com.sky.dto）

```java
package com.sky.dto;

import com.sky.entity.DishFlavor;
import lombok.Data;

import java.io.Serializable;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
public class DishDTO implements Serializable {

    private Long id;

    private String name;

    private Long categoryId;

    private BigDecimal price;

    private String image;

    private String description;

    private Integer status;

    // 口味列表，新增时一起传上来
    private List<DishFlavor> flavors = new ArrayList<>();
}
```

### 2.4 `DishPageQueryDTO`（com.sky.dto）

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class DishPageQueryDTO implements Serializable {

    private int page;

    private int pageSize;

    private String name;

    private Integer categoryId;

    private Integer status;
}
```

### 2.5 `DishVO`（com.sky.vo）

```java
package com.sky.vo;

import com.sky.entity.DishFlavor;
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
public class DishVO implements Serializable {

    private Long id;

    private String name;

    private Long categoryId;

    private BigDecimal price;

    private String image;

    private String description;

    private Integer status;

    private LocalDateTime updateTime;

    // 列表页要显示分类名，所以 SQL 里 join 出来
    private String categoryName;

    private List<DishFlavor> flavors = new ArrayList<>();
}
```

---

## 3. `sky-server`：两个 Mapper

### 3.1 `DishMapper`（com.sky.mapper）

```java
package com.sky.mapper;

import com.sky.annotation.AutoFill;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.enumeration.OperationType;
import com.sky.vo.DishVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface DishMapper {

    @AutoFill(OperationType.INSERT)
    @Insert("insert into dish (name, category_id, price, image, description, status, create_time, update_time, create_user, update_user) " +
            "values (#{name}, #{categoryId}, #{price}, #{image}, #{description}, #{status}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Dish dish);

    @Select("<script>select d.*, c.name as category_name from dish d left join category c on d.category_id = c.id " +
            "<where>" +
            "<if test=\"name != null and name != ''\"> and d.name like concat('%', #{name}, '%')</if>" +
            "<if test=\"categoryId != null\"> and d.category_id = #{categoryId}</if>" +
            "<if test=\"status != null\"> and d.status = #{status}</if>" +
            "</where> order by d.create_time desc</script>")
    List<DishVO> pageQuery(DishPageQueryDTO dishPageQueryDTO);

    @Select("select * from dish where id = #{id}")
    Dish getById(Long id);

    @AutoFill(OperationType.UPDATE)
    @Update("<script>update dish <set>" +
            "<if test=\"name != null\">name = #{name},</if>" +
            "<if test=\"categoryId != null\">category_id = #{categoryId},</if>" +
            "<if test=\"price != null\">price = #{price},</if>" +
            "<if test=\"image != null\">image = #{image},</if>" +
            "<if test=\"description != null\">description = #{description},</if>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "update_time = #{updateTime}, update_user = #{updateUser}" +
            "</set> where id = #{id}</script>")
    void update(Dish dish);

    @Delete("<script>delete from dish where id in " +
            "<foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach></script>")
    void deleteByIds(@Param("ids") List<Long> ids);

    @Select("<script>select * from dish " +
            "<where>" +
            "<if test=\"categoryId != null\"> and category_id = #{categoryId}</if>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "</where> order by create_time desc</script>")
    List<Dish> list(Dish dish);

    @Select("select count(*) from dish where category_id = #{categoryId}")
    Integer countByCategoryId(Long categoryId);
}
```

### 3.2 `DishFlavorMapper`（com.sky.mapper）

```java
package com.sky.mapper;

import com.sky.entity.DishFlavor;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface DishFlavorMapper {

    @Insert("<script>insert into dish_flavor (dish_id, name, `value`) values " +
            "<foreach collection='flavors' item='f' separator=','>(#{f.dishId}, #{f.name}, #{f.value})</foreach></script>")
    void insertBatch(@Param("flavors") List<DishFlavor> flavors);

    @Delete("delete from dish_flavor where dish_id = #{dishId}")
    void deleteByDishId(Long dishId);

    @Select("select * from dish_flavor where dish_id = #{dishId}")
    List<DishFlavor> getByDishId(Long dishId);
}
```

**两个坑**：

| 坑 | 说明 |
| --- | --- |
| `` `value` `` 要加反引号 | `value` 是 MySQL 保留字，不加反引号建表能过、insert 报语法错 |
| `<foreach>` 里写 `#{f.dishId}` | 批量插入必须带集合别名 `f`，写成 `#{dishId}` 会报找不到属性 |

---

## 4. `sky-server`：Service

### 4.1 接口 `DishService`（com.sky.service）

```java
package com.sky.service;

import com.sky.dto.DishDTO;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.result.PageResult;
import com.sky.vo.DishVO;

import java.util.List;

public interface DishService {

    void saveWithFlavor(DishDTO dishDTO);

    PageResult pageQuery(DishPageQueryDTO dishPageQueryDTO);

    DishVO getByIdWithFlavor(Long id);

    void updateWithFlavor(DishDTO dishDTO);

    void deleteBatch(List<Long> ids);

    List<Dish> list(Long categoryId);

    void startOrStop(Integer status, Long id);
}
```

### 4.2 实现 `DishServiceImpl`（com.sky.service.impl）

```java
package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.dto.DishDTO;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.entity.DishFlavor;
import com.sky.exception.DeletionNotAllowedException;
import com.sky.mapper.DishFlavorMapper;
import com.sky.mapper.DishMapper;
import com.sky.result.PageResult;
import com.sky.service.DishService;
import com.sky.vo.DishVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class DishServiceImpl implements DishService {

    private final DishMapper dishMapper;
    private final DishFlavorMapper dishFlavorMapper;

    /**
     * 新增菜品 + 口味：两张表，必须同一事务
     */
    @Override
    @Transactional
    public void saveWithFlavor(DishDTO dishDTO) {
        Dish dish = new Dish();
        BeanUtils.copyProperties(dishDTO, dish);
        dishMapper.insert(dish);

        List<DishFlavor> flavors = dishDTO.getFlavors();
        if (flavors != null && !flavors.isEmpty()) {
            // 菜品 id 是刚回填的，口味要用它
            flavors.forEach(flavor -> flavor.setDishId(dish.getId()));
            dishFlavorMapper.insertBatch(flavors);
        }
    }

    @Override
    public PageResult pageQuery(DishPageQueryDTO dishPageQueryDTO) {
        PageHelper.startPage(dishPageQueryDTO.getPage(), dishPageQueryDTO.getPageSize());
        List<DishVO> list = dishMapper.pageQuery(dishPageQueryDTO);
        Page<DishVO> page = (Page<DishVO>) list;
        return new PageResult(page.getTotal(), page.getResult());
    }

    @Override
    public DishVO getByIdWithFlavor(Long id) {
        Dish dish = dishMapper.getById(id);
        List<DishFlavor> flavors = dishFlavorMapper.getByDishId(id);

        DishVO dishVO = new DishVO();
        BeanUtils.copyProperties(dish, dishVO);
        dishVO.setFlavors(flavors);
        return dishVO;
    }

    @Override
    @Transactional
    public void updateWithFlavor(DishDTO dishDTO) {
        Dish dish = new Dish();
        BeanUtils.copyProperties(dishDTO, dish);
        dishMapper.update(dish);

        // 口味整体先删后加，比逐个比对简单、也不会留下脏数据
        dishFlavorMapper.deleteByDishId(dishDTO.getId());
        List<DishFlavor> flavors = dishDTO.getFlavors();
        if (flavors != null && !flavors.isEmpty()) {
            flavors.forEach(flavor -> flavor.setDishId(dishDTO.getId()));
            dishFlavorMapper.insertBatch(flavors);
        }
    }

    @Override
    @Transactional
    public void deleteBatch(List<Long> ids) {
        // 1. 起售中的不能删
        for (Long id : ids) {
            Dish dish = dishMapper.getById(id);
            if (dish == null) {
                continue;
            }
            if (StatusConstant.ENABLE.equals(dish.getStatus())) {
                throw new DeletionNotAllowedException(MessageConstant.DISH_ON_SALE);
            }
        }
        // 2. 被套餐关联的不能删：08 课 SetmealDishMapper 建好后在这里补

        // 3. 删菜品 + 删口味
        dishMapper.deleteByIds(ids);
        for (Long id : ids) {
            dishFlavorMapper.deleteByDishId(id);
        }
    }

    @Override
    public List<Dish> list(Long categoryId) {
        Dish dish = new Dish();
        dish.setCategoryId(categoryId);
        dish.setStatus(StatusConstant.ENABLE);
        return dishMapper.list(dish);
    }

    @Override
    public void startOrStop(Integer status, Long id) {
        Dish dish = Dish.builder().id(id).status(status).build();
        dishMapper.update(dish);
    }
}
```

**还需要**：

1. `MessageConstant` 补两条：

```java
    public static final String DISH_ON_SALE = "起售中的菜品不能删除";
    public static final String DISH_BE_RELATED_BY_SETMEAL = "当前菜品关联了套餐,不能删除";
```

2. 新建异常 `DeletionNotAllowedException`（com.sky.exception）：

```java
package com.sky.exception;

public class DeletionNotAllowedException extends BaseException {

    public DeletionNotAllowedException() {
    }

    public DeletionNotAllowedException(String msg) {
        super(msg);
    }
}
```

---

## 5. `sky-server`：菜品 Controller

`com.sky.controller.admin.DishController`：

```java
package com.sky.controller.admin;

import com.sky.dto.DishDTO;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.DishService;
import com.sky.vo.DishVO;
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

@RestController("adminDishController")
@RequestMapping("/admin/dish")
@Slf4j
@RequiredArgsConstructor
public class DishController {

    private final DishService dishService;

    @PostMapping("/save")
    public Result<String> save(@RequestBody DishDTO dishDTO) {
        log.info("新增菜品：{}", dishDTO);
        dishService.saveWithFlavor(dishDTO);
        return Result.success();
    }

    @GetMapping("/page")
    public Result<PageResult> page(DishPageQueryDTO dishPageQueryDTO) {
        return Result.success(dishService.pageQuery(dishPageQueryDTO));
    }

    /**
     * 批量删除：DELETE /admin/dish?ids=1,2,3
     */
    @DeleteMapping
    public Result<String> delete(@RequestParam List<Long> ids) {
        log.info("删除菜品：{}", ids);
        dishService.deleteBatch(ids);
        return Result.success();
    }

    @GetMapping("/{id}")
    public Result<DishVO> getById(@PathVariable Long id) {
        return Result.success(dishService.getByIdWithFlavor(id));
    }

    @PutMapping
    public Result<String> update(@RequestBody DishDTO dishDTO) {
        dishService.updateWithFlavor(dishDTO);
        return Result.success();
    }

    @PostMapping("/status/{status}")
    public Result<String> startOrStop(@PathVariable Integer status, Long id) {
        dishService.startOrStop(status, id);
        return Result.success();
    }

    @GetMapping("/list")
    public Result<List<Dish>> list(Long categoryId) {
        return Result.success(dishService.list(categoryId));
    }
}
```

---

## 6. 文件上传（本地磁盘版）

课程原版传阿里云 OSS，离线环境改成存本地目录，再用静态资源映射把 `/upload/**` 映射出去。

### 6.1 yml 加一行

```yaml
sky:
  jwt:
    # 原来三行不动
    admin-secret-key: ${JWT_ADMIN_SECRET:sky-take-out-rebuild-admin-secret-2026}
    admin-ttl: 7200000
    admin-token-name: token
  upload:
    dir: ${UPLOAD_DIR:D:/study-demo/uploads}
```

**期望结果**：`D:/study-demo/uploads` 这个目录不存在也没关系，代码里会自动创建。

### 6.2 `WebMvcConfiguration` 加静态资源映射

在 `addInterceptors` 下面加：

```java
    @Value("${sky.upload.dir}")
    private String uploadDir;

    /**
     * 静态资源映射：/upload/** 指向上传目录，前端才能通过 URL 访问图片
     */
    @Override
    protected void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/upload/**")
                .addResourceLocations("file:" + uploadDir + "/");
    }
```

补 import：

```java
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
```

> 因为 03 课用的是 `extends WebMvcConfigurationSupport`，Boot 默认的静态资源配置被接管了，所以这里必须自己写。用 `WebMvcConfigurer` 就不用——这是当初选 Support 的代价，现在补上。

### 6.3 `CommonController`

`com.sky.controller.admin.CommonController`：

```java
package com.sky.controller.admin;

import com.sky.result.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

/**
 * 通用接口：文件上传（存本地磁盘，代替阿里云 OSS）
 */
@RestController
@RequestMapping("/admin/common")
@Slf4j
@RequiredArgsConstructor
public class CommonController {

    @Value("${sky.upload.dir}")
    private String uploadDir;

    @PostMapping("/upload")
    public Result<String> upload(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return Result.error("文件为空");
        }

        String originalFilename = file.getOriginalFilename();
        String suffix = originalFilename != null && originalFilename.contains(".")
                ? originalFilename.substring(originalFilename.lastIndexOf("."))
                : ".jpg";

        // 用 UUID 重命名，避免同名覆盖、也避免中文/特殊字符
        String fileName = UUID.randomUUID().toString().replace("-", "") + suffix;

        File dir = new File(uploadDir);
        if (!dir.exists() && !dir.mkdirs()) {
            return Result.error("上传目录创建失败");
        }

        try {
            file.transferTo(new File(dir, fileName));
        } catch (IOException e) {
            log.error("文件上传失败", e);
            return Result.error("文件上传失败");
        }

        String url = "/upload/" + fileName;
        log.info("文件上传成功：{}", url);
        return Result.success(url);
    }
}
```

**两个注意点**：

| 关注 | 说明 |
| --- | --- |
| 参数名必须是 `file` | 前端表单字段叫 `file`；叫别的名字会绑定失败，报 400 |
| `MultipartFile` 需要 `spring-boot-starter-web` | 已有，不用额外加依赖 |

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

### 7.1 上传一张图

先随便准备一张 jpg（比如 `D:\study-demo\assets` 里已有的图，或截图存一张），然后：

```powershell
curl.exe -X POST "http://localhost:8080/admin/common/upload" `
  -H "token: $token" `
  -F "file=@D:\study-demo\assets\test.jpg"
```

**期望结果**：

```json
{"code":1,"msg":null,"data":"/upload/3f2a9c8b7d6e4f1a.jpg"}
```

**再验证图片能访问**：

```powershell
curl.exe -i "http://localhost:8080/upload/3f2a9c8b7d6e4f1a.jpg"
```

**期望结果**：`HTTP/1.1 200`、`Content-Type: image/jpeg`。如果 401/403，说明静态资源被拦截器拦了，回 03 课检查 `handler instanceof HandlerMethod` 判断。

### 7.2 新增菜品（带两个口味）

```powershell
$body = @{
    name        = '宫保鸡丁'
    categoryId  = 11
    price       = 38.00
    image       = '/upload/3f2a9c8b7d6e4f1a.jpg'
    description = '经典川菜'
    status      = 1
    flavors     = @(
        @{ name = '辣度'; value = '["不辣","微辣","中辣"]' },
        @{ name = '忌口'; value = '["不要葱","不要蒜"]' }
    )
} | ConvertTo-Json -Depth 4

Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/dish/save" `
    -Headers @{ token = $token } -ContentType 'application/json' -Body $body
```

**期望结果**：`code = 1`。

**查库**：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id,name,category_id,price,status from dish; select * from dish_flavor;"
```

**期望结果**：`dish` 里有一条"宫保鸡丁"，`dish_flavor` 有两条，`dish_id` 和上面那条的 `id` 一致。

> `categoryId=11` 是 06 课建的第一条分类"酒水饮料"。菜品类应该选 `type=1` 的分类，或者先在 06 课里加一个"热菜"分类。

### 7.3 分页查询

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/dish/page?page=1&pageSize=10" -Headers @{ token = $token }
```

**期望结果**：返回的每条里有 `categoryName`（join 出来的），`image` 是 `/upload/...`。

### 7.4 起售状态下删除 → 应该被拒

```powershell
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/admin/dish?ids=1" -Headers @{ token = $token }
```

**期望结果**：`{"code":0,"msg":"起售中的菜品不能删除"}`。

### 7.5 停售后删除 → 成功

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/dish/status/0?id=1" -Headers @{ token = $token }
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/admin/dish?ids=1" -Headers @{ token = $token }
```

**期望结果**：两次都 `code = 1`，查库 `dish`、`dish_flavor` 都没了。

---

## 8. 卡住了看这里

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| 上传返回 400 | 表单字段名不是 `file`，或缺 `Content-Type: multipart/form-data` | `curl -F "file=@路径"` 会自动带 |
| 上传成功但图片打不开（404） | `addResourceHandlers` 没写，或路径拼接错 | `"file:" + uploadDir + "/"`，斜杠别少 |
| 图片访问 401 | 拦截器拦了静态资源 | 保留 `HandlerMethod` 判断 |
| 新增报 `Duplicate entry` | 菜品名唯一索引冲突 | 换名字 |
| `dish_flavor` 没数据 | `flavors` 传空，或 `setDishId` 没做 | 检查 Service 里 `forEach(...setDishId...)` |
| 报 `Unknown column 'value'` | SQL 里 `` `value` `` 没加反引号 | 补上 |
| 事务没生效（菜品有、口味没有） | 方法没加 `@Transactional` | 补注解；另外启动类要能扫到 `com.sky.service.impl` |
| 删除报 `Invalid bound statement` | `deleteByIds` 的 `<foreach>` collection 名和 `@Param` 不一致 | 两边都用 `ids` |
| 价格显示成 `38` 不是 `38.00` | 前端格式化问题，数据库是 decimal(10,2) | 无需改后端 |

---

## 9. 本课交付清单

- [ ] `dish`、`dish_flavor` 两张表
- [ ] pojo 有 `Dish`、`DishFlavor`、`DishDTO`、`DishPageQueryDTO`、`DishVO`
- [ ] `DishMapper`、`DishFlavorMapper`
- [ ] `DishService` + 实现，`saveWithFlavor`、`updateWithFlavor`、`deleteBatch` 有 `@Transactional`
- [ ] `DishController` 七个接口
- [ ] yml 有 `sky.upload.dir`，`WebMvcConfiguration` 有 `addResourceHandlers`
- [ ] 上传能拿到 URL，URL 能直接打开
- [ ] 新增菜品后两张表都有数据
- [ ] 起售中删除被拒，停售后能删

---

## 10. 下一课

08 做套餐：`setmeal`、`setmeal_dish` 两张表，套餐里选多个菜品、要份数，启售前还要检查套餐里的菜品是否都在起售。
