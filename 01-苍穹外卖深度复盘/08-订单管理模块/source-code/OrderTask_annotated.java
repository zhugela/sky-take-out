package com.sky.task;

import com.sky.entity.Orders;
import com.sky.mapper.OrderMapper;
import com.sky.service.OrderService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;

/**
 * 订单定时任务
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 两个定时任务：
 * 1. processTimeoutOrder: 每分钟执行，处理超时未支付订单
 * 2. processDeliveryOrder: 每天凌晨1点，处理超时派送中订单
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *
 * 【Spring Scheduled 定时任务】：
 * - 需要在启动类上加 @EnableScheduling
 * - cron 表达式：秒 分 时 日 月 周
 *
 * 【与订单状态机的关系】：
 * - 超时未支付：待付款(1) → 已取消(6)
 * - 超时派送中：派送中(4) → 已完成(5)
 */
@Component
@Slf4j
public class OrderTask {

    @Autowired
    private OrderService orderService;
    @Autowired
    private OrderMapper orderMapper;

    /**
     * 【处理超时未支付订单】
     *
     * 执行频率：每分钟执行一次（cron = "0 * * * * ?"）
     * 业务规则：下单超过15分钟未支付 → 自动取消
     *
     * 【逻辑】：
     * 1. 计算15分钟前的时间点
     * 2. 查询状态为「待付款」且下单时间早于该时间点的订单
     * 3. 逐个更新为「已取消」状态
     *
     * 【⚠️ 严重BUG】：
     * - getByStatusAndOrdertimeLT 的SQL使用 = 而非 <（小于）
     *   导致几乎无法匹配到任何订单！
     *   应改为：order_time < #{orderTime}
     *
     * 【⚠️ 其他问题】：
     * - 使用 new Date() 打日志，应统一使用 LocalDateTime
     * - 逐条 update，数据量大时效率低（应批量更新）
     * - plusMinutes(-15) 可读性差，建议用 minusMinutes(15)
     */
    @Scheduled(cron = "0 * * * * ?")
    public void processTimeoutOrder() {
        log.info("处理超时订单:{}", new Date());

        // 15分钟前的时间点
        LocalDateTime time = LocalDateTime.now().plusMinutes(-15);  // ⚠️ 建议改为 .minusMinutes(15)

        // ⚠️ 查询方法名含 LT(Less Than)，但SQL用的是 =
        List<Orders> orderList = orderMapper.getByStatusAndOrdertimeLT(Orders.PENDING_PAYMENT, time);

        if (orderList != null && orderList.size() > 0) {
            orderList.forEach(order -> {
                order.setStatus(Orders.CANCELLED);
                order.setCancelReason("支付超时，自动取消");
                order.setCancelTime(LocalDateTime.now());
                orderMapper.update(order);  // ⚠️ 逐条更新，可优化为批量
            });
        }
    }

    /**
     * 【处理超时派送中订单】
     *
     * 执行频率：每天凌晨1点（cron = "0 0 1 * * ?"）
     * 业务规则：派送超过60分钟 → 自动标记为已完成
     *
     * 【设计考虑】：
     * - 凌晨1点执行，此时前一天的派送中订单理应已完成
     * - 60分钟是基于"正常配送不可能超过1小时"的假设
     *
     * 【⚠️ 同样的BUG】：SQL用 = 而非 <
     */
    @Scheduled(cron = "0 0 1 * * ?")
    public void processDeliveryOrder() {
        log.info("处理派送中订单:{}", new Date());

        LocalDateTime time = LocalDateTime.now().plusMinutes(-60);

        List<Orders> orderList = orderMapper.getByStatusAndOrdertimeLT(Orders.DELIVERY_IN_PROGRESS, time);

        if (orderList != null && orderList.size() > 0) {
            orderList.forEach(order -> {
                order.setStatus(Orders.COMPLETED);
                orderMapper.update(order);  // ⚠️ 逐条更新
            });
        }
    }
}
