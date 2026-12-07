# Day 6：数据库基础（MySQL）

> 主线：14 天的第 6 天，讲 Day5 那些 SQL 背后的存储与并发原理。上一篇 Day5 JDBC 基础，下一篇 Day7 综合实战：用户管理系统。
> 本篇解决：能写对建表与查询、看得懂 `EXPLAIN`、解释清楚索引为什么失效、说清 RR 隔离级别与 MVCC/间隙锁的关系。

## 一、SQL 分类与类型选型

| 类别 | 全称 | 作用 | 核心语句 |
|---|---|---|---|
| DDL | Data Definition Language | 定义结构 | `CREATE` / `ALTER` / `DROP` / `TRUNCATE` |
| DML | Data Manipulation Language | 改数据 | `INSERT` / `UPDATE` / `DELETE` |
| DQL | Data Query Language | 查数据 | `SELECT` |
| DCL | Data Control Language | 权限 | `GRANT` / `REVOKE` |
| TCL | Transaction Control Language | 事务 | `COMMIT` / `ROLLBACK` / `SAVEPOINT` |

| 类型 | 长度 | 用在 | 坑 |
|---|---|---|---|
| `TINYINT` | 1 字节 | 状态、布尔 | `TINYINT(1)` 的 `(1)` 只是显示宽度，不限制范围 |
| `INT` / `BIGINT` | 4 / 8 字节 | 常规数值 / 主键 ID | 主键用 `INT UNSIGNED` 十年也可能用尽，直接 `BIGINT` |
| `DECIMAL(M,D)` | 变长 | **金额** | `FLOAT`/`DOUBLE` 是二进制浮点，`0.1+0.2 != 0.3` |
| `VARCHAR(n)` | 变长 | 常用字符串 | `n` 是字符数不是字节数；`utf8mb4` 下索引长度按 4n 算 |
| `CHAR(n)` | 定长 | 定长码（MD5、性别） | 不足补空格，读出可能带尾空格 |
| `TEXT` / `LONGTEXT` | 64KB / 4GB | 长正文 | 不能有默认值；排序只能靠前缀 |
| `DATETIME` / `TIMESTAMP` | 8 / 4 字节 | 时间 | `DATETIME` 与时区无关，`TIMESTAMP` 随会话时区变且只能到 2038 年——**默认选 `DATETIME`** |

> `utf8` 在 MySQL 里是 `utf8mb3`（最多 3 字节），存不了 emoji；`utf8mb4` 才是真 UTF-8。库、表、连接三处都要 `utf8mb4`。

## 二、DDL：库、表、约束

### 1. 库与表

```sql
CREATE DATABASE IF NOT EXISTS school
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_0900_ai_ci;   -- 8.0 默认排序规则；要与 5.7 的老库共存时用 utf8mb4_unicode_ci
USE school;

CREATE TABLE clazz (
    id      BIGINT PRIMARY KEY AUTO_INCREMENT,
    name    VARCHAR(50) NOT NULL UNIQUE,
    teacher VARCHAR(50)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='班级';

CREATE TABLE student (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT COMMENT '主键',
    name        VARCHAR(50) NOT NULL,
    age         INT CHECK (age BETWEEN 1 AND 150),   -- 8.0.16 起 CHECK 才真正生效
    gender      TINYINT DEFAULT 1 COMMENT '1男 2女',
    clazz_id    BIGINT,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_name_age (name, age),
    CONSTRAINT fk_student_clazz FOREIGN KEY (clazz_id) REFERENCES clazz(id)
        ON DELETE SET NULL ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='学生';

DESC student;            -- 看列
SHOW CREATE TABLE student;  -- 看完整 DDL（含索引与外键名，排错最有用）
SHOW INDEX FROM student;    -- 看索引与区分度
```

```sql
-- 改表：ADD / MODIFY / CHANGE / DROP / RENAME 五个动作够用
ALTER TABLE student ADD COLUMN phone VARCHAR(20) AFTER name;
ALTER TABLE student MODIFY COLUMN age TINYINT;              -- 改类型/约束
ALTER TABLE student CHANGE COLUMN phone mobile VARCHAR(20); -- 连列名一起改
ALTER TABLE student DROP COLUMN mobile;
ALTER TABLE student RENAME TO stu;
```

| 操作 | 类型 | 可回滚 | 自增重置 | 说明 |
|---|---|---|---|---|
| `DELETE` | DML | 可（在事务里） | 否 | 逐行删、写 undo/redo，慢；能带 `WHERE` |
| `TRUNCATE` | DDL | 否（隐式提交） | 是 | 重建表，极快；不能带 `WHERE` |
| `DROP` | DDL | 否 | — | 连表结构和索引一起没了 |

### 2. 约束

| 约束 | 关键字 | 要点 |
|---|---|---|
| 主键 | `PRIMARY KEY` | 唯一 + 非空，InnoDB 用它建聚簇索引 |
| 自增 | `AUTO_INCREMENT` | 必须配合索引；删除行不会回退计数器 |
| 非空 | `NOT NULL` | 尽量都加上：`NULL` 让索引统计与 `NOT IN` 语义都变复杂 |
| 唯一 | `UNIQUE` | 允许多个 `NULL`（`NULL != NULL`），是并发下防重复的最后一道闸 |
| 默认 | `DEFAULT` | `TEXT`/`BLOB` 不能有默认值（8.0.13+ 可用表达式默认值） |
| 检查 | `CHECK` | 8.0.16 起才真正校验 |
| 外键 | `FOREIGN KEY` | 保证引用完整性，但**互联网项目普遍禁用**：写入要加锁检查、妨碍分库分表，一致性交给应用层 + 定期对账 |

### 3. 三大范式（够用版）

- **1NF 原子性**：字段不可再分。反例：一个 `tags` 字段存 `"Java,MySQL,Vue"`——真要按标签查询时就废了，该拆中间表。
- **2NF 消除部分依赖**：联合主键的表里，非主键列不能只依赖主键的一部分。反例：`order_item(order_id, product_id, product_name, qty)`，`product_name` 只依赖 `product_id`。
- **3NF 消除传递依赖**：非主键列不能依赖另一个非主键列。反例：`employee(id, dept_id, dept_name)`，`dept_name` 传递依赖 `dept_id`。
- **反范式**：为了少一次 JOIN，可以适度冗余（文章表冗余 `author_name`、`comment_count`）。代价是写要同步多处，得接受"最终一致"。阿里规范的说法是"适度冗余，以空间换时间"。

