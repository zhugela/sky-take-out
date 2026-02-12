# 苍穹外卖 · 分类模块复盘

<aside>

🧭 **定位**：这一页给面试官看时，能一眼看懂「你在分类管理模块上到底掌握了什么」，特别是「删除前的关联校验」和「与菜品/套餐的联动关系」。

</aside>

---

## 一、整体掌握度概览

| 维度 | 自评分 | 一句话说明 |
| --- | --- | --- |
| 分类模块整体业务链路 | ⭐⭐⭐⭐ | 能从"新增分类"讲到"分页查询 + 启用禁用 + 删除校验"的完整闭环 |
| 分类数据建模（字段 / 约束） | ⭐⭐⭐⭐ | 清楚 type/sort/status 等字段的含义和业务规则 |
| 分类与菜品/套餐的关联关系 | ⭐⭐⭐⭐⭐ | 能说明删除前的关联校验逻辑，理解外键约束的业务意义 |
| 分页查询与多条件过滤 | ⭐⭐⭐⭐ | 能手写分页接口，支持按名称+类型组合筛选 |
| 删除前置校验设计 | ⭐⭐⭐⭐⭐ | 理解"有关联数据时禁止删除"的设计思想 |

---

## 二、核心一图：分类模块核心流程

```mermaid
flowchart TD
    A[管理员访问分类管理页面] --> B[前端调用分类分页查询接口]
    B --> C[CategoryController.page]
    C --> D[CategoryService.pageQuery]
    D --> E[PageHelper分页 + 动态SQL多条件]
    E --> F[返回 PageResult]
    F --> G[前端展示分类列表]
    
    G --> H[点击"新增分类"]
    H --> I[前端表单：类型/名称/排序]
    I --> J[CategoryController.save]
    J --> K[CategoryService.save]
    K --> L[设置默认状态=禁用 + 审计字段]
    L --> M[INSERT INTO category]
    M --> N[返回成功，刷新列表]
    
    G --> O[点击"删除"按钮]
    O --> P[CategoryController.deleteById]
    P --> Q[CategoryService.deleteById]
    Q --> R{检查是否关联菜品?}
    R -->|是| S[抛出异常：分类下有菜品]
    R -->|否| T{检查是否关联套餐?}
    T -->|是| U[抛出异常：分类下有套餐]
    T -->|否| V[执行删除]
    
    G --> W[点击"启用/禁用"]
    W --> X[CategoryService.startOrStop]
    X --> Y[更新status字段]
    Y --> Z[影响用户端是否展示该分类]
```

<aside>

🗺️ 面试时重点讲「删除前的关联校验」，这是分类模块区别于员工模块的核心亮点。

</aside>

---

## 三、关键技术要点（卡片式速记）

### 1. 分类表设计与字段含义

| 字段 | 类型 | 说明 | 业务规则 |
|------|------|------|----------|
| `id` | bigint | 主键 | 自增 |
| `type` | int | 分类类型 | 1=菜品分类，2=套餐分类 |
| `name` | varchar | 分类名称 | 唯一约束，如"川菜"、"粤菜" |
| `sort` | int | 排序号 | 越小越靠前，用于前端展示顺序 |
| `status` | int | 状态 | 0=禁用，1=启用，影响用户端展示 |
| `create_time` | datetime | 创建时间 | 审计字段 |
| `update_time` | datetime | 更新时间 | 审计字段 |
| `create_user` | bigint | 创建人ID | 关联employee表 |
| `update_user` | bigint | 修改人ID | 关联employee表 |

**设计亮点**：
- `type` 字段区分菜品/套餐分类，复用同一张表
- `sort` 字段支持自定义排序，不依赖ID或创建时间
- `status` 控制用户端可见性，运营可动态调整

### 2. 分类与菜品/套餐的关系

```
┌─────────────────────────────────────────────────────────┐
│                    数据关系图                            │
├─────────────────────────────────────────────────────────┤
│                                                         │
│   category (分类表)                                      │
│   ┌──────────────────┐                                 │
│   │ id: 1            │                                 │
│   │ name: "川菜"     │◄─────┐                          │
│   │ type: 1 (菜品)   │      │                          │
│   └──────────────────┘      │                          │
│                             │ category_id (外键)       │
│   dish (菜品表)              │                          │
│   ┌──────────────────┐      │                          │
│   │ id: 101          │      │                          │
│   │ name: "宫保鸡丁"  │──────┘                          │
│   │ category_id: 1   │                                 │
│   └──────────────────┘                                 │
│                                                         │
│   setmeal (套餐表)                                       │
│   ┌──────────────────┐                                 │
│   │ id: 201          │                                 │
│   │ name: "双人套餐"  │──────► category_id: 2          │
│   │ category_id: 2   │                                 │
│   └──────────────────┘                                 │
│                                                         │
└─────────────────────────────────────────────────────────┘
```

