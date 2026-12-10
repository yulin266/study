# 第 13 课：统计报表与 Excel 导出（手把手）

> 管理端"数据统计"那一页有四张图：营业额、用户量、订单量、销量 Top10。图表要的数据形状很统一：**日期逗号串 + 数值逗号串**。本课把四个接口做出来，再加一个"导出运营数据 Excel"。
>
> 工程目录：`D:\study-demo\sky-take-out-rebuild`
> 本课验收：四个接口都能返回数据（哪怕全是 0）；`/admin/report/export` 能下载一个 xlsx，打开有 29 天数据。

---

## 0. 开课前

1. 12 课全部打勾。
2. 库里至少有几单已完成（`status=5`）的数据，否则图表全是 0，看不出对错。

补几条已完成订单（在 MySQL 里直接造，只为了看数）：

```powershell
mysql -uroot -p123456 -e "use sky_take_out_rebuild; update orders set status=5 where status in (2,3,4); select id,number,status,amount,order_time from orders;"
```

---

## 1. 先补 Mapper（报表的原料都在这里）

### 1.1 `OrderMapper` 追加五个方法

在 `OrderMapper` 接口末尾加（`import java.time.LocalDateTime; import java.util.Map; import com.sky.dto.GoodsSalesDTO;`）：

```java
    /**
     * 按条件统计订单数量：map 里可放 status / begin / end
     */
    @Select("<script>select count(*) from orders <where>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "<if test=\"begin != null\"> and order_time &gt;= #{begin}</if>" +
            "<if test=\"end != null\"> and order_time &lt;= #{end}</if>" +
            "</where></script>")
    Integer countByMap(Map<String, Object> map);

    /**
     * 按条件统计营业额
     */
    @Select("<script>select sum(amount) from orders <where>" +
            "<if test=\"status != null\"> and status = #{status}</if>" +
            "<if test=\"begin != null\"> and order_time &gt;= #{begin}</if>" +
            "<if test=\"end != null\"> and order_time &lt;= #{end}</if>" +
            "</where></script>")
    Double sumByMap(Map<String, Object> map);

    /**
     * 销量前 10（只算已完成订单）
     */
    @Select("select od.name, sum(od.number) as number from order_detail od, orders o " +
            "where od.order_id = o.id and o.status = 5 and o.order_time between #{begin} and #{end} " +
            "group by od.name order by sum(od.number) desc limit 10")
    List<GoodsSalesDTO> getSalesTop10(@Param("begin") LocalDateTime begin, @Param("end") LocalDateTime end);

    @Select("select count(*) from orders where status = 5 and order_time between #{begin} and #{end}")
    Integer countValidByRange(@Param("begin") LocalDateTime begin, @Param("end") LocalDateTime end);

    @Select("select count(*) from orders where order_time between #{begin} and #{end}")
    Integer countAllByRange(@Param("begin") LocalDateTime begin, @Param("end") LocalDateTime end);
```

`import` 补全：

```java
import com.sky.dto.GoodsSalesDTO;
import org.apache.ibatis.annotations.Param;
import java.time.LocalDateTime;
import java.util.Map;
```

### 1.2 `UserMapper` 追加一个方法

```java
    @Select("select count(*) from user where create_time >= #{begin} and create_time <= #{end}")
    Integer countByDateRange(LocalDateTime begin, LocalDateTime end);
```

（`LocalDateTime` 已 import 就跳过。）

### 1.3 新建 `GoodsSalesDTO`（com.sky.dto）

```java
package com.sky.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GoodsSalesDTO implements Serializable {

    private String name;

    private Integer number;
}
```

---

## 2. `sky-pojo`：五个 VO

前四个是"报表 VO"，第五个 `BusinessDataVO` 是导出 Excel 要用的（第 14 课的工作台也会复用它）。

### 2.1 `TurnoverReportVO`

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
public class TurnoverReportVO implements Serializable {

    // 如 2026-11-01,2026-11-02
    private String dateList;

