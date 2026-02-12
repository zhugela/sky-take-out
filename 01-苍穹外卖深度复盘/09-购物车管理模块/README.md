# 🛒 购物车管理模块深度复盘

> **端**: 用户端（C端）| **管理端无购物车接口**

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 购物车业务理解 | ⭐⭐⭐⭐⭐ | 理解添加、减少、清空、查看四大操作 |
| 口味合并逻辑 | ⭐⭐⭐⭐⭐ | 同菜品不同口味视为不同商品（dishFlavor区分） |
| 动态SQL | ⭐⭐⭐⭐ | `<where>` + `<choose>` + `<foreach>` 组合使用 |
| 参数校验 | ⭐⭐⭐⭐ | dishId/setmealId互斥校验 + 状态校验 |
| 数据隔离 | ⭐⭐⭐⭐⭐ | BaseContext.getCurrentId() 保证只操作自己的数据 |

---

## 二、核心一图：购物车数据流

```mermaid
flowchart TD
    subgraph 用户端操作
        A[浏览菜品/套餐页面] --> B{选择操作}
        B -->|选菜品+口味| C[POST /add]
        B -->|选套餐| D[POST /add]
        B -->|查看购物车| E[GET /list]
        B -->|减少数量| F[POST /sub]
        B -->|清空| G[DELETE /clean]
    end

    subgraph Service层逻辑
        C --> H{购物车已有?}
        D --> H
        H -->|是| I[number + 1]
        H -->|否| J[查菜品/套餐信息]
        J --> K{状态校验}
        K -->|停售| L[抛异常]
        K -->|正常| M[insert新记录]
        
        F --> N{当前数量?}
        N -->|=1| O[删除记录]
        N -->|>1| P[number - 1]
    end

    subgraph Mapper层
        I --> Q[updateNumberById]
        M --> R[insert]
        O --> S[deleteById]
        P --> Q
        E --> T[list - 动态SQL]
        G --> U[deleteByUserId]
    end
```

---

## 三、涉及文件

| 层级 | 文件 | 说明 |
|------|------|------|
| Controller | `user/ShoppingCartController.java` | 4个接口 |
| Service | `ShoppingCartService.java` | 接口定义 |
| ServiceImpl | `ShoppingCartServiceImpl.java` | 核心业务逻辑 |
| Mapper | `ShoppingCartMapper.java` | 注解SQL + XML SQL |
| Mapper XML | `ShoppingCartMapper.xml` | list动态查询 + 批量插入 |
| DTO | `ShoppingCartDTO.java` | dishId/setmealId/dishFlavor |
| Entity | `ShoppingCart.java` | 购物车表实体 |

---

## 四、关键技术要点

### 1. dishFlavor的null BUG（最关键修复）

**原始SQL**：
```xml
<if test="dishFlavor != null">
    and dish_flavor = #{dishFlavor}
</if>
```
**问题**：dishFlavor为null时，条件被跳过，导致同一菜品无口味时每次添加都视为"不存在"，重复插入新记录。

**修复后**：
```xml
<if test="dishId != null">
    <choose>
        <when test="dishFlavor != null">and dish_flavor = #{dishFlavor}</when>
        <otherwise>and dish_flavor is null</otherwise>
    </choose>
</if>
```

### 2. 参数互斥校验

```java
if (dishId == null && setmealId == null) {
    throw new ShoppingCartBusinessException("请选择菜品或套餐");
}
if (dishId != null && setmealId != null) {
    throw new ShoppingCartBusinessException("不能同时选择菜品和套餐");
}
```

### 3. 菜品/套餐状态校验

```java
Dish dish = dishMapper.getById(dishId);
if (dish == null) {
    throw new ShoppingCartBusinessException("菜品不存在或已下架");
}
if (StatusConstant.DISABLE.equals(dish.getStatus())) {
    throw new ShoppingCartBusinessException("该菜品已停售");
}
```

### 4. 数据库表结构

| 字段 | 类型 | 说明 |
|------|------|------|
| id | BIGINT | 主键 |
| name | VARCHAR | 商品名称（快照） |
| user_id | BIGINT | 用户ID |
| dish_id | BIGINT | 菜品ID（与setmeal_id互斥） |
| setmeal_id | BIGINT | 套餐ID（与dish_id互斥） |
| dish_flavor | VARCHAR | 口味（仅菜品有） |
| number | INT | 数量 |
| amount | DECIMAL | 单价（快照） |
| image | VARCHAR | 图片（快照） |
| create_time | DATETIME | 创建时间 |

---

## 五、接口设计汇总

| 功能 | 方法 | 路径 | 请求参数 | 返回类型 |
|------|------|------|----------|----------|
| 添加购物车 | POST | /user/shoppingCart/add | ShoppingCartDTO | - |
| 查看购物车 | GET | /user/shoppingCart/list | - | List\<ShoppingCart\> |
| 减少数量 | POST | /user/shoppingCart/sub | ShoppingCartDTO | - |
| 清空购物车 | DELETE | /user/shoppingCart/clean | - | - |

---

## 六、与其他模块的关系

```
┌─────────────────────────────────────────────────────────────┐
│                   购物车模块依赖关系                          │
├─────────────────────────────────────────────────────────────┤
│  上游依赖                                                    │
│    ├── 菜品模块 → 添加时查菜品信息（名称、价格、图片）         │
│    ├── 套餐模块 → 添加时查套餐信息（名称、价格、图片）         │
│    └── 登录鉴权 → BaseContext获取当前用户ID                   │
├─────────────────────────────────────────────────────────────┤
│  下游被依赖                                                  │
│    └── 订单模块 → 下单时读取购物车并清空                       │
└─────────────────────────────────────────────────────────────┘
```

---

## 七、面试话术模板

> **问：购物车模块是怎么设计的？**
>
> 购物车模块是纯用户端的功能，管理端没有购物车接口。核心是4个接口：添加、查看、减少、清空。
>
> **添加逻辑**：先通过userId + dishId + dishFlavor（或setmealId）查询购物车，如果已存在就数量+1，不存在就新增一条记录。这里有个关键点是**同一菜品不同口味视为不同商品**，所以查询条件里必须包含dishFlavor。
>
> **我发现并修复的一个BUG**：原始SQL在dishFlavor为null时会跳过口味条件，导致无口味的菜品每次添加都被视为"新商品"，产生重复数据。修复方案是用MyBatis的`<choose>`标签，null时显式使用`IS NULL`匹配。
>
> **安全设计**：所有操作都通过`BaseContext.getCurrentId()`绑定当前用户，保证数据隔离。添加时还会校验菜品/套餐是否停售。

---

**更新日期**: 2026-02-12
