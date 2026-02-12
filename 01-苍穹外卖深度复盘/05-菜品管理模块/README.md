# 🍲 菜品管理模块复盘

<aside>
🧭 **定位**：这一页给面试官看时，能一眼看懂「你在菜品管理模块上到底掌握了什么」。
</aside>

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 菜品模块整体业务链路 | ⭐⭐⭐⭐⭐ | 能从"新增菜品"讲到"起售/停售 + 删除 + 分页查询"的完整闭环 |
| 菜品与口味一对多关联设计 | ⭐⭐⭐⭐⭐ | 清楚一对多关联表设计、口味的JSON存储方式 |
| 菜品与套餐联动（停售级联） | ⭐⭐⭐⭐⭐ | 能说明停售菜品时自动停售包含该菜品的套餐 |
| 删除校验（起售+套餐关联） | ⭐⭐⭐⭐ | 删除时双重校验：起售状态、套餐关联 |
| 缓存设计与清理策略 | ⭐⭐⭐⭐ | 使用 Redis 手动管理缓存，理解缓存key设计 |

---

## 二、核心一图：菜品模块核心流程

```mermaid
flowchart TD
    A[管理员访问菜品管理页面] --> B[前端调用菜品分页查询接口]
    B --> C[DishController.page]
    C --> D[DishService.pageQuery]
    D --> E[PageHelper 分页 + DishMapper.pageQuery]
    E --> F[返回 PageResult]
    F --> G[前端展示菜品列表]
    
    G --> H[点击"新增菜品"]
    H --> I[选择分类、填写名称/价格/描述]
    I --> J[添加口味选项]
    J --> K[DishController.save]
    K --> L[DishService.saveWithFlavor]
    L --> M{@Transactional 事务}
    M --> N[1. 插入 dish 表]
    N --> O[2. 批量插入 dish_flavor 关联表]
    O --> P[清除Redis缓存]
    P --> Q[返回成功]
    
    G --> R[点击"起售/停售"]
    R --> S[DishController.startOrStop]
    S --> T[DishService.startOrStop]
    T --> U{status == 0 停售?}
    U -->|是| V[查询包含该菜品的套餐]
    V --> W[批量停售这些套餐]
    U -->|否| X[直接更新状态]
    W --> Y[清除Redis缓存]
    X --> Y
    
    G --> AA[点击"删除"]
    AA --> AB[DishController.delete]
    AB --> AC[DishService.deleteBatch]
    AC --> AD{菜品是否起售中?}
    AD -->|是| AE[抛出 DeletionNotAllowedException]
    AD -->|否| AF{是否被套餐关联?}
    AF -->|是| AG[抛出 DeletionNotAllowedException]
    AF -->|否| AH[删除 dish 表数据]
    AH --> AI[删除 dish_flavor 关联数据]
    AI --> AJ[清除Redis缓存]
```

<aside>
🗺️ 面试时可以用这张图，从「新增菜品」讲到「停售级联套餐」以及「缓存清理策略」。
</aside>

---

## 三、关键技术要点（卡片式速记）

### 1. 菜品表设计与一对多关联

```sql
-- 菜品表
CREATE TABLE dish (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    category_id BIGINT NOT NULL COMMENT '分类id',
    name VARCHAR(32) NOT NULL COMMENT '菜品名称',
    price DECIMAL(10,2) NOT NULL COMMENT '菜品价格',
    status INT DEFAULT 0 COMMENT '状态：0停售 1起售',
    description VARCHAR(255) COMMENT '描述',
    image VARCHAR(255) COMMENT '图片',
    create_time DATETIME,
    update_time DATETIME,
    create_user BIGINT,
    update_user BIGINT
);

-- 菜品口味关联表（一对多）
CREATE TABLE dish_flavor (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    dish_id BIGINT NOT NULL COMMENT '菜品id',
    name VARCHAR(32) COMMENT '口味名称（如：甜味、辣度）',
    value VARCHAR(255) COMMENT '口味数据（JSON数组，如：["无糖","少糖","半糖","多糖","全糖"]）'
);
```

**设计亮点**：
- **一对多关联**：一个菜品可以有多个口味选项（甜度、辣度、温度等）
- **JSON存储**：口味的可选值用JSON数组存储，灵活可扩展
- **分离设计**：口味数据独立表存储，便于复用和管理

### 2. 新增菜品流程（事务 + 关联表）

```java
@Transactional  // 关键：保证主表和关联表的原子性
public void saveWithFlavor(DishDTO dishDTO) {
    // 1. 准备菜品数据
    Dish dish = new Dish();
    BeanUtils.copyProperties(dishDTO, dish);
    
    // 2. 插入菜品主表（@AutoFill 自动填充审计字段）
    dishMapper.insert(dish);
    
    // 3. 获取插入后的主键ID（MyBatis useGeneratedKeys）
    Long dishId = dish.getId();
    
    // 4. 设置关联表的菜品ID并批量插入
    List<DishFlavor> flavors = dishDTO.getFlavors();
    if (flavors != null && flavors.size() > 0) {
        flavors.forEach(flavor -> flavor.setDishId(dishId));
        dishFlavorMapper.insertBatch(flavors);
    }
}
```

