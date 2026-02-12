# 🛒 用户端商品浏览模块深度复盘

> 用户端通过分类浏览菜品和套餐，使用 Redis 手动缓存菜品、Spring Cache 缓存套餐，实现高性能商品展示

---

## 📁 涉及文件

| 层级 | 文件 | 说明 |
|------|------|------|
| Controller | `user/CategoryController.java` | 用户端分类查询 |
| Controller | `user/DishController.java` | 用户端菜品浏览（Redis缓存） |
| Controller | `user/SetmealController.java` | 用户端套餐浏览（Spring Cache） |
| Service | `CategoryService.java` | 分类服务（复用管理端） |
| Service | `DishService.java` | 菜品服务（listWithFlavor） |
| Service | `SetmealService.java` | 套餐服务（list, getDishItemById） |
| ServiceImpl | `DishServiceImpl.java` | 菜品带口味查询实现 |
| ServiceImpl | `SetmealServiceImpl.java` | 套餐条件查询实现 |
| Mapper | `DishMapper.java` | 菜品数据库操作 |
| Mapper | `SetmealMapper.java` | 套餐数据库操作 |
| Mapper | `DishFlavorMapper.java` | 菜品口味查询 |

---

## 🔄 数据流转图

```
用户打开小程序首页
    │
    │ 1. 查询分类列表
    ▼
CategoryController.list(type)
    │ → CategoryService.list(type)
    │ → CategoryMapper 动态SQL查询
    ▼
返回分类列表（菜品分类type=1 / 套餐分类type=2）
    │
    │ 2. 用户选择某个分类
    ▼
    ┌────────────────────┬────────────────────┐
    │ 菜品分类             │ 套餐分类             │
    ▼                    ▼                    │
DishController         SetmealController     │
.list(categoryId)      .list(categoryId)     │
    │                    │                    │
    │ Redis手动缓存       │ @Cacheable注解缓存   │
    │                    │                    │
    │ key: dish_{id}     │ key: setmealCache::{id}
    │                    │                    │
    ▼                    ▼                    │
先查Redis              Spring Cache自动处理    │
    │                    │                    │
    │ 命中→直接返回        │ 命中→直接返回        │
    │ 未命中→查DB→写Redis  │ 未命中→查DB→写缓存   │
    ▼                    ▼                    │
返回 List<DishVO>      返回 List<Setmeal>     │
（含口味信息）           │                    │
                        │ 3. 用户点击某个套餐详情
                        ▼
                   SetmealController.dishList(id)
                        │
                        │ → SetmealMapper.getDishItemBySetmealId()
                        ▼
                   返回 List<DishItemVO>（套餐内含菜品）
```

---

## 🔑 核心知识点

### 1. 两种缓存方案对比

| 对比项 | Redis手动缓存（菜品） | Spring Cache（套餐） |
|--------|---------------------|---------------------|
| 使用方式 | 手动 get/set | `@Cacheable` 注解 |
| 代码量 | 较多（需手动判断） | 极少（注解即可） |
| 灵活性 | 高（可自定义过期、条件） | 中（受注解限制） |
| 缓存清除 | 手动删除 key / key pattern | `@CacheEvict` |
| key设计 | `dish_{categoryId}` | `setmealCache::{categoryId}` |
| 适用场景 | 需要精细控制 | 简单CRUD缓存 |

### 2. Redis手动缓存流程（菜品）
```java
// 1. 构造key
String key = "dish_" + categoryId;

// 2. 查缓存
List<DishVO> list = redisTemplate.opsForValue().get(key);
if (list != null && !list.isEmpty()) {
    return Result.success(list);  // 缓存命中
}

// 3. 缓存未命中 → 查数据库
list = dishService.listWithFlavor(dish);

// 4. 写入缓存
redisTemplate.opsForValue().set(key, list);
```

### 3. Spring Cache注解缓存（套餐）
```java
@Cacheable(cacheNames = "setmealCache", key = "#categoryId")
public Result<List<Setmeal>> list(Long categoryId) {
    // 方法体只在缓存未命中时执行
    // Spring自动处理缓存读取和写入
}
```

### 4. 缓存一致性保证
```
管理端操作           缓存处理
─────────────      ──────────────
新增菜品            → 清除该分类缓存 dish_{categoryId}
修改/删除/状态变更   → 清除所有菜品缓存 dish_*
新增套餐            → @CacheEvict 清除该分类
修改/删除套餐       → @CacheEvict(allEntries=true)
```

### 5. 菜品带口味查询（N+1问题）
```java
// DishServiceImpl.listWithFlavor()
List<Dish> dishList = dishMapper.list(dish);        // 1次查询
for (Dish d : dishList) {
    List<DishFlavor> flavors = dishFlavorMapper.getByDishId(d.getId());  // N次查询
    dishVO.setFlavors(flavors);
}
// 总共 1+N 次查询，可优化为2次（批量查询口味）
```

### 6. 用户端与管理端Controller复用
```
CategoryService.list(type)  ←  共用同一个Service
     ↑                ↑
admin/CategoryController  user/CategoryController
  （CRUD + 分页）         （只有list查询）
  
Bean名称区分：
@RestController("userCategoryController")  // 避免与管理端同名冲突
```

---

## 🎤 面试话术

### Q: 为什么菜品用Redis手动缓存，套餐用Spring Cache？
**A**: 这是项目中**有意设计的对比学习**：
- **菜品用Redis手动缓存**：需要更精细的控制，比如按分类ID构造key、修改时只清除对应分类的缓存
- **套餐用Spring Cache**：代码更简洁，一个 `@Cacheable` 注解就搞定，适合标准的CRUD缓存场景

实际项目中选择哪种取决于**业务复杂度**：简单场景用 Spring Cache，需要精细控制过期时间、条件缓存的场景用 Redis 手动管理。

### Q: 缓存一致性是怎么保证的？
**A**: 使用**更新时删除缓存**策略（Cache-Aside Pattern）：
1. 管理端**新增**菜品/套餐 → 只清除对应分类的缓存
2. 管理端**修改/删除/状态变更** → 清除所有缓存（因为可能涉及分类变更）
3. 用户端请求时，缓存未命中则查数据库并重新写入缓存

### Q: 菜品的N+1查询问题怎么解决？
**A**: 当前实现中 `listWithFlavor` 存在 N+1 问题：先查菜品列表(1次)，再逐个查口味(N次)。优化方案是：
1. 先批量收集所有 dishId
2. 用 `WHERE dish_id IN (...)` 一次查出所有口味
3. 用 Map 按 dishId 分组，然后设置到对应的 DishVO

### Q: 用户端和管理端的Controller为什么要分开？
**A**: 三个原因：
1. **职责不同**：管理端有CRUD，用户端只有查询
2. **权限不同**：管理端需要管理员Token，用户端需要用户Token
3. **路径不同**：`/admin/category` vs `/user/category`，经过不同的拦截器

---

## 📡 API设计

### GET /user/category/list - 查询分类
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| type | Integer | 否 | 1菜品分类 2套餐分类，不传查全部 |

### GET /user/dish/list - 查询菜品（带口味）
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| categoryId | Long | 是 | 分类id |

### GET /user/setmeal/list - 查询套餐
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| categoryId | Long | 是 | 分类id |

### GET /user/setmeal/dish/{id} - 查询套餐内菜品
| 参数 | 类型 | 必填 | 说明 |
|------|------|------|------|
| id | Long | 是 | 套餐id（路径参数） |

