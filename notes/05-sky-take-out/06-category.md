# 第 06 课：分类管理（手把手）

> 菜品、套餐都要挂在分类下。本课把 `category` 表建起来，做出管理端的增删改查 + 分页 + 启停，以及用户端只读的分类列表。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：管理端能新增/改/停用/删分类并分页看到；用户端 `/user/category/list` 能拿到列表。

---

## 0. 开课前

1. 05 课全部打勾。
2. 后端已 `Ctrl + C` 停掉。

---

## 1. 建 `category` 表

新建 `D:\study-demo\sky-take-out-rebuild\database\02-category.sql`，内容整段照抄：

```sql
USE `sky_take_out_rebuild`;

DROP TABLE IF EXISTS `category`;

CREATE TABLE `category`
(
    `id`          bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `type`        int         DEFAULT NULL COMMENT '类型 1 菜品分类 2 套餐分类',
    `name`        varchar(32) NOT NULL COMMENT '分类名称',
    `sort`        int         NOT NULL DEFAULT '0' COMMENT '顺序',
    `status`      int         DEFAULT NULL COMMENT '分类状态 0:禁用 1:启用',
    `create_time` datetime    DEFAULT NULL COMMENT '创建时间',
    `update_time` datetime    DEFAULT NULL COMMENT '更新时间',
    `create_user` bigint      DEFAULT NULL COMMENT '创建人',
    `update_user` bigint      DEFAULT NULL COMMENT '修改人',
    PRIMARY KEY (`id`),
    UNIQUE KEY `idx_category_name` (`name`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4 COMMENT = '菜品及套餐分类';

INSERT INTO `category` (`type`, `name`, `sort`, `status`, `create_time`, `update_time`, `create_user`, `update_user`)
VALUES (1, '酒水饮料', 10, 1, now(), now(), 1, 1),
       (1, '传统主食', 9, 1, now(), now(), 1, 1),
       (2, '人气套餐', 12, 1, now(), now(), 1, 1),
       (2, '商务套餐', 13, 1, now(), now(), 1, 1),
       (1, '蜀味烤鱼', 4, 1, now(), now(), 1, 1),
       (1, '蜀味牛蛙', 5, 1, now(), now(), 1, 1),
       (1, '特色蒸菜', 6, 1, now(), now(), 1, 1),
       (1, '新鲜时蔬', 7, 1, now(), now(), 1, 1),
       (1, '水煮鱼', 8, 1, now(), now(), 1, 1),
       (1, '汤类', 11, 1, now(), now(), 1, 1);
```

执行：

```powershell
mysql -uroot -p123456 --default-character-set=utf8mb4 -e "source D:/study-demo/sky-take-out-rebuild/database/02-category.sql"
```

或者用 Navicat / SQLyog 新建查询整段跑。

**验证**：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; select id, type, name, sort, status from category order by sort desc;"
```

**期望结果**：10 行分类，`type` 有 1 有 2。

> `name` 上建了唯一索引，是为了"同名分类只能有一个"。这也意味着**删了再加能成功，加了重名会报错**，后面验证会用到。

---

## 2. `sky-pojo`：实体和两个 DTO

### 2.1 `Category`（包 `com.sky.entity`）

右键 `com.sky.entity` → `New` → `Java Class` → `Category`：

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
public class Category implements Serializable {

    private static final long serialVersionUID = 1L;

    private Long id;

    // 类型 1 菜品分类 2 套餐分类
    private Integer type;

    // 分类名称
    private String name;

    // 顺序
    private Integer sort;

    // 状态 0 禁用 1 启用
    private Integer status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;

    private Long createUser;

    private Long updateUser;
}
```

### 2.2 `CategoryDTO`（包 `com.sky.dto`）

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class CategoryDTO implements Serializable {

    // 主键
    private Long id;

    // 类型 1 菜品分类 2 套餐分类
    private Integer type;

    // 分类名称
    private String name;

    // 排序
    private Integer sort;
}
```

### 2.3 `CategoryPageQueryDTO`（包 `com.sky.dto`）

```java
package com.sky.dto;

import lombok.Data;

import java.io.Serializable;

@Data
public class CategoryPageQueryDTO implements Serializable {

    // 页码
    private int page;

    // 每页记录数
    private int pageSize;

    // 分类名称
    private String name;

