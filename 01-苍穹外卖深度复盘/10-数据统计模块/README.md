# 📊 数据统计模块复盘

<aside>
🧭 定位：这一页给面试官看时，能一眼看懂「你在数据统计模块上到底掌握了什么」。
</aside>

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 时间范围统计设计 | ⭐⭐⭐⭐⭐ | 掌握逐天遍历 + 动态SQL + 逗号拼接的报表数据构造模式 |
| 多维度数据统计 | ⭐⭐⭐⭐⭐ | 理解营业额、用户增长、订单统计、销量排名4种统计维度 |
| 多表联合查询 | ⭐⭐⭐⭐ | 销量Top10涉及orders和order_detail的JOIN + GROUP BY |
| Excel报表导出 | ⭐⭐⭐⭐ | 掌握Apache POI + 模板填充 + 输出流下载的完整链路 |
| VO数据封装设计 | ⭐⭐⭐⭐⭐ | 逗号分隔字符串适配前端图表组件（ECharts） |

---

## 二、核心一图：数据统计流转

```mermaid
flowchart TD
    subgraph 前端统计页面
        A[营业额统计] --> A1[折线图 每日营业额]
        B[用户统计] --> B1[折线图 新增用户 累计用户]
        C[订单统计] --> C1[折线图 总订单 有效订单]
        C --> C2[汇总 总订单 有效订单 完成率]
        D[销量排名] --> D1[柱状图 Top10 商品]
        E[导出报表] --> E1[Excel下载 近30天数据]
    end
    
    subgraph Controller层
        F[ReportController]
        F --> F1[turnoverStatistics]
        F --> F2[userStatistics]
        F --> F3[ordersStatistics]
        F --> F4[top10]
        F --> F5[export]
    end
    
    subgraph Service层
        G[ReportServiceImpl]
        G --> G1[getTurnover]
        G --> G2[getUserStatistics]
        G --> G3[getOrderStatistics]
        G --> G4[getSalesTop10]
        G --> G5[exportBusinessData]
    end
    
    subgraph Mapper层
        H1[OrderMapper sumByMap]
        H2[OrderMapper countByMap]
        H3[UserMapper countByMap]
        H4[OrderMapper getSalesTop10]
        H5[WorkspaceService getBusinessData]
    end
    
    F1 --> G1
    F2 --> G2
    F3 --> G3
    F4 --> G4
    F5 --> G5
    
    G1 --> H1
    G2 --> H3
    G3 --> H2
    G4 --> H4
    G5 --> H5
```

<aside>
🗺️ 面试时可以用这张图说明「数据统计是如何从数据库逐天统计到前端图表展示的」。
</aside>

---

## 三、关键技术要点（卡片式速记）

### 1. 营业额统计（TurnoverStatistics）

```java
/**
 * 根据时间区间统计营业额
 * 核心：逐天遍历 → 查SUM → null防御 → 逗号拼接
 */
public TurnoverReportVO getTurnover(LocalDate begin, LocalDate end) {
    // 1. 生成日期列表：[2026-02-01, 2026-02-02, ...]
    List<LocalDate> dateList = new ArrayList<>();
    dateList.add(begin);
    while (!begin.equals(end)) {
        begin = begin.plusDays(1);
        dateList.add(begin);
    }

    // 2. 逐天查询营业额
    List<Double> turnoverList = new ArrayList<>();
    for (LocalDate date : dateList) {
        LocalDateTime beginTime = LocalDateTime.of(date, LocalTime.MIN);
        LocalDateTime endTime = LocalDateTime.of(date, LocalTime.MAX);
        
        Map map = new HashMap();
        map.put("status", Orders.COMPLETED);  // 只统计已完成订单
        map.put("begin", beginTime);
        map.put("end", endTime);
        
        Double turnover = orderMapper.sumByMap(map);
        turnover = turnover == null ? 0.0 : turnover;  // ⭐ 空值防御
        turnoverList.add(turnover);
    }

    // 3. 逗号拼接返回
    return TurnoverReportVO.builder()
            .dateList(StringUtils.join(dateList, ","))       // "2026-02-01,2026-02-02,..."
            .turnoverList(StringUtils.join(turnoverList, ",")) // "406.0,1520.0,..."
            .build();
}
```

**核心逻辑**：

