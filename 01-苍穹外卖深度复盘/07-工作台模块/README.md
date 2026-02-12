# 📊 工作台模块复盘

<aside>
🧭 **定位**：这一页给面试官看时，能一眼看懂「你在工作台模块上到底掌握了什么」。
</aside>

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 业务数据统计理解 | ⭐⭐⭐⭐⭐ | 理解营业额、订单完成率、客单价等核心指标的计算方式 |
| 多表联合查询 | ⭐⭐⭐⭐ | 涉及订单表、用户表、菜品表、套餐表的统计查询 |
| 数据聚合与计算 | ⭐⭐⭐⭐ | 掌握COUNT、SUM等聚合函数的使用 |
| VO设计模式 | ⭐⭐⭐⭐⭐ | 根据前端需求设计合理的返回值对象 |

---

## 二、核心一图：工作台数据流转

```mermaid
flowchart TD
    subgraph 前端工作台
        A[今日数据] --> A1[营业额]
        A --> A2[有效订单数]
        A --> A3[订单完成率]
        A --> A4[平均客单价]
        A --> A5[新增用户数]
        
        B[订单管理] --> B1[待接单]
        B --> B2[待派送]
        B --> B3[已完成]
        B --> B4[已取消]
        B --> B5[全部订单]
        
        C[菜品总览] --> C1[已启售]
        C --> C2[已停售]
        
        D[套餐总览] --> D1[已启售]
        D --> D2[已停售]
    end
    
    subgraph Controller层
        E[WorkSpaceController]
        E --> E1[/businessData]
        E --> E2[/overviewOrders]
        E --> E3[/overviewDishes]
        E --> E4[/overviewSetmeals]
    end
    
    subgraph Service层
        F[WorkspaceServiceImpl]
        F --> F1[getBusinessData]
        F --> F2[getOrderOverView]
        F --> F3[getDishOverView]
        F --> F4[getSetmealOverView]
    end
    
    subgraph Mapper层
        G1[OrderMapper.countByMap]
        G2[OrderMapper.sumByMap]
        G3[UserMapper.countByMap]
        G4[DishMapper.countByMap]
        G5[SetmealMapper.countByMap]
    end
    
    E1 --> F1
    E2 --> F2
    E3 --> F3
    E4 --> F4
    
    F1 --> G1
    F1 --> G2
    F1 --> G3
    F2 --> G1
    F3 --> G4
    F4 --> G5
```

<aside>
🗺️ 面试时可以用这张图说明「工作台数据是如何从数据库汇总到前端展示的」。
</aside>

---

## 三、关键技术要点（卡片式速记）

### 1. 今日数据统计（BusinessData）

```java
/**
 * 根据时间段统计营业数据
 * @param begin 开始时间
 * @param end 结束时间
 * @return BusinessDataVO
 */
public BusinessDataVO getBusinessData(LocalDateTime begin, LocalDateTime end) {
    Map map = new HashMap();
    map.put("begin", begin);
    map.put("end", end);

    // 1. 查询总订单数
    Integer totalOrderCount = orderMapper.countByMap(map);

    // 2. 查询已完成订单的营业额
    map.put("status", Orders.COMPLETED);
    Double turnover = orderMapper.sumByMap(map);
    turnover = turnover == null ? 0.0 : turnover;

    // 3. 查询有效订单数（已完成）
    Integer validOrderCount = orderMapper.countByMap(map);

    // 4. 计算订单完成率和平均客单价
    Double unitPrice = 0.0;
    Double orderCompletionRate = 0.0;
    if (totalOrderCount != 0 && validOrderCount != 0) {
        orderCompletionRate = validOrderCount.doubleValue() / totalOrderCount;
        unitPrice = turnover / validOrderCount;
    }

    // 5. 查询新增用户数
    Integer newUsers = userMapper.countByMap(map);

    return BusinessDataVO.builder()
            .turnover(turnover)
            .validOrderCount(validOrderCount)
            .orderCompletionRate(orderCompletionRate)
            .unitPrice(unitPrice)
            .newUsers(newUsers)
            .build();
}
```

**核心指标计算公式**：

| 指标 | 计算公式 | 说明 |
|------|----------|------|
| 营业额 | SUM(已完成订单金额) | 只统计status=5的订单 |
| 有效订单数 | COUNT(已完成订单) | 只统计status=5的订单 |
| 订单完成率 | 有效订单数 / 总订单数 | 百分比形式 |
| 平均客单价 | 营业额 / 有效订单数 | 元/单 |
| 新增用户 | COUNT(今日注册用户) | 按create_time统计 |

### 2. 订单概览（OrderOverView）

