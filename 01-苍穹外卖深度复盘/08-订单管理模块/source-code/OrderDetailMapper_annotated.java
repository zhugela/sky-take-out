package com.sky.mapper;

import com.sky.entity.OrderDetail;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 订单明细Mapper接口
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 操作表：order_detail
 * 与 orders 表的关系：一对多（一个订单 → 多条明细）
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *
 * 方法总览：
 * ┌───────────────┬────────────┬────────────────────────┐
 * │ 方法           │ SQL方式     │ 用途                    │
 * ├───────────────┼────────────┼────────────────────────┤
 * │ insertBatch   │ XML        │ 批量插入（下单时）        │
 * │ getByOrderId  │ 注解SQL     │ 按订单ID查询明细        │
 * └───────────────┴────────────┴────────────────────────┘
 *
 * order_detail 表字段：
 * - id: 主键
 * - name: 商品名称（冗余存储，避免JOIN查询）
 * - order_id: 关联的订单ID
 * - dish_id: 菜品ID（与 setmeal_id 互斥）
 * - setmeal_id: 套餐ID（与 dish_id 互斥）
 * - dish_flavor: 口味（仅菜品有）
 * - number: 数量
 * - amount: 金额（单品金额，非总额）
 * - image: 图片路径（冗余存储）
 *
 * 【设计思想】：
 * - 明细表冗余存储了商品名称、图片等信息
 * - 即使菜品/套餐被删除或修改，历史订单展示不受影响
 * - 这是「快照」设计模式的体现
 */
@Mapper
public interface OrderDetailMapper {

    /**
     * 批量插入订单明细数据
     *
     * XML使用 <foreach> 实现批量插入：
     * INSERT INTO order_detail (name, order_id, ...) VALUES (...), (...), (...)
     *
     * 比逐条插入效率高很多（一次网络往返 vs N次）
     */
    void insertBatch(List<OrderDetail> orderDetails);

    /**
     * 根据订单ID查询订单明细列表
     *
     * 使用场景：
     * - 查看订单详情
     * - 历史订单列表中展示每个订单的菜品
     * - 管理端拼接订单菜品字符串
     * - 再来一单（将明细转为购物车）
     */
    @Select("select * from order_detail where order_id = #{orderId}")
    List<OrderDetail> getByOrderId(Long orderId);
}
