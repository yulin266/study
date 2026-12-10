# 苍穹外卖学习笔记（重建版 · 14 课）

从零重建 `D:\study-demo\sky-take-out-rebuild` 的完整手把手教程。每课都是"点哪里 → 贴什么代码 → 期望输出 → 坑表 → 交付清单"，照着做能一路做完整个后端。

| 课 | 文件 | 做完能干什么 |
| --- | --- | --- |
| 00 | [工程搭建（原始版，先跑通）](00-engineering-setup.md) | 建目录、父 pom、三模块、第一行代码 |
| 01 | [把骨架跑起来](01-engineering-setup.md) | IDEA 认成 Maven 工程、`SkyApplication` 启动成功 |
| 02 | [员工登录](02-employee-login.md) | 建表、JWT、全局异常、能登录拿 token |
| 03 | [登录校验](03-login-check.md) | 拦截器 + ThreadLocal，带 token 才能访问 |
| 04 | [公共字段填充](04-auto-fill.md) | AOP 自动写 create_time / update_time |
| 05 | [员工管理](05-employee-manage.md) | 新增、分页、启用禁用 |
| 06 | [分类管理](06-category.md) | 分类增删改查、起售停售 |
| 07 | [文件上传 + 菜品](07-dish-and-upload.md) | 图片上传、菜品增删改查、起售停售 |
| 08 | [套餐](08-setmeal.md) | 套餐与菜品关联、补回删除校验 |
| 09 | [用户端登录](09-user-login.md) | 微信登录（离线模拟）、用户端 token |
| 10 | [购物车与地址簿](10-cart-and-address.md) | 加购、减购、清空、地址增删改查 |
| 11 | [下单与支付](11-order-submit.md) | 订单主表 + 明细表、模拟支付、再来一单 |
| 12 | [订单管理 + 来单提醒](12-order-manage.md) | 接单/拒单/派送/完成、WebSocket 推送 |
| 13 | [统计报表](13-report.md) | 营业额/用户/订单/Top10、Excel 导出 |
| 14 | [工作台、定时任务与验收](14-workspace-and-task.md) | 今日数据、三个总览、超时自动取消、全项目验收 |

补充材料：

- [00-roadmap.md](15-roadmap.md)：14 课主题地图。
- [03-redis-and-network.md](16-redis-and-network.md)：Redis、网络与部署相关。
- [04-功能清单与学习地图.md](17-功能清单与学习地图.md)：功能清单。
- [05-学完之后怎么走.md](18-学完之后怎么走.md)：做完之后的下一步。

工程与运行：

- 重建工程：`D:\study-demo\sky-take-out-rebuild`（库 `sky_take_out_rebuild`，端口 8080）
- 标准答案工程：`D:\study-demo\sky-take-out-lab`（卡住时对照它的源码）

[返回笔记目录](../README.md)
