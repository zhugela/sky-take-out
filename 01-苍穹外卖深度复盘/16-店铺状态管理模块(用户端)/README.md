# 🏪 店铺状态管理模块深度复盘（用户端）

> **端**: 用户端（C端）`/user/shop` — **只读**，仅获取店铺营业状态
>
> 管理端（读写）请看 → [06-店铺状态管理模块(管理端)](../06-店铺状态管理模块/README.md)

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 用户端接口理解 | ⭐⭐⭐⭐⭐ | 只有1个GET接口，获取店铺营业/打烊状态 |
| Redis读取 | ⭐⭐⭐⭐⭐ | 直接读Redis，无需数据库查询 |
| 空值防御 | ⭐⭐⭐⭐ | null时默认返回打烊状态 |
| 权限设计 | ⭐⭐⭐⭐⭐ | 公开接口，无需登录Token |

---

## 二、核心一图：用户端店铺状态流程

```mermaid
flowchart LR
    A[用户打开小程序] --> B[GET /user/shop/status]
    B --> C[Redis.get SHOP_STATUS]
    C --> D{值存在?}
    D -->|存在| E{status==1?}
    D -->|null| F[默认: 0=打烊]
    E -->|1| G[显示'营业中' 可下单]
    E -->|0| H[显示'休息中' 禁止下单]
    F --> H
```

---

## 三、涉及文件

| 层级 | 文件 | 说明 |
|------|------|------|
| Controller | `user/ShopController.java` | 1个GET接口 |
| 配置 | Redis（KEY: `SHOP_STATUS`） | 存储营业状态值 |
| 常量 | `StatusConstant.java` | ENABLE=1, DISABLE=0 |

> **注意**：用户端没有Service层，Controller直接读Redis（因为逻辑极简）

---

## 四、完整代码解析

```java
@RestController("userShopController")  // 指定Bean名称，避免与管理端ShopController冲突
@RequestMapping("/user/shop")
@Api(tags = "店铺相关接口")
@Slf4j
public class ShopController {

    public static final String KEY = "SHOP_STATUS";

    @Autowired
    private RedisTemplate redisTemplate;

    /**
     * 获取店铺的营业状态（只读）
     *
     * 【设计要点】
     * 1. 公开接口，无需Token（用户未登录也要看到店铺状态）
     * 2. 直接读Redis，响应速度微秒级
     * 3. 空值防御：null时默认返回0（打烊），更安全的默认值
     */
    @GetMapping("/status")
    @ApiOperation("获取店铺的营业状态")
    public Result<Integer> getStatus() {
        Integer status = (Integer) redisTemplate.opsForValue().get(KEY);
        
        // 空值防御：默认为打烊状态（比返回null更安全）
        if (status == null) {
            status = StatusConstant.DISABLE;  // 0
            log.warn("店铺状态未初始化，返回默认值：打烊中");
        } else {
            log.info("获取到店铺的营业状态为：{}", 
                    StatusConstant.ENABLE.equals(status) ? "营业中" : "打烊中");
        }
        
        return Result.success(status);
    }
}
```

---

## 五、用户端 vs 管理端对比

| 维度 | 用户端（本模块） | 管理端（06模块） |
|------|----------------|----------------|
| 路径前缀 | `/user/shop` | `/admin/shop` |
| 接口数 | 1个（GET） | 2个（GET + PUT） |
| 功能 | **只读**：获取营业状态 | **读写**：获取+设置状态 |
| 认证 | **无需Token**（公开接口） | 需要管理员Token |
| Bean名称 | `userShopController` | `adminShopController` |
| 空值处理 | 默认返回0（打烊） | 默认返回0（打烊） |
| 日志详情 | 简单INFO日志 | 记录操作人ID+旧/新状态+时间 |

### 为什么需要两个Controller？

```
同一个功能，不同的权限边界：
├── 管理端：需要登录 → JWT拦截器校验 → 可读可写
└── 用户端：无需登录 → 绕过拦截器 → 只读

如果合并为一个Controller：
❌ 路径前缀不同（/admin vs /user）
❌ 拦截器配置不同
❌ 权限级别不同
所以必须拆分为两个Controller类
```

### Bean名称冲突解决

```java
// 两个类都叫 ShopController，Spring会报冲突
// 解决：@RestController 注解指定唯一Bean名称

@RestController("adminShopController")  // 管理端
@RestController("userShopController")   // 用户端
```

---

## 六、业务影响分析

```
店铺状态(SHOP_STATUS) 是用户端的"总开关"：
├── status = 1（营业中）
│   ├── 用户可以正常浏览菜品
│   ├── 用户可以添加购物车
│   └── 用户可以提交订单
│
└── status = 0（打烊中）
    ├── 用户可以浏览菜品（看看菜单）
    ├── ❌ 禁止添加购物车
    └── ❌ 禁止提交订单
```

> **注意**：店铺状态的拦截主要在**前端**实现（小程序根据status值控制按钮状态），后端的下单接口也应该加店铺状态校验作为二次防线。

---

## 七、面试话术

> **问：用户端怎么获取店铺营业状态的？**
>
> 用户端只有一个GET接口 `/user/shop/status`，直接从Redis读取状态值。这个接口是**公开的**，不需要登录Token，因为用户打开小程序第一件事就是看店铺是否营业。
>
> **设计要点**有三个：
> 1. **用Redis而非数据库**：状态是高频读的热点数据，用Redis微秒级响应
> 2. **空值防御**：Redis中没值时默认返回0（打烊），比返回null或报错更安全——宁可不让下单，也不能让用户在店铺关闭时误下单
> 3. **双端Controller分离**：管理端可读写，用户端只读。两个Controller同名，通过`@RestController("userShopController")`指定Bean名称避免冲突

---

## 八、接口设计汇总

| 功能 | 方法 | 路径 | 认证 | 返回类型 |
|------|------|------|------|----------|
| 获取营业状态 | GET | /user/shop/status | 无需Token | Result\<Integer\> |

**返回值说明**：
| data值 | 含义 | 前端行为 |
|--------|------|---------|
| 0 | 打烊中 | 显示"休息中"，禁止下单按钮 |
| 1 | 营业中 | 正常显示，可以下单 |

---

**更新日期**: 2026-02-12
