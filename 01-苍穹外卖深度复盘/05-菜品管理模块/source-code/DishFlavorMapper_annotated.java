package com.sky.mapper;

import com.sky.entity.DishFlavor;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 🌶️ 菜品口味 Mapper
 * 
 * 【核心职责】
 * - 口味表（dish_flavor）的数据访问
 * - 与菜品表形成一对多关联
 * 
 * 【表结构】
 * dish_flavor:
 * - id：主键
 * - dish_id：菜品ID（外键）
 * - name：口味名称（如：甜度、辣度、温度）
 * - value：口味选项（JSON数组，如：["无糖","少糖","半糖"]）
 * 
 * 【与套餐关联表的区别】
 * - dish_flavor：一对多（菜品 1:N 口味）
 * - setmeal_dish：多对多（套餐 M:N 菜品）
 */
@Mapper
public interface DishFlavorMapper {
    
    /**
     * ➕ 批量插入口味数据
     * 
     * 【使用场景】
     * - 新增菜品时，同时插入口味数据
     * - 修改菜品时，删除原口味后重新插入
     * 
     * 【XML 实现】
     * <insert id="insertBatch">
     *     INSERT INTO dish_flavor (dish_id, name, value) VALUES
     *     <foreach collection="list" item="flavor" separator=",">
     *         (#{flavor.dishId}, #{flavor.name}, #{flavor.value})
     *     </foreach>
     * </insert>
     * 
     * @param flavors 口味列表
     */
    void insertBatch(List<DishFlavor> flavors);
    
    /**
     * 🗑️ 根据菜品ID删除口味数据
     * 
     * 【使用场景】
     * - 删除菜品时，级联删除口味数据
     * - 修改菜品时，先删除原口味再重新插入
     * 
     * 【为什么修改时先删后插？】
     * - 口味数据可能增加、减少、修改
     * - 先删后插比逐条比对更简单
     * - 口味数据量通常很小（5-10条），性能影响可忽略
     * 
     * @param dishId 菜品ID
     */
    @Delete("delete from dish_flavor where dish_id = #{dishId}")
    void deleteByDishId(Long dishId);
    
    /**
     * 🔍 根据菜品ID查询口味数据
     * 
     * 【使用场景】
     * - 查询菜品详情时，需要返回口味列表
     * - 用户端展示菜品时，显示口味选项
     * 
     * 【返回数据示例】
     * [
     *   { id: 1, dishId: 100, name: "甜度", value: "[\"无糖\",\"少糖\"]" },
     *   { id: 2, dishId: 100, name: "辣度", value: "[\"不辣\",\"微辣\"]" }
     * ]
     * 
     * @param id 菜品ID（注意：参数名是 id，但 SQL 中用的是 dish_id）
     * @return 口味列表
     */
    @Select("select * from dish_flavor where dish_id = #{dishId}")
    List<DishFlavor> getByDishId(Long id);
}



