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
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.HashMap;
import java.util.Map;

/**
 * 工作台Service实现
 * 
 * 缓存策略：
 * - 菜品总览/套餐总览：缓存5分钟（数据变化不频繁）
 * - 今日数据/订单概览：不缓存（实时性要求高）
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
        // 使用泛型Map，避免编译警告
        Map<String, Object> map = new HashMap<>();
        map.put("begin", begin);
        map.put("end", end);

        // 1. 查询总订单数（不限状态）
        Integer totalOrderCount = orderMapper.countByMap(map);
        // 空值防御：totalOrderCount为null时默认0
        totalOrderCount = totalOrderCount == null ? 0 : totalOrderCount;

        // 2. 查询已完成订单的营业额
        map.put("status", Orders.COMPLETED);
        Double turnover = orderMapper.sumByMap(map);
        // 空值防御：SUM返回null时默认0.0
        turnover = turnover == null ? 0.0 : turnover;

        // 3. 查询有效订单数（已完成的订单数量）
        Integer validOrderCount = orderMapper.countByMap(map);
        validOrderCount = validOrderCount == null ? 0 : validOrderCount;

        // 4. 计算订单完成率和平均客单价（防止除零）
        Double unitPrice = 0.0;
        Double orderCompletionRate = 0.0;
        
        if (totalOrderCount > 0 && validOrderCount > 0) {
            // 订单完成率 = 有效订单数 / 总订单数
            orderCompletionRate = validOrderCount.doubleValue() / totalOrderCount;
            // 保留4位小数
            orderCompletionRate = Math.round(orderCompletionRate * 10000) / 10000.0;
            
            // 平均客单价 = 营业额 / 有效订单数
            unitPrice = turnover / validOrderCount;
            // 保留2位小数
            unitPrice = Math.round(unitPrice * 100) / 100.0;
        }

        // 5. 查询新增用户数（移除status参数）
        map.remove("status");
        Integer newUsers = userMapper.countByMap(map);
        newUsers = newUsers == null ? 0 : newUsers;

        return BusinessDataVO.builder()
                .turnover(Math.round(turnover * 100) / 100.0)  // 营业额保留2位小数
                .validOrderCount(validOrderCount)
                .orderCompletionRate(orderCompletionRate)
                .unitPrice(unitPrice)
                .newUsers(newUsers)
                .build();
    }


    /**
     * 查询订单管理数据（今日各状态订单数量）
     * 
     * 订单状态：
     * - 2: 待接单 (TO_BE_CONFIRMED)
     * - 3: 已接单/待派送 (CONFIRMED)
     * - 5: 已完成 (COMPLETED)
     * - 6: 已取消 (CANCELLED)
     *
     * @return OrderOverViewVO
     */
    public OrderOverViewVO getOrderOverView() {
        // 使用泛型Map
        Map<String, Object> map = new HashMap<>();
        map.put("begin", LocalDateTime.now().with(LocalTime.MIN));

        // 待接单数量（status=2）
        map.put("status", Orders.TO_BE_CONFIRMED);
        Integer waitingOrders = orderMapper.countByMap(map);
        waitingOrders = waitingOrders == null ? 0 : waitingOrders;

        // 待派送数量（status=3）
        map.put("status", Orders.CONFIRMED);
        Integer deliveredOrders = orderMapper.countByMap(map);
        deliveredOrders = deliveredOrders == null ? 0 : deliveredOrders;

        // 已完成数量（status=5）
        map.put("status", Orders.COMPLETED);
        Integer completedOrders = orderMapper.countByMap(map);
        completedOrders = completedOrders == null ? 0 : completedOrders;

        // 已取消数量（status=6）
        map.put("status", Orders.CANCELLED);
        Integer cancelledOrders = orderMapper.countByMap(map);
        cancelledOrders = cancelledOrders == null ? 0 : cancelledOrders;

        // 全部订单（不限状态）
        map.put("status", null);
        Integer allOrders = orderMapper.countByMap(map);
        allOrders = allOrders == null ? 0 : allOrders;

        return OrderOverViewVO.builder()
                .waitingOrders(waitingOrders)
                .deliveredOrders(deliveredOrders)
                .completedOrders(completedOrders)
                .cancelledOrders(cancelledOrders)
                .allOrders(allOrders)
                .build();
    }

    /**
     * 查询菜品总览（带缓存，5分钟过期）
     * 
     * 菜品状态：
     * - 0: 停售 (DISABLE)
     * - 1: 启售 (ENABLE)
     *
     * @return DishOverViewVO
     */
    @Cacheable(cacheNames = "workspaceCache", key = "'dishOverview'")
    public DishOverViewVO getDishOverView() {
        log.info("查询菜品总览（无缓存，从数据库查询）");
        // 使用泛型Map
        Map<String, Object> map = new HashMap<>();
        
        // 已启售菜品数量
        map.put("status", StatusConstant.ENABLE);
        Integer sold = dishMapper.countByMap(map);
        sold = sold == null ? 0 : sold;

        // 已停售菜品数量
        map.put("status", StatusConstant.DISABLE);
        Integer discontinued = dishMapper.countByMap(map);
        discontinued = discontinued == null ? 0 : discontinued;

        return DishOverViewVO.builder()
                .sold(sold)
                .discontinued(discontinued)
                .build();
    }

    /**
     * 查询套餐总览（带缓存，5分钟过期）
     * 
     * 套餐状态：
     * - 0: 停售 (DISABLE)
     * - 1: 启售 (ENABLE)
     *
     * @return SetmealOverViewVO
     */
    @Cacheable(cacheNames = "workspaceCache", key = "'setmealOverview'")
    public SetmealOverViewVO getSetmealOverView() {
        log.info("查询套餐总览（无缓存，从数据库查询）");
        // 使用泛型Map
        Map<String, Object> map = new HashMap<>();
        
        // 已启售套餐数量
        map.put("status", StatusConstant.ENABLE);
        Integer sold = setmealMapper.countByMap(map);
        sold = sold == null ? 0 : sold;

        // 已停售套餐数量
        map.put("status", StatusConstant.DISABLE);
        Integer discontinued = setmealMapper.countByMap(map);
        discontinued = discontinued == null ? 0 : discontinued;

        return SetmealOverViewVO.builder()
                .sold(sold)
                .discontinued(discontinued)
                .build();
    }
}
