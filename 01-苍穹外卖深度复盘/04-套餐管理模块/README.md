# 🍱 套餐管理模块复盘

<aside>
🧭 **定位**：这一页给面试官看时，能一眼看懂「你在套餐管理模块上到底掌握了什么」。
</aside>

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 套餐模块整体业务链路 | ⭐⭐⭐⭐ | 能从"新增套餐"讲到"起售/停售 + 删除 + 分页查询"的完整闭环 |
| 套餐与菜品关联设计 | ⭐⭐⭐⭐⭐ | 清楚多对多关联表设计、级联操作的处理 |
| 套餐状态与菜品状态联动 | ⭐⭐⭐⭐ | 能说明起售校验规则：套餐内有停售菜品不允许起售 |
| 分页查询与条件搜索 | ⭐⭐⭐⭐ | 能手写分页接口，清楚分页参数与返回结构 |
| 缓存设计与清理策略 | ⭐⭐⭐⭐⭐ | 使用 Spring Cache 注解管理缓存，理解缓存key设计 |

---

## 二、核心一图：套餐模块核心流程

```mermaid
flowchart TD
    A[管理员访问套餐管理页面] --> B[前端调用套餐分页查询接口]
    B --> C[SetmealController.page]
    C --> D[SetmealService.pageQuery]
    D --> E[PageHelper 分页 + SetmealMapper.pageQuery]
    E --> F[返回 PageResult]
    F --> G[前端展示套餐列表]
    
    G --> H[点击"新增套餐"]
    H --> I[选择分类、填写名称/价格/描述]
    I --> J[选择套餐包含的菜品]
    J --> K[SetmealController.save]
    K --> L[SetmealService.save]
    L --> M{@Transactional 事务}
    M --> N[1. 插入 setmeal 表]
    N --> O[2. 批量插入 setmeal_dish 关联表]
    O --> P[@CacheEvict 清除缓存]
    P --> Q[返回成功]
    
    G --> R[点击"起售/停售"]
    R --> S[SetmealController.startOrStop]
    S --> T[SetmealService.startOrStop]
    T --> U{status == 1 起售?}
    U -->|是| V[查询套餐内所有菜品]
    V --> W{有停售菜品?}
    W -->|是| X[抛出 SetmealEnableFailedException]
    W -->|否| Y[更新套餐状态]
    U -->|否| Y
    Y --> Z[@CacheEvict 清除缓存]
    
    G --> AA[点击"删除"]
    AA --> AB[SetmealController.delete]
    AB --> AC[SetmealService.deleteBatch]
    AC --> AD{套餐是否起售中?}
    AD -->|是| AE[抛出 DeletionNotAllowedException]
    AD -->|否| AF[删除 setmeal 表数据]
    AF --> AG[删除 setmeal_dish 关联数据]
    AG --> AH[@CacheEvict 清除缓存]
```

<aside>
🗺️ 面试时可以用这张图，从「新增套餐」讲到「起售校验」以及「缓存清理策略」。
</aside>

---

## 三、关键技术要点（卡片式速记）

### 1. 套餐表设计与多对多关联

```sql
-- 套餐表
CREATE TABLE setmeal (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    category_id BIGINT NOT NULL COMMENT '分类id',
    name VARCHAR(32) NOT NULL COMMENT '套餐名称',
    price DECIMAL(10,2) NOT NULL COMMENT '套餐价格',
    status INT DEFAULT 0 COMMENT '状态：0停售 1起售',
    description VARCHAR(255) COMMENT '描述',
    image VARCHAR(255) COMMENT '图片',
    create_time DATETIME,
    update_time DATETIME,
    create_user BIGINT,
    update_user BIGINT
);

-- 套餐菜品关联表（多对多）
CREATE TABLE setmeal_dish (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    setmeal_id BIGINT NOT NULL COMMENT '套餐id',
    dish_id BIGINT NOT NULL COMMENT '菜品id',
    name VARCHAR(32) COMMENT '菜品名称（冗余）',
    price DECIMAL(10,2) COMMENT '菜品价格（冗余）',
    copies INT COMMENT '份数'
);
```

**设计亮点**：
- **多对多关联**：一个套餐包含多个菜品，一个菜品可以属于多个套餐
- **冗余字段**：`setmeal_dish` 表中冗余了菜品名称和价格，避免频繁关联查询
- **份数设计**：`copies` 字段支持一个套餐包含多份同一菜品

### 2. 新增套餐流程（事务 + 关联表）

```java
@Transactional  // 关键：保证主表和关联表的原子性
public void save(SetmealDTO setmealDTO) {
    // 1. 插入套餐主表
    Setmeal setmeal = new Setmeal();
    BeanUtils.copyProperties(setmealDTO, setmeal);
    setmealMapper.insert(setmeal);  // 使用 @AutoFill 自动填充审计字段
    
    // 2. 获取插入后的主键ID
    Long setmealId = setmeal.getId();  // MyBatis useGeneratedKeys
    
    // 3. 设置关联表的套餐ID并批量插入
    List<SetmealDish> setmealDishes = setmealDTO.getSetmealDishes();
    setmealDishes.forEach(dish -> dish.setSetmealId(setmealId));
    setmealDishMapper.insertBatch(setmealDishes);
}
```

**技术要点**：
- `@Transactional`：保证主表和关联表操作的原子性
- `useGeneratedKeys`：MyBatis 配置返回自增主键
- 批量插入：减少数据库交互次数

