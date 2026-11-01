# Day10：MyBatis 进阶

> 主线：Day10 / 14 · 把 MyBatis 从"能 CRUD"推到"能写业务查询" → 上一篇 Day9 MyBatis 入门 / 下一篇 Day11 Spring 核心
> 本篇解决：动态 SQL 拼不错、关联查询选对型（避开 N+1）、缓存知道什么时候会脏、分页不写错位置。

## 一、动态 SQL

动态 SQL 就是"SQL 里的 if/for"。用它的唯一理由是：**条件可选**，而 Java 里拼字符串既难看又容易漏空格。

### 1. `<if>` 与 test 表达式

```xml
<select id="search" resultType="User">
    SELECT * FROM sys_user
    <where>
        <if test="keyword != null and keyword != ''">
            AND (username LIKE CONCAT('%', #{keyword}, '%')
                 OR nickname LIKE CONCAT('%', #{keyword}, '%'))
        </if>
        <if test="status != null">AND status = #{status}</if>
        <if test="minAge != null">AND age &gt;= #{minAge}</if>
    </where>
    ORDER BY id DESC
</select>
```

| 场景 | 写法 | 备注 |
|---|---|---|
| 字符串非空 | `test="name != null and name != ''"` | 两个条件都要写，`!= null` 不管空串 |
| 数字非空 | `test="age != null"` | `age != 0` 会把 0 当"没填" |
| 集合非空 | `test="ids != null and ids.size() > 0"` | 也可以用 `!ids.isEmpty()` |
| 字符串比较 | `test="type == 'admin'"` | **单引号是字符/字符串字面量**，外层必须是双引号 |
| 更稳的字符串比较 | `test='"admin".equals(type)'` | 避免 OGNL 把单字符当 `char` 比较 |

> ⚠️ XML 里 `<` `>` 要写成 `&lt;` `&gt;`，或用 `<![CDATA[ age >= #{minAge} ]]>`；`&` 要写 `&amp;`。

### 2. `<where>` / `<set>` / `<trim>`：多余的 AND 和逗号去哪了

> **💡 深挖：`<where>` 和 `<set>` 都只是 `<trim>` 的语法糖**
> `WhereSqlNode extends TrimSqlNode`，构造时写死 `prefix="WHERE"`、`prefixOverrides="AND |OR |AND\n|OR\n|AND\t|OR\t"`；`SetSqlNode` 则是 `prefix="SET"`、`suffixOverrides=","`。
> `TrimSqlNode.apply()` 的流程是：先让所有子节点拼出内容 → 去掉首尾空白 → 若**内容非空**才加 `prefix`，否则整段不输出 → 再检查开头是否命中 `prefixOverrides` 里的任一前缀（`|` 分隔，忽略大小写），命中就切掉 → 最后处理 `suffixOverrides`。
> 两个关键推论：① **WHERE 只在有内容时才出现**，所以不会出现空 `WHERE`；② 只处理**开头/结尾**，夹在中间的 `AND` 一条都不会被吃掉。

拿第一节那段 SQL 举例，三种入参的最终形态：

```sql
-- keyword="java", status=1, minAge=null
SELECT * FROM sys_user WHERE (username LIKE ? OR nickname LIKE ?) AND status = ?

-- keyword=null, status=null, minAge=20        ← 第一个 AND 被 cut 掉
SELECT * FROM sys_user WHERE age >= ?

-- 三个条件都为空                            ← prefix 不输出，WHERE 整个消失
SELECT * FROM sys_user ORDER BY id DESC
```

`<set>` 同理（注意它**只在结尾**去逗号）：

```xml
<update id="updateSelective">
    UPDATE sys_user
    <set>
        <if test="nickname != null">nickname = #{nickname},</if>
        <if test="age != null">age = #{age},</if>
    </set>
    WHERE id = #{id}
</update>
```

```sql
-- nickname=null, age=26
UPDATE sys_user SET age = ? WHERE id = ?
-- 全部为空 → 语法错误，Service 层必须拦住"一个字段都没传"的请求
UPDATE sys_user WHERE id = ?
```

等价手写版（理解了这层，`<where>` 出问题就知道往哪查）：

```xml
<trim prefix="WHERE" prefixOverrides="AND |OR ">
    <if test="status != null">AND status = #{status}</if>
</trim>

<trim prefix="SET" suffixOverrides=",">
    <if test="age != null">age = #{age},</if>
</trim>
```

> 💡 书写约定：`AND` 统一写在**每个条件开头**，而不是结尾。这样 `<where>`/`<trim>` 的 `prefixOverrides` 才管得着；写在结尾的话，最后一个条件为真时 SQL 会以悬空 `AND` 收尾。

### 3. `<choose>` / `<when>` / `<otherwise>`

只命中一个分支，等价 Java 的 `switch`：

```xml
<select id="findByCondition" resultType="User">
    SELECT * FROM sys_user
    <where>
        <choose>
            <when test="id != null">AND id = #{id}</when>
            <when test="username != null and username != ''">AND username = #{username}</when>
            <otherwise>AND status = 1</otherwise>
        </choose>
    </where>
</select>
```

