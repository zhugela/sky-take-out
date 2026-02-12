package com.sky.mapper;

import com.github.pagehelper.Page;
import com.sky.dto.GoodsSalesDTO;
import com.sky.dto.OrdersPageQueryDTO;
import com.sky.entity.Orders;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 订单Mapper接口
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 操作表：orders
 * SQL方式：注解SQL + XML动态SQL 混用
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *
 * 方法总览：
 * ┌────────────────────────────┬────────────┬──────────────┐
 * │ 方法                       │ SQL方式     │ 用途          │
 * ├────────────────────────────┼────────────┼──────────────┤
 * │ insert                     │ XML        │ 插入订单       │
 * │ update                     │ XML动态SQL  │ 更新订单       │
 * │ pageQuery                  │ XML动态SQL  │ 分页查询       │
 * │ getByNumber                │ 注解SQL     │ 按订单号查询   │
 * │ getByNumberAndUserId       │ 注解SQL     │ 按订单号+用户  │
 * │ getById                    │ 注解SQL     │ 按ID查询       │
 * │ countStatus                │ 注解SQL     │ 按状态统计     │
 * │ getByStatusAndOrdertimeLT  │ 注解SQL     │ 定时任务用     │
 * │ sumByMap                   │ XML动态SQL  │ 营业额统计     │
 * │ countByMap                 │ XML动态SQL  │ 订单数统计     │
 * │ getSalesTop10              │ XML        │ 销量排名       │
 * └────────────────────────────┴────────────┴──────────────┘
 */
@Mapper
public interface OrderMapper {

    /**
     * 插入订单数据
     *
     * XML中使用 useGeneratedKeys="true" keyProperty="id"
     * 插入后自动回填 order.id，供后续插入订单明细时使用
     */
    void insert(Orders order);

    /**
     * 根据订单号查询订单
     * 用于支付场景：通过订单号定位订单
     */
    @Select("select * from orders where number = #{orderNumber}")
    Orders getByNumber(String orderNumber);

    /**
     * 修改订单信息（动态SQL）
     *
     * XML中使用 <set> + <if> 动态更新字段
     * 只更新非null的字段，非常灵活
     * 
     * 被多个场景复用：
     * - 支付成功更新状态
     * - 取消订单
     * - 拒单
     * - 派送
     * - 完成
     * - 定时任务超时取消
     */
    void update(Orders orders);

    /**
     * 根据订单号和用户ID查询订单
     * 用于支付回调场景
     *
     * 【⚠️ 问题】：在微信支付回调中，userId来自ThreadLocal，
     * 但回调请求不经过JWT拦截器，ThreadLocal中可能没有userId
     */
    @Select("select * from orders where number = #{orderNumber} and user_id= #{userId}")
    Orders getByNumberAndUserId(String orderNumber, Long userId);

    /**
     * 分页条件查询并按下单时间降序排序
     *
     * XML中支持的动态条件：
     * - number: 订单号模糊查询（LIKE）
     * - phone: 手机号模糊查询（LIKE）
     * - userId: 精确匹配（用户端数据隔离）
     * - status: 精确匹配
     * - beginTime / endTime: 时间范围
     */
    Page<Orders> pageQuery(OrdersPageQueryDTO ordersPageQueryDTO);

    /**
     * 根据ID查询订单
     */
    @Select("select * from orders where id =#{id}")
    Orders getById(Long id);

    /**
     * 根据状态统计订单数量
     * 用于管理端订单状态Tab角标
     */
    @Select("select count(id) from orders where status = #{status}")
    Integer countStatus(Integer status);

    /**
     * 根据订单状态和下单时间查询订单
     * 用于定时任务：查找超时未支付/超时派送中的订单
     *
     * 【⚠️ 严重BUG】：SQL条件是 order_time = #{orderTime}
     * 应该是 order_time < #{orderTime}（小于某个时间点的才算超时）
     * 当前用等号几乎查不到任何数据！
     */
    @Select("select * from orders where status = #{status} and order_time = #{orderTime}")
    List<Orders> getByStatusAndOrdertimeLT(Integer status, LocalDateTime orderTime);

    /**
     * 根据动态条件统计营业额（SUM）
     * XML动态SQL，参数通过Map传递
     */
    Double sumByMap(Map<String, Object> map);

    /**
     * 根据动态条件统计订单数量（COUNT）
     * XML动态SQL，参数通过Map传递
     */
    Integer countByMap(Map<String, Object> map);

    /**
     * 查询商品销量排名TOP10
     * 关联 order_detail 和 orders 表
     * 只统计已完成订单(status=5)的商品
     */
    List<GoodsSalesDTO> getSalesTop10(LocalDateTime begin, LocalDateTime end);

    // ==================== 以下为报表模块优化新增 ====================

    /**
     * 按日期分组统计营业额（GROUP BY优化）
     */
    List<Map<String, Object>> sumByDateRange(Map<String, Object> map);

    /**
     * 按日期分组统计订单数量（GROUP BY优化）
     */
    List<Map<String, Object>> countByDateRange(Map<String, Object> map);
}
