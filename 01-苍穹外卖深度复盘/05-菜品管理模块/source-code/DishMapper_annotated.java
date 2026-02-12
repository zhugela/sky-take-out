package com.sky.mapper;

import com.github.pagehelper.Page;
import com.sky.annotation.AutoFill;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.enumeration.OperationType;
import com.sky.vo.DishVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * 🍲 菜品 Mapper
 * 
 * 【核心职责】
 * - 菜品表（dish）的数据访问
 * - 与分类表的关联查询
 * - 与套餐菜品关联表的级联查询
 * 
 * 【AOP 自动填充】
 * - @AutoFill(INSERT)：自动填充 createTime/updateTime/createUser/updateUser
 * - @AutoFill(UPDATE)：自动填充 updateTime/updateUser
 */
@Mapper
public interface DishMapper {

    /**
     * 📊 根据分类ID查询菜品数量
     * 
     * 【使用场景】
     * - 删除分类前，校验该分类下是否有菜品
     * 
     * @param categoryId 分类ID
     * @return 菜品数量
     */
    @Select("select count(id) from dish where category_id = #{categoryId}")
    Integer countByCategoryId(Long categoryId);
    
    /**
     * 📊 根据分类ID查询在售菜品数量
     * 
     * 【使用场景】
     * - 停售分类时，需要知道有多少起售中的菜品
     * 
     * @param categoryId 分类ID
     * @return 在售菜品数量
     */
    @Select("select count(id) from dish where category_id = #{categoryId} and status = 1")
    Integer countOnSaleByCategoryId(Long categoryId);
    
    /**
     * ➕ 插入菜品数据
     * 
     * 【@AutoFill 注解】
     * - 配合 AOP 切面自动填充审计字段
     * - createTime、updateTime、createUser、updateUser
     * 
     * 【useGeneratedKeys】
     * - XML 中配置 useGeneratedKeys="true" keyProperty="id"
     * - 插入后自动回填自增主键到实体对象
     * 
     * @param dish 菜品实体
     */
    @AutoFill(value = OperationType.INSERT)
    void insert(Dish dish);
    
    /**
     * 📄 分页查询菜品
     * 
     * 【动态SQL】
     * - XML 中使用 <where> 和 <if> 实现动态条件
     * - name：模糊查询
     * - categoryId：精确匹配
     * - status：精确匹配
     * 
     * 【关联查询】
     * - LEFT JOIN category 表获取分类名称
     * - 返回 DishVO（包含 categoryName）
     * 
     * @param dishPageQueryDTO 查询条件
     * @return 分页结果
     */
    Page<DishVO> pageQuery(DishPageQueryDTO dishPageQueryDTO);
    
    /**
     * 🔍 根据ID查询菜品
     * 
     * @param id 菜品ID
     * @return 菜品实体
     */
    @Select("select * from dish where id = #{id}")
    Dish getById(Long id);
    
    /**
     * 🗑️ 根据主键删除菜品
     * 
     * 【注意】
     * - 删除前需在 Service 层校验：
     *   1. 菜品不能是起售状态
     *   2. 菜品不能被套餐关联
     * 
     * @param id 菜品ID
     */
    @Delete("delete from dish where id = #{id}")
    void deleteById(Long id);
    
    /**
     * ✏️ 动态修改菜品数据
     * 
     * 【@AutoFill 注解】
     * - 自动填充 updateTime、updateUser
     * 
     * 【动态SQL】
     * - XML 中使用 <set> 和 <if> 实现动态更新
     * - 只更新非空字段
     * 
     * @param dish 菜品实体（只需设置要更新的字段）
     */
    @AutoFill(value = OperationType.UPDATE)
    void update(Dish dish);
    
    /**
     * 📋 根据条件查询菜品列表
     * 
     * 【动态SQL】
     * - categoryId：分类筛选
     * - status：状态筛选
     * - name：名称模糊查询
     * 
     * 【使用场景】
     * - 根据分类查询起售菜品（新增套餐时选择菜品）
     * - 用户端按分类展示菜品
     * 
     * @param dish 查询条件实体
     * @return 菜品列表
     */
    List<Dish> list(Dish dish);
    
    /**
     * 🔗 根据套餐ID查询菜品
     * 
     * 【关联查询】
     * - 通过 setmeal_dish 关联表查询
     * - SQL: SELECT d.* FROM dish d 
     *        LEFT JOIN setmeal_dish sd ON d.id = sd.dish_id
     *        WHERE sd.setmeal_id = ?
     * 
     * 【使用场景】
     * - 套餐起售时，校验套餐内菜品是否都是起售状态
     * 
     * @param id 套餐ID
     * @return 套餐包含的菜品列表
     */
    List<Dish> getBySetmealId(Long id);
    
    /**
     * 📊 根据条件统计菜品数量
     * 
     * 【动态SQL】
     * - Map 中可包含多个查询条件
     * - status：状态
     * - categoryId：分类
     * 
     * 【使用场景】
     * - 工作台数据统计
     * 
     * @param map 查询条件
     * @return 菜品数量
     */
    Integer countByMap(Map map);
}



