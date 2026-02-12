package com.sky.service.impl;

import com.sky.constant.StatusConstant;
import com.sky.entity.Orders;
import com.sky.mapper.DishMapper;
import com.sky.mapper.OrderMapper;
import com.sky.mapper.SetmealMapper;
import com.sky.mapper.UserMapper;
import com.sky.service.WorkspaceService;
import com.sky.vo.BusinessDataVO;
import com.sky.vo.DishOverViewVO;
import com.sky.vo.OrderOverViewVO;
import com.sky.vo.SetmealOverViewVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 工作台Service实现
 * 
 * ┌─────────────────────────────────────────────────────────────┐
 * │                    数据聚合流程                               │
 * ├─────────────────────────────────────────────────────────────┤
 * │  今日数据 (getBusinessData)                                  │
 * │    ├── OrderMapper.countByMap() → 总订单数                   │
 * │    ├── OrderMapper.sumByMap()   → 营业额                     │
 * │    ├── OrderMapper.countByMap() → 有效订单数                 │
 * │    └── UserMapper.countByMap()  → 新增用户数                 │
 * ├─────────────────────────────────────────────────────────────┤
 * │  订单概览 (getOrderOverView)                                 │
 * │    └── OrderMapper.countByMap() × 5 → 各状态订单数           │
 * ├─────────────────────────────────────────────────────────────┤
 * │  菜品总览 (getDishOverView)                                  │
 * │    └── DishMapper.countByMap() × 2 → 启售/停售数             │
 * ├─────────────────────────────────────────────────────────────┤
 * │  套餐总览 (getSetmealOverView)                               │
 * │    └── SetmealMapper.countByMap() × 2 → 启售/停售数          │
 * └─────────────────────────────────────────────────────────────┘
 * 
 * 核心设计：使用Map传参 + 动态SQL实现通用的countByMap和sumByMap方法
 */
@Service
@Slf4j
public class WorkspaceServiceImpl implements WorkspaceService {

    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private DishMapper dishMapper;
    @Autowired
    private SetmealMapper setmealMapper;

    /**
     * 根据时间段统计营业数据
     * 
     * 计算公式：
     * - 营业额 = SUM(已完成订单金额)
     * - 有效订单数 = COUNT(已完成订单)
     * - 订单完成率 = 有效订单数 / 总订单数
     * - 平均客单价 = 营业额 / 有效订单数
     * - 新增用户 = COUNT(时间段内注册用户)
     * 
     * @param begin 开始时间
     * @param end 结束时间
     * @return BusinessDataVO
     */
    public BusinessDataVO getBusinessData(LocalDateTime begin, LocalDateTime end) {
        /*
         * 使用Map传参的好处：
         * 1. 灵活性高：可以传任意参数组合
         * 2. 复用性强：同一个SQL方法可以满足多种场景
         * 3. 扩展性好：新增参数无需修改方法签名
         */
        Map<String, Object> map = new HashMap<>();
        map.put("begin", begin);
        map.put("end", end);

        // 1. 查询总订单数（不限状态）
        Integer totalOrderCount = orderMapper.countByMap(map);

        // 2. 查询已完成订单的营业额
        map.put("status", Orders.COMPLETED);  // status = 5
        Double turnover = orderMapper.sumByMap(map);
        
        /*
         * 空值防御：
         * 当没有已完成订单时，SUM返回null而不是0
         * 必须处理null，否则后续计算会NPE
         */
        turnover = turnover == null ? 0.0 : turnover;

        // 3. 查询有效订单数（已完成的订单数量）
        Integer validOrderCount = orderMapper.countByMap(map);

        // 4. 计算订单完成率和平均客单价
        Double unitPrice = 0.0;
        Double orderCompletionRate = 0.0;
        
        /*
         * 除零防护：
         * 当总订单数或有效订单数为0时，避免除零异常
         */
        if (totalOrderCount != 0 && validOrderCount != 0) {
            // 订单完成率 = 有效订单数 / 总订单数
            orderCompletionRate = validOrderCount.doubleValue() / totalOrderCount;
            // 平均客单价 = 营业额 / 有效订单数
            unitPrice = turnover / validOrderCount;
        }

        // 5. 查询新增用户数（时间段内注册的用户）
        // 移除status参数，使用begin/end查询用户表
        map.remove("status");
        Integer newUsers = userMapper.countByMap(map);

        // 使用Builder模式构建VO
        return BusinessDataVO.builder()
                .turnover(turnover)
                .validOrderCount(validOrderCount)
                .orderCompletionRate(orderCompletionRate)
                .unitPrice(unitPrice)
                .newUsers(newUsers)
                .build();
    }