### 4. `<foreach>`：IN、批量插入、批量更新

```xml
<!-- ① IN 查询 -->
<select id="findByIds" resultType="User">
    SELECT * FROM sys_user WHERE id IN
    <foreach collection="ids" item="id" open="(" separator="," close=")">#{id}</foreach>
</select>

<!-- ② 多行 INSERT：一条 SQL 插入 N 行，比循环单条插入快一个数量级 -->
<insert id="batchInsert">
    INSERT INTO sys_user(username, password, nickname) VALUES
    <foreach collection="users" item="u" separator=",">
        (#{u.username}, #{u.password}, #{u.nickname})
    </foreach>
</insert>

<!-- ③ 批量更新（MySQL 的 ON DUPLICATE KEY，需要唯一键） -->
<insert id="batchUpsert">
    INSERT INTO sys_user(id, username, nickname) VALUES
    <foreach collection="users" item="u" separator=",">
        (#{u.id}, #{u.username}, #{u.nickname})
    </foreach>
    ON DUPLICATE KEY UPDATE nickname = VALUES(nickname)
</insert>
```

| 属性 | 作用 |
|---|---|
| `collection` | 要遍历的集合名：`@Param` 名，或无注解时的 `list` / `array` |
| `item` | 迭代变量名，元素是对象时用 `#{item.属性}` |
| `index` | List 是下标，Map 是 key |
| `open` / `close` / `separator` | 包裹符号与分隔符 |

> ⚠️ `collection` 命名规则：有 `@Param("ids")` 就写 `ids`；没有 `@Param` 时 List 写 `list`、数组写 `array`。别混着记——混着写的典型报错是 `Parameter 'ids' not found. Available parameters are [collection, list]`。

### 5. `<sql>` / `<include>` / `<bind>`

```xml
<sql id="baseColumns">id, username, nickname, age, email, status, create_time</sql>

<sql id="pageCondition">
    <where>
        <if test="keyword != null and keyword != ''">
            AND (username LIKE CONCAT('%', #{keyword}, '%')
                 OR nickname LIKE CONCAT('%', #{keyword}, '%'))
        </if>
        <if test="status != null">AND status = #{status}</if>
    </where>
</sql>

<select id="findByPage" resultType="User">
    SELECT <include refid="baseColumns"/> FROM sys_user
    <include refid="pageCondition"/>
    ORDER BY id DESC LIMIT #{size} OFFSET #{offset}
</select>
```

`<bind>` 把表达式算成一个变量，适合把 `%` 拼装逻辑收进 XML：

```xml
<select id="search" resultType="User">
    <bind name="pattern" value="'%' + keyword + '%'"/>
    SELECT * FROM sys_user WHERE nickname LIKE #{pattern}
</select>
```

> 💡 想把"列表"和"总数"两条 SQL 的 `where` 完全复用，就把条件抽成上面这种 `<sql>` 片段——**改一处两处同时生效**，这是它最大的价值，而不是"少写几个字"。

## 二、关联查询

### 1. 表与实体

```sql
CREATE TABLE category (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, name VARCHAR(50) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE article (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    title VARCHAR(200) NOT NULL, content LONGTEXT NOT NULL, summary VARCHAR(500),
    user_id BIGINT NOT NULL, category_id BIGINT,
    views INT DEFAULT 0, status TINYINT DEFAULT 1,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE comment (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, article_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL, content VARCHAR(1000) NOT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tag (
    id BIGINT PRIMARY KEY AUTO_INCREMENT, name VARCHAR(50) NOT NULL UNIQUE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE article_tag (
    article_id BIGINT NOT NULL, tag_id BIGINT NOT NULL, PRIMARY KEY (article_id, tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

```java
public class Article {
    private Long id;
    private String title;
    private Long userId;
    // 关联对象：一次查询里能带出来什么，就取决于这里的字段
    private User author;              // 多对一
    private Category category;        // 多对一
    private List<Comment> comments;   // 一对多
    private List<Tag> tags;           // 多对多
    // 省略 getter/setter
}
```

### 2. 多对一：`<association>` 的两种实现

**方式 A：嵌套结果（一条 JOIN）**

```xml
<resultMap id="articleWithAuthorMap" type="Article">
    <id column="id" property="id"/>
    <result column="title" property="title"/>
    <result column="create_time" property="createTime"/>
    <association property="author" javaType="User">
        <id column="u_id" property="id"/>
        <result column="u_username" property="username"/>
        <result column="u_nickname" property="nickname"/>
    </association>
</resultMap>

<select id="findArticleWithAuthor" resultMap="articleWithAuthorMap">
    SELECT a.id, a.title, a.create_time,
           u.id AS u_id, u.username AS u_username, u.nickname AS u_nickname
    FROM article a
    LEFT JOIN sys_user u ON a.user_id = u.id
    WHERE a.id = #{id}