**关联关系说明**：
- 分类 : 菜品 = 1 : N（一个分类下可以有多个菜品）
- 分类 : 套餐 = 1 : N（一个分类下可以有多个套餐）
- 删除分类前必须检查是否有关联数据

### 3. 新增分类流程与默认逻辑

```java
public void save(CategoryDTO categoryDTO) {
    Category category = new Category();
    BeanUtils.copyProperties(categoryDTO, category);
    
    // 【重点】新增分类默认状态为禁用
    // 原因：新分类需要配置完菜品后再启用，避免用户看到空分类
    category.setStatus(StatusConstant.DISABLE);
    
    // 审计字段
    category.setCreateTime(LocalDateTime.now());
    category.setUpdateTime(LocalDateTime.now());
    category.setCreateUser(BaseContext.getCurrentId());
    category.setUpdateUser(BaseContext.getCurrentId());
    
    categoryMapper.insert(category);
}
```

**思考题**：为什么新增分类默认是禁用状态？
> 答：新分类通常还没有配置菜品/套餐，如果直接启用，用户端会看到一个空的分类，体验不好。管理员配置完内容后再手动启用。

### 4. 删除前置校验（核心亮点）

```java
public void deleteById(Long id) {
    // 【核心逻辑1】检查分类下是否有菜品
    Integer dishCount = dishMapper.countByCategoryId(id);
    if (dishCount > 0) {
        // 抛出业务异常，返回40903错误码
        throw new DeletionNotAllowedException(MessageConstant.CATEGORY_BE_RELATED_BY_DISH);
        // 提示："当前分类下有菜品，不能删除"
    }

    // 【核心逻辑2】检查分类下是否有套餐
    Integer setmealCount = setmealMapper.countByCategoryId(id);
    if (setmealCount > 0) {
        throw new DeletionNotAllowedException(MessageConstant.CATEGORY_BE_RELATED_BY_SETMEAL);
        // 提示："当前分类下有套餐，不能删除"
    }

    // 没有关联数据，允许删除
    categoryMapper.deleteById(id);
}
```

**设计思想**：
- **数据完整性**：如果直接删除分类，关联的菜品/套餐会成为"孤儿数据"
- **用户友好**：明确告诉用户为什么不能删除，而不是返回"操作失败"
- **业务规则**：必须先删除或转移分类下的菜品/套餐，才能删除分类

### 5. 分页查询 - 多条件动态SQL

```xml
<select id="pageQuery" resultType="Category">
    select * from category
    <where>
        <!-- 按名称模糊查询 -->
        <if test="name != null and name != ''">
            and name like concat('%',#{name},'%')
        </if>
        <!-- 按类型精确查询 -->
        <if test="type != null">
            and type = #{type}
        </if>
    </where>
    <!-- 排序：先按sort升序，再按创建时间降序 -->
    order by sort asc, create_time desc
</select>
```

**排序逻辑说明**：
- 优先按 `sort` 升序（运营设置的排序号）
- `sort` 相同时按 `create_time` 降序（新建的排前面）

### 6. 根据类型查询（下拉框数据源）

```java
// Controller
@GetMapping("/list")
public Result<List<Category>> list(Integer type) {
    List<Category> list = categoryService.list(type);
    return Result.success(list);
}
```

```xml
<!-- 只返回启用状态的分类 -->
<select id="list" resultType="Category">
    select * from category
    where status = 1
    <if test="type != null">
        and type = #{type}
    </if>
    order by sort asc, create_time desc
</select>
```

**使用场景**：
- 新增菜品时，下拉框显示所有"菜品分类"（type=1）
- 新增套餐时，下拉框显示所有"套餐分类"（type=2）
- 只返回启用状态的分类，禁用的不展示

---

## 四、分类状态与用户端的关系

1. **禁用分类对用户端的影响**
   - 分类状态为禁用(0)时，用户端APP不展示该分类
   - 该分类下的菜品/套餐也不会展示给用户
   - 适用场景：季节性菜品分类临时下架

2. **启用/禁用的业务价值**
   - 运营可以根据季节、活动灵活调整分类展示
   - 不需要删除数据，保留历史记录
   - 随时可以恢复启用

3. **与员工模块的区别**
   | 对比项 | 员工状态 | 分类状态 |
   |--------|---------|---------|
   | 影响范围 | 后台登录权限 | 用户端展示 |
   | 禁用后 | 不能登录系统 | 用户看不到该分类 |
   | 数据关联 | 无直接关联 | 关联菜品和套餐 |

---

## 五、典型踩坑 & 反思（精简版）

### 1. 删除分类时没有校验关联数据
- **根因**：直接执行DELETE，没有先检查dish表和setmeal表
- **后果**：分类删除后，关联的菜品category_id指向不存在的分类
- **收获**：删除操作前必须做关联校验，这是数据完整性的基本要求

