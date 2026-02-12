/**
 * ============================================================
 * 文件: CategoryServiceImpl.java
 * 模块: 分类管理业务逻辑
 * 路径: sky-server/src/main/java/com/sky/service/impl/
 * ============================================================
 * 
 * 【核心亮点】
 * 删除前的关联校验：检查菜品表和套餐表是否有关联数据
 * 
 * 【依赖关系】
 * CategoryService → DishMapper (查询菜品数量)
 *                 → SetmealMapper (查询套餐数量)
 *                 → CategoryMapper (CRUD操作)
 */
package com.sky.service.impl;

import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.constant.MessageConstant;
import com.sky.constant.StatusConstant;
import com.sky.context.BaseContext;
import com.sky.dto.CategoryDTO;
import com.sky.dto.CategoryPageQueryDTO;
import com.sky.entity.Category;
import com.sky.exception.DeletionNotAllowedException;
import com.sky.mapper.CategoryMapper;
import com.sky.mapper.DishMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.result.PageResult;
import com.sky.service.CategoryService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
@Slf4j
public class CategoryServiceImpl implements CategoryService {

    @Autowired
    private CategoryMapper categoryMapper;
    
    @Autowired
    private DishMapper dishMapper;      // 用于删除前校验
    
    @Autowired
    private SetmealMapper setmealMapper; // 用于删除前校验

    // ==================== 新增分类 ====================
    
    /**
     * 新增分类
     * 
     * 【业务逻辑】
     * 1. DTO → Entity
     * 2. 设置默认状态为禁用（重要！）
     * 3. 设置审计字段
     * 4. 插入数据库
     */
    public void save(CategoryDTO categoryDTO) {
        Category category = new Category();
        BeanUtils.copyProperties(categoryDTO, category);

        // ========== 重点：默认状态为禁用 ==========
        // 为什么？
        // 1. 新分类通常还没配置菜品，启用会让用户看到空分类
        // 2. 管理员配置完内容后再手动启用
        // 3. 这是一种"安全发布"的设计思想
        category.setStatus(StatusConstant.DISABLE);  // 0=禁用

        // 审计字段
        category.setCreateTime(LocalDateTime.now());
        category.setUpdateTime(LocalDateTime.now());
        category.setCreateUser(BaseContext.getCurrentId());
        category.setUpdateUser(BaseContext.getCurrentId());

        categoryMapper.insert(category);
    }

    // ==================== 分页查询 ====================
    
    /**
     * 分页查询
     * 
     * 【与员工分页的区别】
     * - 支持按type筛选（菜品分类/套餐分类）
     * - 排序规则：先按sort升序，再按create_time降序
     */
    public PageResult pageQuery(CategoryPageQueryDTO categoryPageQueryDTO) {
        PageHelper.startPage(
            categoryPageQueryDTO.getPage(),
            categoryPageQueryDTO.getPageSize()
        );
        
        // 动态SQL支持多条件：name模糊 + type精确
        Page<Category> page = categoryMapper.pageQuery(categoryPageQueryDTO);
        
        return new PageResult(page.getTotal(), page.getResult());
    }

    // ==================== 删除分类（核心亮点）====================
    
