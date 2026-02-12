# 📦 订单管理模块复盘（管理端）

> **本模块聚焦管理端**（`/admin/order`）：订单搜索、统计、接单、拒单、取消、派送、完成
>
> 用户端订单操作请看 → [15-订单管理模块(用户端)](../15-订单管理模块(用户端)/README.md)
>
> 本文档同时包含共享组件（Service层、Mapper层、定时任务、WebSocket）作为整体参考。

<aside>
🧭 **定位**：这一页给面试官看时，能一眼看懂「你在订单模块上到底掌握了什么」。
订单模块是整个项目中**最复杂、最核心**的模块，涉及状态机、支付、WebSocket、定时任务等多项技术。
</aside>

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 订单状态机理解 | ⭐⭐⭐⭐⭐ | 6个状态、8条转换路径，管理端/用户端权限不同 |
| 事务管理 | ⭐⭐⭐⭐ | 下单场景使用@Transactional保证原子性 |
| 微信支付集成 | ⭐⭐⭐⭐ | 统一下单、支付回调、退款三个流程 |
| WebSocket实时推送 | ⭐⭐⭐⭐ | 来单提醒（type=1）、催单提醒（type=2） |
| 定时任务 | ⭐⭐⭐⭐ | Spring Scheduled处理超时订单 |
| 分页查询 | ⭐⭐⭐⭐⭐ | PageHelper + MyBatis动态SQL |
| 安全与权限控制 | ⭐⭐⭐ | BaseContext数据隔离（但存在越权漏洞） |

---

## 二、核心一图：订单状态机

```mermaid
stateDiagram-v2
    [*] --> 待付款: 用户下单

    待付款 --> 待接单: 微信支付成功\n(paySuccess回调)
    待付款 --> 已取消: 用户取消\n/ 超时自动取消

    待接单 --> 已接单: 商家接单\n⚠️缺少此接口
    待接单 --> 已取消: 用户取消(退款)\n/ 商家拒单(退款)

    已接单 --> 派送中: 商家派送
    已接单 --> 已取消: 管理员取消(退款)

    派送中 --> 已完成: 商家确认完成\n/ 定时任务自动完成
    派送中 --> 已取消: 管理员取消(退款)

    已完成 --> [*]
    已取消 --> [*]
```

**订单状态常量**：

| 状态值 | 常量 | 含义 | 用户端可操作 | 管理端可操作 |
|--------|------|------|:---:|:---:|
| 1 | PENDING_PAYMENT | 待付款 | 支付/取消 | - |
| 2 | TO_BE_CONFIRMED | 待接单 | 取消(退款)/催单 | 接单/拒单(退款) |
| 3 | CONFIRMED | 已接单 | - | 派送/取消(退款) |
| 4 | DELIVERY_IN_PROGRESS | 派送中 | - | 完成/取消(退款) |
| 5 | COMPLETED | 已完成 | 再来一单 | - |
| 6 | CANCELLED | 已取消 | 再来一单 | - |

---

## 三、核心数据流转图

```mermaid
flowchart TD
    subgraph 用户端
        A[用户下单] --> B[待付款]
        B --> C[微信支付]
        C --> D[支付回调]
        D --> E[WebSocket来单提醒]

        F[历史订单查询]
        G[订单详情]
        H[取消订单]
        I[再来一单]
        J[催单] --> K[WebSocket催单提醒]
    end

    subgraph 管理端
        L[订单搜索conditionSearch]
        M[状态统计statistics]
        N[拒单rejection]
        O[取消cancel]
        P[派送delivery]
        Q[完成complete]
    end

    subgraph Service层
        S[OrderServiceImpl]
        S --> S1[submitOrder 下单]
        S --> S2[payment 支付]
        S --> S3[paySuccess 回调]
        S --> S4[historyOrders 历史]
        S --> S5[details 详情]
        S --> S6[userCancelById 用户取消]
        S --> S7[repetition 再来一单]
        S --> S8[reminder 催单]
        S --> S9[conditionSearch 搜索]
        S --> S10[statistics 统计]
        S --> S11[rejection 拒单]
        S --> S12[cancel 管理员取消]
        S --> S13[delivery 派送]
        S --> S14[complete 完成]
    end

    subgraph Mapper层
        T1[OrderMapper]
        T2[OrderDetailMapper]
        T3[ShoppingCartMapper]
        T4[AddressBookMapper]
        T5[UserMapper]
    end

    subgraph 外部服务
        W1[微信支付API]
        W2[WebSocketServer]
    end

    subgraph 定时任务
        X1[processTimeoutOrder 每分钟]
        X2[processDeliveryOrder 每天1点]
    end

    A --> S1
    C --> S2
    D --> S3
    F --> S4
    G --> S5
    H --> S6
    I --> S7
    J --> S8
    L --> S9
    M --> S10
    N --> S11
    O --> S12
    P --> S13
    Q --> S14

    S1 --> T1
    S1 --> T2
    S1 --> T3
    S1 --> T4
    S2 --> T5
    S2 --> W1
    S3 --> T1
    S3 --> W2
    S8 --> W2
```