**技术要点**：
- `@Transactional`：保证主表和关联表操作的原子性
- `useGeneratedKeys`：MyBatis 配置返回自增主键
- **条件判断**：口味列表可为空，需判空处理
- 批量插入：减少数据库交互次数

### 3. 删除校验逻辑（双重校验）

```java
@Transactional
public void deleteBatch(List<Long> ids) {
    // 校验1：是否存在起售中的菜品
    for (Long id : ids) {
        Dish dish = dishMapper.getById(id);
        if (dish.getStatus() == StatusConstant.ENABLE) {
            throw new DeletionNotAllowedException(MessageConstant.DISH_ON_SALE);
        }
    }
    
    // 校验2：是否被套餐关联
    List<Long> setmealIds = setmealDishMapper.getSetmealIdsByDishIds(ids);
    if (setmealIds != null && setmealIds.size() > 0) {
        throw new DeletionNotAllowedException(MessageConstant.DISH_BE_RELATED_BY_SETMEAL);
    }
    
    // 通过校验，执行删除
    for (Long id : ids) {
        dishMapper.deleteById(id);
        dishFlavorMapper.deleteByDishId(id);  // 级联删除口味数据
    }
}
```

**业务规则**：
- **起售校验**：起售中的菜品不能删除（保护用户体验）
- **套餐关联校验**：被套餐关联的菜品不能删除（数据完整性）
- **级联删除**：删除菜品时同时删除关联的口味数据

### 4. 停售级联套餐（关键联动逻辑）

```java
@Transactional
public void startOrStop(Integer status, Long id) {
    // 1. 更新菜品状态
    Dish dish = Dish.builder()
            .id(id)
            .status(status)
            .build();
    dishMapper.update(dish);
    
    // 2. 如果是停售操作，级联停售包含该菜品的套餐
    if (status == StatusConstant.DISABLE) {
        List<Long> dishIds = new ArrayList<>();
        dishIds.add(id);
        
        // 查询包含该菜品的所有套餐
        List<Long> setmealIds = setmealDishMapper.getSetmealIdsByDishIds(dishIds);
        
        // 批量停售这些套餐
        if (setmealIds != null && setmealIds.size() > 0) {
            for (Long setmealId : setmealIds) {
                Setmeal setmeal = Setmeal.builder()
                        .id(setmealId)
                        .status(StatusConstant.DISABLE)
                        .build();
                setmealMapper.update(setmeal);
            }
        }
    }
}
```

**业务规则**：
- **停售级联**：菜品停售时，自动停售包含该菜品的所有套餐
- **起售无限制**：菜品起售时无需额外校验（套餐起售时才校验）
- **事务保证**：菜品和套餐状态变更在同一事务中

### 5. 缓存设计（Redis手动管理）

```java
@RestController
@RequestMapping("/admin/dish")
public class DishController {

    @Autowired
    private RedisTemplate redisTemplate;
    
    // 通用缓存清理方法
    private void cleanCache(String pattern) {
        Set keys = redisTemplate.keys(pattern);
        redisTemplate.delete(keys);
    }

    // 新增时清除指定分类的缓存
    @PostMapping
    public Result save(@RequestBody DishDTO dishDTO) {
        dishService.saveWithFlavor(dishDTO);
        String key = "dish_" + dishDTO.getCategoryId();
        cleanCache(key);  // 只清除该分类的缓存
        return Result.success();
    }

    // 删除/修改/起售停售时清除所有菜品缓存
    @DeleteMapping
    public Result delete(@RequestParam List<Long> ids) {
        dishService.deleteBatch(ids);
        cleanCache("dish_*");  // 清除所有菜品缓存
        return Result.success();
    }
}
```

**缓存策略**：
| 操作 | 缓存处理 | Key 设计 | 原因 |
|------|----------|----------|------|
| 新增菜品 | 清除该分类缓存 | dish_{categoryId} | 只影响一个分类 |
| 修改/删除/起售停售 | 清除所有缓存 | dish_* | 可能涉及多个分类 |

**与套餐模块缓存对比**：
| 对比项 | 菜品模块 | 套餐模块 |
|--------|---------|---------|
| 缓存技术 | RedisTemplate 手动管理 | Spring Cache 注解 |
| 清除方式 | cleanCache("dish_*") | @CacheEvict(allEntries=true) |
| 灵活度 | 更灵活，可自定义逻辑 | 更简洁，声明式 |

---

## 四、菜品与套餐的联动关系