    /**
     * 删除分类
     * 
     * 【核心逻辑 - 删除前校验】
     * 
     * ┌────────────────────────────────────────┐
     * │            删除分类流程                 │
     * ├────────────────────────────────────────┤
     * │  1. 查询dish表中category_id=当前id的数量 │
     * │     ↓                                  │
     * │  count > 0 → 抛异常"分类下有菜品"       │
     * │     ↓                                  │
     * │  2. 查询setmeal表中category_id=当前id   │
     * │     ↓                                  │
     * │  count > 0 → 抛异常"分类下有套餐"       │
     * │     ↓                                  │
     * │  3. 都没有 → 执行删除                   │
     * └────────────────────────────────────────┘
     * 
     * 【设计思想】
     * - 数据完整性：避免孤儿数据
     * - 用户友好：明确告知原因
     * - 业务约束：先处理关联数据
     */
    public void deleteById(Long id) {
        
        // ========== 第1步：检查分类下是否有菜品 ==========
        Integer dishCount = dishMapper.countByCategoryId(id);
        // SQL: SELECT COUNT(*) FROM dish WHERE category_id = #{categoryId}
        
        if (dishCount > 0) {
            // 有关联菜品，不允许删除
            throw new DeletionNotAllowedException(MessageConstant.CATEGORY_BE_RELATED_BY_DISH);
            // MessageConstant.CATEGORY_BE_RELATED_BY_DISH = "当前分类下有菜品，不能删除"
            // GlobalExceptionHandler捕获后返回：
            // {"code": 40903, "msg": "当前分类下有菜品，不能删除"}
        }

        // ========== 第2步：检查分类下是否有套餐 ==========
        Integer setmealCount = setmealMapper.countByCategoryId(id);
        // SQL: SELECT COUNT(*) FROM setmeal WHERE category_id = #{categoryId}
        
        if (setmealCount > 0) {
            throw new DeletionNotAllowedException(MessageConstant.CATEGORY_BE_RELATED_BY_SETMEAL);
            // "当前分类下有套餐，不能删除"
        }

        // ========== 第3步：没有关联数据，执行删除 ==========
        categoryMapper.deleteById(id);
        // SQL: DELETE FROM category WHERE id = #{id}
    }

    // ==================== 修改分类 ====================
    
    /**
     * 修改分类
     * 
     * 【与员工修改的区别】
     * - 员工修改不能改username（登录账号）
     * - 分类修改可以改name（分类名称）
     */
    public void update(CategoryDTO categoryDTO) {
        Category category = new Category();
        BeanUtils.copyProperties(categoryDTO, category);

        // 只更新修改相关的审计字段
        category.setUpdateTime(LocalDateTime.now());
        category.setUpdateUser(BaseContext.getCurrentId());

        categoryMapper.update(category);
        // 动态SQL：只更新非null字段
    }

    // ==================== 启用/禁用分类 ====================
    
    /**
     * 启用/禁用分类
     * 
     * 【业务影响】
     * - status=0：用户端不展示该分类及其下的菜品/套餐
     * - status=1：用户端正常展示
     * 
     * 【复用update方法】
     * 通过Builder模式只设置需要更新的字段
     */
    public void startOrStop(Integer status, Long id) {
        Category category = Category.builder()
                .id(id)
                .status(status)
                .updateTime(LocalDateTime.now())
                .updateUser(BaseContext.getCurrentId())
                .build();
        
        categoryMapper.update(category);
        // 动态SQL只更新：status, update_time, update_user
    }

    // ==================== 按类型查询 ====================
    
    /**
     * 根据类型查询分类
     * 
     * 【使用场景】
     * - 新增菜品 → list(1) → 返回所有菜品分类
     * - 新增套餐 → list(2) → 返回所有套餐分类
     * - 不传type → list(null) → 返回所有分类
     * 
     * 【注意】
     * 只返回status=1（启用）的分类
     */
    public List<Category> list(Integer type) {
        return categoryMapper.list(type);
        // SQL: SELECT * FROM category WHERE status = 1 AND type = #{type}
    }
}

/**
 * ============================================================
 * 【扩展思考】删除策略的几种方案
 * ============================================================
 * 
 * 方案1：禁止删除（当前实现）
 * - 有关联数据时抛异常
 * - 优点：最安全，数据完整性有保障
 * - 缺点：用户需要手动处理关联数据
 * 
 * 方案2：级联删除
 * - 删除分类时同时删除关联的菜品/套餐
 * - 优点：操作简单
 * - 缺点：容易误删，数据丢失不可恢复
 * - 不推荐用于生产环境
 * 
 * 方案3：级联转移
 * - 删除分类时把关联数据转移到"默认分类"
 * - 优点：数据不丢失
 * - 缺点：需要维护一个"默认分类"
 * 
 * 方案4：软删除
 * - 不真正删除，只标记deleted=1
 * - 优点：可恢复
 * - 缺点：需要所有查询都加where deleted=0
 */