</select>
```

> ⚠️ 两表都有 `id`/`create_time` 时**必须起别名**（`u_id`），否则后一列覆盖前一列，作者就变成文章自己的 id。这是关联查询最高频的错。

**方式 B：嵌套查询（主表一条 + 关联表 N 条）**

```xml
<resultMap id="articleWithAuthorLazyMap" type="Article">
    <id column="id" property="id"/>
    <result column="title" property="title"/>
    <result column="user_id" property="userId"/>
    <!-- column=传给子查询的参数，select=子查询语句 id（namespace.id） -->
    <association property="author"
                 column="user_id"
                 select="com.example.dao.UserMapper.findById"
                 fetchType="lazy"/>
</resultMap>

<select id="findArticleWithAuthorLazy" resultMap="articleWithAuthorLazyMap">
    SELECT id, title, user_id FROM article WHERE id = #{id}
</select>
```

> **💡 深挖：嵌套结果 vs 嵌套查询，本质是"一次大 SQL"换"N+1 次往返"**
> 嵌套结果：`article LEFT JOIN sys_user`，一次往返拿到全部数据，代价是**表越大 JOIN 越贵**，且一对多时会膨胀成笛卡尔积（1 篇文章 × 3 标签 × 4 评论 = 12 行），要靠 `<id>` 告诉 MyBatis "这 12 行是同一个对象"，再由它合并去重。
> 嵌套查询：主查询返回 N 行，再为每行发一条子查询 → **N+1 条 SQL**。列表页 20 条就是 21 次网络往返，即使每次 1ms，光链路就 20ms+；如果循环里访问关联属性（`for (Article a : list) a.getAuthor().getNickname()`），N+1 必然发生。
> 选型口诀：**列表/分页页 → 嵌套结果（或干脆只查 VO 平铺字段）；详情页（1 条主记录）→ 嵌套查询 + 懒加载**，因为详情页 N=1，N+1 退化成 2 条 SQL，反而比一个大 JOIN 便宜，还能享受"没用到就不查"。

### 3. 一对多：`<collection>`

```xml
<resultMap id="articleWithCommentsMap" type="Article">
    <id column="id" property="id"/>
    <result column="title" property="title"/>
    <collection property="comments" ofType="Comment">
        <id column="c_id" property="id"/>
        <result column="c_content" property="content"/>
        <result column="c_user_id" property="userId"/>
        <result column="c_create_time" property="createTime"/>
    </collection>
</resultMap>

<select id="findArticleWithComments" resultMap="articleWithCommentsMap">
    SELECT a.id, a.title,
           c.id AS c_id, c.content AS c_content, c.user_id AS c_user_id, c.create_time AS c_create_time
    FROM article a
    LEFT JOIN comment c ON a.id = c.article_id
    WHERE a.id = #{id}
    ORDER BY c.create_time DESC
</select>
```

> ⚠️ 集合元素类型用 `ofType`（不是 `javaType`）；`<collection>` 里的 `<id>` 也必须写，否则同一评论会出现多次。分步查询版把 `javaType` 换成 `ofType`，其余与 `association` 一致（`column="id"`、`select="...CommentMapper.findByArticleId"`）。

### 4. 多对多：靠中间表

```xml
<resultMap id="articleWithTagsMap" type="Article">
    <id column="id" property="id"/>
    <result column="title" property="title"/>
    <collection property="tags" ofType="Tag">
        <id column="t_id" property="id"/>
        <result column="t_name" property="name"/>
    </collection>
</resultMap>

<select id="findArticleWithTags" resultMap="articleWithTagsMap">
    SELECT a.id, a.title, t.id AS t_id, t.name AS t_name
    FROM article a
    LEFT JOIN article_tag at ON a.id = at.article_id
    LEFT JOIN tag t ON at.tag_id = t.id
    WHERE a.id = #{id}
</select>
```

### 5. 三种关联的选型对照

| 场景 | 写法 | 注意 |
|---|---|---|
| 列表页要显示作者昵称 | **不要用 association**，直接 `resultType` 平铺成 VO 的 `authorNickname` | 少一次对象组装，SQL 可控 |
| 详情页要完整作者对象 | 嵌套查询 + `fetchType="lazy"` | N=1，懒加载收益最大 |
| 一篇文章的评论列表 | `<collection>` + JOIN | 必须写 `<id>`；数据量大就分页，别一次全查 |
| 多标签展示 | JOIN + `GROUP_CONCAT` 成字符串，或在 Service 里二次查询 | 避免 JOIN 三个以上表导致的笛卡尔积爆炸 |
| 需要"每个分类下最新 3 篇文章" | 用窗口函数或分步查询 | `collection` + LIMIT 在 MyBatis 里做不到（`LIMIT` 是全局的） |

### 6. `resultMap` 的自动映射：三个级别与两个开关

写了 `<resultMap>` 就等于放弃自动映射？不是。`<resultMap>` 里没声明的列，MyBatis 仍会按"列名 → 属性名"尝试自动填，规则由两个全局开关控制：

```xml
<settings>
    <!-- NONE: 只用 resultMap 里手写的映射；PARTIAL(默认): 自动映射没有嵌套映射的字段；FULL: 连嵌套的都自动映射 -->
    <setting name="autoMappingBehavior" value="PARTIAL"/>
    <!-- 查询结果里有列在实体里找不到对应属性时怎么办：NONE(默认，忽略) / WARNING / FAIL -->
    <setting name="autoMappingUnknownColumnBehavior" value="WARNING"/>