**表关系**：一对一（主键相同或外键加 `UNIQUE`）、一对多（多的一方存外键）、多对多（中间表，联合主键 `(a_id, b_id)`）。

### 4. 视图、权限与备份

```sql
-- 视图：把常用联表查询固化成"虚拟表"，只读场景省事（它不存数据，也不会让查询变快）
CREATE OR REPLACE VIEW v_article_list AS
SELECT a.id, a.title, a.create_time, u.nickname AS author, c.name AS category
FROM article a
LEFT JOIN `user` u   ON a.user_id = u.id
LEFT JOIN category c ON a.category_id = c.id
WHERE a.status = 1;

SELECT * FROM v_article_list ORDER BY create_time DESC LIMIT 10;

-- 权限：业务账号只给它需要的库和动作，别用 root 连业务
CREATE USER 'blog_app'@'10.0.0.%' IDENTIFIED BY 'Str0ng#Pwd';
GRANT SELECT, INSERT, UPDATE, DELETE ON blog.* TO 'blog_app'@'10.0.0.%';
SHOW GRANTS FOR 'blog_app'@'10.0.0.%';   -- 只有直接改 mysql 系统表时才需要 FLUSH PRIVILEGES
```

```bash
# 备份 / 恢复：出事故时这是唯一的救命手段
mysqldump -uroot -p --single-transaction --routines --triggers blog > blog_20240101.sql
mysql -uroot -p blog < blog_20240101.sql
```

> `--single-transaction` 让 InnoDB 在一致性快照里导出，不锁表（前提是全 InnoDB 表）。备份要定期**真机恢复演练**——没恢复过的备份等于没有备份。

## 三、DML：写数据的安全姿势

```sql
-- 批量插入：一条语句一行往返，比循环单条快一个量级
INSERT INTO student (name, age, gender, clazz_id) VALUES
    ('张三', 18, 1, 1),
    ('李四', 19, 1, 1),
    ('王五', 20, 2, 2);

-- 幂等写入：主键/唯一键冲突时改走更新（做「有则更新、无则插入」）
INSERT INTO student (id, name, age) VALUES (1, '张三', 26)
    ON DUPLICATE KEY UPDATE age = VALUES(age);   -- 8.0.20+ 推荐别名写法：AS new ... UPDATE age = new.age

-- 冲突就跳过（注意：会吞掉其他错误，比如非空约束）
INSERT IGNORE INTO student (name, age) VALUES ('张三', 25);

-- 更新：一定要带 WHERE，并且先用 SELECT 验证同一个条件
UPDATE student SET age = age + 1 WHERE clazz_id = 2;
```

> 安全习惯：`UPDATE/DELETE` 前把 `WHERE` 单独 `SELECT COUNT(*)` 一遍；生产库开 `SET sql_safe_updates = 1`（无 `WHERE` 或没走索引的更新直接报错）；改完再 `COMMIT`。

## 四、DQL：查询骨架

```sql
SELECT DISTINCT clazz_id, COUNT(*) AS cnt
FROM student
WHERE age BETWEEN 18 AND 60 AND name LIKE '张%'
GROUP BY clazz_id
HAVING cnt > 5
ORDER BY cnt DESC
LIMIT 10 OFFSET 0;
```

**执行顺序**（写的时候按上面，跑的时候是）：`FROM → ON → JOIN → WHERE → GROUP BY → HAVING → SELECT → DISTINCT → ORDER BY → LIMIT`。这就是"`WHERE` 里不能用 `SELECT` 的别名、`HAVING` 里可以"的原因。

| 写法 | 说明 |
|---|---|
| `LIMIT 10 OFFSET 20` | 跳过 20 取 10（第 3 页 / 每页 10）；`LIMIT 20, 10` 等价 |
| `WHERE email IS NULL` | `NULL` 只能用 `IS NULL`，`= NULL` 永远不成立 |
| `WHERE status NOT IN (0, -1)` | 子查询里若有 `NULL`，整个 `NOT IN` 恒为 `NULL`（结果为空），这是经典坑 |
| `GROUP BY` | `SELECT` 的列必须是分组列或聚合函数，否则报 `ONLY_FULL_GROUP_BY`（5.7+ 默认开启） |
| `COUNT(*)` / `COUNT(1)` | 走最小的二级索引计数，InnoDB 有优化；`COUNT(列)` 跳过 `NULL` |

**连接**：`INNER JOIN` 取交集；`LEFT JOIN` 左表全留、右表补 `NULL`（"查没有文章的用户"就靠 `WHERE a.id IS NULL`）；`RIGHT JOIN` 反过来，实际少用（改写 `LEFT JOIN` 更易读）；MySQL 没有 `FULL JOIN`，用 `LEFT UNION RIGHT` 模拟。自连接用于树形结构（员工-上级、评论-父评论）。

**子查询与 `EXISTS`**：`EXISTS` 只关心"有没有行"，一旦命中即返回，大表关联时通常优于 `IN (子查询)`；`IN` 在子查询结果小的时候更直观。`UNION` 去重（要排序，慢），`UNION ALL` 不去重（快，能明确知道无重复就别用 `UNION`）。

### 1. 常用函数

| 类别 | 常用函数 |
|---|---|
| 字符串 | `CONCAT` / `CONCAT_WS`、`SUBSTRING(s,pos,len)`、`REPLACE`、`TRIM`、`UPPER`/`LOWER`、`LENGTH`(字节) vs `CHAR_LENGTH`(字符) |
| 数值 | `ROUND(x,d)`、`CEIL`/`FLOOR`、`ABS`、`MOD`、`TRUNCATE` |
| 日期 | `NOW()`、`CURDATE()`、`DATE_FORMAT(d,'%Y-%m-%d')`、`STR_TO_DATE`、`DATEDIFF`、`DATE_ADD(d, INTERVAL 7 DAY)` |
| 条件 | `IF(cond,a,b)`、`IFNULL(x,0)`、`NULLIF(a,b)`、`CASE WHEN … THEN … ELSE … END` |
| 聚合 | `COUNT` / `SUM` / `AVG` / `MAX` / `MIN`、`GROUP_CONCAT(col SEPARATOR ',')` |

