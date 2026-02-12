# 📱 订单管理模块深度复盘（用户端）

> **端**: 用户端（C端）`/user/order` | 管理端请看 → [08-订单管理模块(管理端)](../08-订单管理模块/README.md)
>
> 用户端订单模块包含：下单、支付、历史查询、订单详情、取消、再来一单、催单

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 下单流程 | ⭐⭐⭐⭐⭐ | 购物车→订单→订单明细，三表事务操作 |
| 支付集成 | ⭐⭐⭐⭐ | 微信支付V3统一下单 + 回调 + 退款 |
| 历史订单查询 | ⭐⭐⭐⭐ | PageHelper分页 + N+1查询优化 |
| 取消与退款 | ⭐⭐⭐⭐ | 状态校验 + 退款 + IDOR防护 |
| 再来一单 | ⭐⭐⭐⭐ | 订单明细→购物车批量插入 |
| WebSocket催单 | ⭐⭐⭐⭐ | 实时推送type=2消息到管理端 |

---

## 二、核心一图：用户端订单流程

```mermaid
flowchart TD
    subgraph 用户操作
        A[浏览菜品] --> B[添加购物车]
        B --> C[确认下单 submit]
        C --> D[微信支付 payment]
        D --> E{支付结果}
        E -->|成功| F[微信回调 paySuccess]
        E -->|超时| G[自动取消 定时任务]
        
        H[查看历史订单 historyOrders]
        I[查看订单详情 orderDetail]
        J[取消订单 cancel]
        K[再来一单 repetition]
        L[催单 reminder]
    end

    subgraph 后端处理
        C --> C1[校验地址+购物车]
        C1 --> C2[创建订单+明细]
        C2 --> C3[清空购物车]
        
        F --> F1[更新状态:待接单]
        F1 --> F2[WebSocket推送来单提醒]
        
        J --> J1{状态校验}
        J1 -->|待付款| J2[直接取消]
        J1 -->|待接单| J3[退款+取消]
        J1 -->|其他状态| J4[抛异常]
        
        K --> K1[查订单明细]
        K1 --> K2[批量插入购物车]
        
        L --> L1[WebSocket推送催单提醒]
    end
```

---

## 三、涉及文件

| 层级 | 文件 | 说明 |
|------|------|------|
| Controller | `user/OrderController.java` | 7个接口 |
| Service | `OrderService.java` | 订单服务接口（双端共享） |
| ServiceImpl | `OrderServiceImpl.java` | 核心业务实现 |
| Mapper | `OrderMapper.java` | 订单表操作 |
| Mapper | `OrderDetailMapper.java` | 订单明细表操作 |
| Mapper XML | `OrderMapper.xml` | 动态SQL |
| Mapper XML | `OrderDetailMapper.xml` | 批量插入 |
| Task | `OrderTask.java` | 定时任务（超时取消、自动完成） |
| WebSocket | `WebSocketServer.java` | 来单/催单实时推送 |
| DTO | `OrdersSubmitDTO.java` | 下单参数 |
| DTO | `OrdersPaymentDTO.java` | 支付参数 |
| VO | `OrderSubmitVO.java` | 下单结果 |
| VO | `OrderPaymentVO.java` | 支付结果 |
| VO | `OrderVO.java` | 订单详情（含明细列表） |

---

## 四、7个接口详解

### 1. 用户下单 `POST /user/order/submit`

**核心代码逻辑**：
```java
@Transactional  // 三张表操作的原子性
public OrderSubmitVO submitOrder(OrdersSubmitDTO ordersSubmitDTO) {
    // 1. 校验收货地址是否存在
    // 2. 校验购物车是否为空
    // 3. 构造Orders对象，设置初始状态=待付款
    // 4. 插入orders表（useGeneratedKeys回填ID）
    // 5. 购物车数据 → 订单明细表（BeanUtils.copyProperties）
    // 6. 清空当前用户购物车
    // 7. 返回OrderSubmitVO
}
```

**技术要点**：
- `@Transactional`：保证orders + order_detail + shopping_cart三张表操作的原子性
- `useGeneratedKeys`：MyBatis主键回填，order_detail需要关联order.id
- 订单号生成：改进为UUID（原System.currentTimeMillis()有并发重复风险）

### 2. 订单支付 `PUT /user/order/payment`

**流程**：
```
用户端 → payment接口 → 调微信统一下单API → 获取prepay_id → 返回签名参数给前端
前端 → 拉起微信支付 → 支付成功 → 微信回调paySuccess → 更新订单状态
```

**改进点**：支付金额从数据库查出而非硬编码0.01

### 3. 历史订单查询 `GET /user/order/historyOrders`

**参数**：page, pageSize, status（可选）