| 步骤 | 操作 | 说明 |
|------|------|------|
| 1 | 生成日期列表 | while循环逐天+1 |
| 2 | 逐天查SUM | `sumByMap` 查 status=5 的金额 |
| 3 | null→0.0 | SUM无数据时返回null |
| 4 | 逗号拼接 | `StringUtils.join` 适配前端 |

### 2. 用户统计（UserStatistics）

```java
/**
 * 根据时间区间统计用户数量
 * 核心：每天同时统计新增用户和累计总用户
 */
for (LocalDate date : dateList) {
    LocalDateTime beginTime = LocalDateTime.of(date, LocalTime.MIN);
    LocalDateTime endTime = LocalDateTime.of(date, LocalTime.MAX);

    // 新增用户：create_time 在当天范围内
    Integer newUser = getUserCount(beginTime, endTime);

    // 总用户：begin传null → SQL中begin条件不生效 → 查 create_time <= endTime
    Integer totalUser = getUserCount(null, endTime);
    
    newUserList.add(newUser);
    totalUserList.add(totalUser);
}

// ⭐ 巧妙设计：通过null参数控制动态SQL条件
private Integer getUserCount(LocalDateTime beginTime, LocalDateTime endTime) {
    Map map = new HashMap();
    map.put("begin", beginTime);  // 为null时SQL中的begin条件不生效
    map.put("end", endTime);
    return userMapper.countByMap(map);
}
```

**双维度统计设计**：

| 维度 | begin参数 | end参数 | SQL效果 |
|------|-----------|---------|---------|
| 新增用户 | 当天00:00 | 当天23:59 | `create_time >= begin AND create_time <= end` |
| 总用户 | **null** | 当天23:59 | `create_time <= end`（无begin条件） |

### 3. 订单统计（OrderStatistics）

```java
/**
 * 根据时间区间统计订单数量
 * 核心：逐天统计总订单+有效订单 → Stream求和 → 计算完成率
 */
for (LocalDate date : dateList) {
    // status传null：查全部订单
    Integer orderCount = getOrderCount(beginTime, endTime, null);
    // status=5：查已完成订单
    Integer validOrderCount = getOrderCount(beginTime, endTime, Orders.COMPLETED);
    
    orderCountList.add(orderCount);
    validOrderCountList.add(validOrderCount);
}

// ⭐ Stream reduce 求和
Integer totalOrderCount = orderCountList.stream().reduce(Integer::sum).get();
Integer validOrderCount = validOrderCountList.stream().reduce(Integer::sum).get();

// ⭐ 除零防御
Double orderCompletionRate = 0.0;
if (totalOrderCount != 0) {
    orderCompletionRate = validOrderCount.doubleValue() / totalOrderCount;
}
```

**订单报表数据结构**：

| 字段 | 类型 | 说明 |
|------|------|------|
| dateList | String | 日期列表（逗号分隔） |
| orderCountList | String | 每日总订单数（逗号分隔） |
| validOrderCountList | String | 每日有效订单数（逗号分隔） |
| totalOrderCount | Integer | 区间总订单数 |
| validOrderCount | Integer | 区间有效订单数 |
| orderCompletionRate | Double | 订单完成率 |

### 4. 销量排名Top10

```java
/**
 * 查询销量排名Top10
 * 核心：orders JOIN order_detail → GROUP BY name → SUM DESC → LIMIT 10
 */
public SalesTop10ReportVO getSalesTop10(LocalDate begin, LocalDate end) {
    LocalDateTime beginTime = LocalDateTime.of(begin, LocalTime.MIN);
    LocalDateTime endTime = LocalDateTime.of(end, LocalTime.MAX);
    
    List<GoodsSalesDTO> goodsSalesDTOList = orderMapper.getSalesTop10(beginTime, endTime);

    // Stream提取并拼接
    String nameList = StringUtils.join(
            goodsSalesDTOList.stream().map(GoodsSalesDTO::getName).collect(Collectors.toList()), ",");
    String numberList = StringUtils.join(
            goodsSalesDTOList.stream().map(GoodsSalesDTO::getNumber).collect(Collectors.toList()), ",");

    return SalesTop10ReportVO.builder()
            .nameList(nameList)
            .numberList(numberList)
            .build();
}
```

**关键SQL（MyBatis XML）**：