<aside>
🗺️ 面试时可以用这张图说明「订单模块有13个核心方法，涉及5张表和2个外部服务」。
</aside>

---

## 四、关键技术要点（卡片式速记）

### 1. 用户下单（submitOrder）- 最核心的事务操作

```java
@Transactional  // 事务保证原子性
public OrderSubmitVO submitOrder(OrdersSubmitDTO ordersSubmitDTO) {
    // 1. 校验收货地址
    AddressBook addressBook = addressBookMapper.getById(ordersSubmitDTO.getAddressBookId());
    if (addressBook == null) {
        throw new AddressBookBusinessException(MessageConstant.ADDRESS_BOOK_IS_NULL);
    }

    // 2. 校验购物车非空
    Long userId = BaseContext.getCurrentId();
    ShoppingCart shoppingCart = new ShoppingCart();
    shoppingCart.setUserId(userId);
    List<ShoppingCart> shoppingCartList = shoppingCartMapper.list(shoppingCart);
    if (shoppingCartList == null || shoppingCartList.size() == 0) {
        throw new ShoppingCartBusinessException(MessageConstant.SHOPPING_CART_IS_NULL);
    }

    // 3. 构造订单
    Orders order = new Orders();
    BeanUtils.copyProperties(ordersSubmitDTO, order);
    order.setNumber(String.valueOf(System.currentTimeMillis()));  // 订单号
    order.setUserId(userId);
    order.setStatus(Orders.PENDING_PAYMENT);    // 初始状态：待付款
    order.setPayStatus(Orders.UN_PAID);
    order.setOrderTime(LocalDateTime.now());

    // 4. 插入订单（useGeneratedKeys 回填ID）
    orderMapper.insert(order);

    // 5. 购物车 → 订单明细
    List<OrderDetail> orderDetailList = new ArrayList<>();
    for (ShoppingCart cart : shoppingCartList) {
        OrderDetail orderDetail = new OrderDetail();
        BeanUtils.copyProperties(cart, orderDetail);
        orderDetail.setOrderId(order.getId());  // 依赖主键回填
        orderDetailList.add(orderDetail);
    }
    orderDetailMapper.insertBatch(orderDetailList);

    // 6. 清空购物车
    shoppingCartMapper.deleteByUserId(userId);

    // 7. 返回结果
    return OrderSubmitVO.builder()
            .id(order.getId())
            .orderNumber(order.getNumber())
            .orderAmount(order.getAmount())
            .orderTime(order.getOrderTime())
            .build();
}
```

**技术要点**：
- `@Transactional`：三张表操作（orders + order_detail + shopping_cart）的原子性
- `useGeneratedKeys`：MyBatis主键回填，order_detail需要关联order.id
- `BeanUtils.copyProperties`：DTO → Entity 的属性拷贝（减少手动set）

### 2. 微信支付流程

```
┌───────┐     ┌───────────┐     ┌──────────────┐     ┌────────────┐
│ 用户   │     │  后端服务   │     │ 微信支付服务器  │     │ 管理端前端  │
└───┬───┘     └─────┬─────┘     └──────┬───────┘     └─────┬──────┘
    │               │                   │                    │
    │ 1.点击支付     │                   │                    │
    ├──────────────►│                   │                    │
    │               │ 2.统一下单         │                    │
    │               ├──────────────────►│                    │
    │               │ 3.返回prepay_id   │                    │
    │               │◄─────────────────┤                    │
    │ 4.返回支付参数  │                   │                    │
    │◄──────────────┤                   │                    │
    │               │                   │                    │
    │ 5.拉起微信支付  │                   │                    │
    ├──────────────────────────────────►│                    │
    │               │ 6.支付成功回调      │                    │
    │               │◄─────────────────┤                    │
    │               │ 7.更新订单状态      │                    │
    │               │ 8.WebSocket推送    │                    │
    │               ├───────────────────────────────────────►│
    │               │                   │                    │ 来单提醒🔔
```

### 3. WebSocket来单提醒 & 催单