```sql
-- 按天统计发文量：DATE_FORMAT 会让 create_time 索引失效，只适合报表，别放进列表页
SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS d, COUNT(*) AS cnt
FROM article
WHERE create_time >= '2024-01-01'      -- 范围条件本身仍能走索引
GROUP BY d ORDER BY d;

-- CASE WHEN 做行转列统计，一次查询顶三次
SELECT SUM(CASE WHEN status = 1 THEN 1 ELSE 0 END) AS published,
       SUM(CASE WHEN status = 0 THEN 1 ELSE 0 END) AS draft
FROM article;
```

### 2. 排序、分组与 `NULL` 的细节

- `NULL` 在 MySQL 里被视为**最小值**：`ORDER BY col ASC` 时全排在最前，`DESC` 时排最后。想固定让 `NULL` 靠后：`ORDER BY col IS NULL, col`。
- 中文默认按字符集编码排，要拼音序得 `ORDER BY CONVERT(name USING gbk)`，或给列指定 `utf8mb4_zh_0900_as_cs` 排序规则。
- 自定义顺序：`ORDER BY FIELD(status, 1, 0, 2)`——多用于"发布→草稿→已删"这种业务优先级。
- `ONLY_FULL_GROUP_BY` 下 `SELECT` 的非聚合列必须函数依赖于分组列；`GROUP BY a.id`（主键）时其余列都函数依赖它，所以合法。
- `GROUP BY clazz_id WITH ROLLUP` 会多出一行合计（`clazz_id` 为 `NULL`），生成报表很方便。

### 3. 窗口函数与 CTE（MySQL 8.0）

```sql
-- 每个作者按浏览量排名，取前三：经典 Top-N，别再用自连接硬写
WITH ranked AS (
    SELECT id, title, user_id, views,
           ROW_NUMBER() OVER (PARTITION BY user_id ORDER BY views DESC) AS rn,
           RANK()       OVER (PARTITION BY user_id ORDER BY views DESC) AS rk,
           SUM(views)   OVER (PARTITION BY user_id)                    AS author_total
    FROM article
    WHERE status = 1
)
SELECT id, title, user_id, views, rn FROM ranked WHERE rn <= 3;
```

- `ROW_NUMBER()` 并列也给不同序号（1,2,3）；`RANK()` 并列同名次并跳号（1,1,3）；`DENSE_RANK()` 并列不跳号（1,1,2）。
- 窗口函数在 `WHERE` 之后、`ORDER BY` 之前执行，所以**不能直接 `WHERE rn <= 3`**，必须套 CTE 或派生表。
- 递归 CTE 查树形结构（评论楼中楼、分类树）：

```sql
WITH RECURSIVE tree AS (
    SELECT id, parent_id, content, 1 AS lvl FROM comment WHERE id = 1
    UNION ALL
    SELECT c.id, c.parent_id, c.content, t.lvl + 1
    FROM comment c JOIN tree t ON c.parent_id = t.id
)
SELECT * FROM tree ORDER BY lvl, id;
```

## 五、InnoDB 索引

### 1. B+ 树：为什么是它

> **💡 深挖：一个节点 16KB、三层能装多少行，为什么范围查询友好，为什么不用 B 树或哈希**
> InnoDB 以**页**为单位读写磁盘，一页 16KB，B+ 树的一个节点就是一页。
> **三层能装多少行**（估算）：非叶子节点每条记录 = 主键 `BIGINT` 8B + 页号 6B ≈ 14B，一页约放 `16384/14 ≈ 1170` 个指针，扇出 1170；叶子节点存整行，假设一行 1KB，一页约 16 行。于是 `1170 × 1170 × 16 ≈ 2190 万行`。也就是说**两千万行以内的表，B+ 树只有三层，查任意一行最多 3 次页访问**；而根节点几乎常驻 Buffer Pool，实际通常只有 1~2 次磁盘 IO。行越小，能存的越多——这也是"别用 `SELECT *` 把大字段塞进主表"的另一半理由。
> **为什么范围查询友好**：B+ 树所有数据都在叶子层，叶子之间是**双向链表**且按键有序。`WHERE id BETWEEN 100 AND 200` 只需从根二分定位到 100 所在的叶子，然后沿链表顺序扫到 200 即可，不回头、不跨层。
> **为什么不用 B 树**：B 树的非叶子节点也存数据行，一页能塞的键就少（扇出小），同样的数据量树更高、IO 更多；而且范围查询要在各层之间中序回溯，跳来跳去。
> **为什么不用哈希**：哈希索引只支持等值，`>`、`BETWEEN`、`ORDER BY`、最左前缀统统不支持。InnoDB 确实有自适应哈希索引（AHI），但它是引擎自己观察热查询后偷偷加的补充，不是你能定义的结构。

### 2. 聚簇索引、二级索引、回表

> **💡 深挖：聚簇索引存整行，二级索引只存主键——回表与覆盖索引**
> InnoDB 的表就是一棵以主键为键的 B+ 树，叫**聚簇索引**（clustered index），叶子节点直接放整行数据。所以：没有主键时 InnoDB 会选一个唯一非空索引顶上，都没有就生成 6 字节的隐藏 `row_id`——**建表时显式给主键，别让它替你选**。
> **二级索引**（普通索引/唯一索引）是另一棵 B+ 树，叶子只存 `索引列 + 主键值`。查 `SELECT * FROM student WHERE name = '张三'`：先在 `idx_name` 上找到主键，再拿主键回聚簇索引取整行——这一步叫**回表**，等于两次 B+ 树查找，这也是"二级索引扫描 1 万行可能比全表扫 10 万行还慢"的原因（优化器会算这笔账，回表比例太高时它宁愿 `type=ALL`）。
> **覆盖索引**：如果 `SELECT` 要的列全在索引里，就不用回表。`EXPLAIN` 的 `Extra` 显示 `Using index` 即命中覆盖索引。
> ```sql
> -- 索引 (name, age)
> EXPLAIN SELECT name, age FROM student WHERE name = '张三';  -- Extra: Using index      → 覆盖，一次查找
> EXPLAIN SELECT *         FROM student WHERE name = '张三';  -- Extra: NULL（或 Using where）→ 回表
> ```
> 注意区分 `Using index`（覆盖索引）与 `Using index condition`（索引下推 ICP：在存储引擎层用索引列先过滤，减少回表次数）——后者仍然要回表。