```java
public OrderOverViewVO getOrderOverView() {
    Map map = new HashMap();
    map.put("begin", LocalDateTime.now().with(LocalTime.MIN));  // 今日开始

    // 待接单（status=2）
    map.put("status", Orders.TO_BE_CONFIRMED);
    Integer waitingOrders = orderMapper.countByMap(map);

    // 待派送（status=3）
    map.put("status", Orders.CONFIRMED);
    Integer deliveredOrders = orderMapper.countByMap(map);

    // 已完成（status=5）
    map.put("status", Orders.COMPLETED);
    Integer completedOrders = orderMapper.countByMap(map);

    // 已取消（status=6）
    map.put("status", Orders.CANCELLED);
    Integer cancelledOrders = orderMapper.countByMap(map);

    // 全部订单
    map.put("status", null);
    Integer allOrders = orderMapper.countByMap(map);

    return OrderOverViewVO.builder()
            .waitingOrders(waitingOrders)
            .deliveredOrders(deliveredOrders)
            .completedOrders(completedOrders)
            .cancelledOrders(cancelledOrders)
            .allOrders(allOrders)
            .build();
}
```

**订单状态定义**：

| 状态值 | 常量 | 含义 |
|--------|------|------|
| 1 | PENDING_PAYMENT | 待付款 |
| 2 | TO_BE_CONFIRMED | 待接单 |
| 3 | CONFIRMED | 已接单/待派送 |
| 4 | DELIVERY_IN_PROGRESS | 派送中 |
| 5 | COMPLETED | 已完成 |
| 6 | CANCELLED | 已取消 |

### 3. 菜品/套餐总览

```java
// 菜品总览
public DishOverViewVO getDishOverView() {
    Map map = new HashMap();
    
    // 已启售
    map.put("status", StatusConstant.ENABLE);  // 1
    Integer sold = dishMapper.countByMap(map);

    // 已停售
    map.put("status", StatusConstant.DISABLE);  // 0
    Integer discontinued = dishMapper.countByMap(map);

    return DishOverViewVO.builder()
            .sold(sold)
            .discontinued(discontinued)
            .build();
}

// 套餐总览（逻辑相同）
public SetmealOverViewVO getSetmealOverView() {
    // ... 相同逻辑
}
```

### 4. 通用countByMap查询设计

```xml
<!-- OrderMapper.xml -->
<select id="countByMap" resultType="java.lang.Integer">
    select count(*) from orders
    <where>
        <if test="begin != null">
            and order_time &gt;= #{begin}
        </if>
        <if test="end != null">
            and order_time &lt;= #{end}
        </if>
        <if test="status != null">
            and status = #{status}
        </if>
    </where>
</select>

<select id="sumByMap" resultType="java.lang.Double">
    select sum(amount) from orders
    <where>
        <if test="begin != null">
            and order_time &gt;= #{begin}
        </if>
        <if test="end != null">
            and order_time &lt;= #{end}
        </if>
        <if test="status != null">
            and status = #{status}
        </if>
    </where>
</select>
```

**设计亮点**：
- **动态SQL**：根据传入参数动态拼接WHERE条件
- **复用性强**：同一个方法可以满足多种统计场景
- **Map传参**：灵活传递任意参数组合

---

## 四、Controller层设计

```java
@RestController
@RequestMapping("/admin/workspace")
@Slf4j
@Api(tags = "工作台相关接口")
public class WorkSpaceController {

    @Autowired
    private WorkspaceService workspaceService;

    /**
     * 工作台今日数据查询
     */
    @GetMapping("/businessData")
    @ApiOperation("工作台今日数据查询")
    public Result<BusinessDataVO> businessData() {
        // 获得当天的开始时间 00:00:00
        LocalDateTime begin = LocalDateTime.now().with(LocalTime.MIN);
        // 获得当天的结束时间 23:59:59.999999999
        LocalDateTime end = LocalDateTime.now().with(LocalTime.MAX);

        BusinessDataVO businessDataVO = workspaceService.getBusinessData(begin, end);
        return Result.success(businessDataVO);
    }

    /**
     * 查询订单管理数据
     */
    @GetMapping("/overviewOrders")
    @ApiOperation("查询订单管理数据")
    public Result<OrderOverViewVO> orderOverView() {
        return Result.success(workspaceService.getOrderOverView());
    }

    /**
     * 查询菜品总览
     */
    @GetMapping("/overviewDishes")
    @ApiOperation("查询菜品总览")
    public Result<DishOverViewVO> dishOverView() {
        return Result.success(workspaceService.getDishOverView());
    }

    /**
     * 查询套餐总览
     */
    @GetMapping("/overviewSetmeals")
    @ApiOperation("查询套餐总览")
    public Result<SetmealOverViewVO> setmealOverView() {
        return Result.success(workspaceService.getSetmealOverView());
    }
}
```

**时间处理技巧**：
```java
// 获取今天的开始时间 00:00:00
LocalDateTime begin = LocalDateTime.now().with(LocalTime.MIN);

// 获取今天的结束时间 23:59:59.999999999
LocalDateTime end = LocalDateTime.now().with(LocalTime.MAX);
```