</settings>
```

| 级别 | 效果 | 什么时候用 |
|---|---|---|
| `NONE` | 只有 `<result>` 显式声明的属性才被赋值 | 列名和属性名完全对不上、又不想改全局 `mapUnderscoreToCamelCase` |
| `PARTIAL` | 自动映射"没有嵌套结果"的列，`association`/`collection` 内的不自动映射 | **默认值，最常用**；配合 `mapUnderscoreToCamelCase=true` 基本能覆盖 90% 的查询 |
| `FULL` | 嵌套的关联对象也尝试自动映射 | 列名命名非常规范时可用，但容易"映射到不该映射的列" |

两个排查利器：

- `autoMappingUnknownColumnBehavior=WARNING`：SQL 里多查了一列而实体没有该属性时，日志会警告。**这条能救命**——它专治"我明明写了 `create_time`，属性里却是 null"这类拼写/别名错误。
- `<resultMap>` 里的 `autoMapping="false"`：局部关掉自动映射，只保留手写的那几个字段。适合"故意不加载某些列"的场景。

`<resultMap>` 的复用也有讲究：

```xml
<!-- 公共部分抽出来 -->
<resultMap id="baseMap" type="Article">
    <id column="id" property="id"/>
    <result column="title" property="title"/>
    <result column="create_time" property="createTime"/>
</resultMap>

<!-- extends 继承，只补关联对象 -->
<resultMap id="detailMap" type="Article" extends="baseMap">
    <association property="author" javaType="User" columnPrefix="u_">
        <id column="id" property="id"/>
        <result column="username" property="username"/>
    </association>
</resultMap>
```

`columnPrefix="u_"` 会自动把子标签里的 `column="id"` 拼成 `u_id` 参与匹配。因此 SQL 里别名统一加前缀（`u_id`、`u_username`），`resultMap` 就只写干净的名字——**列别名与 `columnPrefix` 成对使用**，是避免"同名列覆盖"最省事的写法。

> **💡 深挖：什么时候 `resultMap` 必须手写，光靠 `resultType` 不行**
> 只有三种情况必须手写：① 结构嵌套（`association`/`collection`/`discriminator`），`resultType` 是平铺的，表达不了"一篇文章下有多个评论"；② 列名与属性名的关系**线性规则覆盖不到**（比如库里叫 `nick`、实体内叫 `displayName`，驼峰转换救不了）；③ 需要在映射时立刻执行类型转换（`typeHandler`、`jdbcType`）。
> 其余一律 `resultType` + `mapUnderscoreToCamelCase=true`。判断标准一句话：**能写成"每个属性恰好对应一列"的，用 `resultType`；出现"一列/多行合成为一个属性"的，才用 `resultMap`。** 反过来，很多人一上来就手写 `resultMap` 把每一列都列出来，结果新增字段忘了同步，属性永远为 null —— 这是可维护性上最典型的自伤。

## 三、延迟加载

```xml
<settings>
    <!-- 全局开启懒加载：关联对象第一次被访问时才发 SQL -->
    <setting name="lazyLoadingEnabled" value="true"/>
    <!-- 关掉"访问任一属性就加载全部懒加载属性"的激进模式 -->
    <setting name="aggressiveLazyLoading" value="false"/>
    <!-- 默认触发全量加载的方法列表，建议剔除 toString，否则打日志就触发 N+1 -->
    <setting name="lazyLoadTriggerMethods" value="equals,clone,hashCode"/>