### 2. 新增分类默认启用导致空分类展示
- **根因**：新增时默认status=1（启用）
- **后果**：用户端看到一个空的分类，没有任何菜品
- **收获**：新增分类应该默认禁用，配置完内容后再启用

### 3. 分页查询排序不生效
- **根因**：ORDER BY写在了`<where>`标签内部
- **后果**：SQL语法错误或排序逻辑被忽略
- **收获**：ORDER BY必须写在`<where>`标签外部

### 4. 类型查询接口返回了禁用分类
- **根因**：list接口没有加`status=1`条件
- **后果**：新增菜品时下拉框出现禁用的分类
- **收获**：对外提供的数据接口要考虑状态过滤

---

## 六、面试话术模板（直接照着背）

> **问：你们分类管理模块是怎么做的？**

> 分类模块是菜品和套餐管理的基础，主要负责菜品分类和套餐分类的增删改查。整体设计上有几个要点：
>
> **首先是数据建模**，分类表里有一个 `type` 字段区分菜品分类和套餐分类，复用同一张表。还有一个 `sort` 字段支持自定义排序，运营可以控制前端展示顺序。`status` 字段控制分类是否在用户端展示。
>
> **新增分类这块**，我设计为默认禁用状态。原因是新分类通常还没配置菜品，如果直接启用，用户会看到一个空分类。管理员配置完内容后再手动启用。
>
> **删除分类是这个模块的核心难点**。因为分类和菜品、套餐是一对多关系，如果直接删除会导致数据不完整。所以我在删除前加了两层校验：先查dish表有没有关联菜品，再查setmeal表有没有关联套餐。如果有关联数据，就抛出业务异常，返回明确的错误信息告诉用户"该分类下有菜品/套餐，不能删除"。
>
> **分页查询支持多条件组合**，可以按名称模糊搜索，也可以按类型筛选。排序是先按sort字段升序，再按创建时间降序。
>
> 另外还有一个根据类型查询的接口，用于新增菜品时的下拉框数据源。这个接口只返回启用状态的分类，禁用的不展示。

---

## 七、接口设计清单

| 功能 | 方法 | 路径 | 参数 | 返回 |
|------|------|------|------|------|
| 新增分类 | POST | `/admin/category` | `{type, name, sort}` | `{code:1}` |
| 分页查询 | GET | `/admin/category/page` | `page, pageSize, name?, type?` | `{total, records}` |
| 修改分类 | PUT | `/admin/category` | `{id, type, name, sort}` | `{code:1}` |
| 删除分类 | DELETE | `/admin/category` | `id` | `{code:1}` 或 `{code:40903}` |
| 启用/禁用 | POST | `/admin/category/status/{status}` | `status, id` | `{code:1}` |
| 按类型查询 | GET | `/admin/category/list` | `type?` | `List<Category>` |

---

## 八、错误码场景

| 场景 | 错误码 | 错误信息 |
|------|--------|---------|
| 参数校验失败 | 40000 | 分类名称不能为空 |
| 分类名称重复 | 40902 | '川菜' 已存在 |
| 分类下有菜品 | 40903 | 当前分类下有菜品，不能删除 |
| 分类下有套餐 | 40903 | 当前分类下有套餐，不能删除 |

---

## 九、这次最大的 3 个收获

1. **删除前的关联校验是数据完整性的基本要求**
   - 有外键关联的数据，必须在删除前检查
   - 用户友好的错误提示比"操作失败"重要得多

2. **状态字段的设计要考虑业务场景**
   - 新增数据默认什么状态？需要结合业务分析
   - 状态变更会影响哪些模块？要梳理清楚

3. **分页查询的排序逻辑要明确**
   - 多字段排序的优先级
   - ORDER BY的位置不能写错

---

## 十、还没完全搞明白的 2～3 个问题

1. **如果要支持分类的树形结构（父子分类），表结构怎么改？**
   - 需要加 `parent_id` 字段？
   - 查询时用递归还是嵌套集合？

2. **删除分类时，是否应该支持"级联转移"而非禁止删除？**
   - 比如删除"川菜"时，把下面的菜品转移到"其他"分类
   - 这种设计的优缺点是什么？

3. **分类排序如果要支持拖拽调整，接口怎么设计？**
   - 批量更新sort字段？
   - 还是只更新移动的那一条？

---

## 十一、相关文件索引

```
sky-server/
├── controller/admin/CategoryController.java   # REST接口（6个）
├── service/
│   ├── CategoryService.java                   # 接口
│   └── impl/CategoryServiceImpl.java          # 实现（含删除校验）
├── mapper/CategoryMapper.java                 # Mapper接口
└── resources/mapper/CategoryMapper.xml        # 动态SQL

sky-pojo/
├── dto/CategoryDTO.java                       # 新增/修改参数
├── dto/CategoryPageQueryDTO.java              # 分页查询参数
└── entity/Category.java                       # 实体类
```

---

**更新日期**: 2026-01-29  
**版本**: v1.0


