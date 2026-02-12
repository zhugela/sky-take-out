# 🏪 店铺状态管理模块复盘（管理端）

> **本模块聚焦管理端**（`/admin/shop`）：设置+查询店铺营业状态
>
> 用户端店铺状态请看 → [16-店铺状态管理模块(用户端)](../16-店铺状态管理模块(用户端)/README.md)

<aside>
🧭 **定位**：这一页给面试官看时，能一眼看懂「你在店铺状态管理模块上到底掌握了什么」。
</aside>

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 店铺状态业务理解 | ⭐⭐⭐⭐⭐ | 理解营业/打烊状态对用户端和管理端的影响 |
| Redis存储设计 | ⭐⭐⭐⭐⭐ | 使用Redis存储状态，避免数据库查询 |
| 双端Controller设计 | ⭐⭐⭐⭐ | 管理端可读写，用户端只读 |
| 接口安全设计 | ⭐⭐⭐ | 理解权限隔离的设计思路 |

---

## 二、核心一图：店铺状态管理流程

```mermaid
flowchart TD
    subgraph 管理端
        A[管理员登录后台] --> B[点击营业状态设置]
        B --> C{当前状态?}
        C -->|营业中| D[点击"打烊"]
        C -->|打烊中| E[点击"营业"]
        D --> F[AdminShopController.setStatus]
        E --> F
        F --> G[Redis.set SHOP_STATUS]
        G --> H[返回成功]
    end
    
    subgraph 用户端
        I[用户打开小程序] --> J[请求店铺状态]
        J --> K[UserShopController.getStatus]
        K --> L[Redis.get SHOP_STATUS]
        L --> M{status == 1?}
        M -->|是| N[显示"营业中"，可下单]
        M -->|否| O[显示"休息中"，禁止下单]
    end
    
    subgraph 业务影响
        P[店铺打烊] --> Q[用户端禁止下单]
        P --> R[用户端显示休息提示]
        S[店铺营业] --> T[用户端正常下单]
    end
```

<aside>
🗺️ 面试时可以用这张图说明「店铺状态如何影响用户下单」。
</aside>

---

## 三、关键技术要点（卡片式速记）

### 1. Redis存储设计

```java
public static final String KEY = "SHOP_STATUS";

// 设置状态（管理端）
redisTemplate.opsForValue().set(KEY, status);

// 获取状态（双端）
Integer status = (Integer) redisTemplate.opsForValue().get(KEY);
```

**设计亮点**：
- **无需数据库**：状态存Redis，查询极快
- **单Key设计**：整个系统只有一个店铺，用固定Key
- **类型简单**：状态值为Integer（0=打烊，1=营业）

### 2. 双端Controller设计

```
┌──────────────────────────────────────────────────────────────┐
│                     Controller 设计                           │
├──────────────────────────────────────────────────────────────┤
│  管理端: /admin/shop                                          │
│    ├── PUT /{status}     设置营业状态（需登录+管理员权限）      │
│    └── GET /status       获取营业状态                          │
├──────────────────────────────────────────────────────────────┤
│  用户端: /user/shop                                           │
│    └── GET /status       获取营业状态（只读，无需登录）         │
└──────────────────────────────────────────────────────────────┘
```

**权限设计**：
- **管理端**：可读可写（需要JWT鉴权）
- **用户端**：只读（无需登录，公开接口）

### 3. 管理端Controller代码

```java
@RestController("adminShopController")  // 指定Bean名称，避免冲突
@RequestMapping("/admin/shop")
@Api(tags = "店铺相关接口")
@Slf4j
public class ShopController {

    public static final String KEY = "SHOP_STATUS";

    @Autowired
    private RedisTemplate redisTemplate;

    /**
     * 设置店铺的营业状态
     */
    @PutMapping("/{status}")
    @ApiOperation("设置店铺的营业状态")
    public Result setStatus(@PathVariable Integer status) {
        log.info("设置店铺的营业状态为：{}", status == 1 ? "营业中" : "打烊中");
        redisTemplate.opsForValue().set(KEY, status);
        return Result.success();
    }

    /**
     * 获取店铺的营业状态
     */
    @GetMapping("/status")
    @ApiOperation("获取店铺的营业状态")
    public Result<Integer> getStatus() {
        Integer status = (Integer) redisTemplate.opsForValue().get(KEY);
        log.info("获取到店铺的营业状态为：{}", status == 1 ? "营业中" : "打烊中");
        return Result.success(status);
    }
}
```

### 4. 用户端Controller代码

```java
@RestController("userShopController")  // 指定Bean名称，避免与管理端冲突
@RequestMapping("/user/shop")
@Api(tags = "店铺相关接口")
@Slf4j
public class ShopController {

    public static final String KEY = "SHOP_STATUS";

    @Autowired
    private RedisTemplate redisTemplate;

    /**
     * 获取店铺的营业状态（只读）
     */
    @GetMapping("/status")
    @ApiOperation("获取店铺的营业状态")
    public Result<Integer> getStatus() {
        Integer status = (Integer) redisTemplate.opsForValue().get(KEY);
        log.info("获取到店铺的营业状态为：{}", status == 1 ? "营业中" : "打烊中");
        return Result.success(status);
    }
}
```