</settings>
```

局部用 `fetchType` 覆盖全局：`fetchType="lazy"` 强制懒、`fetchType="eager"` 强制立即。

```java
try (SqlSession session = MyBatisUtil.openSession()) {
    ArticleMapper mapper = session.getMapper(ArticleMapper.class);
    Article a = mapper.findArticleWithAuthorLazy(1L);
    System.out.println("只查了文章：" + a.getTitle());     // 此刻只有 1 条 SQL

    System.out.println("作者：" + a.getAuthor().getNickname());  // 此刻才发第 2 条 SQL
}
```

控制台能看到两条 `==> Preparing`，中间夹着你的第一条打印——这就是懒加载生效的证据。

**四个必须知道的坑：**

1. **Session 关闭后再访问关联属性** → `ExecutorException: Executor was closed.`。因为懒加载需要 `SqlSession` 还活着去发 SQL。
   → 修法：`OpenSessionInViewFilter`（Web 环境，Day13）、或用嵌套结果一次查完、或在 Session 内就 `.getAuthor()` 触发出数据。
2. **`toString()` 触发全量加载**：打印一个代理对象，MyBatis 发现 `toString` 在 `lazyLoadTriggerMethods` 里，会把所有懒加载属性全查一遍。日志框架打印参数时同样会踩到。
3. **序列化也触发**：把懒加载对象丢给 JSON 序列化（Spring MVC 返回 JSON）等于把所有关联查一遍，和"懒加载"初衷相反。→ 接口层用 VO，别直接返回实体。
4. **懒加载不是免费**：它把"一次大 SQL"换成"多次小 SQL"，高并发下对连接池压力更大（每次都要借还连接）。低延迟要求下，一条 JOIN 常常更快。

## 四、缓存

### 1. 一级缓存：`SqlSession` 级，默认开

同一个 `SqlSession`、同一条语句、同样的参数、同样的分页参数 → 第二次直接返回缓存对象（**同一个对象引用**）：

```java
try (SqlSession session = MyBatisUtil.openSession()) {
    UserMapper mapper = session.getMapper(UserMapper.class);
    User u1 = mapper.findById(1L);
    User u2 = mapper.findById(1L);
    System.out.println(u1 == u2);   // true
}
```

> **💡 深挖：一级缓存的 key 与失效时机**
> 实现在 `BaseExecutor`，字段 `PerpetualCache localCache`。`query()` 先构造 `CacheKey`：由 `MappedStatement.id`、`RowBounds` 的 offset/limit、**最终 SQL 文本**、以及每个参数的 `toString()` 拼成。所以"参数值变了"就等于 key 变了，缓存自然不命中。
> 失效时机只有四类：① 执行 `insert`/`update`/`delete` —— `BaseExecutor.update()` 里直接 `clearLocalCache()`，**写完立刻清，不等提交**；② `commit()`/`rollback()` —— `BaseExecutor.commit()` 第一行就是 `clearLocalCache()`；③ 手动 `session.clearCache()`；④ 语句上标了 `flushCache="true"`（`<select>` 默认 false，增删改默认 true）。
> 所以：① 换个 `SqlSession` 就没有缓存（不同 `BaseExecutor` 实例）；② 只要这个 Session 里发生过任何写操作，之前查的全清空；③ 想在同 Session 里强制读最新值，`clearCache()` 比关缓存靠谱。

### 2. 二级缓存：Mapper（namespace）级，需要显式开

开启要**同时**满足四个条件，缺一个都不生效：

1. 全局 `cacheEnabled=true`（默认就是 true，一般不用管）；
2. 该 Mapper XML 里写了 `<cache/>`（或接口上加 `@CacheNamespace`）；
3. 实体类实现 `java.io.Serializable`（`readOnly=false` 时要序列化副本；`readOnly=true` 不需要）；
4. **同一个 `SqlSessionFactory` + 同一个 namespace**，并且触发写入的那个 Session **commit 或 close 之后**，缓存才对其他 Session 可见。

```xml
<mapper namespace="com.example.dao.UserMapper">
    <cache eviction="LRU" flushInterval="60000" size="512" readOnly="true"/>
    <!-- ... -->
</mapper>
```

| 属性 | 含义 | 取值/默认 |
|---|---|---|
| `eviction` | 回收策略 | `LRU`（默认）/ `FIFO` / `SOFT` / `WEAK` |
| `flushInterval` | 定时清空间隔（毫秒） | 不配则只在写操作时清 |
| `size` | 最多缓存多少个结果对象 | 默认 1024 |
| `readOnly` | `true` 返回同一实例（快、调用方改它会污染缓存）；`false` 返回反序列化副本（安全、慢） | `false` |

单条语句可以覆盖：`<select useCache="false">`（不进二级缓存）、`<insert flushCache="false">`（写完不清缓存，危险，慎用）。

> **💡 深挖：为什么说"分布式环境下二级缓存是个坑"**
> 二级缓存默认是**进程内内存**（`PerpetualCache` 里一个 `HashMap`）。三台机器各有一份，请求打到 A 改了 `user` 表并清了 A 的缓存，B、C 上的缓存仍是旧值 —— 读到脏数据，而且**没有任何机制会通知它们**。
> 第二个坑是**跨 namespace 不联动**：`ArticleMapper` 的缓存里存了从 JOIN 出来的作者昵称，`UserMapper` 更新了用户表只会清 `UserMapper` 的缓存，`ArticleMapper` 那份脏数据继续存活到超时。
> 第三个坑是**事务可见性**：`TransactionalCache` 把写入推迟到 commit，如果一个事务里查完不提交就 close，另一个 Session 可能读到未提交前的旧值，排查起来极难。
> 结论：单机 + 只读字典表（省份、分类）可以用；多实例部署要么关掉，要么换 Redis 二级缓存（`mybatis-redis` / 自己实现 `Cache` 接口），并且接受"最终一致"。

### 3. 一级 vs 二级

| 维度 | 一级缓存 | 二级缓存 |
|---|---|---|
| 作用域 | 一个 `SqlSession` | 一个 namespace（跨 Session） |
| 是否默认开 | 开 | 关（要 `<cache/>`） |
| 存哪 | 内存（`PerpetualCache`） | 内存，可换实现 |
| 写入可见时机 | 立即 | 该 Session commit/close 后 |
| 失效触发 | 任意写操作、`clearCache()`、换 Session | 同 namespace 的写操作、超时、`flushCache` |
| 典型用途 | 同一次请求里的重复查询 | 几乎不用（分布式下建议关掉换 Redis） |

> ⚠️ 现代项目的主流做法是：**一级缓存留着（免费），二级缓存关掉，热点数据交给 Redis 显式管**。因为 Redis 的失效是集中式的、可控的，而二级缓存是"每台机器各说各话"。

## 五、PageHelper 分页

### 1. 依赖 + 注册插件

```xml
<dependency>
    <groupId>com.github.pagehelper</groupId>
    <artifactId>pagehelper</artifactId>
    <version>6.1.0</version>