### 3. 索引类型与 DDL

```sql
CREATE INDEX idx_name_age ON student(name, age);      -- 联合索引
CREATE UNIQUE INDEX uk_email ON student(email);
ALTER TABLE student ADD INDEX idx_clazz (clazz_id);   -- 外键列一定要自己建索引
DROP INDEX idx_clazz ON student;
```

主键索引、唯一索引、普通索引、联合索引、全文索引（`FULLTEXT`，中文需 `WITH PARSER ngram`）、前缀索引（`INDEX (name(10))`，长字符串省空间，但失去覆盖能力）。

### 4. 最左前缀

> **💡 深挖：`(a, b, c)` 上 `WHERE b = 1` 为什么废，`WHERE a = 1 AND c = 3` 用到了几列**
> 联合索引的排序规则是**先按 a、a 相同再按 b、b 相同再按 c**（字典序）。所以：
> - `a` 全局有序 → 能二分定位；
> - `b` **只在同一个 a 内部有序**，跨 a 就乱了 → `WHERE b = 1` 找不到入口，只能全索引扫或全表扫（`type=index` 或 `ALL`）；
> - `WHERE a = 1 AND c = 3` → `a` 能定位到一段连续区间，但这段里 `b` 无序、`c` 更无序，所以 `c` **不能用于定位**，`key_len` 只算 `a`。不过 `c` 仍可以在索引上做过滤（`Extra: Using index condition`），少回表几次。
> - `WHERE a = 1 AND b > 2 AND c = 3` → `a`、`b` 参与定位（`b` 是范围，`key_len` 含 `b`），**范围之后的 `c` 失去定位能力**——因为 `b > 2` 的区间里 `c` 不有序。
> - `WHERE a = 1 AND b = 2 AND c > 3` → 三列都参与，这才是完全利用。
> 排序同理：`ORDER BY a, b` 能直接用索引顺序（无 `filesort`）；`ORDER BY b`、`WHERE a = 1 ORDER BY c` 都必然 `Using filesort`。
> 一句话总结：**索引的最左前缀一旦断了（缺列、或前面用了范围），后面的列就只能过滤、不能定位。**

### 5. 索引失效清单（MySQL 8 实情）

| 场景 | 例子 | 真实行为 |
|---|---|---|
| 索引列上做函数/运算 | `WHERE DATE(create_time) = '2024-01-01'`、`WHERE age + 1 = 20` | 失效。8.0.13+ 可建函数索引救：`ADD INDEX idx_d ((DATE(create_time)))` |
| `varchar` 列与数字比较 | `WHERE phone = 13800138000`（`phone` 是 `VARCHAR`） | 失效——列被逐行转成 `double` 再比。**反过来 `INT` 列 `= '123'` 仍走索引**（常量被转成数字），方向很关键 |
| 前导通配 | `WHERE name LIKE '%张'`、`'%张%'` | 无法定位起点，失效；若查询列全在索引里会退化成 `type=index`（全索引扫，比 `ALL` 略好） |
| `OR` 混用 | `WHERE a = 1 OR b = 2`，`b` 无索引 | 整体不走索引；两列都有索引时 MySQL 8 可能用 `index_merge`（`Extra: Using union`） |
| `!=` / `<>` | `WHERE status != 1` | **不必然失效**：命中行占比很低时仍走 `range`；只有选择性差（如 99% 行都满足）时才退化为全扫。别死记"`!=` 一定失效" |
| `IS NULL` | `WHERE email IS NULL` | 能走索引（`NULL` 在 B+ 树里也有序，排在最左）；用不用由优化器按成本定 |
| `IS NOT NULL` / `NOT IN` | `WHERE email IS NOT NULL` | 常退化为全扫；`NOT IN` 子查询含 `NULL` 时结果直接为空（语义坑，不是性能坑） |
| 联合索引顺序错位 | `WHERE a = 1 ORDER BY c` | 索引能定位但排序用不上 → `Using filesort` |
| JOIN 两侧字符集/排序规则不一致 | `utf8mb4` 表 JOIN `utf8mb3` 表 | 被驱动表索引失效，隐式转换 |
| 隐式排序规则/隐式类型 | `WHERE name = 123`（`name` 是 `VARCHAR`） | 同第 2 条，列侧转换 |

### 6. `EXPLAIN` 阅读

> **💡 深挖：`type` 从好到坏的完整顺序，与 `Using filesort` / `Using temporary` 意味着什么**
> 完整序（好 → 坏）：`system > const > eq_ref > ref > fulltext > ref_or_null > index_merge > unique_subquery > index_subquery > range > index > ALL`。
> - `const`：主键/唯一索引与常量等值，最多一行，优化器在优化阶段就能读出数据；
> - `eq_ref`：JOIN 时被驱动表按主键/唯一索引等值匹配，每行只匹配一行；
> - `ref`：普通索引等值匹配，可能多行——这是**绝大多数正常业务查询的目标**；
> - `range`：索引范围扫描（`>`、`<`、`BETWEEN`、`IN`、`LIKE 'x%'`）；
> - `index`：扫整棵索引树（全索引扫描），比 `ALL` 好一点只因为索引比表小；
> - `ALL`：全表扫描，**千万级表上基本等于事故**。
> `Extra` 里三个高频信号：
> - `Using filesort`：无法利用索引顺序完成 `ORDER BY`，要把结果集拿出来再排（内存 `sort_buffer`，放不下就落磁盘）。不是"用了文件"，而是"额外排了一次序"。加与 `ORDER BY` 前缀一致的联合索引可消掉。
> - `Using temporary`：需要临时表，典型于 `GROUP BY` 无索引列、`DISTINCT`、`UNION`。临时表超 `tmp_table_size` 会落磁盘，性能断崖。
> - `Using join buffer (hash join)`：被驱动表关联列没索引，MySQL 8 用哈希连接兜底——能跑，但说明缺索引。
> 看 `EXPLAIN` 的顺序：先看 `type` 有没有 `ALL`，再看 `key` 是不是你想要的那个，再看 `rows` 的量级，最后看 `Extra` 有没有 `filesort` / `temporary`。