```java
// 来单提醒（支付成功后触发）
Map map = new HashMap();
map.put("type", 1);                    // type=1: 来单提醒
map.put("orderId", orders.getId());
map.put("content", "订单号" + outTradeNo);
webSocketServer.sendToAllClient(JSON.toJSONString(map));

// 催单提醒（用户主动催单）
Map map = new HashMap();
map.put("type", 2);                    // type=2: 催单提醒
map.put("orderId", id);
map.put("status", Orders.TO_BE_CONFIRMED);
webSocketServer.sendToAllClient(JSON.toJSONString(map));
```

**WebSocket消息类型**：
| type | 含义 | 触发时机 |
|------|------|----------|
| 1 | 来单提醒 | 用户支付成功后 |
| 2 | 催单提醒 | 用户点击催单 |

### 4. 定时任务（Spring Scheduled）

```java
// 每分钟检查超时未支付订单（15分钟超时）
@Scheduled(cron = "0 * * * * ?")
public void processTimeoutOrder() {
    LocalDateTime time = LocalDateTime.now().plusMinutes(-15);
    List<Orders> orderList = orderMapper.getByStatusAndOrdertimeLT(
            Orders.PENDING_PAYMENT, time);
    // 逐个取消...
}

// 每天凌晨1点处理超时派送订单（60分钟超时）
@Scheduled(cron = "0 0 1 * * ?")
public void processDeliveryOrder() {
    LocalDateTime time = LocalDateTime.now().plusMinutes(-60);
    List<Orders> orderList = orderMapper.getByStatusAndOrdertimeLT(
            Orders.DELIVERY_IN_PROGRESS, time);
    // 逐个标记完成...
}
```

**cron表达式速记**：
| 表达式 | 含义 |
|--------|------|
| `0 * * * * ?` | 每分钟的第0秒执行 |
| `0 0 1 * * ?` | 每天凌晨1:00执行 |
| `0 0/5 * * * ?` | 每5分钟执行 |

### 5. 动态SQL - 订单分页查询

```xml
<select id="pageQuery" resultType="Orders">
    select * from orders
    <where>
        <if test="number != null and number!=''">
            and number like concat('%',#{number},'%')
        </if>
        <if test="phone != null and phone!=''">
            and phone like concat('%',#{phone},'%')
        </if>
        <if test="userId != null">
            and user_id = #{userId}
        </if>
        <if test="status != null">
            and status = #{status}
        </if>
        <if test="beginTime != null">
            and order_time &gt;= #{beginTime}
        </if>
        <if test="endTime != null">
            and order_time &lt;= #{endTime}
        </if>
    </where>
    order by order_time desc
</select>
```

**设计亮点**：
- `<where>` 标签自动处理 AND 前缀
- `LIKE concat('%',#{number},'%')` 模糊搜索
- 同一个SQL复用于管理端（全部订单）和用户端（通过userId隔离）
- `order by order_time desc` 最新订单在前

### 6. 动态更新 - 通用update方法

```xml
<update id="update" parameterType="com.sky.entity.Orders">
    update orders
    <set>
        <if test="cancelReason != null and cancelReason!=''">
            cancel_reason=#{cancelReason},
        </if>
        <if test="status != null">
            status = #{status},
        </if>
        <if test="payStatus != null">
            pay_status=#{payStatus},
        </if>
        <!-- ... 其他字段 -->
    </set>
    where id = #{id}
</update>
```

**设计亮点**：
- `<set>` 标签自动处理末尾逗号
- 只更新非null字段，一个方法覆盖所有更新场景
- 被 8+ 个业务方法复用（取消、拒单、派送、完成、超时处理等）

---

## 五、管理端 vs 用户端对比

### 接口对比

| 维度 | 管理端（admin） | 用户端（user） |
|------|----------------|---------------|
| 搜索 | conditionSearch（全部订单） | historyOrders（仅自己） |
| 详情 | 通过搜索结果查看 | orderDetail/{id} |
| 取消 | cancel（任意状态） | cancel/{id}（仅待付款/待接单） |
| 退款 | 已支付就退 | 仅待接单状态退 |
| 特有 | 拒单/派送/完成/统计 | 下单/支付/再来一单/催单 |

### 数据格式对比

| 场景 | 管理端返回 | 用户端返回 |
|------|-----------|-----------|
| 订单列表 | orderDishes: "宫保鸡丁\*3;鱼香肉丝\*1;" | orderDetailList: \[{name,number,amount,...}\] |
| 原因 | 需要列表概览字符串 | 需要详细的商品信息 |

---

## 六、数据库表结构