</dependency>
```

```xml
<!-- mybatis-config.xml，注意 <plugins> 必须放在 <typeAliases> 之后、<environments> 之前 -->
<plugins>
    <plugin interceptor="com.github.pagehelper.PageInterceptor">
        <property name="helperDialect" value="mysql"/>
        <property name="reasonable" value="true"/>
    </plugin>
</plugins>
```

| 属性 | 作用 |
|---|---|
| `helperDialect` | 方言，`mysql` / `oracle` / `postgresql`；不配会自动探测 |
| `reasonable` | 页码合理化：`pageNum<1` 查第一页，`> pages` 查最后一页 |
| `supportMethodsArguments` | 允许从方法参数自动识别分页（不推荐，隐式行为难排查） |
| `pageSizeZero` | `true` 时 `pageSize=0` 返回全部数据不分页 |

### 2. 用法

```java
public PageInfo<User> findByPage(String keyword, Integer status, int pageNum, int pageSize) {
    try (SqlSession session = MyBatisUtil.openSession()) {
        UserMapper mapper = session.getMapper(UserMapper.class);

        PageHelper.startPage(pageNum, pageSize);   // 只影响"紧随其后的第一条查询"
        List<User> list = mapper.search(keyword, status);
        return new PageInfo<>(list);
    }
}
```

Mapper 里**不写 `LIMIT`**，PageHelper 会自己改写 SQL 并额外跑一条 `COUNT`。

`PageInfo` 常用字段：

| 字段 | 含义 | 字段 | 含义 |
|---|---|---|---|
| `pageNum` | 当前页 | `pages` | 总页数 |
| `pageSize` | 每页条数 | `total` | 总记录数 |
| `size` | 当前页实际条数 | `list` | 当前页数据 |
| `hasPreviousPage` / `hasNextPage` | 有无上下页 | `isFirstPage` / `isLastPage` | 是否首/末页 |
| `navigatepageNums` | 导航页码数组（渲染分页条用） | `prePage` / `nextPage` | 上/下一页页码 |

### 3. 原理

> **💡 深挖：PageHelper 靠 `Executor` 拦截器 + `ThreadLocal` 改写 SQL**
> 它实现 `org.apache.ibatis.plugin.Interceptor`，用 `@Intercepts(@Signature(type = Executor.class, method = "query", ...))` 拦截**所有查询**。
> 流程：`PageHelper.startPage(n, size)` 只是把 `Page` 对象塞进 `ThreadLocal`（`PageMethod` → `setLocalPage`），**此时什么都没发生**；等 `Executor.query()` 被调用时，拦截器从 ThreadLocal 取出 `Page`，判断是否需要 count，先执行一条 `SELECT count(0) FROM ...`（`CountSqlParser` 会剥掉 `ORDER BY`，遇到 `GROUP BY`/`DISTINCT` 则套一层 `SELECT count(0) FROM (原SQL)`），拿到 `total` 后，把原 SQL 改写成 `... LIMIT ?, ?` 并追加两个参数，最后 `finally { clearPage(); }`。
> 三个直接后果：① **`startPage` 后必须紧跟那条要被分页的查询**，中间插一条别的查询，`LIMIT` 就加到它头上，而你的目标查询变成全表查；② 因为 `finally` 里清 ThreadLocal，**一次 `startPage` 只生效一次**；③ `new PageInfo<>(list)` 靠 `list instanceof Page` 取 `total`，一旦你把结果 `new ArrayList<>(list)` 或 `stream().filter()` 过一道，`total` 就退化成"当前页条数"。

更安全的写法是让它自己管 ThreadLocal 的边界：

```java
PageInfo<User> info = PageHelper.startPage(pageNum, pageSize)
        .doSelectPageInfo(() -> mapper.search(keyword, status));
```

> ⚠️ `ThreadLocal` 在线程池里不会被自动回收：如果 `startPage` 之后那条查询因为异常没执行到拦截器，`Page` 会残留在线程上，污染**同一个 Tomcat 工作线程**处理的下一个请求（表现为"莫名多了一次分页/limit"）。这就是要 `doSelectPageInfo` 或 `finally PageHelper.clearPage()` 的原因。

## 六、实战：博客文章列表（关联 + 分页）

需求：分页展示文章，每行显示标题、摘要、作者昵称、分类名、标签、评论数、浏览量，支持关键词与分类筛选。

**思路：列表页不要用 `association`/`collection`**——平铺成一个 VO，一条 SQL 出结果，字段名用下划线靠驼峰映射。

```java
public class ArticleVO {
    private Long id;
    private String title;
    private String summary;
    private Integer views;
    private LocalDateTime createTime;
    private String authorNickname;   // ← author_nickname
    private String categoryName;     // ← category_name
    private Integer commentCount;    // ← comment_count
    private String tagStr;           // GROUP_CONCAT 结果，Service 里再 split
    // 省略 getter/setter
}
```

```xml
<select id="findArticleList" resultType="ArticleVO">
    SELECT a.id, a.title, a.summary, a.views, a.create_time,
           u.nickname AS author_nickname,
           c.name     AS category_name,
           (SELECT COUNT(*) FROM comment cm WHERE cm.article_id = a.id) AS comment_count,
           (SELECT GROUP_CONCAT(t.name)
              FROM article_tag at INNER JOIN tag t ON at.tag_id = t.id
             WHERE at.article_id = a.id) AS tag_str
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
    </where>
    ORDER BY a.create_time DESC