```xml
<select id="getSalesTop10" resultType="com.sky.dto.GoodsSalesDTO">
    select od.name name, sum(od.number) number 
    from order_detail od, orders o
    where od.order_id = o.id
      and o.status = 5
      <if test="begin != null">and order_time &gt;= #{begin}</if>
      <if test="end != null">and order_time &lt;= #{end}</if>
    group by name
    order by number desc
    limit 0, 10
</select>
```

**SQL解析**：

| 要素 | 说明 |
|------|------|
| JOIN条件 | `od.order_id = o.id`（隐式内连接） |
| 状态过滤 | `o.status = 5`（只统计已完成订单） |
| 分组 | `GROUP BY name`（按商品名称分组） |
| 聚合 | `SUM(od.number)`（求销量总和） |
| 排序 | `ORDER BY number DESC`（销量降序） |
| 限制 | `LIMIT 0, 10`（取前10名） |

### 5. Excel报表导出

```java
/**
 * 导出近30天运营数据报表
 * 核心：Apache POI + 模板文件 + WorkspaceService复用 + 输出流下载
 */
public void exportBusinessData(HttpServletResponse response) {
    // 1. 计算时间范围：近30天（不含今天）
    LocalDate begin = LocalDate.now().minusDays(30);
    LocalDate end = LocalDate.now().minusDays(1);

    // 2. 查询30天概览数据（⭐ 复用工作台接口）
    BusinessDataVO businessData = workspaceService.getBusinessData(
            LocalDateTime.of(begin, LocalTime.MIN),
            LocalDateTime.of(end, LocalTime.MAX));

    // 3. 加载Excel模板
    InputStream inputStream = this.getClass().getClassLoader()
            .getResourceAsStream("template/运营数据报表模板.xlsx");

    // 4. Apache POI 填充数据
    XSSFWorkbook excel = new XSSFWorkbook(inputStream);
    XSSFSheet sheet = excel.getSheet("Sheet1");

    // 概览数据
    sheet.getRow(1).getCell(1).setCellValue(begin + "至" + end);
    sheet.getRow(3).getCell(2).setCellValue(businessData.getTurnover());
    // ...

    // 30天明细数据
    for (int i = 0; i < 30; i++) {
        LocalDate date = begin.plusDays(i);
        businessData = workspaceService.getBusinessData(...);  // 逐天查询
        XSSFRow row = sheet.getRow(7 + i);
        row.getCell(1).setCellValue(date.toString());
        row.getCell(2).setCellValue(businessData.getTurnover());
        // ...
    }

    // 5. 输出流下载
    ServletOutputStream out = response.getOutputStream();
    excel.write(out);
    out.flush();
    out.close();
    excel.close();
}
```

**Excel模板行号映射**：

| 行号(0-based) | 内容 | 数据源 |
|---------------|------|--------|
| Row 1 | 时间范围标题 | begin + "至" + end |
| Row 3 | 营业额、完成率、新增用户 | 30天概览 |
| Row 4 | 有效订单数、客单价 | 30天概览 |
| Row 7~36 | 每日明细（30行） | 逐天查询 |

---

## 四、动态SQL复用设计

数据统计模块与工作台模块共用同一套动态SQL方法：

### OrderMapper.xml 核心SQL

```xml
<!-- 动态统计订单金额 -->
<select id="sumByMap" resultType="java.lang.Double">
    select sum(amount) from orders
    <where>
        <if test="status != null">and status = #{status}</if>
        <if test="begin != null">and order_time &gt;= #{begin}</if>
        <if test="end != null">and order_time &lt;= #{end}</if>
    </where>
</select>

<!-- 动态统计订单数量 -->
<select id="countByMap" resultType="java.lang.Integer">
    select count(id) from orders
    <where>
        <if test="status != null">and status = #{status}</if>
        <if test="begin != null">and order_time &gt;= #{begin}</if>
        <if test="end != null">and order_time &lt;= #{end}</if>
    </where>
</select>
```

### UserMapper.xml 核心SQL

```xml
<!-- 动态统计用户数量 -->
<select id="countByMap" resultType="java.lang.Integer">
    select count(id) from user
    <where>
        <if test="begin != null">and create_time &gt;= #{begin}</if>
        <if test="end != null">and create_time &lt;= #{end}</if>
    </where>
</select>
```

**设计亮点**：
- **动态SQL**：根据传入参数动态拼接WHERE条件
- **高复用性**：工作台模块和数据统计模块共用同一组Mapper方法
- **Map传参**：灵活传递任意参数组合（status、begin、end）
- **null巧用**：参数传null → SQL条件不生效 → 实现不同统计口径