    // 如 406.0,1520.0,75.0
    private String turnoverList;
}
```

### 2.2 `UserReportVO`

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
public class UserReportVO implements Serializable {

    private String dateList;

    private String totalUserList;

    private String newUserList;
}
```

### 2.3 `OrderReportVO`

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
public class OrderReportVO implements Serializable {

    private String dateList;

    private String orderCountList;

    private String validOrderCountList;

    private Integer totalOrderCount;

    private Integer validOrderCount;

    private Double orderCompletionRate;
}
```

### 2.4 `SalesTop10ReportVO`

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
public class SalesTop10ReportVO implements Serializable {

    private String nameList;

    private String numberList;
}
```

### 2.5 `BusinessDataVO`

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
public class BusinessDataVO implements Serializable {

    private Double turnover;          // 营业额

    private Integer validOrderCount;  // 有效订单数

    private Double orderCompletionRate; // 订单完成率

    private Double unitPrice;         // 平均客单价

    private Integer newUsers;         // 新增用户数
}
```

---

## 3. `sky-server`：`WorkspaceService`（先只做"某段时间的经营数据"）

导出 Excel 每天一行，每行就是一份"当日经营数据"，所以先建这个。

### 3.1 接口 `WorkspaceService`（com.sky.service）

```java
package com.sky.service;

import com.sky.vo.BusinessDataVO;

import java.time.LocalDateTime;

public interface WorkspaceService {

    /**
     * 指定时间段内的经营数据
     */
    BusinessDataVO getBusinessData(LocalDateTime begin, LocalDateTime end);
}
```

### 3.2 实现 `WorkspaceServiceImpl`

```java
package com.sky.service.impl;

import com.sky.mapper.OrderMapper;
import com.sky.mapper.UserMapper;
import com.sky.service.WorkspaceService;
import com.sky.vo.BusinessDataVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

@Service
@Slf4j
@RequiredArgsConstructor
public class WorkspaceServiceImpl implements WorkspaceService {

    private final OrderMapper orderMapper;
    private final UserMapper userMapper;

    @Override
    public BusinessDataVO getBusinessData(LocalDateTime begin, LocalDateTime end) {
        // 有效订单 = 已完成的订单
        Map<String, Object> validMap = new HashMap<>();
        validMap.put("begin", begin);
        validMap.put("end", end);
        validMap.put("status", 5);

        Integer validOrderCount = orderMapper.countByMap(validMap);
        Double turnover = orderMapper.sumByMap(validMap);
        turnover = turnover == null ? 0.0 : turnover;

        // 总订单
        Map<String, Object> totalMap = new HashMap<>();
        totalMap.put("begin", begin);
        totalMap.put("end", end);
        Integer totalOrderCount = orderMapper.countByMap(totalMap);

        double orderCompletionRate = totalOrderCount == 0 ? 0.0
                : validOrderCount * 1.0 / totalOrderCount;
        double unitPrice = validOrderCount == 0 ? 0.0 : turnover / validOrderCount;
        Integer newUsers = userMapper.countByDateRange(begin, end);

        return BusinessDataVO.builder()
                .turnover(turnover)
                .validOrderCount(validOrderCount)
                .orderCompletionRate(orderCompletionRate)
                .unitPrice(unitPrice)
                .newUsers(newUsers)
                .build();
    }
}
```

---

## 4. `ReportService` + 实现

### 4.1 接口

```java
package com.sky.service;

import com.sky.vo.OrderReportVO;
import com.sky.vo.SalesTop10ReportVO;
import com.sky.vo.TurnoverReportVO;
import com.sky.vo.UserReportVO;

import javax.servlet.http.HttpServletResponse;
import java.time.LocalDate;

public interface ReportService {

    TurnoverReportVO getTurnoverStatistics(LocalDate begin, LocalDate end);

    UserReportVO getUserStatistics(LocalDate begin, LocalDate end);

    OrderReportVO getOrdersStatistics(LocalDate begin, LocalDate end);

    SalesTop10ReportVO getSalesTop10(LocalDate begin, LocalDate end);

    void exportBusinessData(HttpServletResponse response);
}
```

### 4.2 实现

```java
package com.sky.service.impl;