</select>
```

```java
public PageResult<ArticleVO> findPage(String keyword, Long categoryId, int pageNum, int pageSize) {
    try (SqlSession session = MyBatisUtil.openSession()) {
        ArticleMapper mapper = session.getMapper(ArticleMapper.class);
        PageInfo<ArticleVO> info = PageHelper.startPage(pageNum, pageSize)
                .doSelectPageInfo(() -> mapper.findArticleList(keyword, categoryId));
        for (ArticleVO vo : info.getList()) {
            if (vo.getTagStr() != null) {
                vo.setTags(Arrays.asList(vo.getTagStr().split(",")));
            }
        }
        return PageResult.of(info);
    }
}
```

> 💡 两个子查询都是**相关子查询**，只对当前页的 10 行执行（`LIMIT` 在外层），所以不会随全表行数线性变慢。若列表需要"评论数排序"，就得改成 `LEFT JOIN + GROUP BY`，那时要注意 `COUNT(DISTINCT ...)` 防重复计数。

## 七、常见坑与排错

| 现象 | 根因 | 排查/修复 |
|---|---|---|
| `Parameter 'ids' not found. Available parameters are [collection, list]` | `<foreach collection>` 名与 `@Param` 不一致，或没用 `@Param` | 加 `@Param("ids")`；无注解时用 `collection="list"` |
| `There is no getter for property named 'keyword' in 'class ...'` | 多参数没 `@Param`，OGNL 把 `keyword` 当属性取 | 补 `@Param`，或改 `#{param1}` 应急 |
| `SQLSyntaxErrorException: ... near 'WHERE id = ?'` | `<set>` 里所有 `<if>` 都为假，剩下空 `SET` | Service 层校验"至少一个字段非空" |
| 关联对象的所有字段都是文章自己的值 | JOIN 后同名列没起别名，后列覆盖前列 | 别名加表前缀：`u.id AS u_id`、`c.name AS c_name` |
| 一对多查出来 3 条而不是 1 条 | `<collection>` 少了 `<id>`，MyBatis 无法合并同一主键的行 | 在 `<collection>` 内加 `<id column="c_id" property="id"/>` |
| `TooManyResultsException: Expected one result ... but found: 12` | 方法声明返回单对象，但 JOIN 产生多行 | 改返回 `List`，或加 `<id>` 让它合并 |
| `ExecutorException: Executor was closed` | 懒加载在 `SqlSession` 关闭后才触发 | 在 Session 内访问关联属性；或改嵌套结果；Web 层用 `OpenSessionInViewFilter` |
| 打印一个对象就出现一堆 SQL | `toString` 在 `lazyLoadTriggerMethods` 里，触发全量懒加载 | 把它从列表里删掉，或 `fetchType="eager"` |
| 二级缓存配了但还是查库 | 没提交事务（`TransactionalCache` 要 commit 才写入）、实体没 `Serializable`、跨 namespace | 先 `commit`/`close` 再测；实体加 `implements Serializable`；确认是同一 namespace |
| 多实例部署后偶发读到旧数据 | 二级缓存是进程内缓存，各机器不互通 | 关掉二级缓存，热点数据改用 Redis |
| `PageHelper.startPage` 后返回了全表数据 | 中间插了别的查询，或没走 MyBatis 的 `Executor`（如手写 JDBC） | `startPage` 紧贴目标查询；用 `doSelectPageInfo(lambda)` |
| `PageInfo.getTotal()` 等于当前页条数 | 结果被 `new ArrayList<>(list)` / `stream()` 处理过，丢了 `Page` 类型 | 先 `new PageInfo<>(list)` 再加工 `info.getList()` |
| 分页"串页"，上一个请求的页码影响到下一个 | ThreadLocal 残留（查询异常未走到拦截器的 `finally`） | `PageHelper.clearPage()` 或统一用 `doSelectPageInfo` |

## 八、实战任务

### 任务 1（基础）：把动态 SQL 用对
实现 `search(keyword, status, minAge, maxAge)`：
- 四个条件全为 `null` 时，最终 SQL 不能说 `WHERE`；
- 只传 `minAge` 时，`WHERE` 后不能以 `AND` 开头；
- 用 `<where>` 与 `<trim>` 各写一遍，对比日志里生成的 SQL。
**验收**：打开 `logImpl`，四种入参组合各跑一次，把控制台的 `Preparing:` 抄下来贴注释里。