    /**
     * 查询订单管理数据（今日各状态订单数量）
     * 
     * 订单状态定义：
     * - 1: 待付款 (PENDING_PAYMENT)
     * - 2: 待接单 (TO_BE_CONFIRMED)
     * - 3: 已接单/待派送 (CONFIRMED)
     * - 4: 派送中 (DELIVERY_IN_PROGRESS)
     * - 5: 已完成 (COMPLETED)
     * - 6: 已取消 (CANCELLED)
     * 
     * @return OrderOverViewVO
     */
    public OrderOverViewVO getOrderOverView() {
        Map<String, Object> map = new HashMap<>();
        // 只统计今日订单，从今天0点开始
        map.put("begin", LocalDateTime.now().with(LocalTime.MIN));

        // 待接单数量（status=2）
        map.put("status", Orders.TO_BE_CONFIRMED);
        Integer waitingOrders = orderMapper.countByMap(map);

        // 待派送数量（status=3）
        map.put("status", Orders.CONFIRMED);
        Integer deliveredOrders = orderMapper.countByMap(map);

        // 已完成数量（status=5）
        map.put("status", Orders.COMPLETED);
        Integer completedOrders = orderMapper.countByMap(map);

        // 已取消数量（status=6）
        map.put("status", Orders.CANCELLED);
        Integer cancelledOrders = orderMapper.countByMap(map);

        // 全部订单（不限状态）
        map.put("status", null);
        Integer allOrders = orderMapper.countByMap(map);

        return OrderOverViewVO.builder()
                .waitingOrders(waitingOrders)
                .deliveredOrders(deliveredOrders)
                .completedOrders(completedOrders)
                .cancelledOrders(cancelledOrders)
                .allOrders(allOrders)
                .build();
    }

    /**
     * 查询菜品总览
     * 
     * 菜品状态：
     * - 0: 停售 (DISABLE)
     * - 1: 启售 (ENABLE)
     * 
     * @return DishOverViewVO
     */
    public DishOverViewVO getDishOverView() {
        Map<String, Object> map = new HashMap<>();
        
        // 已启售菜品数量
        map.put("status", StatusConstant.ENABLE);  // 1
        Integer sold = dishMapper.countByMap(map);

        // 已停售菜品数量
        map.put("status", StatusConstant.DISABLE);  // 0
        Integer discontinued = dishMapper.countByMap(map);

        return DishOverViewVO.builder()
                .sold(sold)
                .discontinued(discontinued)
                .build();
    }

    /**
     * 查询套餐总览
     * 
     * 套餐状态：
     * - 0: 停售 (DISABLE)
     * - 1: 启售 (ENABLE)
     * 
     * @return SetmealOverViewVO
     */
    public SetmealOverViewVO getSetmealOverView() {
        Map<String, Object> map = new HashMap<>();
        
        // 已启售套餐数量
        map.put("status", StatusConstant.ENABLE);  // 1
        Integer sold = setmealMapper.countByMap(map);

        // 已停售套餐数量
        map.put("status", StatusConstant.DISABLE);  // 0
        Integer discontinued = setmealMapper.countByMap(map);

        return SetmealOverViewVO.builder()
                .sold(sold)
                .discontinued(discontinued)
                .build();
    }
}