**索引设计原则**：`WHERE`/`ORDER BY`/`GROUP BY` 用到的列才建；区分度高的列优先（`SELECT COUNT(DISTINCT col)/COUNT(*)` 越接近 1 越好，性别这种 0.5 的别单独建）；联合索引把等值列放前面、范围列放后面；单表索引别超过 5~6 个（每个索引都拖慢写入）；频繁更新的列慎建；小表不需要索引。

### 7. 索引统计与优化器

```sql
SHOW INDEX FROM article;          -- Cardinality 是区分度估算，越小说明这个索引越不"值钱"
ANALYZE TABLE article;            -- 重新采样统计信息：大批量增删后优化器可能选错索引
EXPLAIN FORMAT=JSON SELECT ...;   -- 看成本估算与候选索引
EXPLAIN ANALYZE SELECT ...;       -- 8.0.18+：真跑一遍，给每步实际耗时与行数
```

- `Cardinality` 很低（如 `status` 只有 3 个取值）的列单独建索引意义不大；联合索引把高区分度列放前面。
- 优化器选错索引时先 `ANALYZE TABLE` 修统计信息；实在不行才临时 `FORCE INDEX (idx_x)`——**写死在 SQL 里等于把优化器的活抢过来，数据量一变往往更糟**。
- `EXPLAIN ANALYZE` 里 `actual ... rows=N` 与 `rows=估算` 差一个量级，说明统计信息不准，或者列之间相关性太强（如 `city` 与 `province`），这时可考虑 `HISTOGRAM` 统计。

## 六、事务、MVCC 与锁

### 1. ACID

| 特性 | 含义 | 靠什么实现 |
|---|---|---|
| 原子性 A | 要么全成功要么全失败 | undo log（回滚日志） |
| 一致性 C | 约束与业务规则不被破坏 | 由 A、I、D 共同保证 |
| 隔离性 I | 并发事务互不干扰 | 锁 + MVCC |
| 持久性 D | 提交后断电也在 | redo log（WAL，先写日志再刷脏页） |

```sql
START TRANSACTION;                -- 或 BEGIN
UPDATE account SET balance = balance - 100 WHERE id = 1;
SAVEPOINT sp1;
UPDATE account SET balance = balance + 100 WHERE id = 2;
ROLLBACK TO sp1;                  -- 回到保存点，第一条更新仍在事务里
COMMIT;                           -- 或 ROLLBACK
SELECT @@transaction_isolation;   -- 5.7.20+ 用这个变量名，老版本是 @@tx_isolation
```

### 2. 并发问题与隔离级别

| 问题 | 现象 |
|---|---|
| 脏读 | 读到了别的事务**未提交**的数据 |
| 不可重复读 | 同一事务内两次读同一行，值不一样（别人 `UPDATE` 并提交了） |
| 幻读 | 同一事务内两次**范围**查询，行数不一样（别人 `INSERT` 并提交了） |

| 隔离级别 | 脏读 | 不可重复读 | 幻读 |
|---|---|---|---|
| `READ UNCOMMITTED` | 会 | 会 | 会 |
| `READ COMMITTED` | 不会 | 会 | 会 |
| `REPEATABLE READ`（MySQL 默认） | 不会 | 不会 | 快照读不会，当前读靠间隙锁 |
| `SERIALIZABLE` | 不会 | 不会 | 不会（全加锁，并发最差） |

### 3. MVCC

> **💡 深挖：undo log 版本链 + ReadView，RR 与 RC 的差别只在 ReadView 何时创建**
> 每行记录有两个隐藏列：`DB_TRX_ID`（6 字节，最后修改它的事务 id）、`DB_ROLL_PTR`（7 字节，指向 undo log 里的上一个版本）。一次 `UPDATE` 会把旧值写进 undo log，`DB_ROLL_PTR` 串成一条**版本链**，链头是最新版本。
> **ReadView** 是快照读时的"可见性判据"，四个字段：`m_ids`（创建时仍活跃的读写事务 id 列表）、`min_trx_id`（`m_ids` 最小值）、`max_trx_id`（下一个待分配的事务 id）、`creator_trx_id`（创建者自己）。
> 拿到一行的 `DB_TRX_ID` 后按四条规则判断：① 等于 `creator_trx_id` → 可见（自己的修改）；② 小于 `min_trx_id` → 可见（早于我且已提交）；③ 大于等于 `max_trx_id` → 不可见（在我之后才开的事务）；④ 落在 `[min_trx_id, max_trx_id)` 之间，看是否在 `m_ids` 里：在 → 不可见（还活跃），不在 → 可见（已提交）。不可见就顺着 `DB_ROLL_PTR` 找下一个版本，直到找到可见版本或链到头。
> **RR 与 RC 的唯一区别是 ReadView 的创建时机**：RC 每次 `SELECT` 都重新生成一个 ReadView，所以能看到别人新提交的数据（不可重复读）；RR 只在事务内**第一次**快照读时生成，之后一直复用，所以同一事务里反复读到的都是同一个快照——这才是"RR 能防不可重复读和幻读"的机制。
> 但快照读的"不幻读"和当前读的"不幻读"是两码事：`SELECT ... FOR UPDATE`、`UPDATE`、`DELETE` 是**当前读**，看到的是最新数据，靠**间隙锁**挡住插入。混用时会看到"幽灵"：先 `SELECT` 说没有，`UPDATE` 却影响了 1 行，再 `SELECT` 又有了——因为第二次是当前读/或读到了自己刚改的行。

