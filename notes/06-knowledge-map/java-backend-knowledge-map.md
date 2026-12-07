# 《JavaSE 与 MySQL 后续学习内容：知识体系精讲》

> 面向对象：已经接触过 Java 语法和 MySQL 基础、希望走 Java 后端就业或项目实战方向的学习者。文中同时照顾零基础读者：遇到陌生概念时，先解释“它是什么”，再说明“为什么需要它”，最后给出“怎么做”。
>
> 建议环境：一个可运行的 JDK、任意 Java IDE、MySQL、Git，以及能够执行 Maven 项目的命令行环境。版本差异以所在团队的统一配置为准。

---

## 目录

- [第 0 章 学习准备：从“会写语法”到“能做项目”](#第-0-章-学习准备从会写语法到能做项目)
- [第 1 章 JavaSE 深化：面向对象、集合、异常与 I/O](#第-1-章-javase-深化面向对象集合异常与-io)
- [第 2 章 并发与 JVM 基础](#第-2-章-并发与-jvm-基础)
- [第 3 章 JDBC、事务与数据库工程化](#第-3-章-jdbc事务与数据库工程化)
- [第 4 章 Maven、Git 与项目工程化](#第-4-章-mavengit-与项目工程化)
- [第 5 章 HTTP、Servlet 与 Web 基础](#第-5-章-httpservlet-与-web-基础)
- [第 6 章 Spring 核心：IoC、DI 与 AOP](#第-6-章-spring-核心iocdi-与-aop)
- [第 7 章 MyBatis 与持久层设计](#第-7-章-mybatis-与持久层设计)
- [第 8 章 Spring MVC 与 REST 接口](#第-8-章-spring-mvc-与-rest-接口)
- [第 9 章 Spring Boot 与应用配置](#第-9-章-spring-boot-与应用配置)
- [第 10 章 Redis、缓存与分布式基础](#第-10-章-redis缓存与分布式基础)
- [第 11 章 测试、安全、日志与代码质量](#第-11-章-测试安全日志与代码质量)
- [第 12 章 项目实战：校园课程管理系统](#第-12-章-项目实战校园课程管理系统)
- [第 13 章 部署、性能与就业能力构建](#第-13-章-部署性能与就业能力构建)

---

# 第 0 章 学习准备：从“会写语法”到“能做项目”

## 0.1 本章学习目标

1. 明确 Java 后端项目由哪些层次组成。
2. 理解“语言、框架、数据库、中间件、工程工具”的关系。
3. 建立从需求到代码、从代码到上线的完整视角。
4. 学会使用一套可重复的学习和排错方法。

## 0.2 核心知识点

### 0.2.1 Java 后端技术栈的分层

一个典型的 Java 后端应用可以抽象为五层：

| 层次 | 主要职责 | 常见内容 |
|---|---|---|
| 表现层 | 接收请求、返回结果 | HTTP、JSON、Spring MVC |
| 业务层 | 编排业务规则 | Service、事务、领域对象 |
| 持久层 | 读写数据库 | JDBC、MyBatis、SQL |
| 基础设施层 | 提供通用能力 | Redis、消息队列、文件存储 |
| 工程与运行层 | 构建、测试、部署、监控 | Maven、Git、Linux、日志 |

**关系可以写成：**

```text
用户请求 -> 控制器 Controller -> 业务服务 Service
        -> 持久层 Mapper/Repository -> MySQL
        -> 其他基础设施 Redis/消息队列
        -> 统一返回 JSON
```

### 0.2.2 “会语法”和“会开发”的区别

会语法，说明你能写出变量、循环、方法和类；会开发，说明你能把需求拆解成模块，设计数据结构，写出可维护的代码，处理异常，保证数据一致性，并让程序可以被部署和监控。

项目能力通常由以下公式近似表示：

```text
项目能力 = 语言基础 × 设计能力 × 工程实践 × 排错能力
```

这是一个乘法关系。任何一项接近零，整体能力都会明显下降。例如，SQL 很强但不会处理事务，仍然很难完成可靠的订单系统。

### 0.2.3 学习顺序的逻辑

本资料按下面的因果链组织：

```text
JavaSE 深化 -> 能写稳定的业务代码
并发与 JVM -> 能理解程序在运行时如何工作
JDBC 与事务 -> 能让 Java 正确访问 MySQL
Maven/Git -> 能管理真实项目
HTTP/Servlet -> 理解 Web 请求的本质
Spring -> 解决对象创建、事务和横切逻辑
MyBatis -> 高效组织 SQL 和持久化代码
MVC/Boot -> 快速开发标准 Web 服务
Redis -> 解决高频读取与并发场景
测试/安全/部署 -> 让项目可以交付
综合项目 -> 将知识串成完整能力
```

## 0.3 直观理解

把开发一个系统想象成经营一家餐厅：

- Java 是厨房里的基本操作技能。
- MySQL 是仓库，负责保存食材和订单。
- Spring 是管理制度，负责安排厨师、分配任务和统一流程。
- MyBatis 是仓库管理员与厨房之间的取货单。
- Redis 像前台的快速取餐柜，常用内容可以直接拿到。
- Maven 是采购和装配清单，保证每个人拿到相同的工具。
- Git 是操作记录，能追踪谁在什么时候做了什么修改。

如果只会写一个菜谱，却不懂仓库、流程和交付，仍然无法稳定经营餐厅。

## 0.4 实际应用：把一个需求拆成任务

需求：实现“学生查看自己已选课程”。

1. **明确角色和动作**：学生登录后查看选课列表。
2. **设计数据**：学生表、课程表、选课关系表。
3. **设计接口**：`GET /api/students/{id}/courses`。
4. **设计业务规则**：学生只能查看自己的数据；课程按选课时间倒序。
5. **设计持久层 SQL**：三张表连接查询。
6. **设计异常**：学生不存在、未登录、参数非法。
7. **设计测试**：正常查询、空结果、非法 id、越权访问。
8. **设计上线信息**：数据库连接、日志位置、启动命令。

## 0.5 典型例题及详细解析

### 例题：判断学习顺序是否合理

某同学打算先学 Redis，再学 JDBC，最后学 Java 集合。这个顺序有什么问题？

**解析：**

Redis 建立在“数据结构、并发、缓存一致性”等基础之上；JDBC 需要先掌握 Java 对象、异常和 SQL；集合又是所有这些代码中都会使用的基础工具。因此合理顺序应当先补 JavaSE，再学 JDBC 和 Web 基础，之后再学习 Redis。

## 0.6 本章重点和难点

- 重点：理解技术栈是有依赖关系的，不是知识点清单。
- 难点：从“单个语法题”切换到“完整需求”的思维方式。

## 0.7 常见错误总结

1. 只背框架注解，不理解 HTTP、SQL 和 Java 对象。
2. 只追求代码能运行，不考虑异常、权限、事务和日志。
3. 学习时同时切换多个框架，导致每个都停留在复制代码阶段。
4. 出错时直接搜索报错文本，忽略最小复现和调用链分析。

## 0.8 章节练习题

1. 解释 Controller、Service、Mapper 各自的职责。
2. 为什么说项目能力近似是乘法，而不是加法？
3. 将“用户修改头像”拆解成至少六个开发任务。
4. 画出“浏览器查询商品详情”经过后端的调用链。

## 0.9 练习题参考答案及解析

1. Controller 负责协议和参数；Service 负责业务规则和事务编排；Mapper 负责数据库访问。
2. 任一关键能力缺失都会阻塞项目交付，因此短板会放大整体风险。
3. 包括文件上传、格式校验、用户身份认证、文件存储、数据库更新、旧文件清理、异常处理、测试和日志。
4. 浏览器 -> HTTP -> Controller -> Service -> Mapper -> MySQL/Redis -> Service -> Controller -> JSON。

## 0.10 本章知识体系总结

本章建立了全书的地图：先补 JavaSE，再掌握数据库访问和 Web 原理，随后使用 Spring 体系提高开发效率，最后补上缓存、测试、安全和部署。后续每一章都会回答三个问题：它是什么、为什么需要、如何落地。

---

# 第 1 章 JavaSE 深化：面向对象、集合、异常与 I/O

## 1.1 本章学习目标

1. 掌握接口、抽象类、组合、封装和多态在项目中的真实用法。
2. 理解集合、泛型、Lambda 和 Stream 的适用边界。
3. 能够设计清晰的异常体系。
4. 能够使用 I/O 完成配置、日志和文件处理。

## 1.2 核心知识点

### 1.2.1 面向对象的职责划分

**封装**：把数据和操作数据的方法放在一起，并限制外部直接修改内部状态。

**继承**：复用父类的共性，但不应为了少写几行代码而滥用。

**多态**：调用方依赖抽象类型，运行时再决定具体实现。

**组合优于继承**：对象内部持有另一个对象，比建立复杂的继承树更灵活。

```java
public interface Payment {
    void pay(BigDecimal amount);
}

public final class AlipayPayment implements Payment {
    @Override
    public void pay(BigDecimal amount) {
        System.out.println("支付宝支付：" + amount);
    }
}

public final class OrderService {
    private final Payment payment;

    public OrderService(Payment payment) {
        this.payment = payment;
    }

    public void submit(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("金额必须大于 0");
        }
        payment.pay(amount);
    }
}
```

代码中 `OrderService` 不依赖具体的支付宝类，而依赖 `Payment` 接口，这使得后续接入微信支付时只需增加实现类。

### 1.2.2 集合的选择规则

| 需求 | 首选 | 原因 |
|---|---|---|
| 按索引访问 | `ArrayList` | 连续存储，读取快 |
| 频繁头尾插入 | `ArrayDeque` | 双端操作效率高 |
| 去重且保持插入顺序 | `LinkedHashSet` | 去重并保序 |
| 键值查找 | `HashMap` | 平均查找复杂度接近 O(1) |
| 按键排序 | `TreeMap` | 基于红黑树排序 |
| 并发读写 | `ConcurrentHashMap` | 线程安全且并发性能较好 |

集合的平均复杂度并不等于绝对保证。例如哈希冲突严重时，`HashMap` 的性能会下降，因此键对象必须正确实现 `equals` 和 `hashCode`。

### 1.2.3 泛型

泛型把“类型检查”提前到编译期。

```java
List<String> names = new ArrayList<>();
names.add("Ana");
String first = names.get(0);
```

`List<String>` 表示该列表只允许存放字符串。泛型的基本原则是：生产者使用 `? extends T`，消费者使用 `? super T`，即 PECS 原则。

```java
static double sum(List<? extends Number> numbers) {
    double result = 0;
    for (Number number : numbers) {
        result += number.doubleValue();
    }
    return result;
}
```

### 1.2.4 异常与错误边界

异常不是“程序突然坏了”，而是对异常路径的一种结构化表达。

- `Error`：通常表示虚拟机级严重问题，应用代码不应主动捕获。
- `RuntimeException`：参数错误、状态错误等编程问题。
- 受检异常：调用方必须显式处理，常用于外部资源失败。

设计异常时要保留上下文：

```java
public class UserNotFoundException extends RuntimeException {
    public UserNotFoundException(Long userId) {
        super("用户不存在，userId=" + userId);
    }
}
```

不要这样写：

```java
try {
    // ...
} catch (Exception e) {
    e.printStackTrace();
}
```

生产代码应记录结构化日志，并给调用方返回稳定的错误码。

### 1.2.5 Lambda 与 Stream

Lambda 用于表达“把一段行为作为数据传递”。Stream 适合描述集合上的转换、过滤和聚合流程。

```java
List<String> result = users.stream()
        .filter(User::isEnabled)
        .map(User::getName)
        .sorted()
        .toList();
```

常见操作：

- `filter`：筛选元素。
- `map`：把一种元素转换成另一种元素。
- `flatMap`：把嵌套结构展开。
- `collect`：把流结果收集到集合或映射中。
- `reduce`：聚合成单个结果。

Stream 是一次性的，不能重复消费；复杂业务逻辑不要为了“看起来函数式”而强行写成长链。

### 1.2.6 I/O 与资源管理

文件操作的核心是“打开资源—读取或写入—关闭资源”。`try-with-resources` 能自动关闭实现了 `AutoCloseable` 的资源。

```java
Path path = Path.of("config/app.properties");
try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
    String line;
    while ((line = reader.readLine()) != null) {
        System.out.println(line);
    }
}
```

## 1.3 直观理解

- 接口像插座标准：只规定插孔形状，不规定电器内部如何工作。
- 集合像不同类型的仓库：货架、抽屉、传送带分别适合不同的取放方式。
- 泛型像仓库标签：在入库时就标明“只能放书”，避免运行时才发现放错。
- 异常像快递异常单：不仅告诉你“失败了”，还要说明哪一单、在哪一步、为什么失败。
- Stream 像流水线：原料经过筛选、加工、包装，最终得到成品。

## 1.4 实际应用：统计订单金额

```java
import java.math.BigDecimal;
import java.util.List;

record Order(String id, BigDecimal amount, boolean paid) {}

public class OrderStatistics {
    public static void main(String[] args) {
        List<Order> orders = List.of(
                new Order("A001", new BigDecimal("99.90"), true),
                new Order("A002", new BigDecimal("20.00"), false),
                new Order("A003", new BigDecimal("35.50"), true)
        );

        BigDecimal total = orders.stream()
                .filter(Order::paid)
                .map(Order::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        System.out.println("已支付订单总额：" + total);
    }
}
```

逐行说明：

1. `record Order` 只描述不可变数据，适合简单 DTO。
2. `filter` 保留已支付订单。
3. `map` 只取金额字段。
4. `reduce` 从零开始逐项累加。
5. 使用 `BigDecimal`，避免 `double` 的二进制浮点误差。

## 1.5 典型例题及详细解析

### 例题：为什么金额不能优先使用 double？

`double` 使用二进制浮点存储，某些十进制小数无法精确表示，因此 `0.1 + 0.2` 可能不等于精确的 `0.3`。金融和订单系统要求十进制精度，应使用 `BigDecimal`，并通过字符串构造：

```java
new BigDecimal("0.1")
```

不要写 `new BigDecimal(0.1)`，因为此时误差已经在构造前产生。

## 1.6 本章重点和难点

- 重点：接口与组合、集合选择、异常边界、Stream 的数据处理流程。
- 难点：理解对象职责，而不是把所有逻辑都塞进一个类。

## 1.7 常见错误总结

1. 使用可变对象作为 `HashMap` 的键，导致取值失败。
2. 捕获异常后只打印，不向上层传递或转换。
3. 在循环中不断拼接字符串，应该优先考虑 `StringBuilder`。
4. 对大数据集合无脑使用 Stream，忽略可读性和性能。
5. 文件路径写死为本机路径，导致项目换电脑无法运行。

## 1.8 章节练习题

1. 设计一个 `DiscountPolicy` 接口，并实现满减和折扣两种策略。
2. 使用 `Map` 统计一段文本中每个单词的出现次数。
3. 写一个方法，读取 UTF-8 文件并统计非空行数量。
4. 解释 `List<? extends Number>` 为什么不能直接 `add(1)`。

## 1.9 练习题参考答案及解析

1. 接口只暴露 `calculate(BigDecimal original)`，订单服务依赖接口；不同优惠方式负责自己的规则。
2. 先按空白切分，再使用 `merge(word, 1, Integer::sum)` 累加。
3. 使用 `Files.lines(path, UTF_8)` 并过滤 `!line.isBlank()`；流使用完毕后自动关闭。
4. `extends` 只保证读取出的对象至少是 `Number`，但编译器无法确定列表的具体子类型，因此禁止写入任意数字。

## 1.10 本章知识体系总结

JavaSE 深化的目标是让代码具备可扩展性、可读性和可维护性。后续的 Spring、MyBatis 和 Web 代码，本质上仍然是对象、集合、异常、I/O 和接口的组合应用。基础越扎实，框架越容易学会。

---

# 第 2 章 并发与 JVM 基础

## 2.1 本章学习目标

1. 理解进程、线程、任务和线程池的关系。
2. 掌握共享变量、竞态条件、锁和并发容器。
3. 会使用 `ExecutorService`、`CompletableFuture` 组织异步任务。
4. 了解 JVM 内存区域、垃圾回收和常见排错思路。

## 2.2 核心知识点

### 2.2.1 进程与线程

进程是正在运行的程序，线程是进程内部的执行单元。多个线程共享进程的堆内存，但各自拥有独立的栈。

线程适合处理并行任务，例如同时查询多个远程服务。线程并不等于越多越好，线程切换和内存占用都会产生成本。

### 2.2.2 竞态条件与原子性

当多个线程同时读写同一变量，最终结果依赖执行顺序，就产生竞态条件。

```java
count++; // 不是一个原子动作
```

它至少包含“读、加一、写回”三个步骤。两个线程可能同时读到相同旧值，导致一次更新丢失。

解决方式：

- `synchronized`：保证互斥和可见性。
- `AtomicInteger`：使用 CAS 完成无锁原子更新。
- 不可变对象：通过不修改共享状态减少竞争。
- 消息传递：线程之间传递任务，而不是共享变量。

### 2.2.3 线程池

线程池的核心参数包括：

- 核心线程数 `corePoolSize`
- 最大线程数 `maximumPoolSize`
- 空闲存活时间 `keepAliveTime`
- 工作队列 `workQueue`
- 拒绝策略 `RejectedExecutionHandler`

```java
ExecutorService pool = new ThreadPoolExecutor(
        4, 8,
        60, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(100),
        Executors.defaultThreadFactory(),
        new ThreadPoolExecutor.CallerRunsPolicy()
);
```

任务提交后，线程池通常按“创建核心线程—入队—创建非核心线程—拒绝”的顺序处理。队列容量和拒绝策略必须结合业务预期设置。

### 2.2.4 JVM 内存与垃圾回收

常见区域：

- 堆：对象实例和数组。
- 虚拟机栈：方法调用、局部变量和栈帧。
- 方法区/元空间：类元数据、常量等。
- 程序计数器：当前线程执行位置。

垃圾回收的基本判断是对象是否仍然可达。常见错误包括：静态集合长期保存对象、监听器未注销、线程任务持有大对象引用。

## 2.3 直观理解

把共享变量想象成一张公共白板。多个同学同时擦写，如果没有排队机制，最后的内容就不可预测。`synchronized` 就像给白板加锁；`AtomicInteger` 像自带版本号的电子白板；线程池则是固定数量的工作人员，避免每来一项任务就重新招聘一个人。

## 2.4 实际应用：并行查询多个服务

```java
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ParallelQueryDemo {
    public static void main(String[] args) {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            CompletableFuture<String> profile = CompletableFuture.supplyAsync(
                    () -> query("profile"), pool);
            CompletableFuture<String> orders = CompletableFuture.supplyAsync(
                    () -> query("orders"), pool);

            String result = profile.thenCombine(orders,
                    (p, o) -> "用户信息=" + p + ", 订单信息=" + o).join();
            System.out.println(result);
        } finally {
            pool.shutdown();
        }
    }

    static String query(String name) {
        try {
            Thread.sleep(100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("任务被中断", e);
        }
        return name + "-ok";
    }
}
```

这里的关键是：两个互不依赖的查询并行执行，最后再合并结果。如果一个查询依赖另一个查询，就不能简单并行。

## 2.5 典型例题及详细解析

### 例题：为什么线程池不能无限创建线程？

每个线程都需要栈空间。线程数过多会造成内存压力、频繁上下文切换和队列堆积，最终降低吞吐量。应根据任务类型估算：

- CPU 密集型：线程数通常接近 CPU 核心数。
- I/O 密集型：线程可以多于核心数，但必须受队列和下游服务承载能力约束。

估算只是起点，最终要通过压测和监控调整。

## 2.6 本章重点和难点

- 重点：理解共享状态和任务执行器的关系。
- 难点：区分并发安全、可见性、原子性和有序性。

## 2.7 常见错误总结

1. 在共享变量上使用 `volatile` 就认为所有复合操作都安全。
2. 捕获 `InterruptedException` 后什么也不做。
3. 使用无界队列，导致请求堆积后才发现系统变慢。
4. 为每个请求创建新线程。
5. 没有关闭线程池，导致程序无法正常退出。

## 2.8 章节练习题

1. 编写一个线程安全的计数器，分别使用 `synchronized` 和 `AtomicInteger` 实现。
2. 设计一个线程池，限制最多同时执行 8 个任务，队列最多等待 100 个任务。
3. 解释 `volatile` 能解决什么问题，不能解决什么问题。
4. 列举三种可能造成内存泄漏的 Java 代码模式。

## 2.9 练习题参考答案及解析

1. `synchronized` 保护 `count++`；`AtomicInteger` 使用 `incrementAndGet()`。
2. 使用 `ThreadPoolExecutor(8, 8, 0, MILLISECONDS, new ArrayBlockingQueue<>(100), handler)`，并明确拒绝策略。
3. `volatile` 保证可见性和一定的有序性，但不能保证 `count++` 这类复合操作的原子性。
4. 静态集合不断追加、未移除的监听器、线程长期持有大对象、缓存没有淘汰策略等。

## 2.10 本章知识体系总结

并发编程的核心不是“开很多线程”，而是管理共享状态和任务生命周期。JVM 基础帮助你把代码行为与运行时资源联系起来，为后续理解连接池、缓存、异步接口和性能调优打下基础。

# 第 3 章 JDBC、事务与数据库工程化

## 3.1 本章学习目标

1. 理解 Java 连接 MySQL 的完整链路。
2. 能使用 JDBC 编写增删改查，并正确关闭资源。
3. 理解预编译、事务、隔离级别和批量操作。
4. 知道为什么真实项目需要连接池和持久层框架。

## 3.2 核心知识点

### 3.2.1 JDBC 的工作流程

JDBC 是 Java 访问关系型数据库的一组标准接口。典型流程如下：

```text
加载驱动（现代驱动通常自动完成）
-> 获取 Connection
-> 创建 PreparedStatement
-> 设置参数
-> 执行 SQL
-> 读取 ResultSet
-> 关闭资源
```

连接字符串通常包含协议、主机、端口、数据库名和参数：

```text
jdbc:mysql://localhost:3306/course_db?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC
```

### 3.2.2 PreparedStatement 与 SQL 注入

不要把用户输入直接拼到 SQL 中：

```java
String sql = "select * from user where name = '" + name + "'";
```

攻击者可以构造特殊输入改变 SQL 语义。应使用占位符：

```java
String sql = "select id, name from user where name = ?";
try (PreparedStatement ps = connection.prepareStatement(sql)) {
    ps.setString(1, name);
    try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
            System.out.println(rs.getLong("id"));
        }
    }
}
```

数据库驱动会把参数当作值处理，而不是 SQL 代码。

### 3.2.3 事务与 ACID

事务是一个不可分割的工作单元。

- **原子性 Atomicity**：全部成功或全部失败。
- **一致性 Consistency**：事务前后数据满足约束。
- **隔离性 Isolation**：并发事务相互隔离到一定程度。
- **持久性 Durability**：提交后数据不会因普通故障丢失。

事务的基本代码：

```java
try {
    connection.setAutoCommit(false);
    // 多条 SQL
    connection.commit();
} catch (Exception e) {
    connection.rollback();
    throw e;
} finally {
    connection.setAutoCommit(true);
}
```

### 3.2.4 隔离级别与并发问题

| 隔离级别 | 脏读 | 不可重复读 | 幻读 | 并发性能 |
|---|---:|---:|---:|---:|
| READ UNCOMMITTED | 可能 | 可能 | 可能 | 高 |
| READ COMMITTED | 不允许 | 可能 | 可能 | 较高 |
| REPEATABLE READ | 不允许 | 不允许 | 依数据库实现 | 中 |
| SERIALIZABLE | 不允许 | 不允许 | 不允许 | 低 |

- 脏读：读到了别的事务尚未提交的数据。
- 不可重复读：同一事务两次读取同一行，结果不同。
- 幻读：同一条件两次查询，第二次多出或少了符合条件的行。

选择隔离级别本质上是在一致性和并发能力之间做权衡。

### 3.2.5 批量操作与连接池

批量插入比逐条提交更高效：

```java
String sql = "insert into course(name, credit) values (?, ?)";
try (PreparedStatement ps = connection.prepareStatement(sql)) {
    for (Course course : courses) {
        ps.setString(1, course.name());
        ps.setBigDecimal(2, course.credit());
        ps.addBatch();
    }
    ps.executeBatch();
}
```

连接池提前创建并复用连接，减少建立 TCP 连接、认证和初始化的成本。常见配置包括最大连接数、最小空闲数、获取连接超时时间和空闲回收策略。

## 3.3 直观理解

把银行转账想象成柜台内的一次封闭操作：扣款和加款必须一起成功；任意一步失败，就回到原来的状态。连接池像共享会议室，使用完归还，下一位直接使用，不必每次重新建房子。

## 3.4 实际应用：完成一次转账

```java
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

public class TransferService {
    public void transfer(Connection connection, long from, long to,
                         BigDecimal amount) throws SQLException {
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("转账金额必须大于 0");
        }

        boolean oldAutoCommit = connection.getAutoCommit();
        try {
            connection.setAutoCommit(false);

            int updated = updateBalance(connection, from, amount.negate());
            if (updated != 1) {
                throw new SQLException("付款账户不存在或余额不足");
            }

            updated = updateBalance(connection, to, amount);
            if (updated != 1) {
                throw new SQLException("收款账户不存在");
            }

            connection.commit();
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(oldAutoCommit);
        }
    }

    private int updateBalance(Connection connection, long userId,
                              BigDecimal delta) throws SQLException {
        String sql = "update account set balance = balance + ? "
                   + "where id = ? and balance + ? >= 0";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setBigDecimal(1, delta);
            ps.setLong(2, userId);
            ps.setBigDecimal(3, delta);
            return ps.executeUpdate();
        }
    }
}
```

注意：把“余额不能小于 0”放在 SQL 条件中，可以减少并发下的覆盖风险；真正的生产系统还需要锁策略、幂等号和审计记录。

## 3.5 典型例题及详细解析

### 例题：为什么必须使用 `finally` 恢复 autoCommit？

连接池中的连接会被重复使用。若一次事务把 `autoCommit` 关闭，却没有恢复，下一次借到该连接的业务可能意外处于手动事务模式，造成数据迟迟不提交。因此归还连接前必须恢复连接状态，或交给成熟连接池进行状态重置。

## 3.6 本章重点和难点

- 重点：PreparedStatement、事务边界、隔离级别、连接池。
- 难点：理解事务不是“包住几条 SQL”这么简单，还涉及并发、异常和资源状态。

## 3.7 常见错误总结

1. 字符串拼接 SQL，导致注入风险。
2. 在循环里每条数据都单独提交。
3. 捕获异常后不回滚。
4. 连接、语句或结果集没有关闭。
5. 把事务边界放在错误的层次，导致一个业务操作只提交了一半。

## 3.8 章节练习题

1. 编写 JDBC 方法，根据用户 id 查询用户名称。
2. 设计一个“创建订单并扣库存”的事务流程。
3. 解释脏读、不可重复读和幻读的区别。
4. 为什么连接池可以提高性能？

## 3.9 练习题参考答案及解析

1. 使用参数化查询、`try-with-resources`，并通过 `rs.next()` 判断是否有结果。
2. 开启事务，先插入订单，再执行带库存条件的更新；任意一步失败都回滚。
3. 脏读关注未提交数据，不可重复读关注同一行两次读取不同，幻读关注符合条件的行集合发生变化。
4. 复用已建立连接，减少创建和销毁成本，同时限制并发连接数，保护数据库。

## 3.10 本章知识体系总结

JDBC 让你看见 Java 和数据库之间的真实边界：连接是资源，SQL 是协议，事务是业务一致性的保障。理解这些原理后，MyBatis、JPA 等框架才不会变成只会复制的黑盒。

---

# 第 4 章 Maven、Git 与项目工程化

## 4.1 本章学习目标

1. 读懂 Maven 项目结构和依赖声明。
2. 理解编译、测试、打包的生命周期。
3. 掌握 Git 的日常协作流程。
4. 能够建立可重复构建的项目。

## 4.2 核心知识点

### 4.2.1 Maven 的作用

Maven 解决三类问题：依赖管理、标准目录、构建流程。

标准目录：

```text
src/main/java       主代码
src/main/resources  配置和模板
src/test/java       测试代码
src/test/resources  测试资源
```

### 4.2.2 POM 核心元素

```xml
<project>
    <modelVersion>4.0.0</modelVersion>
    <groupId>com.example</groupId>
    <artifactId>course-service</artifactId>
    <version>1.0.0</version>

    <properties>
        <maven.compiler.release>17</maven.compiler.release>
        <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
    </properties>

    <dependencies>
        <dependency>
            <groupId>org.junit.jupiter</groupId>
            <artifactId>junit-jupiter</artifactId>
            <version>5.x.x</version>
            <scope>test</scope>
        </dependency>
    </dependencies>
</project>
```

`scope` 决定依赖在哪些阶段可用：`compile`、`test`、`runtime`、`provided` 等。真实项目应使用团队确认过的版本，并通过父 POM 或版本管理统一维护。

### 4.2.3 生命周期

```bash
mvn clean        # 清理 target
mvn test         # 编译并运行测试
mvn package      # 打包
mvn verify       # 执行更完整的校验
```

生命周期阶段有顺序，执行 `package` 会先完成前置阶段。

### 4.2.4 Git 基本模型

```text
工作区 -> git add -> 暂存区 -> git commit -> 本地仓库 -> git push -> 远程仓库
```

常用流程：

```bash
git switch -c feature/course-query
git add src/main/java
git commit -m "feat: add course query"
git pull --rebase
git push -u origin feature/course-query
```

## 4.3 直观理解

Maven 像项目采购系统，Git 像实验记录本。前者让环境可复现，后者让修改可追踪、可回退、可协作。

## 4.4 实际应用：建立一个可运行的 Maven 项目

1. 创建标准目录。
2. 编写 `pom.xml`。
3. 在 `src/main/java` 创建启动类。
4. 在 `src/test/java` 创建测试类。
5. 执行 `mvn test`。
6. 使用 Git 提交能够复现构建的最小版本。

```java
package com.example;

public class App {
    public static void main(String[] args) {
        System.out.println("course-service started");
    }
}
```

## 4.5 典型例题及详细解析

### 例题：为什么不能把所有 jar 包直接复制到项目目录？

手工复制无法表达版本、传递依赖和升级关系。不同成员可能复制到不同版本，最终出现“在我机器上能运行”的问题。Maven 通过 POM 和本地仓库保证依赖来源可追踪、构建过程可重复。

## 4.6 本章重点和难点

- 重点：POM、生命周期、标准目录、分支协作。
- 难点：理解依赖冲突和可重复构建的意义。

## 4.7 常见错误总结

1. 把 `target` 提交到 Git。
2. 直接修改别人分支的提交历史。
3. 依赖版本散落在多个模块，升级时漏改。
4. 只在本机测试，不在干净环境验证。
5. 把密码写进 POM、配置文件或 Git。

## 4.8 章节练习题

1. 说明 `mvn test` 和 `mvn package` 的区别。
2. 设计一个 feature 分支的提交流程。
3. 解释为什么要使用 `.gitignore`。
4. 当出现依赖冲突时，你会如何排查？

## 4.9 练习题参考答案及解析

1. `test` 运行测试并停止在测试阶段；`package` 会继续生成 jar/war 包。
2. 从主分支创建 feature，频繁小提交，开发前同步主分支，完成后发起合并请求。
3. 避免提交构建产物、IDE 配置、日志和敏感文件。
4. 查看依赖树，确认同一库出现的多个版本，再通过显式声明或依赖排除统一版本。

## 4.10 本章知识体系总结

工程工具把“代码能运行”升级为“团队能复现、能协作、能发布”。

---

# 第 5 章 HTTP、Servlet 与 Web 基础

## 5.1 本章学习目标

1. 理解 HTTP 请求和响应的结构。
2. 掌握状态码、请求方法、Cookie 和 Session。
3. 理解 Servlet 的生命周期和过滤器。
4. 能够从协议层解释一次接口调用。

## 5.2 核心知识点

### 5.2.1 HTTP 请求与响应

请求包含请求行、请求头、空行和请求体：

```http
POST /api/courses HTTP/1.1
Host: example.com
Content-Type: application/json

{"name":"Java Web","credit":3}
```

响应包含状态行、响应头、空行和响应体：

```http
HTTP/1.1 201 Created
Content-Type: application/json

{"id":1,"name":"Java Web"}
```

常见状态码：200 成功，201 创建成功，204 成功但无响应体，400 参数错误，401 未认证，403 无权限，404 不存在，500 服务器错误。

### 5.2.2 请求方法与幂等性

| 方法 | 语义 | 常见用途 |
|---|---|---|
| GET | 获取资源 | 查询 |
| POST | 创建或执行动作 | 新增 |
| PUT | 整体更新 | 替换资源 |
| PATCH | 部分更新 | 修改字段 |
| DELETE | 删除资源 | 删除 |

幂等表示同一个请求执行一次或多次，最终效果相同。支付、下单等接口要设计幂等号。

### 5.2.3 Servlet 生命周期

```text
加载 -> 实例化 -> init -> 多次 service -> destroy
```

Servlet 实例可能被多个线程并发访问，不要把请求级数据放到实例字段中。

### 5.2.4 Cookie 与 Session

Cookie 保存在客户端，请求时自动携带；Session 通常把状态保存在服务端，再通过 Cookie 保存会话标识。前后端分离系统也可以使用令牌，但身份认证的核心仍然是确认请求者是谁。

### 5.2.5 Filter 与 Listener

Filter 适合做统一处理：编码、日志、认证、跨域；Listener 监听容器或会话生命周期事件。

## 5.3 直观理解

HTTP 像快递单：请求方法是寄件目的，URL 是地址，请求头是包装信息，请求体是包裹内容，状态码是处理结果。Servlet 像仓库分拣员，按地址接收、处理并返回包裹。

## 5.4 实际应用：一个最小 Servlet

```java
@WebServlet("/hello")
public class HelloServlet extends HttpServlet {
    @Override
    protected void doGet(HttpServletRequest request,
                          HttpServletResponse response) throws IOException {
        response.setContentType("text/plain;charset=UTF-8");
        response.getWriter().println("hello web");
    }
}
```

`@WebServlet` 完成 URL 映射；`doGet` 处理 GET；响应编码避免中文乱码；输出流写入响应内容。

## 5.5 典型例题及详细解析

### 例题：为什么登录接口不能用 GET 提交密码？

GET 参数可能出现在 URL、历史记录和代理日志中，容易泄露。登录应使用 HTTPS 下的 POST，并使用安全的密码哈希保存密码，不能明文保存。

## 5.6 本章重点和难点

- 重点：HTTP 结构、状态码、方法语义、会话管理。
- 难点：接口设计不仅是写 URL，还要定义协议和错误语义。

## 5.7 常见错误总结

1. 所有异常都返回 200。
2. 把密码放在 URL 中。
3. 把用户数据放到 Servlet 成员变量中。
4. 混淆 401 和 403。
5. 不处理重复提交和幂等性。

## 5.8 章节练习题

1. 设计“创建课程”接口的请求和响应。
2. 说明 401 与 403 的区别。
3. 为什么 HTTP 请求头适合放认证信息？
4. 写出一次文件上传请求中可能出现的关键字段。

## 5.9 练习题参考答案及解析

1. `POST /api/courses`，请求体包含名称和学分，成功返回 201 与新资源。
2. 401 表示没有通过身份认证；403 表示身份已确认，但权限不足。
3. 请求头用于描述请求元信息，便于统一中间件处理，不污染业务参数。
4. `Content-Type: multipart/form-data`、文件字段名、文件名、大小、MIME 类型等。

## 5.10 本章知识体系总结

HTTP 是所有 Java Web 框架的基础。理解请求、响应、状态码、会话和幂等性，才能真正理解 Spring MVC 的注解和参数绑定。

# 第 6 章 Spring 核心：IoC、DI 与 AOP

## 6.1 本章学习目标

1. 理解 IoC 容器解决了什么问题。
2. 掌握 Bean、依赖注入、作用域和生命周期。
3. 理解 AOP 的连接点、切点、通知和代理。
4. 能把事务、日志等横切逻辑放到合适位置。

## 6.2 核心知识点

### 6.2.1 IoC 与 DI

IoC（控制反转）表示对象的创建和依赖关系管理交给容器。DI（依赖注入）是实现 IoC 的具体方式：容器把依赖对象传给需要它的对象。

没有容器时：

```java
Payment payment = new AlipayPayment();
OrderService service = new OrderService(payment);
```

使用容器后，业务类只声明依赖，不负责选择实现：

```java
@Service
public class OrderService {
    private final Payment payment;

    public OrderService(Payment payment) {
        this.payment = payment;
    }
}
```

构造器注入优于字段注入，因为依赖是明确的，类可以保持不可变，也更容易测试。

### 6.2.2 Bean 与作用域

Bean 是由 Spring 容器创建、组装和管理的对象。常见作用域：

- `singleton`：容器中通常只有一个实例。
- `prototype`：每次获取都创建新实例。
- Web 作用域：请求、会话等。

单例 Bean 必须尽量设计为无状态；如果把用户请求数据放到成员变量，就会出现并发污染。

### 6.2.3 配置方式

Spring 可以通过注解、Java 配置或 XML 注册 Bean。现代项目通常使用组件扫描和 Java 配置：

```java
@Configuration
public class AppConfig {
    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
```

### 6.2.4 AOP

AOP 用来统一处理横切关注点，例如日志、权限、事务和耗时统计。

核心概念：

- 连接点：程序执行过程中可被拦截的位置。
- 切点：筛选哪些连接点。
- 通知：拦截前、后或异常时执行的逻辑。
- 切面：切点和通知的组合。
- 代理：实际接收调用并执行增强逻辑的对象。

```java
@Aspect
@Component
public class TimingAspect {
    @Around("execution(* com.example..service..*(..))")
    public Object time(ProceedingJoinPoint pjp) throws Throwable {
        long start = System.nanoTime();
        try {
            return pjp.proceed();
        } finally {
            long cost = System.nanoTime() - start;
            System.out.println(pjp.getSignature() + " cost=" + cost);
        }
    }
}
```

## 6.3 直观理解

IoC 像酒店前台安排房间：客人只提出需要一间带早餐的房间，不必自己建房子、找水电工。AOP 像大楼的门禁和监控，所有房间都需要，但不应该把门禁代码复制到每个房间里。

## 6.4 实际应用：服务层事务边界

```java
@Service
public class CourseSelectionService {
    private final CourseMapper courseMapper;
    private final SelectionMapper selectionMapper;

    public CourseSelectionService(CourseMapper courseMapper,
                                  SelectionMapper selectionMapper) {
        this.courseMapper = courseMapper;
        this.selectionMapper = selectionMapper;
    }

    @Transactional
    public void select(Long studentId, Long courseId) {
        if (selectionMapper.exists(studentId, courseId)) {
            throw new IllegalStateException("不能重复选课");
        }
        int affected = courseMapper.decreaseCapacity(courseId);
        if (affected != 1) {
            throw new IllegalStateException("课程已满或不存在");
        }
        selectionMapper.insert(studentId, courseId);
    }
}
```

事务应放在业务操作的边界上，因为一个“选课”业务由扣减容量和写入关系两步组成，必须一起成功。

## 6.5 典型例题及详细解析

### 例题：为什么 `new Service()` 会削弱可测试性？

如果服务类内部直接 `new` 出数据库访问对象，测试时无法替换成假的依赖，也无法控制数据库行为。依赖注入允许测试传入 Stub 或 Mock，从而把单元测试与真实数据库解耦。

## 6.6 本章重点和难点

- 重点：依赖注入、Bean 生命周期、单例无状态、AOP 与事务。
- 难点：理解代理对象和实际对象可能不是同一个引用。

## 6.7 常见错误总结

1. 依赖注入方式混乱，字段注入导致隐藏依赖。
2. 单例 Bean 保存请求级数据。
3. 事务方法自调用，绕过代理导致事务不生效。
4. 切点范围过大，拦截了不需要增强的代码。
5. 业务类直接依赖具体实现，失去替换能力。

## 6.8 章节练习题

1. 用构造器注入改写一个含有两个依赖的服务类。
2. 设计一个统计接口耗时的切面。
3. 解释事务为什么通常放在 Service 层。
4. 说明单例 Bean 为什么不能保存当前用户 id。

## 6.9 练习题参考答案及解析

1. 将依赖声明为 `private final`，通过构造器传入。
2. 使用 `@Around` 记录开始时间，在 `finally` 中记录结束时间，确保异常请求也能统计。
3. Service 层能覆盖一个完整业务流程，Controller 过薄、Mapper 过细，不适合表达跨多条 SQL 的事务。
4. 所有请求共享同一个对象实例，成员变量会被不同请求互相覆盖。

## 6.10 本章知识体系总结

Spring 的价值不是少写几个 `new`，而是建立统一的对象管理和扩展机制。理解 IoC、DI 和 AOP 后，框架注解就不再神秘。

---

# 第 7 章 MyBatis 与持久层设计

## 7.1 本章学习目标

1. 理解 Mapper、SQL 映射和参数绑定。
2. 掌握结果映射、动态 SQL 和分页思想。
3. 了解一级缓存、二级缓存和 N+1 查询问题。
4. 能设计职责清晰的持久层。

## 7.2 核心知识点

### 7.2.1 MyBatis 的工作方式

MyBatis 不隐藏 SQL，而是把 Java 方法与 SQL 语句建立映射。典型链路：

```text
Service 调用 Mapper 接口
-> MyBatis 生成代理对象
-> 根据映射找到 SQL
-> 绑定参数
-> 执行 JDBC
-> 将结果映射为对象
```

### 7.2.2 Mapper 示例

接口：

```java
@Mapper
public interface CourseMapper {
    Course findById(Long id);
    int insert(Course course);
}
```

XML：

```xml
<mapper namespace="com.example.CourseMapper">
    <select id="findById" resultType="com.example.Course">
        select id, name, credit
        from course
        where id = #{id}
    </select>

    <insert id="insert" useGeneratedKeys="true" keyProperty="id">
        insert into course(name, credit)
        values(#{name}, #{credit})
    </insert>
</mapper>
```

`#{id}` 是参数绑定，会使用预编译；`${column}` 是字符串替换，只能用于经过白名单校验的动态标识符，不能直接接收用户输入。

### 7.2.3 动态 SQL

```xml
<select id="search" resultType="Course">
    select id, name, credit
    from course
    <where>
        <if test="name != null and name != ''">
            and name like concat('%', #{name}, '%')
        </if>
        <if test="minCredit != null">
            and credit &gt;= #{minCredit}
        </if>
    </where>
    order by id desc
</select>
```

`where` 标签会自动处理多余的 `and`。动态 SQL 要避免生成全表更新或无条件删除。

### 7.2.4 分页

分页的核心公式：

```text
offset = (pageNumber - 1) × pageSize
```

SQL 通常包含 `limit pageSize offset`。同时要查询总数，才能计算总页数：

```text
pageCount = ceil(total / pageSize)
```

大页码分页会出现性能问题，可使用基于主键的游标分页：`where id < lastId order by id desc limit ?`。

### 7.2.5 N+1 查询

先查询 N 个学生，再为每个学生查询课程，会产生 `1 + N` 次 SQL。解决方式包括连接查询、批量查询、合理的对象组装和缓存。

## 7.3 直观理解

Mapper 像翻译员：业务层用 Java 语言表达“找课程”，Mapper 把它翻译成 SQL，再把查询结果翻译回对象。动态 SQL 像可配置的表单，只有用户填写的条件才进入查询。

## 7.4 实际应用：分页查询课程

```java
public record CourseQuery(String name, Integer page, Integer size) {}
public record PageResult<T>(List<T> records, long total,
                            int page, int size) {}
```

Service：

```java
public PageResult<Course> page(CourseQuery query) {
    int page = Math.max(query.page(), 1);
    int size = Math.min(Math.max(query.size(), 1), 100);
    int offset = (page - 1) * size;

    List<Course> rows = mapper.selectPage(query.name(), offset, size);
    long total = mapper.count(query.name());
    return new PageResult<>(rows, total, page, size);
}
```

这里限制 `size <= 100`，防止客户端一次拉取过多数据；分页参数必须校验，不能直接信任请求。

## 7.5 典型例题及详细解析

### 例题：`#{}` 与 `${}` 有什么区别？

`#{}` 经过参数绑定和预编译，适合值；`${}` 直接拼接文本，适合经过白名单筛选的表名、列名等标识符。若把用户输入放进 `${}`，可能导致 SQL 注入。

## 7.6 本章重点和难点

- 重点：参数绑定、结果映射、动态 SQL、分页和 N+1。
- 难点：既要保持 SQL 可控，又要让查询足够灵活。

## 7.7 常见错误总结

1. 使用 `${}` 接收搜索关键词。
2. 更新语句缺少条件。
3. 查询返回大量字段，导致不必要的网络和对象开销。
4. 把复杂业务逻辑写进 XML，导致难以测试。
5. 只测正常查询，不测空值、重复数据和超大分页。

## 7.8 章节练习题

1. 编写按名称和状态条件查询课程的动态 SQL。
2. 解释分页公式中 `offset` 的含义。
3. 设计一个避免 N+1 查询的学生课程列表接口。
4. 为什么更新和删除必须重点检查影响行数？

## 7.9 练习题参考答案及解析

1. 使用 `<where>` 和多个 `<if>`，所有值使用 `#{}`。
2. `offset` 表示从结果集的第几条记录开始取。
3. 先批量查询学生，再一次性查询这些学生的课程，按学生 id 在内存中分组。
4. 影响行数为 0 可能表示记录不存在或条件不符合，不能直接当作成功。

## 7.10 本章知识体系总结

MyBatis 的核心是让 SQL 透明、参数安全、结果可控。它把 JDBC 的资源管理细节交给框架，同时保留数据库设计和 SQL 优化的主动权。

---

# 第 8 章 Spring MVC 与 REST 接口

## 8.1 本章学习目标

1. 掌握请求映射、参数绑定、校验和统一响应。
2. 能设计规范的 REST API。
3. 能处理全局异常和跨域问题。
4. 理解 DTO、VO、Entity 的边界。

## 8.2 核心知识点

### 8.2.1 Controller 的职责

Controller 负责协议适配，不负责复杂业务。它应完成：

1. 接收路径、查询参数和请求体。
2. 调用 Service。
3. 将结果转换为响应格式。
4. 把异常交给统一处理器。

```java
@RestController
@RequestMapping("/api/courses")
public class CourseController {
    private final CourseService service;

    public CourseController(CourseService service) {
        this.service = service;
    }

    @GetMapping("/{id}")
    public CourseView get(@PathVariable Long id) {
        return service.getView(id);
    }
}
```

### 8.2.2 DTO、Entity 与 VO

- Entity：与数据库表或持久化模型相关。
- DTO：接口接收的输入对象。
- VO：接口返回的展示对象。

不建议直接把 Entity 作为接口输入输出，因为数据库字段、敏感信息和外部协议的变化节奏不同。

### 8.2.3 参数校验

```java
public record CreateCourseRequest(
        @NotBlank(message = "课程名不能为空")
        String name,
        @DecimalMin(value = "0.5", message = "学分必须大于等于 0.5")
        BigDecimal credit) {}
```

校验的价值是把非法输入尽早挡在业务层之外。校验消息应让调用方知道如何修正。

### 8.2.4 统一响应与异常

```java
public record ApiResponse<T>(String code, String message, T data) {}
```

统一异常处理：

```java
@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiResponse<Void>> handleValidation(
            MethodArgumentNotValidException ex) {
        return ResponseEntity.badRequest().body(
                new ApiResponse<>("INVALID_ARGUMENT", "参数校验失败", null));
    }
}
```

错误码要稳定，具体技术堆栈写日志，不直接返回给用户。

### 8.2.5 REST 资源设计

资源名使用名词，层级反映关系：

```text
GET    /api/courses              查询课程
POST   /api/courses              创建课程
GET    /api/courses/{id}         查询详情
PATCH  /api/courses/{id}         部分更新
DELETE /api/courses/{id}         删除课程
```

不要把所有动作都写成 `/doSomething`；确实无法用资源表达时，再设计动作型接口。

## 8.3 直观理解

Controller 像酒店前台：记录客户需求、核对信息、把任务交给后厨，再把结果包装成客户看得懂的形式。后厨（Service）不应该直接暴露数据库字段，也不应该处理 HTTP 细节。

## 8.4 实际应用：创建课程接口

```java
@PostMapping
public ResponseEntity<CourseView> create(
        @Valid @RequestBody CreateCourseRequest request) {
    CourseView created = service.create(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(created);
}
```

调用过程：

1. MVC 根据路径和方法找到该方法。
2. JSON 反序列化为请求对象。
3. `@Valid` 执行参数校验。
4. 校验通过后调用 Service。
5. Service 返回 VO。
6. MVC 序列化为 JSON 并返回 201。

## 8.5 典型例题及详细解析

### 例题：为什么不能在 Controller 中直接写 SQL？

Controller 的职责是协议适配。把 SQL 写在 Controller 会导致接口、业务和数据库强耦合；同一业务被多个接口复用时会重复；事务和测试也难以组织。应由 Service 编排业务、Mapper 执行 SQL。

## 8.6 本章重点和难点

- 重点：参数绑定、校验、REST 设计、统一异常。
- 难点：把外部协议模型和内部数据模型分开。

## 8.7 常见错误总结

1. 不校验分页参数和路径参数。
2. 将密码、内部状态等敏感字段直接返回。
3. 用 200 表示所有异常。
4. 错误消息暴露数据库、堆栈和 SQL。
5. 让 Controller 承担复杂业务逻辑。

## 8.8 章节练习题

1. 设计“修改课程学分”的 PATCH 接口。
2. 为课程查询定义一个分页响应结构。
3. 设计“课程不存在”异常的 HTTP 状态码和错误码。
4. 解释 DTO 与 VO 的区别。

## 8.9 练习题参考答案及解析

1. `PATCH /api/courses/{id}`，请求体只包含允许修改的字段，成功返回更新后的 VO。
2. 包含 `records`、`page`、`size`、`total` 和 `pages`。
3. 返回 404，错误码如 `COURSE_NOT_FOUND`，日志中保留 id 和调用链。
4. DTO 描述外部输入，VO 描述外部输出；二者都不应等同于数据库 Entity。

## 8.10 本章知识体系总结

Spring MVC 把 HTTP 协议转换成 Java 方法调用。高质量接口的标准是：参数可校验、语义清楚、错误稳定、响应安全、职责分层。

# 第 9 章 Spring Boot 与应用配置

## 9.1 本章学习目标

1. 理解自动配置和约定优于配置。
2. 掌握配置文件、环境隔离和敏感信息管理。
3. 认识启动类、健康检查和优雅关闭。
4. 能构建一个结构清晰的 Boot 应用。

## 9.2 核心知识点

### 9.2.1 Spring Boot 解决什么问题

传统 Spring 项目需要手动配置大量组件。Spring Boot 通过自动配置、起步依赖和内嵌服务器，减少样板代码，让项目快速启动。

它并没有取消 Spring 原理，而是把常见配置变成默认行为。遇到问题时仍需要知道容器、MVC、数据源和事务如何工作。

### 9.2.2 配置文件与绑定

```yaml
server:
  port: 8080
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/course_db
    username: ${DB_USERNAME:root}
    password: ${DB_PASSWORD:}
course:
  page-size: 20
```

配置要分为：

- 默认配置：所有环境共用。
- 开发配置：本地数据库、调试日志。
- 测试配置：测试库或容器数据库。
- 生产配置：正式连接、资源限制、日志输出。

不要把真实密码提交到 Git。使用环境变量、配置中心或部署平台的密钥管理。

### 9.2.3 自动配置的理解方式

自动配置一般根据“类路径上是否存在某组件、配置是否打开、容器中是否已有自定义 Bean”来决定是否注册默认 Bean。你可以覆盖默认配置，但应先理解默认配置的条件。

### 9.2.4 日志与健康检查

日志应包含时间、级别、线程、类名、请求标识和关键业务 id。生产环境避免打印密码、令牌和完整身份证号。

健康检查用于判断应用是否能够接收流量。它与“业务完全正常”不是一回事，例如数据库短暂不可用时，应用可能仍能提供静态接口，但不能接收写入流量。

## 9.3 直观理解

Spring Boot 像一套预装好的厨房：水、电、炉灶都按常见方式接好。你仍然可以改布局，但先理解默认线路，排错会更快。

## 9.4 实际应用：按环境加载配置

```yaml
# application.yml
spring:
  profiles:
    active: ${APP_PROFILE:dev}
```

```yaml
# application-dev.yml
logging:
  level:
    com.example: DEBUG
```

```yaml
# application-prod.yml
logging:
  level:
    root: INFO
```

部署时设置 `APP_PROFILE=prod`，不修改代码即可切换环境。

## 9.5 典型例题及详细解析

### 例题：为什么不能只在配置文件中写一个固定数据库密码？

配置文件可能进入 Git、备份、日志或镜像层。一旦泄露，攻击者可以直接访问数据库。正确做法是把密码作为部署时注入的机密，并限制数据库账户权限。

## 9.6 本章重点和难点

- 重点：自动配置、配置绑定、环境隔离、日志和健康检查。
- 难点：区分“配置错误”和“代码错误”，并建立可观察性。

## 9.7 常见错误总结

1. 开发和生产使用同一套数据库配置。
2. 通过字符串拼接读取配置，缺少类型约束。
3. 生产日志使用 DEBUG 并打印敏感数据。
4. 修改默认配置前没有查看条件装配结果。
5. 把本地路径写死进应用。

## 9.8 章节练习题

1. 设计一个分页配置项，并绑定到 Java 配置类。
2. 解释 profile 的作用。
3. 列出日志中不应出现的五类敏感信息。
4. 为什么健康检查不能只返回“进程还活着”？

## 9.9 练习题参考答案及解析

1. 在 YAML 中写 `course.page-size`，使用配置属性类绑定为整数并限制范围。
2. profile 让同一套代码在不同环境加载不同配置。
3. 密码、访问令牌、完整身份证号、银行卡号、私钥等。
4. 进程活着不代表数据库、消息队列等关键依赖可用，健康检查应反映接收流量所需的核心能力。

## 9.10 本章知识体系总结

Spring Boot 的效率来自约定和自动化，但可靠性仍依赖你对配置、资源和运行状态的理解。把配置外置、把日志结构化，项目才容易部署和排错。

---

# 第 10 章 Redis、缓存与分布式基础

## 10.1 本章学习目标

1. 理解缓存解决的问题和代价。
2. 掌握 Redis 常见数据类型和使用场景。
3. 设计缓存过期、穿透、击穿和雪崩的处理方案。
4. 了解分布式锁、幂等和限流的基本思想。

## 10.2 核心知识点

### 10.2.1 缓存的收益与成本

缓存通过减少慢速存储访问提高响应速度。常见指标：

```text
命中率 = 命中次数 / 总请求次数
```

缓存不是免费加速器，它会带来内存成本、数据一致性问题、失效策略和热点管理。

### 10.2.2 Redis 数据类型

| 类型 | 典型用途 |
|---|---|
| String | 简单值、计数器、令牌 |
| Hash | 对象字段 |
| List | 队列、时间线 |
| Set | 去重、集合运算 |
| ZSet | 排行榜、按分数排序 |
| Stream | 消息流和消费组 |

### 10.2.3 Cache-Aside 模式

读取：

```text
查缓存 -> 命中直接返回
       -> 未命中查数据库 -> 写入缓存 -> 返回
```

更新：

```text
更新数据库 -> 删除缓存
```

删除缓存通常比直接更新缓存简单，避免并发下写入顺序导致旧值覆盖新值。必要时可以使用延迟双删、消息通知或版本号校验。

### 10.2.4 缓存穿透、击穿和雪崩

- 穿透：大量请求查询不存在的数据，缓存和数据库都被访问。方案：缓存空值、布隆过滤器、参数校验。
- 击穿：某个热点键刚好失效，大量请求同时查数据库。方案：互斥锁、逻辑过期、预热。
- 雪崩：大量键同时失效或缓存服务整体不可用。方案：随机过期时间、分批预热、降级和限流。

### 10.2.5 分布式锁

锁需要满足：唯一标识、过期时间、释放时校验持有者。简单的 Redis 锁通常使用带唯一值的 `SET key value NX EX seconds`，释放时通过 Lua 脚本比较 value 后再删除。

锁并不能自动解决所有并发问题。任务执行时间超过过期时间、客户端暂停、网络分区都可能导致锁失效，因此重要业务要设计幂等和状态校验。

## 10.3 直观理解

缓存像图书馆门口的热门书架：常用书放在手边，读者不用每次去地下仓库找。但书架上的副本可能过期，仓库更新后要决定何时替换。

## 10.4 实际应用：查询课程详情

```java
public CourseView get(Long id) {
    String key = "course:detail:" + id;
    CourseView cached = redis.get(key, CourseView.class);
    if (cached != null) {
        return cached;
    }

    CourseView fromDb = mapper.findViewById(id);
    if (fromDb == null) {
        redis.set(key, NullValue.INSTANCE, Duration.ofSeconds(30));
        throw new NotFoundException("课程不存在");
    }

    redis.set(key, fromDb, Duration.ofMinutes(10));
    return fromDb;
}
```

实际项目中应对空值、序列化、缓存版本和并发重建做更严格设计。

## 10.5 典型例题及详细解析

### 例题：为什么更新数据库后要删除缓存，而不是先删除缓存？

如果先删缓存，再更新数据库，期间的并发读请求可能从数据库读到旧值并把旧值重新写入缓存。先更新数据库，再删除缓存，虽然仍需考虑并发窗口，但旧值被重新写入的概率和影响更容易控制。高一致性场景还需要消息、版本号或串行化策略。

## 10.6 本章重点和难点

- 重点：缓存模式、过期策略、三类缓存问题、分布式锁。
- 难点：理解缓存一致性是业务权衡，而不是一个注解就能完全解决。

## 10.7 常见错误总结

1. 没有设置过期时间。
2. 缓存键没有命名空间，导致不同业务互相覆盖。
3. 把大对象无限写入缓存。
4. 只加锁，不做幂等和超时设计。
5. Redis 宕机时应用完全不可用，没有降级策略。

## 10.8 章节练习题

1. 设计一个商品详情缓存的键和值。
2. 分别给出缓存穿透、击穿、雪崩的处理方案。
3. 为什么分布式锁必须设置过期时间？
4. 计算命中 920 次、未命中 80 次时的命中率。

## 10.9 练习题参考答案及解析

1. 键可为 `product:detail:{id}`，值包含展示所需字段并设置合理 TTL。
2. 穿透用空值或布隆过滤器；击穿用互斥锁或逻辑过期；雪崩用随机 TTL、分批预热和降级。
3. 防止持锁进程崩溃后锁永远存在。
4. `920 / (920 + 80) = 92%`。

## 10.10 本章知识体系总结

Redis 解决的是访问速度、热点数据和部分分布式协调问题。使用缓存前要先定义一致性要求、失效策略、故障降级和监控指标。

---

# 第 11 章 测试、安全、日志与代码质量

## 11.1 本章学习目标

1. 区分单元测试、集成测试和端到端测试。
2. 掌握输入校验、认证、授权和密码存储原则。
3. 设计可搜索、可追踪的日志。
4. 建立代码评审和质量检查习惯。

## 11.2 核心知识点

### 11.2.1 测试分层

- 单元测试：测试一个类或方法，速度快，依赖可替换。
- 集成测试：测试多个模块与数据库、缓存的协作。
- 端到端测试：从 HTTP 入口模拟真实业务流程。

测试金字塔强调：底层快速测试数量多，上层慢测试数量少，但关键路径必须覆盖。

### 11.2.2 测试示例

```java
class PriceServiceTest {
    @Test
    void shouldApplyDiscount() {
        PriceService service = new PriceService();
        BigDecimal result = service.finalPrice(
                new BigDecimal("100"), new BigDecimal("0.8"));
        assertEquals(new BigDecimal("80.00"), result);
    }
}
```

好测试具有：明确输入、明确行为、明确结果；一个测试只验证一个主要规则。

### 11.2.3 认证与授权

- 认证 Authentication：你是谁？
- 授权 Authorization：你能做什么？

权限判断应在服务端完成，不能只依赖前端隐藏按钮。资源权限通常需要同时检查当前用户身份、资源归属和角色权限。

### 11.2.4 密码与敏感信息

密码应使用专门的慢哈希算法和随机盐保存，不能使用可逆加密，也不能明文保存。令牌、数据库密码和私钥应放在安全配置中，并限制日志输出。

### 11.2.5 日志与链路追踪

一条有用的日志至少包含：时间、级别、请求标识、用户或业务 id、事件、耗时和异常摘要。日志应使用结构化字段，方便检索和统计。

## 11.3 直观理解

测试像给桥做不同层次的验收：单元测试检查一块钢梁，集成测试检查桥面和支柱是否连接，端到端测试让车辆真正通过。安全像门锁和门卫，前端按钮只是指示牌，真正的权限必须在服务端验证。

## 11.4 实际应用：防止越权查询

```java
public CourseView getMyCourse(Long currentUserId, Long courseId) {
    CourseSelection selection = mapper.findSelection(currentUserId, courseId);
    if (selection == null) {
        throw new ForbiddenException("无权访问该课程记录");
    }
    return mapper.findViewById(courseId);
}
```

关键点是查询条件包含当前用户 id，而不是先根据课程 id 查询后再由前端判断。

## 11.5 典型例题及详细解析

### 例题：为什么“接口返回 200，data 里 code=500”不推荐？

HTTP 状态码用于表达协议层结果。如果所有请求都返回 200，中间件、监控、客户端重试和网关都无法准确判断失败。应让 HTTP 状态码表达大类，再用业务错误码表达具体原因。

## 11.6 本章重点和难点

- 重点：测试分层、权限校验、密码保护、结构化日志。
- 难点：把安全和质量融入正常开发流程，而不是上线前补救。

## 11.7 常见错误总结

1. 只测成功路径。
2. 依赖前端传来的 userId 判断权限。
3. 日志打印密码、令牌和完整请求体。
4. 用 MD5 直接保存密码。
5. 测试数据与生产数据混用。

## 11.8 章节练习题

1. 为“创建课程”列出至少五个测试用例。
2. 解释认证与授权的区别。
3. 设计一条查询接口的结构化日志字段。
4. 为什么资源归属校验应尽量放在 SQL 条件中？

## 11.9 练习题参考答案及解析

1. 正常创建、名称为空、学分非法、重复名称、未登录、无权限、数据库异常。
2. 认证确认身份，授权确认权限。
3. `traceId`、`userId`、`courseId`、请求路径、耗时、结果码、异常类型。
4. 让数据库只返回当前用户有权访问的数据，减少先查后判造成的越权窗口。

## 11.10 本章知识体系总结

可交付的后端项目不仅要功能正确，还要可测试、可审计、可追踪、难以被滥用。质量能力决定了项目能否从练习升级为工作成果。

# 第 12 章 项目实战：校园课程管理系统

## 12.1 本章学习目标

1. 把前面章节的知识组合成一个完整项目。
2. 学会从需求、数据模型、接口到部署逐步落地。
3. 理解分层架构和业务边界。
4. 能够形成可写入简历的项目成果。

## 12.2 核心知识点：项目需求

角色：管理员、教师、学生。

核心功能：

- 用户登录和角色权限。
- 教师发布课程、修改课程容量。
- 学生查询课程、选课和退课。
- 管理员维护用户和课程。
- 查询课程列表，支持分页、关键词和状态筛选。
- 记录关键操作，便于审计。

非功能要求：

- 关键写操作必须具备事务。
- 列表接口必须限制分页大小。
- 失败请求返回稳定错误码。
- 日志不能泄露密码和令牌。

## 12.3 直观理解：模块划分

```text
用户模块：登录、用户信息、角色
课程模块：课程新增、修改、查询、上下架
选课模块：选课、退课、容量校验
权限模块：角色、资源访问控制
基础设施：数据库、缓存、日志、异常处理
```

模块划分的原则是高内聚、低耦合：同一业务规则放在一个模块内，模块之间通过清晰接口协作。

## 12.4 实际应用：数据库设计

### 12.4.1 表结构

```sql
create table sys_user (
    id bigint primary key auto_increment,
    username varchar(50) not null unique,
    password_hash varchar(255) not null,
    role varchar(20) not null,
    status tinyint not null default 1,
    created_at datetime not null default current_timestamp
);

create table course (
    id bigint primary key auto_increment,
    name varchar(100) not null,
    teacher_id bigint not null,
    capacity int not null,
    selected_count int not null default 0,
    status varchar(20) not null default 'DRAFT',
    created_at datetime not null default current_timestamp,
    updated_at datetime not null default current_timestamp,
    constraint fk_course_teacher foreign key (teacher_id) references sys_user(id)
);

create table course_selection (
    id bigint primary key auto_increment,
    student_id bigint not null,
    course_id bigint not null,
    created_at datetime not null default current_timestamp,
    unique key uk_student_course (student_id, course_id),
    constraint fk_selection_student foreign key (student_id) references sys_user(id),
    constraint fk_selection_course foreign key (course_id) references course(id)
);
```

### 12.4.2 设计推导

- `uk_student_course` 防止同一学生重复选同一课程。
- `selected_count` 用于快速显示余量，但必须通过事务维护。
- `teacher_id` 和外键表达课程归属关系。
- `status` 使用有限状态值，避免任意字符串污染数据。

## 12.5 接口设计

| 方法 | 路径 | 说明 | 权限 |
|---|---|---|---|
| POST | `/api/auth/login` | 登录 | 匿名 |
| GET | `/api/courses` | 分页查询 | 登录 |
| POST | `/api/courses` | 创建课程 | 教师 |
| POST | `/api/courses/{id}/select` | 选课 | 学生 |
| DELETE | `/api/courses/{id}/select` | 退课 | 学生 |
| PATCH | `/api/courses/{id}` | 修改课程 | 教师/管理员 |

## 12.6 核心业务实现

### 12.6.1 选课事务

```java
@Service
public class SelectionService {
    private final CourseMapper courseMapper;
    private final SelectionMapper selectionMapper;

    public SelectionService(CourseMapper courseMapper,
                            SelectionMapper selectionMapper) {
        this.courseMapper = courseMapper;
        this.selectionMapper = selectionMapper;
    }

    @Transactional
    public void select(long studentId, long courseId) {
        if (selectionMapper.exists(studentId, courseId)) {
            throw new BusinessException("ALREADY_SELECTED", "不能重复选课");
        }

        int affected = courseMapper.increaseSelectedCount(courseId);
        if (affected != 1) {
            throw new BusinessException("COURSE_FULL", "课程已满或不可选");
        }

        selectionMapper.insert(studentId, courseId);
    }
}
```

对应的更新 SQL 应包含容量条件：

```sql
update course
set selected_count = selected_count + 1
where id = ?
  and status = 'PUBLISHED'
  and selected_count < capacity;
```

### 12.6.2 为什么需要数据库唯一约束

仅在 Java 中先查询再插入，两个并发请求可能同时通过查询，最终插入两条重复记录。唯一索引是数据库层的最后防线；应用层仍应捕获唯一约束异常并转成友好错误。

## 12.7 前后端联调流程

1. 先用接口文档确认请求字段和响应结构。
2. 使用数据库初始化脚本创建测试数据。
3. 先验证登录，再带认证信息调用课程接口。
4. 记录每次请求的 `traceId`。
5. 对正常、空数据、非法参数、无权限、并发选课分别验证。

## 12.8 典型例题及详细解析

### 例题：如何避免并发超卖课程名额？

错误做法是先查询余量，再在 Java 中加一，最后更新。两个请求可能读到同一个余量。更稳妥的做法是执行带条件的原子更新：

```sql
update course
set selected_count = selected_count + 1
where id = ? and selected_count < capacity;
```

检查影响行数：1 表示成功，0 表示课程不存在、已满或不可选。然后在同一事务中写选课关系。

## 12.9 本章重点和难点

- 重点：需求拆分、表结构、接口、事务、唯一约束、并发控制。
- 难点：同时从业务、数据库和并发三个角度验证方案。

## 12.10 常见错误总结

1. 只写功能，不写角色和权限。
2. 只依赖前端限制选课按钮。
3. 用查询结果在内存中判断容量，忽略并发。
4. 没有唯一约束，重复数据只能靠人工清理。
5. 项目没有初始化脚本和运行说明，别人无法复现。

## 12.11 章节练习题

1. 为“退课”设计事务步骤和 SQL 条件。
2. 设计课程状态流转：草稿、已发布、已结束。
3. 写出学生查询自己选课记录的 SQL 思路。
4. 为项目设计至少 10 个测试场景。

## 12.12 练习题参考答案及解析

1. 校验关系存在，删除关系，再原子减少 `selected_count`；任意一步失败回滚。
2. 状态只能按允许的方向流转，结束课程后禁止新增选课。
3. 以 `course_selection.student_id` 过滤，连接 `course` 获取课程信息，按选课时间倒序。
4. 包括登录成功和失败、无权限、重复选课、课程已满、并发选课、退课、分页边界、非法参数、数据库异常、日志审计。

## 12.13 本章知识体系总结

一个完整项目不是把技术名词堆在一起，而是让需求、数据、接口、事务、权限、测试和部署互相支撑。这个项目可以作为学习终点，也可以继续扩展为简历项目。

---

# 第 13 章 部署、性能与就业能力构建

## 13.1 本章学习目标

1. 理解应用从本地到服务器的基本流程。
2. 掌握性能分析的正确顺序。
3. 学会整理项目文档和简历成果。
4. 建立持续学习和面试准备方法。

## 13.2 核心知识点

### 13.2.1 部署流程

```text
提交代码 -> 构建测试 -> 生成 jar -> 准备配置
-> 启动数据库/Redis -> 启动应用 -> 健康检查
-> 查看日志和监控 -> 灰度或正式放量
```

服务器部署至少要准备：

- Java 运行环境。
- 数据库和初始化脚本。
- 外置配置和密钥。
- 日志目录与轮转策略。
- 启动、停止、重启命令。
- 健康检查和回滚方案。

### 13.2.2 Docker 的基本思想

容器把应用及其运行环境打包成镜像，启动时形成容器。一个简单 Dockerfile：

```dockerfile
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY target/course-service.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

镜像中不应写入生产密码，配置应在运行时注入。

### 13.2.3 性能分析顺序

不要一开始就“优化代码”。建议按顺序：

1. 明确指标：响应时间、吞吐量、错误率、资源使用率。
2. 找到慢点：日志、数据库慢查询、线程池、外部调用。
3. 先解决数量级问题：缺索引、N+1、重复远程调用、无界队列。
4. 再做局部优化：对象创建、序列化、批量大小。
5. 压测并比较前后数据。

性能的基本关系可以用排队思想理解：当到达速率接近或超过处理能力时，队列会增长，响应时间会急剧上升。

### 13.2.4 索引与 SQL 调优

索引适合高选择性、频繁过滤、连接和排序字段。索引并非越多越好，因为写入时需要维护索引，查询也可能选择错误索引。

排查慢 SQL：

- 查看执行计划。
- 检查是否发生全表扫描。
- 检查联合索引的列顺序。
- 避免在索引列上做不可用的函数转换。
- 只查询需要的列。

### 13.2.5 就业项目表达

简历中的项目描述应包含：

```text
项目背景 + 负责模块 + 技术方案 + 难点处理 + 可量化结果
```

示例：

> 负责课程管理系统的选课模块，使用事务、唯一索引和条件更新解决并发重复选课与容量超卖问题；通过 Redis 缓存课程详情，降低高频查询对数据库的压力；补充接口校验、统一异常和集成测试。

避免只写“使用 Spring Boot、MyBatis、Redis 完成项目”，因为这没有说明你真正解决了什么问题。

## 13.3 直观理解

部署像把实验室里的设备搬到工厂：不仅要搬代码，还要保证电源、原料、操作手册、报警器和维修方案齐全。性能优化像给汽车找故障，先看仪表和数据，再拆具体部件，不能凭感觉换零件。

## 13.4 实际应用：一次发布检查清单

1. 代码已合并并通过测试。
2. 生产配置不包含本地路径和默认密码。
3. 数据库脚本可重复执行或有明确版本。
4. 新接口有参数校验、权限校验和错误码。
5. 关键写操作有事务和幂等策略。
6. 日志包含请求标识，敏感信息已脱敏。
7. 启动后健康检查通过。
8. 已准备回滚版本和回滚步骤。

## 13.5 典型例题及详细解析

### 例题：接口突然变慢，排查顺序是什么？

先看是否所有请求都变慢，还是某个接口变慢；再看错误率、线程池队列、数据库连接池、慢 SQL 和外部依赖耗时。若发现某查询从 20ms 变成 2s，检查执行计划、数据量和索引，而不是先扩大线程池。扩大线程池可能只是把压力转移给数据库。

## 13.6 本章重点和难点

- 重点：可重复部署、配置安全、性能排查、项目表达。
- 难点：用数据定位问题，而不是凭经验猜测。

## 13.7 常见错误总结

1. 只会在 IDE 中运行，不会写启动说明。
2. 把数据库密码写进镜像或仓库。
3. 看到慢就增加线程数，导致下游雪崩。
4. 简历只列技术名词，没有业务结果。
5. 项目没有 README、初始化 SQL 和接口示例。

## 13.8 章节练习题

1. 写出一个 Java Web 项目的最小部署清单。
2. 为什么性能问题要先定义指标？
3. 设计一段能够体现并发难点的简历描述。
4. 解释为什么扩大线程池可能让数据库更慢。

## 13.9 练习题参考答案及解析

1. 运行环境、构建产物、配置、数据库脚本、启动命令、日志目录、健康检查和回滚方案。
2. 没有指标就无法判断是否改善，也无法比较优化前后效果。
3. 说明业务场景、并发问题、使用的事务或索引策略，以及可验证的结果。
4. 更多线程会同时发起数据库请求，连接池和数据库 CPU、锁竞争、磁盘 I/O 可能成为瓶颈。

## 13.10 本章知识体系总结

就业能力来自“能交付”：能构建、能测试、能部署、能排错、能解释技术选择。完成本资料后，应继续通过一个完整项目反复练习，而不是继续无止境地收藏教程。

---

# 附录 A：自学执行清单

## A.1 每章学习方法

1. 先通读概念，回答“它解决什么问题”。
2. 手敲示例代码，不要只复制粘贴。
3. 主动制造错误，再观察异常和日志。
4. 做完章节练习，写出自己的解释。
5. 将本章内容接入综合项目。

## A.2 项目完成标准

- 能从空目录创建并运行项目。
- 能独立设计三张以上有关联的表。
- 能写出分页、校验、异常和事务。
- 能解释一次请求的完整调用链。
- 能用日志定位一个真实错误。
- 能写 README、初始化 SQL 和接口示例。
- 能向面试官说明一个技术决策的权衡。

## A.3 进一步学习方向

在掌握本资料后，可以按项目需要继续深入：消息队列、搜索引擎、微服务、容器编排、领域驱动设计、响应式编程、云原生监控与持续交付。学习顺序应由项目问题驱动，并始终回到基础原理、数据一致性和可观测性。

# 附录 B：常用术语速查表

| 术语 | 含义 |
|---|---|
| API | 程序之间约定的调用接口 |
| DTO | 接收或传输数据的对象 |
| VO | 面向调用方展示的数据对象 |
| ORM | 对象与关系数据库之间的映射思想 |
| IoC | 对象控制权交给容器 |
| DI | 容器向对象注入依赖 |
| AOP | 将横切逻辑集中处理 |
| ACID | 事务的原子性、一致性、隔离性、持久性 |
| TTL | 数据的存活时间 |
| 幂等 | 重复执行后结果保持一致 |
| QPS | 每秒请求数 |
| P99 | 99% 请求不超过的延迟值 |
| TraceId | 用于串联一次请求链路的标识 |

---

> **结语**
>
> 学习 Java 后端的关键，是把每个知识点放回真实问题中：对象如何协作，数据如何保存，请求如何流动，失败如何处理，并发如何控制，系统如何上线。当你能独立完成一个小型项目并解释其中的取舍时，才真正从“学过技术”走向“具备开发能力”。