### orders 表（核心字段）

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT | 主键 |
| number | VARCHAR | 订单号（时间戳） |
| status | INT | 订单状态（1-6） |
| user_id | BIGINT | 下单用户ID |
| address_book_id | BIGINT | 地址簿ID |
| order_time | DATETIME | 下单时间 |
| checkout_time | DATETIME | 结账时间 |
| pay_method | INT | 支付方式 |
| pay_status | INT | 支付状态（0/1/2） |
| amount | DECIMAL | 实收金额 |
| phone | VARCHAR | 手机号（冗余） |
| address | VARCHAR | 地址（冗余） |
| consignee | VARCHAR | 收货人（冗余） |
| cancel_reason | VARCHAR | 取消原因 |
| rejection_reason | VARCHAR | 拒单原因 |
| cancel_time | DATETIME | 取消时间 |
| delivery_time | DATETIME | 送达时间 |

### order_detail 表

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT | 主键 |
| name | VARCHAR | 商品名称（快照） |
| order_id | BIGINT | 关联订单ID |
| dish_id | BIGINT | 菜品ID |
| setmeal_id | BIGINT | 套餐ID |
| dish_flavor | VARCHAR | 口味 |
| number | INT | 数量 |
| amount | DECIMAL | 金额 |
| image | VARCHAR | 图片（快照） |

---

## 七、典型踩坑 & 反思

### 1. 定时任务SQL的 = 号BUG 🔴
- **现象**：超时订单无法被自动取消
- **根因**：`order_time = #{orderTime}` 用了等号，应该是 `<`（小于）
- **后果**：除非下单时间恰好精确到秒匹配，否则永远查不到数据
- **修复**：改为 `order_time < #{orderTime}`
- **收获**：方法名带 `LT`（Less Than）但SQL没对应上，命名和实现要一致

### 2. 支付回调中的 BaseContext 问题 🔴
- **现象**：支付成功后可能 NPE
- **根因**：微信支付回调不经过JWT拦截器，ThreadLocal中没有userId
- **修复**：回调中应直接通过订单号查询，不依赖userId
- **收获**：回调接口不在正常请求链路中，不能依赖拦截器设置的上下文

### 3. 订单号并发重复
- **现象**：高并发下两个用户同时下单，订单号相同
- **根因**：`System.currentTimeMillis()` 毫秒级精度不够
- **修复**：使用 UUID 或 雪花算法
- **收获**：分布式ID生成是面试热门话题

### 4. 退款金额写死
- **现象**：退款金额永远是 0.01 元
- **根因**：测试阶段写死，忘记改回
- **修复**：使用订单的实际金额 `ordersDB.getAmount()`
- **收获**：测试用的硬编码要及时清理

### 5. 魔法数字
- **现象**：`payStatus == 1` 直接用数字比较
- **根因**：编码不够规范
- **修复**：改为 `payStatus.equals(Orders.PAID)`
- **收获**：始终使用常量代替魔法数字

---

## 八、与其他模块的关系

```
┌─────────────────────────────────────────────────────────────────┐
│                     订单管理模块依赖关系                          │
├─────────────────────────────────────────────────────────────────┤
│  上游依赖                                                       │
│    ├── 购物车模块 → 下单时读取并清空购物车                        │
│    ├── 地址簿模块 → 下单时查询收货地址                            │
│    ├── 用户模块   → 支付时获取用户openid                         │
│    └── 登录鉴权   → BaseContext获取当前用户ID                    │
├─────────────────────────────────────────────────────────────────┤
│  外部服务                                                       │
│    ├── 微信支付API → 统一下单 / 退款                             │
│    └── WebSocket   → 来单提醒 / 催单通知                        │
├─────────────────────────────────────────────────────────────────┤
│  下游被依赖                                                     │
│    ├── 工作台模块  → 复用 OrderMapper.countByMap/sumByMap        │
│    ├── 数据统计模块 → 复用 OrderMapper 做营业额/订单数统计        │
│    └── 定时任务    → 调用 OrderMapper 处理超时订单               │
└─────────────────────────────────────────────────────────────────┘
```

---

## 九、面试话术模板