### 4. 锁：记录锁、间隙锁、临键锁

> **💡 深挖：RR 下 next-key lock 到底锁了哪些区间，以及死锁为什么常见**
> InnoDB 的行级锁有三种形态：**记录锁**（Record Lock，锁一条索引记录）、**间隙锁**（Gap Lock，锁两个索引值之间的开区间，只挡插入）、**临键锁**（Next-Key Lock = 记录锁 + 前面的间隙，左开右闭）。RR 下默认加的就是临键锁。
> 加锁范围取决于**扫描到的索引记录**，不是"符合 `WHERE` 的行数"：
> - 唯一索引/主键**等值且记录存在** → 临键锁退化为记录锁，只锁那一行；
> - 唯一索引等值但**记录不存在** → 加间隙锁，锁住它该在的那个空隙；
> - 范围条件（`BETWEEN`、`>`、`<`）→ 一直锁到**第一个不满足条件的记录**为止，可能一路锁到 `supremum`（表尾的伪记录）。
> 例：`id` 有 5、10、15，执行 `SELECT * FROM t WHERE id BETWEEN 8 AND 12 FOR UPDATE`，锁定区间是 `(5,10]` 与 `(10,15)`——注意 7、8、9、11、12 这些不存在的值都被挡住了，此时别的会话 `INSERT id=7` 会阻塞。
> **为什么死锁多**：两个事务以不同顺序拿临键锁（`A` 先锁 1 再锁 2，`B` 先锁 2 再锁 1），或各持一个间隙锁再互相插对方的空隙，就成环。InnoDB 有 `innodb_deadlock_detect`（默认开）主动检测，回滚代价小的一方并报 `Deadlock found when trying to get lock; try restarting transaction`——**这个错要重试，不是修代码**。查现场用 `SHOW ENGINE INNODB STATUS`，看 `LATEST DETECTED DEADLOCK` 段。
> 缓解手段：固定加锁顺序、事务尽量短、别在事务里做 RPC、必要时用 `READ COMMITTED`（RC 下间隙锁基本关闭，只剩记录锁，并发更好但要自己处理幻读）。

## 七、博客库设计与核心查询

```sql
CREATE DATABASE IF NOT EXISTS blog DEFAULT CHARACTER SET utf8mb4;
USE blog;

CREATE TABLE `user` (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    username    VARCHAR(50)  NOT NULL,
    password    VARCHAR(100) NOT NULL COMMENT '存 BCrypt 或加盐 SHA-256，别存明文',
    nickname    VARCHAR(50),
    email       VARCHAR(100),
    status      TINYINT DEFAULT 1 COMMENT '1正常 0禁用',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_username (username),
    UNIQUE KEY uk_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE category (
    id   BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL,
    sort INT DEFAULT 0,
    UNIQUE KEY uk_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE tag (
    id   BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(50) NOT NULL,
    UNIQUE KEY uk_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE article (
    id          BIGINT PRIMARY KEY AUTO_INCREMENT,
    title       VARCHAR(200) NOT NULL,
    content     LONGTEXT NOT NULL,
    summary     VARCHAR(500),
    user_id     BIGINT NOT NULL,
    category_id BIGINT,
    views       INT DEFAULT 0,
    likes       INT DEFAULT 0,
    status      TINYINT DEFAULT 1 COMMENT '1发布 0草稿 2删除',
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_user_id (user_id),
    KEY idx_category_id (category_id),
    KEY idx_status_create (status, create_time),   -- 列表页 where status=? order by create_time desc
    FULLTEXT KEY ft_title_content (title, content) WITH PARSER ngram
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE article_tag (
    article_id BIGINT NOT NULL,
    tag_id     BIGINT NOT NULL,
    PRIMARY KEY (article_id, tag_id),
    KEY idx_tag_id (tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE comment (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    article_id BIGINT NOT NULL,
    user_id    BIGINT NOT NULL,
    parent_id  BIGINT DEFAULT NULL COMMENT 'NULL 为顶层评论',
    content    VARCHAR(1000) NOT NULL,
    status     TINYINT DEFAULT 1,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    KEY idx_article_status (article_id, status),
    KEY idx_parent_id (parent_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE like_record (
    id         BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id    BIGINT NOT NULL,
    article_id BIGINT NOT NULL,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_user_article (user_id, article_id),  -- 靠唯一索引防重复点赞
    KEY idx_article_id (article_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
```

> 设计取舍：`article_tag` 用联合主键 `(article_id, tag_id)`，天然去重且左前缀可查"某文章的所有标签"；要反查"某标签下的文章"才需要 `idx_tag_id`。`like_record` 的 `uk_user_article` 是并发下防重复点赞的唯一可靠手段——先查再插一定会有两个人同时查到"没点过"。

```sql
-- 初始化数据：够跑下面所有查询
INSERT INTO `user` (username, password, nickname, email) VALUES
    ('zhangsan', '$2a$10$abcdefghijklmnopqrstuv', '张三', 'zhangsan@example.com'),
    ('lisi',     '$2a$10$abcdefghijklmnopqrstuv', '李四', 'lisi@example.com');

INSERT INTO category (name, sort) VALUES ('后端', 1), ('前端', 2), ('数据库', 3);
INSERT INTO tag (name) VALUES ('Java'), ('MySQL'), ('Spring'), ('Vue');

INSERT INTO article (title, content, summary, user_id, category_id, views, status) VALUES
    ('JDBC 六步走',      '正文……', 'JDBC 基础',  1, 1, 120, 1),
    ('索引为什么失效',   '正文……', 'MySQL 索引', 1, 3, 340, 1),
    ('Servlet 生命周期', '正文……', 'Servlet',    2, 1,  80, 1),
    ('草稿：还没写完',   '正文……', NULL,         2, 2,   0, 0);

INSERT INTO article_tag (article_id, tag_id) VALUES (1,1),(1,2),(2,2),(3,1),(3,3);
INSERT INTO comment (article_id, user_id, content) VALUES
    (1, 2, '写得好'), (1, 2, '收藏了'), (2, 1, '补充一点');
```

