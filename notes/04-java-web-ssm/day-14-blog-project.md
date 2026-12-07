# Day 14：综合项目 —— 博客系统（SSM 完整实战）

> 主线：Day 13 把三个框架接上了 → 本篇用它们做完一个能演示的完整系统，重点是「只有整合起来才会暴露」的坑｜ 上一篇：Day 13 SSM 整合 · 下一篇：无（两周收官，学习路线见文末）

> 本篇不再讲 API 怎么用。假设你已经会 Spring MVC、会 SSM 整合，只讲**项目里真会踩、书上不写**的六件事：多对多怎么保证一致、点赞怎么防重、评论树怎么查、PageHelper 为什么把你的 count 改错、权限该在哪一层拦、一次请求到底走了哪些类。

## 一、需求与表设计

### 1. 功能清单（够用就好）

| 模块 | 做这些 | 明确不做 |
|------|--------|----------|
| 用户 | 注册、登录、注销、个人主页 | 找回密码、第三方登录 |
| 文章 | 发布、编辑、删除、列表、详情 | 草稿箱、版本历史 |
| 分类 | 增删改、按分类筛选 | 多级分类 |
| 标签 | 增删、按标签筛选（多对多） | 标签合并 |
| 评论 | 发表、回复、删除、列表 | 评论审核队列 |
| 点赞 | 点赞/取消、计数 | 点赞通知 |

### 2. 表结构

六张表：`sys_user`、`category`、`tag`、`article`、`article_tag`、`comment`、`like_record`（七张，`article_tag` 和 `like_record` 是关联表）。

`sys_user`、`category`、`tag` 都是老三样（id + 业务列 + `create_time`），建表 SQL 略。下面三张是重点：

```sql
-- 文章：注意三个索引
CREATE TABLE `article` (
    `id`            BIGINT PRIMARY KEY AUTO_INCREMENT,
    `title`         VARCHAR(200) NOT NULL,
    `content`       LONGTEXT     NOT NULL,
    `summary`       VARCHAR(500),
    `user_id`       BIGINT       NOT NULL,
    `category_id`   BIGINT,
    `views`         INT DEFAULT 0,
    `likes`         INT DEFAULT 0,
    `comment_count` INT DEFAULT 0,
    `status`        TINYINT DEFAULT 1 COMMENT '1发布 0草稿 2删除',
    `create_time`   DATETIME DEFAULT CURRENT_TIMESTAMP,
    KEY `idx_status_create` (`status`, `create_time`),  -- 首页列表就是它
    KEY `idx_user_id` (`user_id`),                      -- 个人主页
    FULLTEXT KEY `ft_title_content` (`title`, `content`) WITH PARSER ngram
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 文章-标签：联合主键本身就是唯一索引
CREATE TABLE `article_tag` (
    `article_id` BIGINT NOT NULL,
    `tag_id`     BIGINT NOT NULL,
    PRIMARY KEY (`article_id`, `tag_id`),
    KEY `idx_tag_id` (`tag_id`)          -- 反查「某标签下所有文章」必须单独建
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 点赞记录：唯一索引是防重的唯一可靠手段
CREATE TABLE `like_record` (
    `id`         BIGINT PRIMARY KEY AUTO_INCREMENT,
    `user_id`    BIGINT NOT NULL,
    `article_id` BIGINT NOT NULL,
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY `uk_user_article` (`user_id`, `article_id`),
    KEY `idx_article_id` (`article_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- 评论：parent_id 自关联，NULL 表示一级评论