> **问：你们订单模块是怎么设计的？**
>
> 订单模块是整个系统最核心的模块，我从**状态机设计**、**支付流程**、**实时通知**三个方面来说：
>
> **1. 状态机设计**：
> 订单有6个状态：待付款、待接单、已接单、派送中、已完成、已取消。不同角色有不同的操作权限：
> - 用户可以下单、支付、取消（仅限待付款/待接单）、催单、再来一单
> - 管理员可以接单、拒单、派送、完成、取消（任意状态）
> - 定时任务自动处理超时未支付（15分钟）和超时派送（每天凌晨）
>
> **2. 微信支付**：
> 采用标准的微信支付V3流程：后端调用统一下单接口获取prepay_id，返回给前端拉起支付，支付成功后微信服务器回调我们的接口更新订单状态。
>
> **3. 实时通知**：
> 使用WebSocket实现来单提醒和催单通知。支付成功后通过WebSocket群发消息到所有管理端客户端，管理员可以实时看到新订单。
>
> **技术要点**：
> - 下单用了`@Transactional`保证订单表、明细表、购物车三张表操作的原子性
> - MyBatis的`useGeneratedKeys`实现主键回填，明细表需要关联订单ID
> - 通用的动态SQL `update` 方法，一个方法复用8个以上的更新场景
> - 使用PageHelper实现分页，动态SQL实现多条件搜索

> **问：订单号是怎么生成的？有什么问题？**
>
> 当前用的是 `System.currentTimeMillis()` 时间戳，但在高并发下可能重复。改进方案可以用：
> - UUID（简单但不有序）
> - 雪花算法（有序、分布式唯一，推荐）
> - 数据库自增序列 + 日期前缀

> **问：超时订单是怎么处理的？**
>
> 使用Spring的`@Scheduled`定时任务：
> - 每分钟扫描一次，查找下单超过15分钟仍未支付的订单，自动取消
> - 每天凌晨1点，查找派送超过60分钟的订单，自动标记为已完成
> - 这种方式简单但有延迟（最多1分钟），更精确可以用延迟队列（如RabbitMQ的死信队列或Redis的过期通知）

---

## 十、接口设计汇总

### 管理端接口（/admin/order）

| 功能 | 方法 | 路径 | 请求参数 | 返回类型 |
|------|------|------|----------|----------|
| 订单搜索 | GET | /conditionSearch | OrdersPageQueryDTO | PageResult |
| 状态统计 | GET | /statistics | - | OrderStatisticsVO |
| 拒单 | PUT | /rejection | OrdersRejectionDTO | - |
| 取消订单 | PUT | /cancel | OrdersCancelDTO | - |
| 派送订单 | PUT | /delivery/{id} | id | - |
| 完成订单 | PUT | /complete/{id} | id | - |

### 用户端接口（/user/order）

| 功能 | 方法 | 路径 | 请求参数 | 返回类型 |
|------|------|------|----------|----------|
| 用户下单 | POST | /submit | OrdersSubmitDTO | OrderSubmitVO |
| 订单支付 | PUT | /payment | OrdersPaymentDTO | OrderPaymentVO |
| 历史订单 | GET | /historyOrders | page, pageSize, status | PageResult |
| 订单详情 | GET | /orderDetail/{id} | id | OrderVO |
| 取消订单 | PUT | /cancel/{id} | id | - |
| 再来一单 | POST | /repetition/{id} | id | - |
| 催单 | GET | /reminder/{id} | id | - |

### 支付回调（/notify）

| 功能 | 方法 | 路径 | 说明 |
|------|------|------|------|
| 支付成功回调 | POST | /paySuccess | 微信服务器调用，非用户调用 |

---

## 十一、VO/DTO设计汇总

### OrdersSubmitDTO（下单请求）
```java
@Data
public class OrdersSubmitDTO implements Serializable {
    private Long addressBookId;           // 地址簿ID
    private int payMethod;                // 支付方式 1微信 2支付宝
    private String remark;                // 备注
    private LocalDateTime estimatedDeliveryTime; // 预计送达时间
    private Integer deliveryStatus;       // 配送状态 1立即送出 0指定时间
    private Integer tablewareNumber;      // 餐具数量
    private Integer tablewareStatus;      // 餐具数量状态
    private Integer packAmount;           // 打包费
    private BigDecimal amount;            // 总金额
}
```

### OrderSubmitVO（下单响应）
```java
@Data @Builder
public class OrderSubmitVO implements Serializable {
    private Long id;                  // 订单ID
    private String orderNumber;       // 订单号
    private BigDecimal orderAmount;   // 金额
    private LocalDateTime orderTime;  // 下单时间
}
```

### OrderVO（订单详情/列表）
```java
@Data
public class OrderVO extends Orders implements Serializable {
    private String orderDishes;              // 菜品信息字符串（管理端用）
    private List<OrderDetail> orderDetailList; // 明细列表（用户端用）
}
```

### OrderStatisticsVO（状态统计）
```java
@Data
public class OrderStatisticsVO implements Serializable {
    private Integer toBeConfirmed;      // 待接单
    private Integer confirmed;          // 待派送
    private Integer deliveryInProgress; // 派送中
}
```

---

**更新日期**: 2026-02-11