**关键点**：
- `@RestController("userShopController")`：指定Bean名称，避免同名类冲突
- 用户端**没有**设置状态的接口，只能查询

### 5. 为什么用Redis而不是数据库？

| 对比项 | 数据库存储 | Redis存储 |
|--------|-----------|-----------|
| 查询速度 | 毫秒级（需IO） | 微秒级（内存） |
| 数据特点 | 适合持久化 | 适合热点数据 |
| 本场景 | ❌ 过重 | ✅ 轻量快速 |

**选择Redis的原因**：
1. **高频访问**：每个用户打开小程序都要查状态
2. **数据简单**：只有一个Integer值
3. **实时性要求高**：状态变更需要立即生效
4. **无需持久化**：服务重启后可以重新设置

---

## 四、业务影响分析

### 店铺状态与其他模块的关系

```
┌─────────────────────────────────────────────────────────────┐
│                    店铺状态影响范围                           │
├─────────────────────────────────────────────────────────────┤
│  店铺打烊(status=0)                                          │
│    ├── 用户端：显示"休息中"提示                               │
│    ├── 用户端：禁止添加购物车                                 │
│    ├── 用户端：禁止提交订单                                   │
│    └── 管理端：正常管理菜品/套餐/分类                          │
├─────────────────────────────────────────────────────────────┤
│  店铺营业(status=1)                                          │
│    ├── 用户端：正常浏览和下单                                 │
│    └── 管理端：正常管理                                       │
└─────────────────────────────────────────────────────────────┘
```

**核心理解**：店铺状态是"总开关"，打烊时用户端的所有下单流程都应该被拦截。

---

## 五、与其他模块的对比

| 对比项 | 店铺状态模块 | 菜品/套餐模块 |
|--------|-------------|--------------|
| **存储方式** | Redis | MySQL |
| **数据复杂度** | 单个值 | 复杂实体 |
| **Controller** | 双端分离 | 仅管理端 |
| **Service层** | 无（直接操作Redis） | 有完整Service |
| **缓存策略** | 本身就是缓存 | 额外加缓存层 |

---

## 六、典型踩坑 & 反思

### 1. 两个ShopController类名冲突
- **现象**：启动报错 `Conflicting bean definition`
- **根因**：admin和user包下有同名Controller类
- **解决**：使用 `@RestController("adminShopController")` 指定唯一Bean名称
- **收获**：同名类需要显式指定Bean名称

### 2. 首次启动时店铺状态为null
- **现象**：`NullPointerException` 或返回null
- **根因**：Redis中没有初始值
- **解决**：需要在项目初始化时设置默认值，或代码中处理null
- **收获**：Redis查询结果可能为null，需要防御性编程

### 3. Redis序列化问题
- **现象**：存入1，取出来不是1
- **根因**：RedisTemplate默认序列化器问题
- **解决**：配置Redis序列化器
- **收获**：使用Redis前要确认序列化配置

---

## 七、面试话术模板

> **问：你们店铺状态是怎么管理的？**
>
> 店铺状态管理是一个比较简单但很关键的模块，它控制着整个外卖平台的"营业/打烊"状态。
>
> **存储方案**方面，我选择用 **Redis** 而不是数据库。因为店铺状态是一个高频访问的热点数据，每个用户打开小程序都要查，而且数据本身只是一个Integer值，用Redis存储响应更快。
>
> **接口设计**方面，我设计了两套Controller：
> - **管理端**：可以设置和查询状态（需要登录鉴权）
> - **用户端**：只能查询状态（公开接口）
>
> 这里有一个技巧：因为两个Controller类名相同都叫ShopController，我用 `@RestController("adminShopController")` 指定了不同的Bean名称来避免冲突。
>
> **业务影响**方面，店铺状态是整个系统的"总开关"：
> - 打烊时，用户端显示"休息中"，禁止下单
> - 营业时，用户端正常浏览和下单
>
> 这个设计让管理员可以一键控制店铺的营业状态，比如节假日休息时可以快速打烊。

---

## 八、接口设计汇总

| 功能 | 端 | 方法 | 路径 | 参数 | 返回 |
|------|---|------|------|------|------|
| 设置营业状态 | 管理端 | PUT | /admin/shop/{status} | status (path) | Result |
| 获取营业状态 | 管理端 | GET | /admin/shop/status | - | Result\<Integer\> |
| 获取营业状态 | 用户端 | GET | /user/shop/status | - | Result\<Integer\> |

---

## 九、状态值定义

| 状态值 | 含义 | 用户端表现 |
|--------|------|-----------|
| 0 | 打烊中 | 显示"休息中"，禁止下单 |
| 1 | 营业中 | 正常显示，可以下单 |

---

**更新日期**: 2026-01-31