import com.sky.dto.GoodsSalesDTO;
import com.sky.mapper.OrderMapper;
import com.sky.mapper.UserMapper;
import com.sky.service.ReportService;
import com.sky.service.WorkspaceService;
import com.sky.vo.BusinessDataVO;
import com.sky.vo.OrderReportVO;
import com.sky.vo.SalesTop10ReportVO;
import com.sky.vo.TurnoverReportVO;
import com.sky.vo.UserReportVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private final OrderMapper orderMapper;
    private final UserMapper userMapper;
    private final WorkspaceService workspaceService;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    @Override
    public TurnoverReportVO getTurnoverStatistics(LocalDate begin, LocalDate end) {
        List<LocalDate> dateList = buildDateList(begin, end);
        List<Double> turnoverList = new ArrayList<>();

        for (LocalDate date : dateList) {
            Map<String, Object> map = new HashMap<>();
            map.put("begin", date.atStartOfDay());
            map.put("end", date.atTime(23, 59, 59));
            map.put("status", 5);
            Double turnover = orderMapper.sumByMap(map);
            turnoverList.add(turnover == null ? 0.0 : turnover);   // sum() 没数据时返回 null
        }

        return TurnoverReportVO.builder()
                .dateList(join(dateList))
                .turnoverList(join(turnoverList))
                .build();
    }

    @Override
    public UserReportVO getUserStatistics(LocalDate begin, LocalDate end) {
        List<LocalDate> dateList = buildDateList(begin, end);
        List<Integer> totalUserList = new ArrayList<>();
        List<Integer> newUserList = new ArrayList<>();

        for (LocalDate date : dateList) {
            LocalDateTime beginTime = date.atStartOfDay();
            LocalDateTime endTime = date.atTime(23, 59, 59);
            // 总量：从很早以前到今天为止
            totalUserList.add(userMapper.countByDateRange(LocalDateTime.of(2000, 1, 1, 0, 0), endTime));
            // 新增：当天注册
            newUserList.add(userMapper.countByDateRange(beginTime, endTime));
        }

        return UserReportVO.builder()
                .dateList(join(dateList))
                .totalUserList(join(totalUserList))
                .newUserList(join(newUserList))
                .build();
    }

    @Override
    public OrderReportVO getOrdersStatistics(LocalDate begin, LocalDate end) {
        List<LocalDate> dateList = buildDateList(begin, end);
        List<Integer> orderCountList = new ArrayList<>();
        List<Integer> validOrderCountList = new ArrayList<>();

        for (LocalDate date : dateList) {
            LocalDateTime beginTime = date.atStartOfDay();
            LocalDateTime endTime = date.atTime(23, 59, 59);
            orderCountList.add(orderMapper.countAllByRange(beginTime, endTime));
            validOrderCountList.add(orderMapper.countValidByRange(beginTime, endTime));
        }

        int totalOrderCount = orderCountList.stream().mapToInt(Integer::intValue).sum();
        int validOrderCount = validOrderCountList.stream().mapToInt(Integer::intValue).sum();
        // 分母为 0 必须单独处理，否则 NaN
        double rate = totalOrderCount == 0 ? 0.0 : validOrderCount * 1.0 / totalOrderCount;

        return OrderReportVO.builder()
                .dateList(join(dateList))
                .orderCountList(join(orderCountList))
                .validOrderCountList(join(validOrderCountList))
                .totalOrderCount(totalOrderCount)
                .validOrderCount(validOrderCount)
                .orderCompletionRate(rate)
                .build();
    }

    @Override
    public SalesTop10ReportVO getSalesTop10(LocalDate begin, LocalDate end) {
        List<GoodsSalesDTO> sales = orderMapper.getSalesTop10(
                begin.atStartOfDay(), end.atTime(23, 59, 59));
        List<String> names = sales.stream().map(GoodsSalesDTO::getName).collect(Collectors.toList());
        List<Integer> numbers = sales.stream().map(GoodsSalesDTO::getNumber).collect(Collectors.toList());

        return SalesTop10ReportVO.builder()
                .nameList(join(names))
                .numberList(join(numbers))
                .build();
    }

    /**
     * 导出最近 30 天（不含今天）的运营数据
     */
    @Override
    public void exportBusinessData(HttpServletResponse response) {
        LocalDate begin = LocalDate.now().minusDays(29);
        LocalDate end = LocalDate.now().minusDays(1);

        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("运营数据报表");

            Row header = sheet.createRow(0);
            String[] headers = {"日期", "营业额", "有效订单", "订单完成率", "平均客单价", "新增用户数"};
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }

            int rowIndex = 1;
            for (LocalDate date : buildDateList(begin, end)) {
                BusinessDataVO data = workspaceService.getBusinessData(
                        date.atStartOfDay(), date.atTime(23, 59, 59));
                Row row = sheet.createRow(rowIndex++);
                row.createCell(0).setCellValue(date.format(DATE_FORMAT));
                row.createCell(1).setCellValue(data.getTurnover());
                row.createCell(2).setCellValue(data.getValidOrderCount());
                row.createCell(3).setCellValue(data.getOrderCompletionRate());
                row.createCell(4).setCellValue(data.getUnitPrice());
                row.createCell(5).setCellValue(data.getNewUsers());
            }

            response.setContentType(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
            response.setHeader("Content-Disposition", "attachment;filename=business-data.xlsx");

            ServletOutputStream out = response.getOutputStream();
            workbook.write(out);
            out.flush();
        } catch (IOException e) {
            throw new RuntimeException("导出报表失败", e);
        }
    }

    private List<LocalDate> buildDateList(LocalDate begin, LocalDate end) {
        List<LocalDate> dateList = new ArrayList<>();
        LocalDate current = begin;
        while (!current.isAfter(end)) {
            dateList.add(current);
            current = current.plusDays(1);
        }
        return dateList;
    }

    private String join(List<?> list) {
        return list.stream().map(String::valueOf).collect(Collectors.joining(","));
    }
}
```

> POI 依赖父 pom 里已经有了（07 课用过 `poi` 与 `poi-ooxml`）。这里是 `.xlsx`，必须用 `XSSFWorkbook`，不能用 `HSSFWorkbook`（那是 .xls）。

---

## 5. `ReportController`（管理端）

```java
package com.sky.controller.admin;