---

## 五、VO设计汇总

### TurnoverReportVO（营业额报表）

```java
@Data @Builder
public class TurnoverReportVO implements Serializable {
    private String dateList;      // "2026-02-01,2026-02-02,..."
    private String turnoverList;  // "406.0,1520.0,75.0,..."
}
```

### UserReportVO（用户报表）

```java
@Data @Builder
public class UserReportVO implements Serializable {
    private String dateList;      // "2026-02-01,2026-02-02,..."
    private String totalUserList; // "200,210,220,..."（累计总用户）
    private String newUserList;   // "20,21,10,..."（每天新增用户）
}
```

### OrderReportVO（订单报表）

```java
@Data @Builder
public class OrderReportVO implements Serializable {
    private String dateList;            // "2026-02-01,2026-02-02,..."
    private String orderCountList;      // "260,210,215,..."（每日总订单）
    private String validOrderCountList; // "20,21,10,..."（每日有效订单）
    private Integer totalOrderCount;    // 区间总订单数
    private Integer validOrderCount;    // 区间有效订单数
    private Double orderCompletionRate; // 订单完成率
}
```

### SalesTop10ReportVO（销量排名报表）

```java
@Data @Builder
public class SalesTop10ReportVO implements Serializable {
    private String nameList;   // "鱼香肉丝,宫保鸡丁,水煮鱼,..."
    private String numberList; // "260,215,200,..."
}
```

### GoodsSalesDTO（商品销量DTO）

```java
@Data @Builder
public class GoodsSalesDTO implements Serializable {
    private String name;     // 商品名称
    private Integer number;  // 销量
}
```

**VO设计模式分析**：

| 特点 | 说明 | 原因 |
|------|------|------|
| String类型存列表 | 用逗号分隔字符串 | 前端ECharts图表直接使用 |
| Builder模式 | 链式构造 | 字段多，构造方便 |
| Serializable | 可序列化 | 网络传输需要 |

---

## 六、典型踩坑 & 反思

### 1. SUM返回null导致NPE
- **现象**：查询某天营业额时返回null，后续计算报NullPointerException
- **根因**：SQL的`SUM(amount)` 在没有匹配行时返回null而不是0
- **解决**：`turnover = turnover == null ? 0.0 : turnover;`
- **收获**：所有聚合函数（SUM、AVG、COUNT等）在无数据时的返回值要特别注意

### 2. 订单完成率除零异常
- **现象**：`validOrderCount / totalOrderCount` 报ArithmeticException
- **根因**：`totalOrderCount` 为0时发生除零
- **解决**：`if (totalOrderCount != 0) { ... }`
- **收获**：涉及除法的计算必须先判断分母不为0

### 3. 用户总量vs新增用户的区分
- **现象**：新增用户和总用户查询的区别是什么？
- **根因**：同一个`countByMap`方法，通过begin参数是否传null来区分
- **解决**：begin=null时SQL中begin条件不生效，只保留end条件 → 累计统计
- **收获**：动态SQL + null传参是一种灵活的设计模式

### 4. 销量Top10只统计已完成订单
- **现象**：销量统计包含了已取消的订单
- **根因**：SQL中没有过滤订单状态
- **解决**：在SQL中加`AND o.status = 5`条件
- **收获**：统计类查询要明确「有效数据」的定义

### 5. 报表导出的30次数据库查询
- **现象**：导出报表时要循环30天，每天调一次`getBusinessData`
- **根因**：逐天查询设计，30天 = 30次查询
- **影响**：单次导出可能较慢
- **收获**：可优化为批量查询或异步导出

### 6. LocalDate vs LocalDateTime 的转换
- **现象**：前端传的是`LocalDate`（只有日期），但数据库存的是`datetime`
- **根因**：需要将日期转为当天的时间范围
- **解决**：`LocalDateTime.of(date, LocalTime.MIN/MAX)` 转换
- **收获**：`LocalTime.MIN` = 00:00:00，`LocalTime.MAX` = 23:59:59.999999999

---

## 七、与其他模块的关系