    // 类型 1 菜品分类 2 套餐分类
    private Integer type;
}
```

---

## 3. `sky-server`：`CategoryMapper`

右键 `com.sky.mapper` → `New` → **`Interface`** → `CategoryMapper`：

```java
package com.sky.mapper;

import com.sky.annotation.AutoFill;
import com.sky.dto.CategoryPageQueryDTO;
import com.sky.entity.Category;
import com.sky.enumeration.OperationType;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

@Mapper
public interface CategoryMapper {

    @AutoFill(OperationType.INSERT)
    @Insert("insert into category (type, name, sort, status, create_time, update_time, create_user, update_user) " +
            "values (#{type}, #{name}, #{sort}, #{status}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    void insert(Category category);

    @Select("<script>select * from category " +
            "<where>" +
            "<if test=\"name != null and name != ''\"> and name like concat('%', #{name}, '%')</if>" +
            "<if test=\"type != null\"> and type = #{type}</if>" +
            "</where> order by sort asc, create_time desc</script>")
    List<Category> pageQuery(CategoryPageQueryDTO categoryPageQueryDTO);

    @Delete("delete from category where id = #{id}")
    void deleteById(Long id);

    @AutoFill(OperationType.UPDATE)
    @Update("<script>update category <set>" +
            "<if test=\"type != null\">type = #{type},</if>" +
            "<if test=\"name != null\">name = #{name},</if>" +
            "<if test=\"sort != null\">sort = #{sort},</if>" +
            "<if test=\"status != null\">status = #{status},</if>" +
            "update_time = #{updateTime}, update_user = #{updateUser}" +
            "</set> where id = #{id}</script>")
    void update(Category category);

    /**
     * 条件查询：type 为空查全部（管理端下拉框），有值只查该类型（用户端）
     */
    @Select("<script>select * from category " +
            "<where><if test=\"type != null\"> and type = #{type}</if></where>" +
            " order by sort asc, create_time desc</script>")
    List<Category> list(Integer type);
}
```

**期望结果**：`@AutoFill` 不标红（04 课已经把切面写好了，这里直接能用）。

> 注意 `list(Integer type)` 的参数没有 `@Param`。只有一个参数时 MyBatis 直接用参数名，编译时加了 `-parameters` 才稳（Spring Boot 的 Maven 插件默认已加）。如果启动报 `There is no getter for property named 'type'`，就改成 `list(@Param("type") Integer type)`。

---

## 4. `sky-server`：Service 和实现

### 4.1 接口 `CategoryService`（包 `com.sky.service`）

```java
package com.sky.service;

import com.sky.dto.CategoryDTO;
import com.sky.dto.CategoryPageQueryDTO;
import com.sky.entity.Category;
import com.sky.result.PageResult;

import java.util.List;

public interface CategoryService {

    void save(CategoryDTO categoryDTO);

    PageResult pageQuery(CategoryPageQueryDTO categoryPageQueryDTO);

    void deleteById(Long id);

    void update(CategoryDTO categoryDTO);

    List<Category> list(Integer type);

    void startOrStop(Integer status, Long id);
}
```

### 4.2 实现 `CategoryServiceImpl`（包 `com.sky.service.impl`）

```java
package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.dto.CategoryDTO;
import com.sky.dto.CategoryPageQueryDTO;
import com.sky.entity.Category;
import com.sky.mapper.CategoryMapper;
import com.sky.result.PageResult;
import com.sky.service.CategoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final CategoryMapper categoryMapper;

    @Override
    public void save(CategoryDTO categoryDTO) {
        Category category = new Category();
        category.setType(categoryDTO.getType());
        category.setName(categoryDTO.getName());
        category.setSort(categoryDTO.getSort());
        // 新分类默认启用
        category.setStatus(1);
        categoryMapper.insert(category);
    }

    @Override
    public PageResult pageQuery(CategoryPageQueryDTO categoryPageQueryDTO) {
        PageHelper.startPage(categoryPageQueryDTO.getPage(), categoryPageQueryDTO.getPageSize());
        List<Category> list = categoryMapper.pageQuery(categoryPageQueryDTO);
        Page<Category> page = (Page<Category>) list;
        return new PageResult(page.getTotal(), page.getResult());
    }

    @Override
    public void deleteById(Long id) {
        // 07、08 课会在这里补"有关联菜品/套餐就不许删"的校验
        categoryMapper.deleteById(id);
    }