### 3. 起售校验逻辑（关键业务规则）

```java
public void startOrStop(Integer status, Long id) {
    // 起售时必须校验：套餐内不能有停售的菜品
    if (status == StatusConstant.ENABLE) {
        // 查询套餐包含的所有菜品
        List<Dish> dishList = dishMapper.getBySetmealId(id);
        
        // 遍历检查是否有停售菜品
        if (dishList != null && dishList.size() > 0) {
            dishList.forEach(dish -> {
                if (StatusConstant.DISABLE == dish.getStatus()) {
                    // 有停售菜品，抛出异常
                    throw new SetmealEnableFailedException(
                        MessageConstant.SETMEAL_ENABLE_FAILED);
                }
            });
        }
    }
    
    // 校验通过，更新状态
    Setmeal setmeal = Setmeal.builder()
            .id(id)
            .status(status)
            .build();
    setmealMapper.update(setmeal);
}
```

**业务规则**：
- **起售限制**：套餐内有停售菜品时，不允许起售套餐
- **停售无限制**：停售套餐时不做额外校验
- **联动逻辑**：与菜品模块的 `startOrStop` 形成闭环（菜品停售会自动停售关联套餐）

### 4. 缓存设计（Spring Cache）

```java
@RestController
@RequestMapping("/admin/setmeal")
public class SetmealController {

    // 新增时清除指定分类的缓存
    @PostMapping
    @CacheEvict(cacheNames = "setmealCache", key = "#setmealDTO.categoryId")
    public Result save(@RequestBody SetmealDTO setmealDTO) { ... }

    // 删除/修改/起售停售时清除所有套餐缓存
    @DeleteMapping
    @CacheEvict(cacheNames = "setmealCache", allEntries = true)
    public Result delete(@RequestParam List<Long> ids) { ... }

    @PutMapping
    @CacheEvict(cacheNames = "setmealCache", allEntries = true)
    public Result update(@RequestBody SetmealDTO setmealDTO) { ... }

    @PostMapping("/status/{status}")
    @CacheEvict(cacheNames = "setmealCache", allEntries = true)
    public Result startOrStop(@PathVariable Integer status, Long id) { ... }
}
```

**缓存策略**：
| 操作 | 缓存处理 | 原因 |
|------|----------|------|
| 新增套餐 | 清除该分类缓存 | 只影响一个分类 |
| 修改/删除/起售停售 | 清除所有缓存 | 可能涉及多个分类 |

---

## 四、套餐与菜品的联动关系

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

---

## 五、典型踩坑 & 反思

### 1. 套餐起售失败，提示"套餐内包含未启售菜品"
- **根因**：套餐包含的某个菜品是停售状态
- **解决**：先起售该菜品，再起售套餐
- **收获**：理解了套餐和菜品状态的强关联性

### 2. 删除套餐时报"套餐正在售卖中"
- **根因**：尝试删除起售状态的套餐
- **解决**：先停售套餐，再删除
- **收获**：理解了删除校验的业务意义（保护用户体验）

### 3. 新增套餐后关联表数据丢失
- **根因**：没有加 `@Transactional` 注解，主表插入成功但关联表失败时没有回滚
- **解决**：Service 方法加上 `@Transactional` 保证原子性
- **收获**：涉及多表操作一定要用事务

### 4. 缓存不生效
- **根因**：启动类没有加 `@EnableCaching`
- **解决**：在 `SkyApplication` 上添加 `@EnableCaching` 注解
- **收获**：Spring Cache 需要手动开启

---

## 六、面试话术模板

> **问：你们套餐管理模块是怎么做的？**
>
> 套餐模块是整个项目中业务逻辑比较复杂的一个模块，主要涉及**多对多关联**和**状态联动**。
>
> **数据模型**方面，套餐和菜品是多对多关系，我用一张 `setmeal_dish` 关联表来维护，表里冗余了菜品名称和价格，这样查询套餐详情时可以减少关联查询。
>
> **新增套餐**时，因为要同时操作主表和关联表，我用 `@Transactional` 保证原子性。先插入套餐表获取自增ID，再批量插入关联表。
>
> **状态管理**是这个模块的核心。我设计了两个联动规则：
> 1. **套餐起售时**，必须校验套餐内所有菜品都是起售状态，否则抛出业务异常
> 2. **菜品停售时**，会自动把包含该菜品的套餐也停售，避免用户看到不完整的套餐
>
> **缓存**方面，我用 Spring Cache 的 `@CacheEvict` 注解管理。新增套餐时只清除该分类的缓存，修改/删除/状态变更时清除所有缓存。
>
> **删除校验**方面，起售中的套餐不允许删除，删除时会同时删除关联表数据。

---

## 七、接口设计汇总

| 功能 | 方法 | 路径 | 参数 | 返回 |
|------|------|------|------|------|
| 新增套餐 | POST | /admin/setmeal | SetmealDTO (body) | Result |
| 分页查询 | GET | /admin/setmeal/page | page, pageSize, name, categoryId, status | PageResult |
| 修改套餐 | PUT | /admin/setmeal | SetmealDTO (body) | Result |
| 批量删除 | DELETE | /admin/setmeal | ids (query) | Result |
| 起售停售 | POST | /admin/setmeal/status/{status} | status (path), id (query) | Result |

---

**更新日期**: 2026-01-29