import com.sky.result.Result;
import com.sky.service.ReportService;
import com.sky.vo.OrderReportVO;
import com.sky.vo.SalesTop10ReportVO;
import com.sky.vo.TurnoverReportVO;
import com.sky.vo.UserReportVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletResponse;
import java.time.LocalDate;

@RestController
@RequestMapping("/admin/report")
@Slf4j
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/turnoverStatistics")
    public Result<TurnoverReportVO> turnoverStatistics(
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate begin,
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return Result.success(reportService.getTurnoverStatistics(begin, end));
    }

    @GetMapping("/userStatistics")
    public Result<UserReportVO> userStatistics(
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate begin,
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return Result.success(reportService.getUserStatistics(begin, end));
    }

    @GetMapping("/ordersStatistics")
    public Result<OrderReportVO> ordersStatistics(
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate begin,
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return Result.success(reportService.getOrdersStatistics(begin, end));
    }

    @GetMapping("/top10")
    public Result<SalesTop10ReportVO> top10(
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate begin,
            @DateTimeFormat(pattern = "yyyy-MM-dd") LocalDate end) {
        return Result.success(reportService.getSalesTop10(begin, end));
    }

    /**
     * 导出：直接写进 response 的流，返回值是 void
     */
    @GetMapping("/export")
    public void export(HttpServletResponse response) {
        reportService.exportBusinessData(response);
    }
}
```

> `begin`、`end` 是查询参数，用 `@DateTimeFormat` 转成 `LocalDate`。**不要**给它们加 `@RequestBody`。

---

## 6. 构建 + 启动 + 验证

```powershell
cd D:\study-demo\sky-take-out-rebuild
mvn -o -B package -DskipTests
java -jar sky-server\target\sky-server-1.0.0.jar
```

```powershell
$admin = Invoke-RestMethod -Method Post -Uri "http://localhost:8080/admin/employee/login" `
    -ContentType 'application/json' -Body '{"username":"admin","password":"123456"}'
$adminToken = $admin.data.token
```