```
┌─────────────────────────────────────────────────────────────┐
│                        联动规则                              │
├─────────────────────────────────────────────────────────────┤
│  菜品停售 ──────► 自动停售包含该菜品的所有套餐                 │
│                  (DishServiceImpl.startOrStop)              │
├─────────────────────────────────────────────────────────────┤
│  套餐起售 ──────► 校验套餐内所有菜品必须是起售状态             │
│                  (SetmealServiceImpl.startOrStop)           │
├─────────────────────────────────────────────────────────────┤
│  菜品删除 ──────► 校验菜品不能被套餐关联                      │
│                  (DishServiceImpl.deleteBatch)              │
├─────────────────────────────────────────────────────────────┤
│  套餐删除 ──────► 校验套餐必须是停售状态                      │
│                  (SetmealServiceImpl.deleteBatch)           │
└─────────────────────────────────────────────────────────────┘
```

**核心理解**：菜品是套餐的基础，菜品状态变更会影响套餐；套餐起售时需要校验菜品状态。

---

## 五、与套餐模块的对比

| 对比项 | 菜品模块 | 套餐模块 |
|--------|---------|---------|
| **关联设计** | 一对多（菜品-口味） | 多对多（套餐-菜品） |
| **关联表** | dish_flavor | setmeal_dish |
| **删除校验** | 起售状态 + 套餐关联 | 仅起售状态 |
| **停售联动** | 级联停售套餐 | 无级联 |
| **起售联动** | 无限制 | 校验菜品状态 |
| **缓存技术** | RedisTemplate | Spring Cache |
| **缓存key** | dish_{categoryId} | setmealCache::categoryId |

---

## 六、典型踩坑 & 反思

### 1. 删除菜品时报"菜品正在售卖中"
- **根因**：尝试删除起售状态的菜品
- **解决**：先停售菜品，再删除
- **收获**：理解了删除校验的业务意义

### 2. 删除菜品时报"菜品被套餐关联"
- **根因**：菜品被某个套餐引用
- **解决**：先从套餐中移除该菜品，或删除该套餐
- **收获**：理解了数据完整性约束

### 3. 停售菜品后套餐自动停售
- **根因**：设计如此，保证用户看到的套餐是完整的
- **收获**：理解了业务联动的设计思路

### 4. 新增菜品后口味数据丢失
- **根因**：没有加 `@Transactional` 注解，主表插入成功但口味表失败时没有回滚
- **解决**：Service 方法加上 `@Transactional` 保证原子性
- **收获**：涉及多表操作一定要用事务

### 5. 缓存不生效
- **根因**：Redis Key 设计不一致，或清除时遗漏
- **解决**：统一 Key 命名规范 `dish_{categoryId}`
- **收获**：缓存 Key 设计要有规范

---

## 七、面试话术模板

> **问：你们菜品管理模块是怎么做的？**
>
> 菜品模块是整个项目中比较核心的一个模块，涉及**一对多关联**和**跨模块联动**。
>
> **数据模型**方面，菜品和口味是一对多关系，我用一张 `dish_flavor` 关联表来维护。口味的可选值用JSON数组存储，比如甜度选项存为 `["无糖","少糖","半糖","多糖"]`，这样设计比较灵活。
>
> **新增菜品**时，因为要同时操作主表和关联表，我用 `@Transactional` 保证原子性。先插入菜品表获取自增ID，再批量插入口味表。
>
> **状态管理**是这个模块的重点。我实现了一个关键的联动规则：**菜品停售时，会自动停售包含该菜品的所有套餐**。因为用户看到的套餐必须是完整可售的，如果套餐里有停售的菜品，用户下单会有问题。
>
> **删除校验**方面，我做了两层校验：
> 1. **起售校验**：起售中的菜品不能删除
> 2. **套餐关联校验**：被套餐关联的菜品不能删除
>
> **缓存**方面，我用 `RedisTemplate` 手动管理。缓存Key设计为 `dish_{categoryId}`，新增时只清除该分类的缓存，修改/删除/状态变更时清除所有菜品缓存。

---

## 八、接口设计汇总

| 功能 | 方法 | 路径 | 参数 | 返回 |
|------|------|------|------|------|
| 新增菜品 | POST | /admin/dish | DishDTO (body) | Result |
| 分页查询 | GET | /admin/dish/page | page, pageSize, name, categoryId, status | PageResult |
| 修改菜品 | PUT | /admin/dish | DishDTO (body) | Result |
| 批量删除 | DELETE | /admin/dish | ids (query) | Result |
| 起售停售 | POST | /admin/dish/status/{status} | status (path), id (query) | Result |
| 根据ID查询 | GET | /admin/dish/{id} | id (path) | DishVO |
| 根据分类查询 | GET | /admin/dish/list | categoryId (query) | List\<DishVO\> |

---

**更新日期**: 2026-01-30




