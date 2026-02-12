/**
 * ============================================================
 * 文件: CategoryMapper.java + CategoryMapper.xml
 * 模块: 分类数据访问层
 * 路径: sky-server/src/main/java/com/sky/mapper/
 *       sky-server/src/main/resources/mapper/
 * ============================================================
 * 
 * 【SQL类型】
 * - 简单SQL：用注解（@Insert, @Delete, @Select）
 * - 复杂SQL：用XML（动态条件查询、动态更新）
 */
package com.sky.mapper;

import com.github.pagehelper.Page;
import com.sky.annotation.AutoFill;
import com.sky.dto.CategoryPageQueryDTO;
import com.sky.entity.Category;
import com.sky.enumeration.OperationType;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

import java.util.List;

@Mapper
public interface CategoryMapper {

    /**
     * 插入分类数据
     * 
     * @AutoFill 触发AOP自动填充审计字段
     * 实际上Service里已经手动设置了，这里的注解是双重保险
     */
    @Insert("insert into category" +
            "(type, name, sort, status, create_time, update_time, create_user, update_user) " +
            "VALUES " +
            "(#{type}, #{name}, #{sort}, #{status}, #{createTime}, #{updateTime}, #{createUser}, #{updateUser})")
    @AutoFill(value = OperationType.INSERT)
    void insert(Category category);

    /**
     * 分页查询（XML实现）
     * 
     * 支持多条件动态查询：
     * - name: 模糊匹配
     * - type: 精确匹配
     */
    Page<Category> pageQuery(CategoryPageQueryDTO categoryPageQueryDTO);

    /**
     * 根据id删除分类
     * 
     * 【注意】
     * 调用前Service层已做关联校验
     * 这里是物理删除，不是软删除
     */
    @Delete("delete from category where id = #{id}")
    void deleteById(Long id);

    /**
     * 修改分类（XML实现）
     * 
     * 动态更新：只更新非null字段
     * 复用于：修改分类信息、启用/禁用
     */
    @AutoFill(value = OperationType.UPDATE)
    void update(Category category);

    /**
     * 根据类型查询分类（XML实现）
     * 
     * 用于下拉框数据源
     * 只返回status=1的分类
     */
    List<Category> list(Integer type);
}

/**
 * ============================================================
 * 【XML文件】CategoryMapper.xml
 * ============================================================
 * 
 * <?xml version="1.0" encoding="UTF-8" ?>
 * <!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
 *         "http://mybatis.org/dtd/mybatis-3-mapper.dtd" >
 * <mapper namespace="com.sky.mapper.CategoryMapper">
 *
 *     <!-- 分页查询：多条件动态SQL -->
 *     <select id="pageQuery" resultType="com.sky.entity.Category">
 *         select * from category
 *         <where>
 *             <!-- 按名称模糊查询 -->
 *             <if test="name != null and name != ''">
 *                 and name like concat('%',#{name},'%')
 *             </if>
 *             <!-- 按类型精确查询 -->
 *             <if test="type != null">
 *                 and type = #{type}
 *             </if>
 *         </where>
 *         <!-- 排序：先按sort升序，再按创建时间降序 -->
 *         order by sort asc, create_time desc
 *     </select>
 *
 *     <!-- 动态更新 -->
 *     <update id="update" parameterType="Category">
 *         update category
 *         <set>
 *             <if test="type != null">type = #{type},</if>
 *             <if test="name != null">name = #{name},</if>
 *             <if test="sort != null">sort = #{sort},</if>
 *             <if test="status != null">status = #{status},</if>
 *             <if test="updateTime != null">update_time = #{updateTime},</if>
 *             <if test="updateUser != null">update_user = #{updateUser}</if>
 *         </set>
 *         where id = #{id}
 *     </update>
 *
 *     <!-- 按类型查询（下拉框数据源）-->
 *     <select id="list" resultType="Category">
 *         select * from category
 *         where status = 1  <!-- 只返回启用的分类 -->
 *         <if test="type != null">
 *             and type = #{type}
 *         </if>
 *         order by sort asc, create_time desc
 *     </select>
 *
 * </mapper>
 *
 * ============================================================
 * 【分页查询的排序逻辑】
 * ============================================================
 * 
 * ORDER BY sort ASC, create_time DESC
 * 
 * 含义：
 * 1. 优先按 sort 升序（值越小越靠前）
 * 2. sort 相同时，按 create_time 降序（新建的靠前）
 * 
 * 示例数据排序结果：
 * | id | name | sort | create_time |
 * |----|------|------|-------------|
 * | 3  | 川菜 | 1    | 2024-01-03  |  ← sort=1最小，排第一
 * | 1  | 粤菜 | 2    | 2024-01-01  |  ← sort=2，排第二
 * | 4  | 湘菜 | 2    | 2024-01-04  |  ← sort=2相同，但更新，排第三？不对！
 * | 2  | 鲁菜 | 3    | 2024-01-02  |  ← sort=3，排最后
 * 
 * 注意：上面id=4的create_time更晚，应该排在id=1前面
 * 正确结果：
 * 3(sort=1) → 4(sort=2,新) → 1(sort=2,旧) → 2(sort=3)
 * 
 * ============================================================
 * 【list接口只返回启用分类的原因】
 * ============================================================
 * 
 * 使用场景：新增菜品时的分类下拉框
 * 
 * 如果返回禁用分类会怎样？
 * 1. 管理员看到下拉框有"川菜(禁用)"
 * 2. 管理员可能选择它创建菜品
 * 3. 但用户端看不到这个分类，也看不到这道菜
 * 4. 导致数据配置混乱
 * 
 * 所以：下拉框只展示启用的分类
 */