**改进点 - N+1查询优化**：
```java
// 优化前：1次查订单 + N次查明细 = N+1次SQL
// 优化后：1次查订单 + 1次批量查明细 = 2次SQL

List<Long> orderIds = page.getResult().stream()
        .map(Orders::getId).collect(Collectors.toList());
List<OrderDetail> allDetails = orderDetailMapper.getByOrderIds(orderIds);
Map<Long, List<OrderDetail>> detailsMap = allDetails.stream()
        .collect(Collectors.groupingBy(OrderDetail::getOrderId));
```

### 4. 订单详情 `GET /user/order/orderDetail/{id}`

**改进点 - IDOR防护**：
```java
// 防止用户通过遍历ID查看他人订单
Long currentUserId = BaseContext.getCurrentId();
if (currentUserId != null && !currentUserId.equals(orders.getUserId())) {
    throw new OrderBusinessException("无权查看此订单");
}
```

### 5. 取消订单 `PUT /user/order/cancel/{id}`

**状态限制**：
| 当前状态 | 操作 | 结果 |
|---------|------|------|
| 待付款(1) | 取消 | 直接取消，无需退款 |
| 待接单(2) | 取消 | 退款 + 取消 |
| 已接单(3)及以上 | 取消 | 拒绝，提示"请联系商家" |

**改进点**：添加IDOR校验 + 退款使用实际金额

### 6. 再来一单 `POST /user/order/repetition/{id}`

**逻辑**：查原订单明细 → 复制为购物车数据 → 批量插入购物车

### 7. 催单 `GET /user/order/reminder/{id}`

**WebSocket消息**：
```json
{"type": 2, "orderId": 1, "content": "订单号xxx"}
```

---

## 五、用户端 vs 管理端对比

| 维度 | 用户端（本模块） | 管理端（08模块） |
|------|----------------|----------------|
| 路径前缀 | `/user/order` | `/admin/order` |
| 接口数 | 7个 | 7个（含接单） |
| 核心操作 | 下单、支付、取消、再来一单 | 接单、拒单、派送、完成 |
| 订单搜索 | historyOrders（仅自己） | conditionSearch（所有用户） |
| 取消权限 | 仅待付款/待接单 | 任意状态（管理员权限） |
| 退款 | 仅待接单状态退 | 已支付就退 |
| 特有功能 | 支付、催单、再来一单 | 统计、接单确认、派送、完成 |
| 返回格式 | orderDetailList(详细商品列表) | orderDishes(字符串概览) |

---

## 六、定时任务（共享组件）

```java
// 每分钟检查：15分钟未支付自动取消
@Scheduled(cron = "0 * * * * ?")
public void processTimeoutOrder() {
    LocalDateTime time = LocalDateTime.now().minusMinutes(15);
    List<Orders> orderList = orderMapper.getByStatusAndOrdertimeLT(
            Orders.PENDING_PAYMENT, time);
    // 逐个标记为已取消...
}

// 每天凌晨1点：派送超60分钟自动完成
@Scheduled(cron = "0 0 1 * * ?")
public void processDeliveryOrder() { ... }
```

**已修复BUG**：原SQL用 `=` 号，应为 `<`（小于），否则超时订单永远匹配不到

---

## 七、面试话术

> **问：用户端订单流程是怎么设计的？**
>
> 用户端订单有7个接口，核心流程是：**下单 → 支付 → 查询/取消/催单 → 再来一单**
>
> **下单**用了`@Transactional`保证orders、order_detail、shopping_cart三张表操作的原子性。MyBatis的`useGeneratedKeys`实现主键回填，明细表需要关联订单ID。
>
> **支付**采用微信支付V3流程，回调接口有个坑：它来自微信服务器不经过JWT拦截器，所以不能用`BaseContext.getCurrentId()`，我改为直接用订单号查询。同时加了幂等处理防止微信重复回调。
>
> **历史订单**有N+1查询问题，一页10条要查11次数据库，我改成批量IN查询，降为2次。
>
> **安全方面**，我发现了IDOR漏洞：用户可以通过遍历ID查看他人订单。加了用户归属校验解决。

---

## 八、接口设计汇总

| 功能 | 方法 | 路径 | 请求参数 | 返回类型 |
|------|------|------|----------|----------|
| 用户下单 | POST | /user/order/submit | OrdersSubmitDTO | OrderSubmitVO |
| 订单支付 | PUT | /user/order/payment | OrdersPaymentDTO | OrderPaymentVO |
| 历史订单 | GET | /user/order/historyOrders | page,pageSize,status | PageResult |
| 订单详情 | GET | /user/order/orderDetail/{id} | id | OrderVO |
| 取消订单 | PUT | /user/order/cancel/{id} | id | - |
| 再来一单 | POST | /user/order/repetition/{id} | id | - |
| 催单 | GET | /user/order/reminder/{id} | id | - |

---

**更新日期**: 2026-02-12