    @Override
    public void update(CategoryDTO categoryDTO) {
        Category category = new Category();
        category.setId(categoryDTO.getId());
        category.setType(categoryDTO.getType());
        category.setName(categoryDTO.getName());
        category.setSort(categoryDTO.getSort());
        categoryMapper.update(category);
    }

    @Override
    public List<Category> list(Integer type) {
        return categoryMapper.list(type);
    }

    @Override
    public void startOrStop(Integer status, Long id) {
        Category category = Category.builder().id(id).status(status).build();
        categoryMapper.update(category);
    }
}
```

---

## 5. `sky-server`：两个 Controller（同名类，靠 bean 名区分）

管理端和用户端都有"分类列表"，类名都想叫 `CategoryController`。Spring 默认用类名首字母小写作 bean 名，两个同名会启动失败：

```text
ConflictingBeanDefinitionException: Annotation-specified bean name 'categoryController' ...
```

解决办法：`@RestController("adminCategoryController")` 里给个不同的名字。

### 5.1 管理端 `com.sky.controller.admin.CategoryController`

```java
package com.sky.controller.admin;

import com.sky.dto.CategoryDTO;
import com.sky.dto.CategoryPageQueryDTO;
import com.sky.entity.Category;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.CategoryService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController("adminCategoryController")
@RequestMapping("/admin/category")
@Slf4j
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    /**
     * 新增分类
     */
    @PostMapping("/save")
    public Result<String> save(@RequestBody CategoryDTO categoryDTO) {
        log.info("新增分类：{}", categoryDTO);
        categoryService.save(categoryDTO);
        return Result.success();
    }

    /**
     * 分类分页查询
     */
    @GetMapping("/page")
    public Result<PageResult> page(CategoryPageQueryDTO categoryPageQueryDTO) {
        return Result.success(categoryService.pageQuery(categoryPageQueryDTO));
    }

    /**
     * 删除分类
     */
    @DeleteMapping
    public Result<String> deleteById(Long id) {
        categoryService.deleteById(id);
        return Result.success();
    }

    /**
     * 修改分类
     */
    @PutMapping
    public Result<String> update(@RequestBody CategoryDTO categoryDTO) {
        categoryService.update(categoryDTO);
        return Result.success();
    }

    /**
     * 分类下拉列表（type 为空=全部）
     */
    @GetMapping("/list")
    public Result<List<Category>> list(Integer type) {
        return Result.success(categoryService.list(type));
    }

    /**
     * 启用 / 禁用
     */
    @PostMapping("/status/{status}")
    public Result<String> startOrStop(@PathVariable Integer status, Long id) {
        categoryService.startOrStop(status, id);
        return Result.success();
    }
}
```

### 5.2 用户端 `com.sky.controller.user.CategoryController`

```java
package com.sky.controller.user;

import com.sky.entity.Category;
import com.sky.result.Result;
import com.sky.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController("userCategoryController")
@RequestMapping("/user/category")
@RequiredArgsConstructor
public class CategoryController {

    private final CategoryService categoryService;

    /**
     * 用户端：按类型查分类（点餐页面左侧的分类栏）
     */
    @GetMapping("/list")
    public Result<List<Category>> list(Integer type) {
        return Result.success(categoryService.list(type));
    }
}
```

**期望结果**：两个类的图标都不标红；启动时不报 bean 名冲突。

---

## 6. 构建 + 启动 + 验证

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

另开窗口，先登录拿 token：

```powershell
$login = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" `
    -ContentType 'application/json' -Body '{"username":"admin","password":"123456"}'
$token = $login.data.token
```

### 6.1 新增分类

```powershell
$body = @{ type = 1; name = '新菜系'; sort = 1 } | ConvertTo-Json
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/category/save" `
    -Headers @{ token = $token } -ContentType 'application/json' -Body $body
```

**期望结果**：`code = 1`。查库确认新行 `status=1`、`create_user=1`。

### 6.2 分页查询

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/category/page?page=1&pageSize=10" -Headers @{ token = $token }
```

**期望结果**：`total = 11`，每条有 `createTime`（格式 `yyyy-MM-dd HH:mm`）。

**带条件**：

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/category/page?page=1&pageSize=10&type=2" -Headers @{ token = $token }
```

**期望结果**：`total = 2`（人气套餐、商务套餐）。

### 6.3 修改分类

```powershell
$body = @{ id = 30; type = 1; name = '新菜系改名'; sort = 2 } | ConvertTo-Json
Invoke-RestMethod -Method Put -Uri "http://localhost:8080/admin/category" `
    -Headers @{ token = $token } -ContentType 'application/json' -Body $body
```