### 6.1 营业额

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/report/turnoverStatistics?begin=2026-12-01&end=2026-12-10" -Headers @{ token = $adminToken }
```

**期望结果**：

```text
dateList     : "2026-12-01,2026-12-02,...,2026-12-10"   （10 个）
turnoverList : "0.0,0.0,...,45.0,0.0"                    （10 个，个数必须和日期一致）
```

> 判断标准：**两个串的逗号个数必须一样多**。少一个就说明循环里某天中断了。

### 6.2 用户量

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/report/userStatistics?begin=2026-12-01&end=2026-12-10" -Headers @{ token = $adminToken }
```

三个串等长；`totalUserList` 是单调不减的。

### 6.3 订单量

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/report/ordersStatistics?begin=2026-12-01&end=2026-12-10" -Headers @{ token = $adminToken }
```

**期望结果**：`totalOrderCount` 等于各天之和，`validOrderCount` 等于已完成数之和，`orderCompletionRate` 在 0～1 之间。

### 6.4 销量 Top10

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/report/top10?begin=2026-12-01&end=2026-12-10" -Headers @{ token = $adminToken }
```

**期望结果**：`nameList` 与 `numberList` 一一对应，最多 10 项。

### 6.5 导出 Excel

```powershell
Invoke-WebRequest -Method Get -Uri "http://localhost:8080/admin/report/export" `
    -Headers @{ token = $adminToken } -OutFile "D:\study-demo\business-data.xlsx"
```

打开：

```powershell
Invoke-Item "D:\study-demo\business-data.xlsx"
```

**期望结果**：Excel 里 30 行（表头 + 29 天），日期从 `2026-11-11` 到 `2026-12-09`，六列表头齐全。

### 6.6 边界：起始日期晚于结束日期

```powershell
Invoke-RestMethod -Method Get -Uri "http://localhost:8080/admin/report/turnoverStatistics?begin=2026-12-10&end=2026-12-01" -Headers @{ token = $adminToken }
```

**期望结果**：两个空串（`""`），不报错。这是正常行为——`buildDateList` 进不去循环。

---

## 7. 卡住了看这里

| 现象 | 原因 | 怎么改 |
| --- | --- | --- |
| 营业额全是 0 | `status=5` 的单一条也没有 | 先把订单推到已完成 |
| 接口 400 | `begin`/`end` 没传或格式不是 `yyyy-MM-dd` | 参数必须写全 |
| 导出文件打不开 | 用了 `HSSFWorkbook` 却命名 xlsx | `.xlsx` 必须 `XSSFWorkbook` |
| 导出报 500 | `poi-ooxml` 缺，或响应已提交 | pom 确认 `poi` + `poi-ooxml`；导出方法别加 `@ResponseBody` 包装 |
| `orderCompletionRate` 是 `NaN` | 总订单为 0 时直接除 | 先判 `totalOrderCount == 0` |
| 日期串比数值串长 | `sum()` 返回 null 没兜底 | `turnover == null ? 0.0 : turnover` |
| `top10` 报 SQL 错 | `between` 参数为 null | 必须传 `begin`/`end` |
| 导出后 Excel 打开乱码 | 文件名中文未编码 | 这里用英文文件名，避开该问题 |

---

## 8. 本课交付清单

- [ ] `OrderMapper` 五个方法、`UserMapper` 一个方法、`GoodsSalesDTO`
- [ ] 四个报表 VO + `BusinessDataVO`
- [ ] `WorkspaceService` + 实现（`getBusinessData`）
- [ ] `ReportService` + 实现（四个统计 + 导出）
- [ ] `ReportController` 五个接口
- [ ] 四个接口返回的串等长、导出文件 30 行

---

## 9. 下一课

14 做工作台：今日数据、订单/菜品/套餐总览，加上两个定时任务（超时订单自动取消、每天凌晨清理派送中订单），最后跑一遍全项目验收。