CREATE TABLE `comment` (
    `id`          BIGINT PRIMARY KEY AUTO_INCREMENT,
    `article_id`  BIGINT NOT NULL,
    `user_id`     BIGINT NOT NULL,
    `parent_id`   BIGINT DEFAULT NULL,
    `content`     VARCHAR(1000) NOT NULL,
    `status`      TINYINT DEFAULT 1,
    `create_time` DATETIME DEFAULT CURRENT_TIMESTAMP,
    KEY `idx_article_id` (`article_id`),
    KEY `idx_parent_id` (`parent_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

### 3. 三个设计决定及理由

- **`article_tag` 用联合主键 `(article_id, tag_id)`**，而不是 `id` 自增 + 唯一索引：省一个索引、天然防重复；**但反查必须另建 `idx_tag_id`**——联合索引 `(article_id, tag_id)` 只能从 `article_id` 出发，`WHERE tag_id = ?` 用不上它，会全表扫。
- **`likes`、`comment_count` 冗余在 `article` 上**：列表页每行都要显示点赞数/评论数，实时 `COUNT(*)` 会变成 N+1 查询。代价是要保证计数和明细一致——靠事务和唯一索引（见 六、3）。
- **软删除用 `status` 而不是 `DELETE`**：`status=2` 表示已删，列表查询带 `a.status = 1` 即可；好处是误删可恢复、评论不悬空。**代价**：所有查询都必须记得带 `status` 条件，忘一处就漏出已删文章——这也是「状态字段满天飞」的项目最容易翻车的地方。


### 4. 初始化数据（方便反复测试）

```sql
INSERT INTO sys_user (username, password, nickname, role, status) VALUES
('admin',    'e10adc3949ba59abbe56e057f20f883e', '管理员', 'ADMIN', 1),
('zhangsan', 'e10adc3949ba59abbe56e057f20f883e', '张三',   'USER',  1);

INSERT INTO category (name, description, sort) VALUES
('Java', 'Java 相关', 1), ('数据库', 'MySQL/Redis', 2), ('前端', 'HTML/CSS/JS', 3);

INSERT INTO tag (name) VALUES ('Java'), ('Spring'), ('MySQL'), ('Vue');

INSERT INTO article (title, content, summary, user_id, category_id, status) VALUES
('Spring IoC 详解', 'IoC 是 Spring 的核心...', 'Spring IoC 入门', 1, 1, 1),
('MySQL 索引原理', 'B+ 树是索引的核心...', '索引原理详解', 1, 2, 1);

INSERT INTO article_tag (article_id, tag_id) VALUES (1,1),(1,2),(2,3);
```

上面那两个 `e10adc3949ba59abbe56e057f20f883e` 就是 `123456` 的 MD5 —— 记住这个值，调登录接口时能省一次注册。

## 二、项目结构与一次请求的调用链

### 1. 目录树（只标关键文件）

```text
blog-system/
├── pom.xml                          # war 打包，Spring 6.1.6 + MyBatis 3.5.16
└── src/main/
    ├── java/com/example/blog/
    │   ├── config/                  # WebAppInitializer / RootConfig / WebConfig
    │   ├── entity/                  # 与表一一对应：User Article Category Tag Comment
    │   ├── dto/                     # 收请求：ArticleDTO CommentDTO LoginDTO
    │   ├── vo/                      # 回响应：ArticleVO CommentVO（含连表字段）
    │   ├── dao/                     # Mapper 接口，XML 在 resources/mapper/
    │   ├── service/ + impl/         # 事务边界在这里
    │   ├── controller/              # 页面用 @Controller，接口用 @RestController
    │   ├── interceptor/             # LoginInterceptor
    │   ├── handler/                 # GlobalExceptionHandler
    │   ├── common/                  # Result / PageResult
    │   └── exception/               # BusinessException
    ├── resources/
    │   ├── db.properties
    │   └── mapper/*.xml
    └── webapp/
        ├── WEB-INF/views/           # JSP，浏览器直接访问不到
        └── static/                  # css/js，由 addResourceHandlers 放行
```

包名的分界线就是**方向**：`dto` 只进不出、`vo` 只出不进、`entity` 只在 dao 和 service 之间走。搞混的典型症状：把 `Article` 直接返回给前端，`content` 里 2 万字全文传到列表页，还顺带把 `user_id` 暴露出去。

### 2. 一次「发文章」请求的完整调用链

```text
POST /api/articles   {"title":..,"tagIds":[1,2]}
 │
 ├─ ① CharacterEncodingFilter      设 UTF-8（否则中文标题变问号）
 ├─ ② DispatcherServlet.doDispatch
 │    ├─ HandlerMapping → HandlerExecutionChain{ArticleApiController#publish, LoginInterceptor}
 │    ├─ LoginInterceptor.preHandle  没登录 → 401 JSON，直接 return false（不进入方法）
 │    ├─ HandlerAdapter → RequestResponseBodyMethodProcessor
 │    │     └─ MappingJackson2HttpMessageConverter 读 body → ArticleDTO
 │    │     └─ @Valid 校验失败 → MethodArgumentNotValidException → 全局异常 → Result(400)
 │    ├─ ArticleApiController.publish(dto, session)   session 里取 userId
 │    ├─ ArticleServiceImpl.publish(dto, userId)      @Transactional 在这里开事务
 │    │    ├─ articleMapper.insert(article)           XML: useGeneratedKeys 把 id 回填
 │    │    ├─ articleTagMapper.batchInsert(id, tagIds) foreach 批量插入
 │    │    └─ 提交；任一步抛异常 → 整体回滚
 │    └─ @ResponseBody 返回值 → Jackson 序列化成 Result<Long>
 └─ ③ 响应 200 {"code":200,"msg":"ok","data":15}
```

> **💡 深挖：为什么事务边界必须落在 `Service`，而不是 `Controller`**

`@Transactional` 靠 AOP 代理生效，代理对象只在**从容器里取出来**的时候存在。`Controller` 里注入的 `articleService` 是代理对象，所以事务在 `publish()` 一进来就开了；如果写成 `Controller` 里手动 `articleMapper.insert()` + `articleTagMapper.batchInsert()`，那是两次独立 `SqlSession`、两个自动提交事务 —— 标签插失败时文章已经进库了。同理，`Service` 内部的 `this.otherMethod()` 拿的是原始对象，事务不生效（Day 13 已列，此处是它最真实的应用场景）。

## 三、配置：与 Day 13 的差异

Day 13 已经把 `RootConfig` / `WebConfig` / `WebAppInitializer` 讲透了，这里只列**本项目多出来的三处**：

| 位置 | 差异 | 为什么 |
|------|------|--------|
| `RootConfig` | `factory.setPlugins(new Interceptor[]{pageInterceptor})` | PageHelper 6 不再自动注册，必须手动挂到 `SqlSessionFactoryBean` |
| `RootConfig` | `@Value("${jdbc.maxPoolSize:10}")` 带默认值 | 配置文件缺这一项时不至于启动失败（冒号后就是默认值） |
| `WebConfig` | 拦截器 `excludePathPatterns("/", "/login", "/article/*", "/static/**", ...)` | 首页、详情页、静态资源必须匿名可访问，否则一进站就跳登录 |

配套 `db.properties`：

```properties
jdbc.driver=com.mysql.cj.jdbc.Driver
jdbc.url=jdbc:mysql://localhost:3306/blog?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true
jdbc.username=root
jdbc.password=123456
jdbc.maxPoolSize=10
jdbc.minIdle=5
```

> ⚠️ `WebConfig` 里配置 Jackson 用 **`extendMessageConverters`**，不要用 `configureMessageConverters`：后者会**清空默认转换器列表**，结果是 `String` 返回值被当成资源名，接口突然 404 或乱码（Day 12 详细讲过）。
> ⚠️ `serverTimezone` 一定要写。不写时 MySQL 8 驱动连上去按服务器时区解释 `DATETIME`，页面上时间会差 8 小时——这类 bug 不会报错，只会在演示时被老师问一句「你这文章是昨晚八点发的？」

## 四、VO / DTO：什么时候真的需要

| 类型 | 进/出 | 用途 | 典型字段差异 |
|------|-------|------|--------------|
| `entity` | 内部 | 与表一一对应 | 全字段，含 `status`、`update_time` |
| `dto` | 只进 | 接请求参数、承载校验注解 | 无 `id`（新增时）、有 `tagIds`（表里没有） |
| `vo` | 只出 | 页面/接口展示 | 有 `authorNickname`、`tags`（连表来的） |

小项目容易觉得 VO/DTO 是形式主义，直到你遇到这三件事：列表页要显示作者昵称（表里只有 `user_id`）、发布时要一次提交标签数组（表里是多行）、返回实体把密码 `password` 一起序列化给了前端。

```java
// dto/ArticleDTO.java —— 只留字段和校验，setter 略
public class ArticleDTO {
    private Long id;
    @NotBlank(message = "标题不能为空") @Size(max = 200)
    private String title;
    @NotBlank(message = "内容不能为空")
    private String content;
    @Size(max = 500) private String summary;
    private Long categoryId;
    private List<Long> tagIds;     // 表里没有这一列，靠它写 article_tag
    private Integer status;
}
```

```java
// vo/ArticleVO.java —— 列表页专用的扁平结构，查一次 SQL 就能填满
public class ArticleVO {
    private Long id;
    private String title;
    private String summary;
    private Integer views;
    private Integer likes;
    private Integer commentCount;
    private LocalDateTime createTime;
    private String authorNickname;   // 来自 LEFT JOIN sys_user
    private String categoryName;     // 来自 LEFT JOIN category
    private List<String> tags;       // 单独一条 SQL 补齐
}
```

> 返回 `VO` 而不是 `entity` 还有一个隐性收益：**接口字段变更不再等于表结构变更**。以后 `article` 加一列「置顶权重」，只要不动 `ArticleVO`，前端一行代码都不用改。


### 补充：`PageResult` —— 给分页结果收口

```java
public class PageResult<T> {
    private List<T> list;
    private long total;
    private int pageNum;
    private int pageSize;
    private int pages;

    public static <T> PageResult<T> of(PageInfo<T> info) {          // 单表查询直接转
        PageResult<T> r = new PageResult<>();
        r.list = info.getList();
        r.total = info.getTotal();
        r.pageNum = info.getPageNum();
        r.pageSize = info.getPageSize();
        r.pages = info.getPages();
        return r;
    }

    public static <T> PageResult<T> of(List<T> list, long total, int pageNum, int size) {
        PageResult<T> r = new PageResult<>();                        // count 自己写时用这个
        r.list = list;
        r.total = total;
        r.pageNum = pageNum;
        r.pageSize = size;
        r.pages = (int) Math.ceil((double) total / size);
        return r;
    }
}
```

两个 `of` 重载对应两种分页策略：单表查询用 `new PageInfo<>(list)` 让 PageHelper 算好 total；多表 JOIN（count 会被改写）就自己调 `countByCondition` 再走第二个重载。**页面上永远只认 `PageResult` 的五个字段**，将来换成分页插件还是两段式查询，JSP 一行不用改。


## 五、Mapper：动态条件 + 标签筛选

### 1. 列表查询（全篇最复杂的 SQL）

```xml
<select id="findArticleList" resultType="com.example.blog.vo.ArticleVO">
    SELECT a.id, a.title, a.summary, a.views, a.likes,
           a.comment_count AS commentCount, a.create_time AS createTime,
           u.nickname AS authorNickname, c.name AS categoryName
    FROM article a
    LEFT JOIN sys_user u ON a.user_id = u.id
    LEFT JOIN category c ON a.category_id = c.id
    <where>
        a.status = 1
        <if test="keyword != null and keyword != ''">
            AND (a.title LIKE CONCAT('%', #{keyword}, '%')
                 OR a.content LIKE CONCAT('%', #{keyword}, '%'))
        </if>
        <if test="categoryId != null">AND a.category_id = #{categoryId}</if>
        <if test="userId != null">AND a.user_id = #{userId}</if>
        <if test="tagId != null">
            AND EXISTS (SELECT 1 FROM article_tag at
                        WHERE at.article_id = a.id AND at.tag_id = #{tagId})
        </if>
    </where>
    ORDER BY a.create_time DESC
</select>
```

两个细节：

- **标签筛选用 `EXISTS` 而不是 `JOIN article_tag`**。用 `JOIN` 时，一篇文章有 3 个标签、筛某个标签会得到 1 行（没问题）；但如果同时 `JOIN` 了评论表，行数就会相乘，`COUNT` 和列表一起虚高。`EXISTS` 是「存不存在」的语义，不放大行数，这是多对多筛选的默认写法。
- **`LIKE CONCAT('%', #{keyword}, '%')` 用 `#{}` 不用 `${}`**：`${}` 是字符串拼接，`keyword` 传 `' OR 1=1 --` 就是 SQL 注入；`#{}` 走 `PreparedStatement` 占位符。代价是 `LIKE '%x%'` 左模糊用不上索引——数据量上万再上全文索引或 ES，别在课程项目里提前优化。

### 2. 接口清单：方法名就是文档

```java
public interface ArticleMapper {
    List<ArticleVO> findArticleList(@Param("keyword") String keyword,
                                    @Param("categoryId") Long categoryId,
                                    @Param("tagId") Long tagId,
                                    @Param("userId") Long userId,
                                    @Param("status") Integer status);

    long countByCondition(@Param("keyword") String keyword,
                          @Param("categoryId") Long categoryId,
                          @Param("tagId") Long tagId,
                          @Param("userId") Long userId,
                          @Param("status") Integer status);

    Article findDetailById(Long id);
    List<String> findTagNamesByArticleId(Long articleId);
    long countByCategoryId(Long categoryId);
    int insert(Article article);          // useGeneratedKeys 回填 id
    int update(Article article);
    int deleteById(Long id);
    int incrementViews(Long id);
    int incrementLikes(Long id);
    int decrementLikes(Long id);          // XML 里带 likes > 0，防减成负数
    int updateCommentCount(@Param("id") Long id, @Param("delta") int delta);
}
```

四条命名约定，照做能省很多沟通成本：`find*` 查集合或单条、`count*` 只回数字、`insert/update/delete*` 改数据、`increment*/decrement*` 是**原子的字段自增**——不要「查出来在内存里 +1 再 update」，那是教科书级的并发丢更新（两个请求同时读到 `likes=10`，都写回 11）。参数超过两个一律 `@Param` 命名，否则 XML 里只能写 `arg0`、`param1`。

### 3. 详情：association 映射作者与分类

```xml
<resultMap id="articleDetailMap" type="com.example.blog.entity.Article">
    <id column="id" property="id"/>
    <result column="comment_count" property="commentCount"/>
    <association property="author" javaType="com.example.blog.entity.User">
        <id column="u_id" property="id"/>
        <result column="u_nickname" property="nickname"/>
    </association>
    <association property="category" javaType="com.example.blog.entity.Category">
        <id column="c_id" property="id"/>
        <result column="c_name" property="name"/>
    </association>
</resultMap>

<select id="findDetailById" resultMap="articleDetailMap">
    SELECT a.*, u.id AS u_id, u.nickname AS u_nickname,
           c.id AS c_id, c.name AS c_name
    FROM article a
    LEFT JOIN sys_user u ON a.user_id = u.id
    LEFT JOIN category c ON a.category_id = c.id
    WHERE a.id = #{id}
</select>
```

`a.*` 和 `u.id AS u_id` 必须**起别名**：两张表都有 `id`，不起别名时 MyBatis 按列名取值，主表的 `id` 会被关联表的 `id` 覆盖——症状是「文章详情页作者 ID 变成了文章 ID」。用 `<association>` 时列名冲突永远显式 `AS`，这条经验值 30 分钟调试。

> **💡 深挖：PageHelper 遇到多表 JOIN，为什么会把你的 count 改错**

`PageHelper.startPage()` 的原理是拦截 `Executor.query`，把原 SQL 改写成两条：`SELECT count(0) FROM (原SQL) tmp_count`（默认）和带 `LIMIT` 的分页语句。它对**简单单表**会做智能简化——把 `SELECT` 列换成 `count(0)`、把 `ORDER BY` 删掉。但遇到 `LEFT JOIN` + 子查询时，简化可能生成 `SELECT count(0) FROM article a LEFT JOIN ...`，行数被关联表放大，于是「共 53 条」而实际只有 20 篇。

三种解法，按推荐顺序：

1. **把 `count` 语句写死**（最稳）：`countByCondition` 单独一条 SQL、不连表、条件手写一遍，`PageInfo` 用 `new PageInfo<>(list)` 拿不到准确 total 时，就自己 new `PageResult<>(list, total, page, size)`。代价是多写一条 SQL，收益是 `total` 永远正确。
2. `PageHelper.startPage(page, size, true)` 之后调 `PageHelper.stopPage()` 之类的手动控制——只在你确定 SQL 形状安全时可用。
3. 分页前先把 id 捞出来再回表：`SELECT id FROM ... LIMIT` → `WHERE id IN (...)`，两段式，避免 JOIN 参与分页。

判断标准很简单：**只要 `total` 的数值和你肉眼看数据库条数对不上，就是 count 被改写了**，不要去怀疑前端分页组件。

## 六、Service 与事务：全篇的核心

### 1. 权限校验放在 Service，不放在 Controller

```java
@Transactional(rollbackFor = Exception.class)
public void update(ArticleDTO dto, Long userId) {
    Article old = articleMapper.findDetailById(dto.getId());
    if (old == null) throw new BusinessException(404, "文章不存在");
    if (!old.getUserId().equals(userId)) {
        throw new BusinessException(403, "无权编辑他人文章");   // 只有作者本人能改
    }
    articleMapper.update(toEntity(dto));
    articleTagMapper.deleteByArticleId(dto.getId());       // 标签「先删后插」
    if (dto.getTagIds() != null && !dto.getTagIds().isEmpty()) {
        articleTagMapper.batchInsert(dto.getId(), dto.getTagIds());
    }
}
```

为什么在 Service 而不是 Controller：**接口层不止一个入口**。页面版 `ArticleController` 和接口版 `ArticleApiController` 都会调 `update`，校验只写一份才不会漏。在 Controller 里靠 `@PreAuthorize` 或手写 `if` 的项目，一旦加了新的入口（比如后台管理），权限就悄悄丢了。

### 2. 发布文章：多对多关联必须同一个事务

```java
@Transactional(rollbackFor = Exception.class)
public Long publish(ArticleDTO dto, Long userId) {
    Article article = toEntity(dto);
    article.setUserId(userId);
    if (article.getStatus() == null) article.setStatus(1);
    articleMapper.insert(article);                    // useGeneratedKeys 回填 id
    if (dto.getTagIds() != null && !dto.getTagIds().isEmpty()) {
        articleTagMapper.batchInsert(article.getId(), dto.getTagIds());
    }
    return article.getId();
}
```

```xml
<insert id="insert" useGeneratedKeys="true" keyProperty="id">
    INSERT INTO article(title, content, summary, user_id, category_id, status)
    VALUES(#{title}, #{content}, #{summary}, #{userId}, #{categoryId}, #{status})
</insert>

<insert id="batchInsert">
    INSERT INTO article_tag(article_id, tag_id) VALUES
    <foreach collection="tagIds" item="tagId" separator=",">
        (#{articleId}, #{tagId})
    </foreach>
</insert>
```

> **💡 深挖：为什么「先 insert 文章 → 拿 id → 批量 insert 关联表」必须包在一个事务里**

`article_tag.article_id` 依赖主表刚生成的 id，这条链有三个天然的顺序约束：①`useGeneratedKeys` 只有在 `insert` 执行后才回填 `article.id`，所以拿不到 id 就没法写关联表；②两条 insert 是**两次独立的数据库操作**，没有事务时 MyBatis 各开一个连接、各自提交；③中间任何一步失败（标签 id 已被别人删掉触发外键约束、`tagIds` 里混进 `null`、连接池取连接超时）都会留下**只有文章没有标签**的半成品数据。

这种数据最恶心的地方在于它不报错：文章正常显示，只是标签云里找不到它，用户重新编辑保存一次「又好了」，于是永久留在库里。所以 `batchInsert` 必须在 `publish` 的事务里，并且 `@Transactional(rollbackFor = Exception.class)` 要显式写——默认只回滚 `RuntimeException`，而 `SQLException` 是检查异常（Day 13 失效场景第 4 条）。

`ExecutorType.BATCH` 的批量插入是另一个话题：它把 N 条 `INSERT` 攒成一个 `JDBC batch`，网络往返从 N 次降到 1 次，1 万行从「几十秒」到「一两秒」。但**它不能和已有的注解事务混用**（`Cannot change the ExecutorType when there is an existing transaction`），正确姿势是 `SqlSessionTemplate` 用 `BATCH` 另开一个 `SqlSession`，或者干脆走 `foreach` 多值 INSERT——本项目标签最多十来个，`foreach` 足够。

### 3. 点赞：唯一索引 + 幂等

```java
@Transactional(rollbackFor = Exception.class)
public boolean toggle(Long userId, Long articleId) {
    try {
        likeMapper.insert(userId, articleId);       // uk_user_article 兜底
        articleMapper.incrementLikes(articleId);
        return true;
    } catch (DuplicateKeyException e) {
        likeMapper.delete(userId, articleId);       // 已点赞 → 取消
        articleMapper.decrementLikes(articleId);
        return false;
    }
}
```

> **💡 深挖：为什么点赞防重必须靠数据库唯一索引，而不是「先查后插」**

「先 `SELECT` 有没有点过，没有就 `INSERT`」在单线程下永远正确，在多线程/多标签页下必错：两个请求同时查到「没点过」，然后都去 `INSERT`，两条记录都进库，`likes` 加 2。这不是理论问题，是双击点赞按钮的常规操作。查和插之间的时间窗**任何应用层代码都关不上**，只有数据库的唯一索引能在写入瞬间做原子性判定。

所以设计成：`UNIQUE KEY uk_user_article (user_id, article_id)`，插入冲突时 MySQL 抛 `DuplicateKeyException`（Spring 把 `SQLIntegrityConstraintViolationException` 翻译过来的），catch 到就当作「已点赞」走取消分支。这样接口天然幂等：同一个用户连点 5 次，结果是「赞-取消-赞-取消-赞」，计数永远和明细一致。

一个必须注意的陷阱：**catch 在事务方法内部不会回滚，但当前事务已经被标记为 rollback-only**。上面这段代码能用，是因为 `insert` 失败那条 SQL 本身没有改任何数据，后续 `delete` + `decrementLikes` 在同一事务里提交没有问题；但如果 `insert` 之前还做了别的写操作，Spring 会在提交时抛 `UnexpectedRollbackException`。更安全的做法是把「查重」和「写」拆成两个事务方法（或直接 `INSERT ... ON DUPLICATE KEY UPDATE`），让冲突只影响一条语句。

### 4. 评论树：递归查询 vs 一次查全量

一级评论 + 无限层回复，表里只有一个 `parent_id`。两种查法：

| 方案 | 做法 | 查询次数 | 适合 |
|------|------|----------|------|
| 递归查询 | 每条评论再查一次子评论 | 1 + N（N=评论数） | 树深、评论上万 |
| 一次查全量 + 内存组树 | `WHERE article_id=?` 一次拿回，Java 里按 `parent_id` 挂孩子 | 1 | 文章详情页，评论几十~几百 |

```java
// 一次查全量，内存组树（推荐给课程项目）
public List<CommentVO> findTree(Long articleId) {
    List<CommentVO> all = commentMapper.findByArticleId(articleId);  // 一条 SQL
    Map<Long, CommentVO> byId = all.stream()
            .collect(Collectors.toMap(CommentVO::getId, c -> c));
    List<CommentVO> roots = new ArrayList<>();
    for (CommentVO c : all) {
        if (c.getParentId() == null) {
            roots.add(c);
        } else {
            CommentVO parent = byId.get(c.getParentId());
            if (parent != null) parent.getChildren().add(c);
        }
    }
    return roots;
}
```

> **💡 深挖：为什么课程项目应该用「一次查全量在内存组树」**

递归查询的问题不是慢，是**不可控**：每层一次 SQL，N+1；如果有人在数据里造了个环（`parent_id` 指回自己或互相指），递归直接栈溢出；MySQL 8 的 `WITH RECURSIVE` 能一次查完，但 MyBatis 映射成树仍然要自己写映射逻辑，复杂度并不更低。

内存组树则是**责任清晰**：数据库只负责「把这篇文章的评论都拿出来」，树结构是展示层的事。它天然免疫循环引用（找不到 `parent` 就当根），天然免疫深度（没有递归调用），一次数据库往返也最容易优化——加个 `idx_article_id` 就是索引扫描。唯一的代价是一次性把几百行读进内存，这在「一篇文章的评论」这个量级下完全不是问题。真正要换方案的门槛是「评论十万级、需要分页折叠」，那时才上 `WITH RECURSIVE` 或闭包表。


### 5. 用户注册与登录：密码到底怎么存

```java
@Service
public class UserServiceImpl implements UserService {

    private static final String SALT = "blog@2024";   // 课程项目：盐写死即可

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void register(RegisterDTO dto) {
        if (userMapper.findByUsername(dto.getUsername()) != null) {
            throw new BusinessException(400, "用户名已存在");
        }
        User u = new User();
        u.setUsername(dto.getUsername());
        u.setNickname(dto.getNickname() == null ? dto.getUsername() : dto.getNickname());
        u.setPassword(MD5Util.md5(dto.getPassword() + SALT));   // 加盐后再哈希
        u.setRole("USER");
        u.setStatus(1);
        userMapper.insert(u);
    }

    @Override
    public User login(String username, String rawPassword) {
        User u = userMapper.findByUsername(username);
        if (u == null || !u.getPassword().equals(MD5Util.md5(rawPassword + SALT))) {
            return null;                       // 用户名错和密码错给同一个提示，别泄露账号是否存在
        }
        if (u.getStatus() == 0) throw new BusinessException(403, "账号已被禁用");
        u.setPassword(null);                   // 绝不把密码哈希放进 Session
        return u;
    }
}
```

- 注册的「先查重再插入」和点赞一样有并发窗，最终防线是 `uk_username` 唯一索引；`findByUsername` 只是为了给出友好提示。
- **MD5 + 盐是课程项目的下限，不是正确答案**。真实项目用 BCrypt，它自带随机盐、可调计算强度；面试被问「MD5 存密码有什么问题」，答案是：无盐 MD5 可被彩虹表反查，MD5 计算太快，加盐只提高成本不改变算法缺陷。
- 登录成功把 `User` 放 Session 前**先把 `password` 置 null**——否则整个会话期间密码哈希都在内存里，Session 一旦被序列化落盘就跟着出去了。

> ⚠️ 拦截器放行 `/article/*` 会**同时放行** `/article/write`，症状是「未登录也能打开写文章页，提交时才 401」。要么把写文章路径改成 `/write`，要么在 `excludePathPatterns` 里写精确模式如 `/article/[0-9]+`，只放行详情页。

### 6. 分类与标签：最简单 Service 最容易漏的三件事

```java
@Service
public class CategoryServiceImpl implements CategoryService {

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        long used = articleMapper.countByCategoryId(id);
        if (used > 0) {
            throw new BusinessException(400, "该分类下还有 " + used + " 篇文章，不能删除");
        }
        categoryMapper.deleteById(id);
    }
}
```

三件事：①**删除前查引用**，否则文章 `category_id` 悬空，详情页分类名显示空；②**名字唯一靠 `uk_name`**，`INSERT` 冲突抛 `DuplicateKeyException`，在全局异常里把它翻译成「分类已存在」而不是 500；③**标签是纯多对多**，删标签要么连 `article_tag` 一起删（同一事务），要么直接禁止删除有引用的标签——课程项目选后者更省事。

## 七、Controller：页面与接口分成两套

页面控制器（返回视图名）和接口控制器（返回 JSON）分开写，**同一份 Service**：

```java
@Controller
public class PageController {
    private final ArticleService articleService;
    // 构造器注入，@Autowired 可省

    @GetMapping("/")
    public String index(@RequestParam(required = false) String keyword,
                        @RequestParam(required = false) Long categoryId,
                        @RequestParam(required = false) Long tagId,
                        @RequestParam(defaultValue = "1") int page,
                        Model model) {
        model.addAttribute("pageResult",
                articleService.findPage(keyword, categoryId, tagId, null, 1, page, 10));
        model.addAttribute("categories", categoryService.findAll());
        model.addAttribute("tags", tagService.findAll());
        return "index";                       // → /WEB-INF/views/index.jsp
    }

    @GetMapping("/article/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("article", articleService.findDetail(id));  // 查不到会抛 404
        model.addAttribute("comments", commentService.findTree(id));
        return "article-detail";
    }
}
```

```java
@RestController
@RequestMapping("/api/articles")
public class ArticleApiController {

    @PostMapping
    public Result<Long> publish(@RequestBody @Valid ArticleDTO dto, HttpSession session) {
        User user = (User) session.getAttribute("loginUser");   // 拦截器已保证非空
        return Result.success(articleService.publish(dto, user.getId()));
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id,
                               @RequestBody @Valid ArticleDTO dto,
                               HttpSession session) {
        dto.setId(id);
        User user = (User) session.getAttribute("loginUser");
        articleService.update(dto, user.getId());       // 权限在 Service 里查原对象判
        return Result.success();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id, HttpSession session) {
        articleService.delete(id, ((User) session.getAttribute("loginUser")).getId());
        return Result.success();
    }

    @PostMapping("/{id}/like")
    public Result<Boolean> like(@PathVariable Long id, HttpSession session) {
        return Result.success(likeService.toggle(
                ((User) session.getAttribute("loginUser")).getId(), id));
    }
}
```

三点约定：

- **`id` 从 `@PathVariable` 来，`userId` 从 `Session` 来**，绝不用请求体里的 `userId`。用请求体就是「谁都能编辑别人的文章」。
- 页面版失败走重定向 + `RedirectAttributes` 提示（PRG 模式防刷新重复提交），接口版失败抛 `BusinessException` 交给全局异常——两套出口，别混。
- 列表接口的 `page` / `size` 一定要有 `defaultValue`，否则 `?page=` 传空串直接 500（`IllegalArgumentException: For input string: ""`）。

### 补充：用户与评论接口控制器（Session 与 `@Valid`）

```java
@RestController
@RequestMapping("/api/users")
public class UserApiController {

    @PostMapping("/register")
    public Result<Void> register(@RequestBody @Valid RegisterDTO dto) {
        userService.register(dto);
        return Result.success();
    }

    @PostMapping("/login")
    public Result<User> login(@RequestBody @Valid LoginDTO dto, HttpSession session) {
        User user = userService.login(dto.getUsername(), dto.getPassword());
        if (user == null) throw new BusinessException(401, "用户名或密码错误");
        session.setAttribute("loginUser", user);      // 会话里只放脱敏后的对象
        return Result.success(user);
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpSession session) {
        session.invalidate();
        return Result.success();
    }

    @GetMapping("/me")
    public Result<User> me(HttpSession session) {
        User user = (User) session.getAttribute("loginUser");
        if (user == null) throw new BusinessException(401, "未登录");
        return Result.success(user);
    }
}
```

```java
@RestController
@RequestMapping("/api/comments")
public class CommentApiController {

    @GetMapping("/article/{articleId}")
    public Result<List<CommentVO>> list(@PathVariable Long articleId) {
        return Result.success(commentService.findTree(articleId));   // 直接返回树
    }

    @PostMapping
    public Result<Void> add(@RequestBody @Valid CommentDTO dto, HttpSession session) {
        User user = (User) session.getAttribute("loginUser");
        commentService.add(dto, user.getId());
        return Result.success();
    }
}
```

登录接口这里**抛异常而不是返回 `Result.error(401, ...)`**，是因为「用户名或密码错误」在业务上是可预期错误，交给全局异常能保证所有接口的错误形状一致；而真正未登录（拦截器挡下的）走 HTTP 401，让前端 axios 拦截器统一跳登录页。两套语义别混：**HTTP 401 表示「你没身份」，`code:401` 表示「这次业务操作失败」**。

## 八、拦截器、全局异常与 `Result<T>`：三道闸

> **💡 深挖：登录校验、异常、返回值，三道闸各自负责什么**

一个请求的失败有三种性质，对应三个处理位置，放错位置就会出现「有的接口返回 401 有的返回 200 里套 401」：

| 闸口 | 位置 | 管什么 | 典型产物 |
|------|------|--------|----------|
| ① 拦截器 | `preHandle`，方法**之前** | 身份、权限前置：没登录直接挡 | 401 JSON 或重定向到登录页 |
| ② 全局异常 | `@RestControllerAdvice` | 方法**内部**抛出的已知错误 | `Result(403, "无权编辑他人文章")` |
| ③ 统一返回 | `Result<T>` 包装正常结果 | 成功路径的形状统一 | `{"code":200,"msg":"ok","data":...}` |

```java
public class LoginInterceptor implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest req, HttpServletResponse resp, Object handler)
            throws Exception {
        HttpSession session = req.getSession(false);
        Object user = session == null ? null : session.getAttribute("loginUser");
        if (user != null) return true;

        if (isAjax(req)) {                       // 接口请求：401 + JSON，前端能识别
            resp.setStatus(401);
            resp.setContentType("application/json;charset=UTF-8");
            resp.getWriter().write("{\"code\":401,\"msg\":\"请先登录\"}");
        } else {                                 // 页面请求：重定向，用户看到登录页
            resp.sendRedirect(req.getContextPath() + "/login");
        }
        return false;                            // 中断：不进 Controller，也不走视图
    }
}
```

`return false` 之后 `postHandle` 和 `afterCompletion` 的行为要记清：**本拦截器的 `afterCompletion` 不会执行，后续拦截器的 `preHandle` 不会执行，Controller 和视图渲染都不会发生**——响应完全由你在 `preHandle` 里写的内容决定。这也是它比 Filter 好用的地方：Filter 里拿不到「这次请求将要进入哪个方法」，没法做「除了 `/api/public/**` 之外都要登录」这种基于映射的判断。

```java
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(BusinessException.class)
    public Result<Void> handleBusiness(BusinessException e) {      // 业务异常：可预期
        return Result.error(e.getCode(), e.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<Void> handleValid(MethodArgumentNotValidException e) {   // @Valid 失败
        String msg = e.getBindingResult().getFieldErrors().stream()
                .map(FieldError::getDefaultMessage)
                .collect(Collectors.joining("；"));
        return Result.error(400, msg);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleOther(Exception e) {                 // 兜底：不可预期
        log.error("未捕获异常", e);                                 // 一定要打日志
        return Result.error(500, "系统繁忙，请稍后再试");              // 别把 e.getMessage() 抛给用户
    }
}
```

两个细节：`@RestControllerAdvice` 只能处理**进入 Controller 之后**抛出的异常，拦截器里 `return false` 的 401、Filter 里抛的异常它都接不到；兜底分支不要把 `e.getMessage()` 直接返回前端，SQL 报错信息会暴露表名和字段名（`Unknown column 'a.statuss'` 直接把你的库结构送出去了）。

## 九、JSP 视图：只留三处关键

视图层不逐页贴，三个必须掌握的写法：

```jsp
<%-- ① 公共头：登录态判断 + 上下文路径 --%>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<c:choose>
  <c:when test="${not empty sessionScope.loginUser}">
    <a href="${ctx}/article/write">写文章</a>
    <a href="${ctx}/user/${sessionScope.loginUser.id}">${sessionScope.loginUser.nickname}</a>
  </c:when>
  <c:otherwise><a href="${ctx}/login">登录</a></c:otherwise>
</c:choose>
```

```jsp
<%-- ② 评论列表：父评论昵称用连表字段直接显示，不再递归 --%>
<c:forEach items="${comments}" var="c">
  <li>
    <strong>${c.userNickname}</strong>
    <c:if test="${not empty c.parentNickname}">回复 <strong>${c.parentNickname}</strong></c:if>
    <p><c:out value="${c.content}"/></p>       <%-- 转义，防 XSS --%>
  </li>
</c:forEach>
```

```javascript
// ③ 点赞：fetch + X-Requested-With，让拦截器知道你期望 JSON
async function toggleLike(id) {
  const res = await fetch(`${ctx}/api/articles/${id}/like`, {
    method: 'POST',
    headers: { 'X-Requested-With': 'XMLHttpRequest' }   // 关键：拦截器靠它区分 AJAX
  });
  const data = await res.json();
  if (data.code === 200) location.reload();
  else alert(data.msg);
}
```

- `${c.content}` 直接输出会被当 HTML 执行，注释里带 `<script>` 就是存储型 XSS。统一用 `<c:out>` 或 `${fn:escapeXml(...)}`。
- 写文章的 `<input type="checkbox" name="tagIds" value="${t.id}">` 多选，JS 里用 `fd.getAll('tagIds').map(Number)` 才拿到数组；`fd.get('tagIds')` 只拿到第一个。
- 所有 `href` 都要拼 `${ctx}`。部署在 `blog-system` 上下文时，`/article/1` 会跳到 `localhost:8080/article/1`（根路径），直接 404。


### 补充：首页与写文章页骨架

```jsp
<%-- index.jsp：列表 + 侧栏，样式交给 css --%>
<jsp:include page="common/header.jsp"/>
<div class="container">
  <div class="article-list">
    <c:forEach items="${pageResult.list}" var="a">
      <div class="card">
        <h3><a href="${ctx}/article/${a.id}">${a.title}</a></h3>
        <p>${a.summary}</p>
        <span>${a.authorNickname}</span> · <span>${a.categoryName}</span>
        · <span>${a.views} 阅读</span>
        <c:forEach items="${a.tags}" var="t"><span class="tag">${t}</span></c:forEach>
      </div>
    </c:forEach>
    <c:if test="${pageResult.pages > 1}">
      <c:if test="${pageResult.pageNum > 1}">
        <a href="${ctx}/?page=${pageResult.pageNum - 1}&categoryId=${categoryId}&tagId=${tagId}&keyword=${keyword}">上一页</a>
      </c:if>
      <span>第 ${pageResult.pageNum}/${pageResult.pages} 页，共 ${pageResult.total} 篇</span>
      <c:if test="${pageResult.pageNum < pageResult.pages}">
        <a href="${ctx}/?page=${pageResult.pageNum + 1}&categoryId=${categoryId}&tagId=${tagId}&keyword=${keyword}">下一页</a>
      </c:if>
    </c:if>
  </div>
  <aside>
    <c:forEach items="${categories}" var="c">
      <a href="${ctx}/?categoryId=${c.id}">${c.name}</a>
    </c:forEach>
    <c:forEach items="${tags}" var="t">
      <a href="${ctx}/?tagId=${t.id}">${t.name}</a>
    </c:forEach>
  </aside>
</div>
```

```jsp
<%-- article-write.jsp：标签用同名 checkbox 提交数组 --%>
<form id="articleForm">
  <input name="title" required maxlength="200" placeholder="标题">
  <input name="summary" maxlength="500" placeholder="摘要">
  <select name="categoryId">
    <option value="">请选择分类</option>
    <c:forEach items="${categories}" var="c">
      <option value="${c.id}">${c.name}</option>
    </c:forEach>
  </select>
  <c:forEach items="${tags}" var="t">
    <label><input type="checkbox" name="tagIds" value="${t.id}">${t.name}</label>
  </c:forEach>
  <textarea name="content" rows="18" required></textarea>
  <button type="submit">发布</button>
</form>
```

翻页链接把 `categoryId`、`tagId`、`keyword` 全带上——`PageController.index` 里已经把这三个放进了 `Model`，就是给这里用的。漏一个，翻页就变回「全站列表」。

## 十、验收与 curl 自测

八条硬验收，一条不过就别说做完了：

| # | 验收点 | 怎么验 |
|---|--------|--------|
| 1 | 首页列表带作者/分类/标签/浏览量，分页正确 | 点第二页，URL 变 `?page=2` |
| 2 | 分类、标签、关键词三种筛选可叠加 | `?categoryId=1&tagId=2&keyword=Spring` |
| 3 | 未登录访问 `/article/write` 跳登录页 | 无痕窗口直接开链接 |
| 4 | 发布文章带 2 个标签，`article_tag` 有 2 行 | `SELECT * FROM article_tag WHERE article_id=?` |
| 5 | 发布中途失败全部回滚 | Service 里 `batchInsert` 前 `throw new RuntimeException()`，两张表都无新数据 |
| 6 | 同一用户连点 5 次赞，`likes` 与 `like_record` 一致 | 连点，再看 `SELECT COUNT(*) FROM like_record` |
| 7 | 他人文章编辑接口返回 403 | 用另一个账号的 Cookie 调 `PUT /api/articles/{id}` |
| 8 | 中文标题不乱码、发布时间不差 8 小时 | 发一篇中文标题，看详情页 |

```bash
# 登录 → 拿 Cookie
curl -i -c cookie.txt -H "Content-Type: application/json" \
  -d '{"username":"zhangsan","password":"123456"}' \
  http://localhost:8080/blog-system/api/users/login

# 发文章（带标签）
curl -b cookie.txt -H "Content-Type: application/json" \
  -d '{"title":"测试","content":"内容","categoryId":1,"tagIds":[1,2]}' \
  http://localhost:8080/blog-system/api/articles

# 点赞两次（应为 赞→取消，且不抛 500）
curl -b cookie.txt -X POST http://localhost:8080/blog-system/api/articles/1/like
curl -b cookie.txt -X POST http://localhost:8080/blog-system/api/articles/1/like
```

## 十一、常见坑与排错

| 现象（具体报错/表现） | 根因 | 修复 |
|------------------------|------|------|
| 页面 CSS 全丢，`No mapping for GET /css/style.css` | 静态资源被 `DispatcherServlet` 接走 | `addResourceHandlers("/static/**")` + 拦截器 exclude |
| 列表 `total` 是 53、实际 20 篇 | PageHelper 改写的 count 被 JOIN 放大 | count 单独写一条不连表的 SQL |
| 详情页作者 ID 变成文章 ID | `a.id` 与 `u.id` 同名列覆盖 | 关联列全起别名 `u_id` |
| 首页 500 `Unknown column 'a.statuss'` | XxxMapper.xml 手误，MyBatis 只报列名 | 看控制台打印的 SQL 原文 |
| 发文章成功但标签没进库 | `publish` 上没有 `@Transactional`，或自调用绕过代理 | 事务放 Service 公有方法 + `rollbackFor` |
| 连点两次赞 `likes` 变成 2、`like_record` 只有 1 行 | 没用唯一索引，先查后插有并发窗 | `uk_user_article` + catch `DuplicateKeyException` |
| 评论回复不显示在某条评论下 | `findByArticleId` 按时间平铺返回，前端没组树 | 内存组树后返回 `children` |
| `@Valid` 不生效，非法数据照进库 | Controller 少了 `@Valid`，或异常被 `catch` 吞了 | 加 `@Valid`，交给全局异常处理 |
| 中文标题变成 `???` | `CharacterEncodingFilter` 没配或 `forceEncoding` 为 false | `getServletFilters()` 里配 UTF-8 强制 |
| `Property 'sqlSessionFactory' ... are required` | `@MapperScan` 扫到了子容器 | Mapper 扫描只写在 `RootConfig` |
| 时间差 8 小时 | JDBC URL 缺 `serverTimezone=Asia/Shanghai` | 补上 |
| 未登录调接口返回登录页 HTML | `isAjax` 判断失效 | 前端请求带 `X-Requested-With` 或 `Accept: application/json` |
| `Cannot change the ExecutorType when there is an existing transaction` | `BATCH` 执行器与注解事务混用 | 别混，或改 `foreach` 多值 INSERT |
| 编辑文章把标签全丢了 | 忘了「先删后插」 | `deleteByArticleId` + `batchInsert` 同事务 |

## 十二、递进式练习

### 任务 1（基础）：跑通一条链路，约 1 小时

发一篇带 2 个标签的文章，用 `curl` 查到 `article` 和 `article_tag` 都有数据，首页能显示标签。

**验收**：`SELECT COUNT(*) FROM article_tag WHERE article_id = <新id>` 返回 2；首页该卡片显示两个标签。

### 任务 2（综合）：制造并修复一个事务 bug，约 1.5 小时

注释掉 `publish` 上的 `@Transactional`，在 `batchInsert` 前手动 `throw new RuntimeException()`，观察库里出现的「有文章无标签」脏数据；再恢复注解验证两张表都干净。

**验收**：无注解时 `article` 多一行、`article_tag` 无对应行；有注解时两张表都无新增，日志里有 `Rollback` 或 `SqlSession was not registered for synchronization` 之外的正常回滚痕迹。

### 任务 3（进阶）：点赞的并发与幂等，约 1 小时

用两个终端（或两个浏览器标签）同时点同一个赞按钮，观察 `likes` 与 `like_record` 是否一致；再写一个 for 循环连发 10 次请求。

**验收**：`SELECT COUNT(*) FROM like_record WHERE user_id=? AND article_id=?` 永远是 0 或 1，且 `article.likes` 等于全表 `like_record` 行数之和；日志中没有 `UnexpectedRollbackException`。

## 十三、打包部署与从零复现

### 1. 打包成 war 丢进 Tomcat

```bash
mvn clean package                 # target/blog-system.war
# 复制到 %TOMCAT_HOME%/webapps/ 下，bootstrp/startup 启动
# 访问 http://localhost:8080/blog-system/
```

- `finalName` 决定上下文路径：`<finalName>blog-system</finalName>` → `/blog-system/`。所以前端所有链接都要拼 `${pageContext.request.contextPath}`。
- `jakarta.servlet-api` 必须 `provided`：否则你的 jar 和 Tomcat 自带的 Servlet API 打架，启动报 `ClassCastException` 或 `NoSuchMethodError: jakarta/servlet/...`。
- 部署后 404 的排查顺序：`webapps/blog-system/WEB-INF/classes/` 有没有 `config/`、`entity/` 包 → `WEB-INF/views/` 有没有 JSP → `classes/db.properties` 是否打进去 → `WEB-INF/lib` 里有没有 `spring-webmvc`。

### 2. 从零复现清单（顺序别乱）

| 步骤 | 做什么 | 通过标准 |
|------|--------|----------|
| 1 | 建库建表 + 初始化数据 | `SHOW TABLES` 出七张 |
| 2 | pom 依赖 | `mvn dependency:tree` 里没有 `javax.*` |
| 3 | `db.properties` | Navicat 能用同一份账号连上 |
| 4 | `RootConfig` 三件套（数据源 / Mapper / 事务） | 启动无 `DataSource` 相关异常 |
| 5 | `WebConfig` + `WebAppInitializer` | 访问 `/` 不 404（哪怕返回空白页） |
| 6 | entity / dto / vo | 编译通过 |
| 7 | Mapper 接口 + XML | 控制台能打印出 SQL 和参数 |
| 8 | Service + 事务 | 手动抛异常能回滚 |
| 9 | Controller | `curl` 能拿到 `Result` |
| 10 | 拦截器 + 全局异常 + `Result` | 401/403/400 全是 JSON |
| 11 | JSP 页面 | 中文不乱码、样式正常加载 |
| 12 | 打 war 部署独立 Tomcat | 换个端口也能起来 |

前 5 步不通就别往下写业务代码——SSM 项目一半的调试时间浪费在「配置没通就写业务，报错分不清是配置还是代码」。

## 十四、小结

### 一句话记住

1. **关联保存靠事务**：先 insert 主表拿 id → 再批量 insert 关联表，两步必须同一事务。
2. **防重靠唯一索引**：应用层的「先查后插」在并发下必然失效，`DuplicateKeyException` 是正常分支不是错误。
3. **分页靠可数的 count**：`total` 不对就怀疑 PageHelper 改写，别怀疑前端。
4. **权限在 Service 判**：所有入口共用一份校验，才不会有第二个入口漏掉。
5. **失败分三道闸**：拦截器挡身份、全局异常接错误、`Result<T>` 统一成功。

### 高频面试题

**问：为什么 `article_tag` 要建 `(article_id, tag_id)` 联合主键，还要单独建 `idx_tag_id`？**
答：联合主键兼做唯一约束，从 `article_id` 出发的查询（某文章的标签）走最左前缀；反查「某标签下的文章」`WHERE tag_id=?` 用不上这个索引，会退化成全表扫描，所以必须为 `tag_id` 单独建索引。

**问：点赞为什么用 `try/catch DuplicateKeyException` 而不是先查一次？**
答：查和插之间存在时间窗，两个并发请求会同时查到「未点赞」然后都插入。唯一索引由数据库在写入时原子判定，是唯一可靠手段。catch 到异常说明已点过，正好当取消分支用，接口天然幂等。

**问：`@Transactional` 加在 `Controller` 上行不行？**
答：技术上能生效（Controller 也是 Bean、也会被代理），但错误：事务边界应该包住一个完整的业务用例，Controller 里往往还有视图渲染、参数处理；更关键的是第二个 Controller 复用时得再写一遍。边界放 Service 公有方法，是所有入口共享的唯一位置。

**问：评论树为什么不用递归查？**
答：每层一条 SQL 就是 N+1，且 `parent_id` 一旦形成环就栈溢出。文章详情页评论量级小，一次查全量再按 `parent_id` 在内存挂树，一条 SQL、免疫环、免疫深度，最稳。

**问：PageHelper 的 `total` 为什么会错？**
答：它把原 SQL 改写成 `count` 语句时，遇到 `LEFT JOIN` / 子查询可能生成会放大行数的 SQL，于是 `total` 大于实际文章数。解法是把 count 写成独立的不连表 SQL。

### 两周知识地图

```text
第 1 周：Java Web 基础（不借框架也能做出一个网站）
├── Day 1  HTTP / RESTful / JSON        ← 地基：一个请求到底长什么样
├── Day 2  Servlet 入门                 ← 容器怎么调到你的类
├── Day 3  Servlet 进阶                 ← 转发/重定向、Session、Filter
├── Day 4  JSP / EL / JSTL / MVC        ← 视图层与分层思想
├── Day 5  JDBC / 连接池                ← 没有 ORM 时怎么操作数据库
├── Day 6  MySQL（SQL/索引/事务/设计）   ← 数据库这一侧的硬功夫
└── Day 7  综合实战：用户管理系统         ← 手写 Servlet + JSP + JDBC

第 2 周：主流框架（把第 1 周的手工活交给框架）
├── Day 8  Maven 进阶 + 分层架构         ← 工程化：依赖、目录、分层
├── Day 9  MyBatis 入门                 ← SQL 从 Java 代码搬进 XML
├── Day 10 MyBatis 进阶                 ← 动态 SQL、关联、缓存、分页
├── Day 11 Spring 核心                  ← IoC/DI/AOP：对象与横切归容器管
├── Day 12 Spring MVC                   ← 请求到方法参数，返回值到响应
├── Day 13 SSM 整合 + 声明式事务         ← 三个框架接起来，事务归注解管
└── Day 14 博客系统（本篇）              ← 全部串起来，暴露整合期的坑
```

一句话串起来：**第 1 周学「不借框架怎么实现」，第 2 周学「框架把这件手工活换成了什么」。** 框架的每一处抽象，都能在第 1 周找到它替代的那段手写代码——所以直接上手 Spring Boot 的人，遇到 404、乱码、事务不生效时才无从下手。

### 明日衔接

两周的路线到这儿收尾。接下来建议按这个顺序走，每一步都对应你已经写过的东西：

| 下一步 | 和你已经会的对应 | 学它的理由 |
|--------|------------------|------------|
| Spring Boot | Day 11-13 的所有 `@Configuration` | 自动配置就是把这些配置类写进了 starter |
| MyBatis-Plus | Day 9-10 的 CRUD 与分页 | 单表 CRUD 全部省掉，复杂 SQL 仍写 XML |
| Redis | Day 13 的缓存章节 | 二级缓存换成集中式，解决多实例不一致 |
| 前后端分离 | Day 12 的 `@RestController` + `Result<T>` | 前端换成 Vue，接口一行不用改 |
| 微服务 | Day 14 的分层与事务 | 事务从「本地」变成「分布式」，问题换了名字 |

本篇所有代码都在这个 blog-system 项目里：先跑通验收清单第 1-8 条，再挑一条「拓展方向」（Markdown 编辑、评论审核、全文搜索）把它做完——**加过一个功能，这个项目才算你的**。
