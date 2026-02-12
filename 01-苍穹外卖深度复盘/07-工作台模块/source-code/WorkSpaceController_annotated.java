package com.sky.controller.admin;

import com.sky.result.Result;
import com.sky.service.WorkspaceService;
import com.sky.vo.BusinessDataVO;
import com.sky.vo.DishOverViewVO;
import com.sky.vo.OrderOverViewVO;
import com.sky.vo.SetmealOverViewVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.time.LocalDateTime;
import java.time.LocalTime;

/**
 * 工作台Controller
 * 
 * ┌─────────────────────────────────────────────────────────────┐
 * │                     工作台功能概览                            │
 * ├─────────────────────────────────────────────────────────────┤
 * │  /businessData     → 今日数据（营业额、订单数、完成率等）      │
 * │  /overviewOrders   → 订单概览（各状态订单数量）               │
 * │  /overviewDishes   → 菜品总览（启售/停售数量）                │
 * │  /overviewSetmeals → 套餐总览（启售/停售数量）                │
 * └─────────────────────────────────────────────────────────────┘
 * 
 * 技术要点：
 * 1. 纯查询接口，无需参数校验
 * 2. 依赖Service层聚合多表数据
 * 3. 时间处理使用LocalDateTime.now().with(LocalTime.MIN/MAX)
 */
@RestController
@RequestMapping("/admin/workspace")  // 统一前缀
@Slf4j
@Api(tags = "工作台相关接口")
public class WorkSpaceController {

    @Autowired
    private WorkspaceService workspaceService;

    /**
     * 工作台今日数据查询
     * 
     * 返回数据：
     * - turnover: 营业额（今日已完成订单总金额）
     * - validOrderCount: 有效订单数（今日已完成订单数）
     * - orderCompletionRate: 订单完成率（有效订单数/总订单数）
     * - unitPrice: 平均客单价（营业额/有效订单数）
     * - newUsers: 新增用户数（今日注册用户数）
     * 
     * @return Result<BusinessDataVO>
     */
    @GetMapping("/businessData")
    @ApiOperation("工作台今日数据查询")
    public Result<BusinessDataVO> businessData(){
        // 获得当天的开始时间 00:00:00
        // LocalTime.MIN = 00:00:00
        LocalDateTime begin = LocalDateTime.now().with(LocalTime.MIN);
        
        // 获得当天的结束时间 23:59:59.999999999
        // LocalTime.MAX = 23:59:59.999999999
        LocalDateTime end = LocalDateTime.now().with(LocalTime.MAX);

        log.info("查询今日数据，时间范围：{} - {}", begin, end);
        
        BusinessDataVO businessDataVO = workspaceService.getBusinessData(begin, end);
        return Result.success(businessDataVO);
    }

    /**
     * 查询订单管理数据
     * 
     * 返回各状态订单数量：
     * - waitingOrders: 待接单（status=2）
     * - deliveredOrders: 待派送（status=3）
     * - completedOrders: 已完成（status=5）
     * - cancelledOrders: 已取消（status=6）
     * - allOrders: 全部订单
     * 
     * @return Result<OrderOverViewVO>
     */
    @GetMapping("/overviewOrders")
    @ApiOperation("查询订单管理数据")
    public Result<OrderOverViewVO> orderOverView(){
        return Result.success(workspaceService.getOrderOverView());
    }

    /**
     * 查询菜品总览
     * 
     * 返回数据：
     * - sold: 已启售数量（status=1）
     * - discontinued: 已停售数量（status=0）
     * 
     * @return Result<DishOverViewVO>
     */
    @GetMapping("/overviewDishes")
    @ApiOperation("查询菜品总览")
    public Result<DishOverViewVO> dishOverView(){
        return Result.success(workspaceService.getDishOverView());
    }

    /**
     * 查询套餐总览
     * 
     * 返回数据：
     * - sold: 已启售数量（status=1）
     * - discontinued: 已停售数量（status=0）
     * 
     * @return Result<SetmealOverViewVO>
     */
    @GetMapping("/overviewSetmeals")
    @ApiOperation("查询套餐总览")
    public Result<SetmealOverViewVO> setmealOverView(){
        return Result.success(workspaceService.getSetmealOverView());
    }
}