> `id` 换成你库里刚新增那条的 id（`select max(id) from category;` 查一下）。

### 6.4 启用 / 禁用

```powershell
Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/category/status/0?id=30" -Headers @{ token = $token }
```

**期望结果**：`code = 1`，查库 `status` 变 0。

### 6.5 分类列表

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/category/list" -Headers @{ token = $token }
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/category/list?type=2" -Headers @{ token = $token }
```

**期望结果**：第一条返回 11 条，第二条只返回 2 条（套餐分类）。

### 6.6 删除

```powershell
Invoke-RestMethod -Method Delete -Uri "http://localhost:8080/admin/category?id=30" -Headers @{ token = $token }
```

**期望结果**：`code = 1`，库里少一条。

> 现在删是"无条件删"。07、08 课建了菜品/套餐后会补上校验：分类下有菜品/套餐时拒绝删除，提示"当前分类关联了菜品,不能删除"。

### 6.7 用户端（不用 token）

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/user/category/list?type=2"
```

**期望结果**：返回两条套餐分类。**注意这次没带 token 也能通**——因为 09 课才会给 `/user/**` 注册拦截器。

---

## 7. 卡住了看这里

| 现象 | 真实原因 | 怎么改 |
| --- | ��� --- |
| 启动报 `ConflictingBeanDefinitionException` | 两个 `CategoryController` 同名 | 两个类都要写 `@RestController("xxx")` 里的不同名字 |
| 新增报 `Duplicate entry '新菜系'` | 分类名唯一索引冲突 | 换个名字，或先删旧的 |
| 新增后 `status` 是 null | Service 里没写 `category.setStatus(1)` | 补上 |
| 分页 `records` 为空 | `PageHelper.startPage` 没紧贴查询 | 检查顺序 |
| `There is no getter for property named 'type'` | Mapper 单参数没加 `@Param` | 改成 `list(@Param("type") Integer type)` |
| 删除接口 405 | 用了 `GET` 调 `@DeleteMapping` | 客户端必须是 `DELETE`，PowerShell 用 `-Method Delete` |
| 用户端列表 401 | 09 课以后才需要 token | 本课阶段应该 200；如果 401 说明你把 user 拦截器提前加了 |
| 中文乱码 | 数据库连接没带 `characterEncoding` | 回 00 课核对 yml 的 url 参数 |

---

## 8. 本课交付清单

- [ ] `category` 表建成，10 条初始数据
- [ ] `Category`、`CategoryDTO`、`CategoryPageQueryDTO` 在 pojo
- [ ] `CategoryMapper` 五个方法，insert/update 有 `@AutoFill`
- [ ] `CategoryService` + 实现类
- [ ] 两个 `CategoryController`，bean 名不冲突
- [ ] 新增、分页、条件分页、修改、启停、列表、删除逐个验证通过
- [ ] 用户端 `/user/category/list` 免 token 可访问

---

## 9. 自查 4 问

1. 为什么管理端和用户端要写两个 `CategoryController`，不合成一个？
2. `list(Integer type)` 为什么能"type 为空查全部"？
3. 新增分类时 `status` 为什么由后端设成 1，而不是让前端传？
4. 现在的删除接口有什么风险，07 课要怎么补？

**答案**

1. 两边接口路径、权限、返回结构都不一样（管理端要分页和增删改，用户端只读），拆开才能各自挂拦截器、各自演进，不影响对方。
2. 动态 SQL 的 `<if test="type != null">` 不成立时，那条 `and type = #{type}` 整个不拼进 SQL，等于无条件。
3. 状态是业务规则（新分类默认启用），不该由前端决定；由前端传就可能建出"一上线就禁用"的分类。
4. 分类下如果已经有菜品/套餐，直接删会让那些数据变成孤儿（category_id 指向不存在的分类），前端页面直接报错。07/08 课要在 `deleteById` 里先查 `dish`、`setmeal` 的关联数量，大于 0 就抛 `DeletionNotAllowedException`。

---

## 10. 下一课

07 做文件上传 + 菜品管理：`dish`、`dish_flavor` 两张表、图片上传（本地磁盘代替 OSS）、新增菜品（主表 + 口味表在同一事务）、菜品分页与起售停售。