```sql
-- ① 列表页：带作者与分类名（走 idx_status_create，ORDER BY 也能用上索引）
SELECT a.id, a.title, a.summary, a.views, a.create_time,
       u.nickname AS author, c.name AS category
FROM article a
LEFT JOIN `user` u   ON a.user_id = u.id
LEFT JOIN category c ON a.category_id = c.id
WHERE a.status = 1
ORDER BY a.create_time DESC
LIMIT 10 OFFSET 0;

-- ② 详情页：一次查出标签，靠 GROUP_CONCAT 免掉 N+1
SELECT a.id, a.title, a.content, u.nickname AS author, c.name AS category,
       GROUP_CONCAT(t.name ORDER BY t.id SEPARATOR ',') AS tags
FROM article a
LEFT JOIN `user` u      ON a.user_id = u.id
LEFT JOIN category c    ON a.category_id = c.id
LEFT JOIN article_tag at ON a.id = at.article_id
LEFT JOIN tag t          ON at.tag_id = t.id
WHERE a.id = 1
GROUP BY a.id;      -- ONLY_FULL_GROUP_BY 下 a.id 是主键，其余列函数依赖它，不会报错

-- ③ 评论数排行：LEFT JOIN 保证零评论的文章也在结果里
SELECT a.id, a.title, COUNT(c.id) AS comment_count
FROM article a
LEFT JOIN comment c ON a.id = c.article_id AND c.status = 1  -- 条件写在 ON 里，别写 WHERE
WHERE a.status = 1
GROUP BY a.id
ORDER BY comment_count DESC
LIMIT 10;

-- ④ 搜索：小数据量用 LIKE，大数据量走全文索引（ngram 分词器支持中文）
SELECT id, title FROM article
WHERE status = 1 AND MATCH(title, content) AGAINST('索引' IN NATURAL LANGUAGE MODE)
ORDER BY MATCH(title, content) AGAINST('索引' IN NATURAL LANGUAGE MODE) DESC;
```

> ③ 里 `c.status = 1` 如果写到 `WHERE`，`LEFT JOIN` 会被降级成 `INNER JOIN`（`NULL` 行被条件过滤掉），零评论的文章就消失了。

```sql
-- ⑤ 每个分类的文章数：条件必须写在 ON 里，否则 LEFT JOIN 退化成 INNER JOIN，空分类消失
SELECT c.id, c.name, COUNT(a.id) AS article_count
FROM category c
LEFT JOIN article a ON a.category_id = c.id AND a.status = 1
GROUP BY c.id
ORDER BY article_count DESC;

-- ⑥ 标签云：按使用次数排序（article_tag 上的 idx_tag_id 支撑这次 JOIN）
SELECT t.id, t.name, COUNT(at.article_id) AS use_count
FROM tag t
LEFT JOIN article_tag at ON t.id = at.tag_id
GROUP BY t.id
HAVING use_count > 0
ORDER BY use_count DESC
LIMIT 10;
```

**深分页优化**（`LIMIT 1000000, 10` 要扫描 100 万行再丢掉）：

```sql
-- ❌ 越翻越慢
SELECT * FROM article ORDER BY id LIMIT 1000000, 10;

-- ✅ 游标式：记住上一页最后一个 id（适合"下一页"，不支持跳页）
SELECT * FROM article WHERE id > 1000000 ORDER BY id LIMIT 10;

-- ✅ 延迟关联：先用覆盖索引拿到 10 个主键，再回表取整行（支持跳页）
SELECT a.* FROM article a
JOIN (SELECT id FROM article ORDER BY id LIMIT 1000000, 10) t ON a.id = t.id;
```

**慢查询定位**：`SHOW VARIABLES LIKE 'slow_query_log';` / `long_query_time`；临时开 `SET GLOBAL slow_query_log = ON; SET GLOBAL long_query_time = 1;`，再用 `mysqldumpslow` 或 `pt-query-digest` 排序。线上先用 `SHOW FULL PROCESSLIST` 看谁在跑。

**优化手段分层**（按成本从低到高，别一上来就谈分库分表）：

| 层次 | 手段 | 典型收益 |
|---|---|---|
| SQL 层 | 只取需要的列、去掉 `SELECT *`、消除 `N+1`、深分页改游标 | 中 |
| 索引层 | 建覆盖索引、调整联合索引顺序、删冗余索引 | 高 |
| 表结构层 | 大字段拆表、冷热数据分离、适度反范式减少 JOIN | 中 |
| 架构层 | Redis 缓存、读写分离、分库分表 | 高（成本也高） |

优化顺序固定为：`EXPLAIN` 定位瓶颈 → 补/改索引 → 改写 SQL → 才考虑架构。每次只改一个变量并压测对比，否则无法归因；也别对着一条只在报表里跑的 SQL 做微优化。

## 八、常见坑与排错