---

## 五、VO设计汇总

### BusinessDataVO（今日数据）

```java
@Data
@Builder
public class BusinessDataVO implements Serializable {
    private Double turnover;           // 营业额
    private Integer validOrderCount;   // 有效订单数
    private Double orderCompletionRate;// 订单完成率
    private Double unitPrice;          // 平均客单价
    private Integer newUsers;          // 新增用户数
}
```

### OrderOverViewVO（订单概览）

```java
@Data
@Builder
public class OrderOverViewVO implements Serializable {
    private Integer waitingOrders;    // 待接单数量
    private Integer deliveredOrders;  // 待派送数量
    private Integer completedOrders;  // 已完成数量
    private Integer cancelledOrders;  // 已取消数量
    private Integer allOrders;        // 全部订单
}
```

### DishOverViewVO / SetmealOverViewVO

```java
@Data
@Builder
public class DishOverViewVO implements Serializable {
    private Integer sold;         // 已启售数量
    private Integer discontinued; // 已停售数量
}
```

---

## 六、典型踩坑 & 反思

### 1. 营业额为null
- **现象**：`turnover` 返回 null
- **根因**：没有已完成的订单时，SUM返回null
- **解决**：`turnover = turnover == null ? 0.0 : turnover;`
- **收获**：聚合函数结果可能为null，需要防御性处理

### 2. 除零异常
- **现象**：计算订单完成率或客单价时报错
- **根因**：`totalOrderCount` 或 `validOrderCount` 为0
- **解决**：计算前先判断分母不为0
- **收获**：涉及除法计算必须处理分母为0的情况

### 3. 时间范围不准确
- **现象**：统计数据不包含今天的部分订单
- **根因**：时间范围设置不正确
- **解决**：使用 `LocalTime.MIN` 和 `LocalTime.MAX`
- **收获**：日期统计要注意时间边界

### 4. Map泛型警告
- **现象**：`Map map = new HashMap()` 有警告
- **根因**：没有指定泛型
- **解决**：可以用 `Map<String, Object> map = new HashMap<>()`
- **收获**：虽然功能不影响，但规范的泛型使用更清晰

---

## 七、与其他模块的关系

```
┌─────────────────────────────────────────────────────────────┐
│                    工作台模块依赖关系                         │
├─────────────────────────────────────────────────────────────┤
│  工作台模块                                                  │
│    ├── 依赖 OrderMapper   → 统计订单数量和金额               │
│    ├── 依赖 UserMapper    → 统计新增用户                     │
│    ├── 依赖 DishMapper    → 统计菜品数量                     │
│    └── 依赖 SetmealMapper → 统计套餐数量                     │
├─────────────────────────────────────────────────────────────┤
│  被依赖情况                                                  │
│    └── 报表导出模块 → 复用 getBusinessData 方法              │
└─────────────────────────────────────────────────────────────┘
```

---

## 八、面试话术模板

> **问：你们工作台是怎么设计的？**
>
> 工作台是管理后台的首页，主要展示**今日经营数据**和**各类数据概览**。
>
> **数据维度**方面，我设计了4个主要板块：
> 1. **今日数据**：营业额、有效订单数、订单完成率、平均客单价、新增用户
> 2. **订单概览**：待接单、待派送、已完成、已取消的订单数量
> 3. **菜品总览**：已启售和已停售的菜品数量
> 4. **套餐总览**：已启售和已停售的套餐数量
>
> **技术实现**方面：
> - 使用**动态SQL**的`countByMap`和`sumByMap`方法，通过Map传参实现灵活查询
> - 一个方法复用多种统计场景，只需要改变Map中的参数即可
> - 例如查订单数量，传不同的status就能统计不同状态的订单
>
> **计算逻辑**方面：
> - 营业额 = SUM(已完成订单金额)
> - 订单完成率 = 有效订单数 / 总订单数
> - 平均客单价 = 营业额 / 有效订单数
>
> **注意事项**：
> - 聚合函数结果可能为null，需要默认值处理
> - 涉及除法要防止除零异常
> - 日期统计要用 `LocalTime.MIN` 和 `LocalTime.MAX` 确保时间边界准确

---

## 九、接口设计汇总

| 功能 | 方法 | 路径 | 返回VO |
|------|------|------|--------|
| 今日数据 | GET | /admin/workspace/businessData | BusinessDataVO |
| 订单概览 | GET | /admin/workspace/overviewOrders | OrderOverViewVO |
| 菜品总览 | GET | /admin/workspace/overviewDishes | DishOverViewVO |
| 套餐总览 | GET | /admin/workspace/overviewSetmeals | SetmealOverViewVO |

---

**更新日期**: 2026-02-03





