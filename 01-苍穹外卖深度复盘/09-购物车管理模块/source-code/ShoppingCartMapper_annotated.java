package com.sky.mapper;

import com.sky.entity.ShoppingCart;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Update;
import java.util.List;

/**
 * 购物车Mapper
 *
 * 【设计特点】
 * 1. 简单SQL用注解（@Select/@Insert/@Update/@Delete）
 * 2. 复杂动态SQL放XML（list、insertBatch）
 * 3. 无独立的getById方法，通过list条件查询代替
 *
 * 【SQL分布】
 * - 注解SQL：updateNumberById、insert、deleteByUserId、deleteById
 * - XML SQL：list（动态WHERE条件）、insertBatch（批量插入）
 */
@Mapper
public interface ShoppingCartMapper {

    /**
     * 条件查询
     *
     * 【XML实现】ShoppingCartMapper.xml
     * 核心SQL: SELECT * FROM shopping_cart WHERE user_id=? AND dish_id=? AND ...
     *
     * 【关键修复】dishFlavor为null时使用 IS NULL 而不是 = null
     * 解决同一菜品不同口味被错误合并的BUG
     *
     * @param shoppingCart 查询条件（userId/dishId/setmealId/dishFlavor）
     * @return 匹配的购物车列表
     */
    List<ShoppingCart> list(ShoppingCart shoppingCart);

    /**
     * 更新商品数量
     *
     * 【场景】购物车商品数量+1或-1时调用
     * 只更新number字段，通过id精准定位
     *
     * @param shoppingCart 必须包含id和number
     */
    @Update("update shopping_cart set number = #{number} where id = #{id}")
    void updateNumberById(ShoppingCart shoppingCart);

    /**
     * 插入购物车数据（单条）
     *
     * 【场景】购物车中不存在该商品时，新增一条记录
     * 【注意】没有使用useGeneratedKeys回填主键（购物车不需要）
     *
     * @param shoppingCart 购物车实体
     */
    @Insert("insert into shopping_cart (name, user_id, dish_id, setmeal_id, dish_flavor, number, amount, image, create_time) " +
            " values (#{name},#{userId},#{dishId},#{setmealId},#{dishFlavor},#{number},#{amount},#{image},#{createTime})")
    void insert(ShoppingCart shoppingCart);

    /**
     * 根据用户id删除购物车数据
     *
     * 【场景1】清空购物车（cleanShoppingCart）
     * 【场景2】下单成功后自动清空（submitOrder）
     *
     * @param userId 用户ID
     */
    @Delete("delete from shopping_cart where user_id = #{userId}")
    void deleteByUserId(Long userId);

    /**
     * 根据id删除购物车中的一条记录
     *
     * 【场景】减少商品数量至0时，删除该条记录
     *
     * @param id 购物车记录ID
     */
    @Delete("delete from shopping_cart where id = #{id}")
    void deleteById(Long id);

    /**
     * 批量插入购物车数据
     *
     * 【XML实现】ShoppingCartMapper.xml
     * 使用 <foreach> 标签拼接VALUES
     * 【场景】"再来一单"功能，将历史订单的商品批量添加到购物车
     *
     * @param shoppingCartList 购物车列表
     */
    void insertBatch(List<ShoppingCart> shoppingCartList);
}