| 现象 | 根因 | 排查 / 修复 |
|---|---|---|
| `ERROR 1071 (42000): Specified key was too long; max key length is 3072 bytes` | `utf8mb4` 下 `VARCHAR(768)` 以上建索引超限（4 字节/字符） | 缩短列或用前缀索引 `INDEX (col(191))`；联合索引总长度别超 3072 |
| `Incorrect string value: '\xF0\x9F\x98\x80' for column ...` | 存 emoji 进 `utf8mb3` 列 | 库/表/连接全改 `utf8mb4`；`ALTER TABLE ... CONVERT TO CHARACTER SET utf8mb4` |
| `ERROR 1215 (HY000): Cannot add foreign key constraint` | 两表引擎、列类型、字符集/排序规则不一致 | `SHOW CREATE TABLE` 对比双方；`InnoDB` 对 `InnoDB`，`BIGINT` 对 `BIGINT` |
| `Deadlock found when trying to get lock; try restarting transaction` | 加锁顺序不一致或间隙锁互等 | 固定顺序；缩短事务；`SHOW ENGINE INNODB STATUS` 看 `LATEST DETECTED DEADLOCK`；应用层要重试 |
| `Lock wait timeout exceeded; try restarting transaction` | 有长事务持锁不放（默认 `innodb_lock_wait_timeout = 50` 秒） | `SELECT * FROM information_schema.innodb_trx` 找长事务；查 `performance_schema.data_locks` |
| `Expression #2 of SELECT list is not in GROUP BY clause ...` | 5.7+ 默认开启 `ONLY_FULL_GROUP_BY` | 把列加进 `GROUP BY`，或用 `ANY_VALUE(col)`；别直接关 `sql_mode` |
| `You can't specify target table 'x' for update in FROM clause` | `UPDATE` 的子查询里又读了同一张表 | 套一层派生表 `UPDATE t JOIN (SELECT ...) d ON ...` |
| 查询突然变慢、`type=ALL` | 索引列上加了函数，或 `varchar` 列被数字比较 | `EXPLAIN` 看 `key` 是否为 `NULL`；按"索引失效清单"逐条对 |
| `COUNT(*)` 比预想的大很多 | JOIN 造成行放大（一对多） | 改成 `COUNT(DISTINCT a.id)`，或先聚合再 JOIN |
| `SUM()` 返回 `NULL` 而不是 0 | 没有任何行时聚合返回 `NULL` | `IFNULL(SUM(x), 0)` |
| `WHERE name = '张三'` 查不到但表里明明有 | 尾空格（`CHAR` 补齐 / 录入带空格）或大小写与排序规则 | `WHERE name LIKE '张三%'` 试；`LENGTH(name)` 与 `CHAR_LENGTH(name)` 对比定位空格 |
| 主从/读写分离下刚写入查不到 | 主从复制异步，存在延迟 | 关键读走主库；或写后短时间内强制读主 |

## 九、递进练习

**任务 1（基础）**：用第二章的 `clazz` / `student` 建表，插 3 个班 20 个学生，写出：年龄 > 18 的学生、每班人数、平均年龄、没有学生的班级。
验收：`GROUP BY` 查询在 `ONLY_FULL_GROUP_BY` 开启时不报错；"没有学生的班级"用 `LEFT JOIN ... WHERE s.id IS NULL` 实现。

**任务 2（综合）**：在博客库上跑通第七章 ①~④ 四条查询，并用 `EXPLAIN` 逐条记录 `type` / `key` / `rows` / `Extra`。
验收：① 的 `type` 应为 `ref` 或 `range` 且 `Extra` 不含 `Using filesort`；② 能解释为什么 `GROUP BY a.id` 不触发 `ONLY_FULL_GROUP_BY`；④ 的 `type` 应为 `fulltext`。

**任务 3（进阶）**：用两个 `mysql` 会话手工复现三件事：① `REPEATABLE READ` 下的不可重复读免疫（一边改一边读）；② 间隙锁导致的插入阻塞；③ 一次死锁并读懂 `SHOW ENGINE INNODB STATUS` 的输出。
验收：能说清"为什么第二次 `SELECT` 还是老值"（ReadView 复用）、"为什么插入被卡住"（间隙锁）、"为什么死锁是重试而不是改代码"。

## 十、小结

### 一句话记住

- 建表：`ENGINE=InnoDB`、`utf8mb4`、显式主键、金额 `DECIMAL`、时间 `DATETIME`。
- 联合索引 `(a,b,c)` 只支持 `a`、`ab`、`abc`，**最左前缀一断，后面的列只能过滤不能定位**。
- 索引失效的三个高频原因：列上做函数/运算、`varchar` 列与数字比较、前导 `%`。
- `EXPLAIN` 看四样：`type` 别有 `ALL`、`key` 对不对、`rows` 量级、`Extra` 别出现 `filesort` / `temporary`。
- 事务：MySQL 默认 RR；快照读靠 MVCC（undo log 版本链 + ReadView），当前读靠 next-key lock。

### 高频面试题

1. **为什么用 B+ 树而不是 B 树或哈希？** B+ 树非叶子只存键和页号，扇出大、树矮（三层约 2000 万行），叶子层有序链表让范围查询顺序扫；B 树非叶也存数据导致树更高、范围查要跨层回溯；哈希只支持等值，不支持范围、排序和最左前缀。
2. **什么是回表？怎么避免？** 二级索引叶子只存索引列 + 主键，查其他列要拿主键再回聚簇索引查一次。让 `SELECT` 的列全被索引覆盖即可，`Extra: Using index` 就是覆盖索引。
3. **联合索引 `(a,b,c)`，`WHERE b=1` 为什么用不上？`WHERE a=1 AND c=3` 用了几列？** 索引按 a→b→c 字典序排列，b 跨 a 无序，没有入口可二分；后者只用上 a 定位，c 可作索引下推过滤但不参与定位。
4. **RR 为什么能防幻读？MVCC 的 ReadView 怎么判断可见性？** 快照读复用第一次读时创建的 ReadView（字段 `m_ids`、`min_trx_id`、`max_trx_id`、`creator_trx_id`）：自己的改动可见、早于 `min_trx_id` 可见、晚于 `max_trx_id` 不可见、落在中间看是否在 `m_ids` 里，不可见就沿 `DB_ROLL_PTR` 找上一版本；当前读（`FOR UPDATE`/`UPDATE`）则用 next-key lock 锁住区间挡插入。RC 每次 `SELECT` 都重建 ReadView，所以会幻读。
5. **`Using filesort` 和 `Using temporary` 分别意味着什么？** 前者表示 `ORDER BY` 用不上索引顺序、需要额外排序；后者表示需要临时表（`GROUP BY` 无索引列、`DISTINCT`、`UNION`），临时表落磁盘时性能断崖。
6. **`!=`、`IS NULL` 一定让索引失效吗？** 不一定。选择性高时 `!=` 仍走 `range`；`IS NULL` 在 B+ 树里也有序，完全可以用索引。用不用由优化器按成本决定，用 `EXPLAIN` 验证而不是背结论。

### 明日衔接

Day7 把 Day1~6 拼起来做用户管理系统：Servlet 收参 → Service 管事务 → JDBC 落库，本篇的索引与分页直接决定列表页能不能扛住数据量。