```
┌────────────────────────────────────────────────────────────────────┐
│                    数据统计模块依赖关系                              │
├────────────────────────────────────────────────────────────────────┤
│  数据统计模块                                                       │
│    ├── 依赖 OrderMapper.sumByMap()       → 统计营业额              │
│    ├── 依赖 OrderMapper.countByMap()     → 统计订单数量             │
│    ├── 依赖 OrderMapper.getSalesTop10()  → 查询销量排名             │
│    ├── 依赖 UserMapper.countByMap()      → 统计用户数量             │
│    └── 依赖 WorkspaceService.getBusinessData() → 报表导出复用       │
├────────────────────────────────────────────────────────────────────┤
│  与工作台模块的关系                                                  │
│    ├── 共用 OrderMapper 的 countByMap / sumByMap 方法               │
│    ├── 共用 UserMapper 的 countByMap 方法                           │
│    └── 报表导出直接调用 WorkspaceService.getBusinessData()          │
├────────────────────────────────────────────────────────────────────┤
│  区别                                                               │
│    ├── 工作台：统计「今天」的数据（单天）                              │
│    └── 数据统计：统计「时间范围」内的数据（多天趋势）                   │
└────────────────────────────────────────────────────────────────────┘
```

---

## 八、面试话术模板

> **问：你们数据统计模块是怎么设计的？**
>
> 数据统计是管理后台的报表功能，支持**4种维度的统计报表**和**Excel导出**。
>
> **统计维度**方面：
> 1. **营业额统计**：按日期范围统计每天的已完成订单总金额，用折线图展示
> 2. **用户统计**：每天的新增用户数和累计总用户数，双折线展示增长趋势
> 3. **订单统计**：每天的总订单和有效订单数，以及区间内的订单完成率
> 4. **销量排名**：关联订单表和订单明细表，按商品名称分组，取销量前10名
>
> **技术实现**方面：
> - 使用**逐天遍历**模式，将日期范围拆分为每一天，分别查询统计
> - 复用**动态SQL**的`countByMap`和`sumByMap`方法，通过Map传参实现灵活查询
> - 同一个方法通过传不同参数实现不同统计口径，比如begin传null就变成了累计统计
> - VO中用**逗号分隔字符串**封装列表数据，适配前端ECharts图表组件
>
> **报表导出**方面：
> - 使用**Apache POI**操作Excel文件
> - 基于预设的**模板文件**填充数据，保证样式统一
> - **复用**工作台模块的`getBusinessData`方法，避免重复编写统计逻辑
>
> **注意事项**：
> - 聚合函数SUM无数据时返回null，需要默认值处理
> - 计算完成率要防止除零异常
> - 日期到时间的转换用 `LocalTime.MIN/MAX` 确保边界准确
> - 销量排名只统计已完成订单，避免统计到取消的订单

---

## 九、接口设计汇总

| 功能 | 方法 | 路径 | 参数 | 返回VO |
|------|------|------|------|--------|
| 营业额统计 | GET | /admin/report/turnoverStatistics | begin, end | TurnoverReportVO |
| 用户统计 | GET | /admin/report/userStatistics | begin, end | UserReportVO |
| 订单统计 | GET | /admin/report/ordersStatistics | begin, end | OrderReportVO |
| 销量排名Top10 | GET | /admin/report/top10 | begin, end | SalesTop10ReportVO |
| 导出报表 | GET | /admin/report/export | 无（HttpServletResponse） | void（Excel流） |

**参数格式**：

| 参数 | 类型 | 格式 | 示例 |
|------|------|------|------|
| begin | LocalDate | yyyy-MM-dd | 2026-02-01 |
| end | LocalDate | yyyy-MM-dd | 2026-02-10 |

---

## 十、核心设计模式总结

### 1. 逐天遍历模式

```
begin → begin+1 → begin+2 → ... → end
  ↓       ↓         ↓              ↓
 查DB    查DB      查DB           查DB
  ↓       ↓         ↓              ↓
List<Data> → StringUtils.join(",") → VO返回
```

### 2. null参数复用模式

```
同一个 countByMap 方法：
  传 status=5, begin, end  → 某天已完成订单数
  传 status=null, begin, end → 某天全部订单数
  传 begin=null, end       → 截止到某天的累计用户数
```

### 3. 服务复用模式

```
WorkspaceService.getBusinessData()
  ├── 被 WorkSpaceController 调用 → 工作台今日数据
  └── 被 ReportServiceImpl.exportBusinessData() 调用 → Excel报表导出
```

---

**更新日期**: 2026-02-10