### 任务 2（综合）：文章列表 + 分页
- 用一条 SQL（含两个相关子查询）查出列表页所需全部字段，`resultType` 平铺到 VO；
- `PageHelper` 分页，返回 `PageInfo` 并转成自己的 `PageResult`；
- 额外实现"文章详情"：用 `<association>`（作者、分类）+ `<collection>`（标签），并解释你为什么在列表页不用它。
**验收**：`PageInfo.getTotal()` 与 `SELECT COUNT(*) FROM article WHERE status=1` 一致；详情接口日志里的 SQL 条数为 1。

### 任务 3（进阶）：验证缓存与 N+1
1. 同一 `SqlSession` 内连查两次 `findById(1L)`，确认只发 1 条 SQL；中间插一次 `update` 后再查，确认重新发 SQL。
2. 开二级缓存，两个 `SqlSession` 分别查同一 id，确认第二个走缓存；然后把 `User` 的 `Serializable` 接口去掉，观察是否报错或退化。
3. 用嵌套查询查 20 篇文章的作者，数日志里的 SQL 条数；改成嵌套结果（JOIN）后再数一次。
**验收**：能写出"20 篇文章 → 懒加载下最多 21 条 SQL，改为 JOIN 后 1 条"的结论，并说出各自适合的场景。

## 九、小结

### 一句话记住
1. `<where>`/`<set>` 都是 `<trim>` 的糖：只在**有内容时**加前缀，只处理**开头/结尾**的多余 `AND`/逗号。
2. `AND` 写在每个条件开头；不要写 `WHERE 1=1`；空 `SET` 是语法错误，Service 必须拦。
3. 列表页用平铺 VO（一条 SQL），详情页才用 `association`/`collection`；JOIN 的冲突列必须加表前缀别名。
4. 嵌套查询 = N+1；懒加载只能减少"真的不用"的查询，不能减少"循环里都要用"的查询。
5. 一级缓存免费留用（写操作即失效）；二级缓存是进程内的，多实例部署就是脏数据源头。
6. `startPage` 只对紧随其后的第一条查询生效，结果必须保持 `Page` 类型，`total` 才不会丢。

### 高频面试题

**Q1：`<where>` 是怎么去掉多余的 `AND` 的？**
`WhereSqlNode` 继承 `TrimSqlNode`，配置 `prefix="WHERE"`、`prefixOverrides="AND |OR |AND\n|OR\n|AND\t|OR\t"`。子节点拼完后先判断内容是否为空（为空则整段不输出，避免空 `WHERE`），非空才加 `WHERE`，然后检查开头是否命中任一前缀并切掉。它只处理首部，所以 `AND` 要写在条件开头。

**Q2：嵌套结果和嵌套查询怎么选？为什么会有 N+1？**
嵌套结果是一条 JOIN，一次往返，但数据量大时 JOIN 成本高、一对多会膨胀成笛卡尔积（靠 `<id>` 合并）。嵌套查询是"主查 1 条 + 每条关联 1 条"，N 条主记录就是 N+1 条 SQL，延迟加载只是把子查询推迟到"真正访问属性"时，循环访问一样会打满 N+1。列表页选前者，单条详情页选后者。

**Q3：一级缓存什么时候失效？**
在 `BaseExecutor` 里，key 由语句 id、offset/limit、最终 SQL、参数值组成。执行任意 `insert/update/delete` 会 `clearLocalCache()`（写完即清，不等提交），`commit()`/`rollback()` 也会清，手动 `clearCache()`、语句 `flushCache="true"`、换一个 `SqlSession` 同样让缓存不命中。

**Q4：二级缓存开启条件？为什么生产环境常被关掉？**
需要：`cacheEnabled=true` + namespace 内声明 `<cache/>` + 实体 `Serializable`（`readOnly=false` 时）+ 同一 `SqlSessionFactory`，且写入方要 commit/close 才对其他 Session 可见。被关掉的原因是它是**进程内**缓存，多实例之间不互通、跨 namespace 不联动，容易读到脏数据；需要缓存就用 Redis。

**Q5：PageHelper 是怎么把 SQL 变成带 `LIMIT` 的？**
它实现 MyBatis 的 `Interceptor` 拦截 `Executor.query`。`startPage` 只把 `Page` 放进 `ThreadLocal`；拦截器取出后先跑一条 `COUNT`（剥掉 `ORDER BY`，`GROUP BY`/`DISTINCT` 时套子查询），再改写原 SQL 追加 `LIMIT ?, ?`，最后在 `finally` 里 `clearPage()`。所以它只对紧随其后的第一条查询生效。

**Q6：为什么 `PageInfo.getTotal()` 会变成当前页条数？**
`PageInfo` 通过 `list instanceof Page` 取总数。一旦对结果做了 `new ArrayList<>(list)`、`stream().collect()`、`Collections.unmodifiableList()` 等操作，`Page` 类型丢失，`PageInfo` 只能退化成用 `list.size()`。正确做法是先 `new PageInfo<>(list)`，再加工 `info.getList()`。

### 明日衔接
Day11 进 Spring：IoC 容器怎么把 `new` 换成注入、`refresh()` 启动流程、三级缓存解决循环依赖、AOP 的 JDK 代理与 CGLIB —— 这些正是 Day13 把 `SqlSession` 和事务交给 `@Transactional` 的前提。
