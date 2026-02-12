package com.sky.controller.admin;

import com.sky.dto.OrdersCancelDTO;
import com.sky.dto.OrdersPageQueryDTO;
import com.sky.dto.OrdersRejectionDTO;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.OrderService;
import com.sky.vo.OrderStatisticsVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 【管理端】订单管理控制器
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 核心职责：管理员对订单的搜索、状态流转操作
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *
 * 接口汇总（6个）：
 * ┌─────────────┬────────┬──────────────────────────────┐
 * │ 功能         │ 方法   │ 路径                          │
 * ├─────────────┼────────┼──────────────────────────────┤
 * │ 订单搜索     │ GET    │ /admin/order/conditionSearch  │
 * │ 状态统计     │ GET    │ /admin/order/statistics       │
 * │ 拒单         │ PUT    │ /admin/order/rejection        │
 * │ 取消订单     │ PUT    │ /admin/order/cancel           │
 * │ 派送订单     │ PUT    │ /admin/order/delivery/{id}    │
 * │ 完成订单     │ PUT    │ /admin/order/complete/{id}    │
 * └─────────────┴────────┴──────────────────────────────┘
 *
 * 【注意】：
 * - Bean名称指定为 "adminOrderController"，避免和 user 端的 OrderController 冲突
 * - 缺少「接单/确认订单」接口（状态2→3），这是一个功能缺失
 *
 * 【订单状态机】：
 * 管理端可执行的状态转换：
 *   待接单(2) → 拒单 → 已取消(6)
 *   待接单(2) → 接单 → 已接单(3)  ← 当前缺失此接口！
 *   已接单(3) → 派送 → 派送中(4)
 *   派送中(4) → 完成 → 已完成(5)
 *   任意状态  → 取消 → 已取消(6)
 */
@RestController("adminOrderController")  // 指定Bean名称，解决同名Controller冲突
@RequestMapping("/admin/order")
@Slf4j
@Api(tags = "订单管理接口")
public class OrderController {

    @Autowired
    private OrderService orderService;

    /**
     * 【订单搜索】 - 管理端条件分页查询
     *
     * 支持的搜索条件（通过 OrdersPageQueryDTO）：
     * - number: 订单号（模糊匹配）
     * - phone: 手机号（模糊匹配）
     * - status: 订单状态（精确匹配）
     * - beginTime / endTime: 下单时间范围
     * - page / pageSize: 分页参数
     *
     * 【设计要点】：
     * - 使用 GET + Query参数，而非 POST + Body，符合RESTful查询语义
     * - DTO参数通过 Spring MVC 自动绑定（不需要 @RequestBody）
     * - 返回的 OrderVO 包含订单菜品信息字符串（如 "宫保鸡丁*3;鱼香肉丝*1;"）
     */
    @GetMapping("/conditionSearch")
    @ApiOperation("订单搜索")
    public Result<PageResult> conditionSearch(OrdersPageQueryDTO ordersPageQueryDTO) {
        PageResult pageResult = orderService.conditionSearch(ordersPageQueryDTO);
        return Result.success(pageResult);
    }

    /**
     * 【订单状态统计】 - 查询各状态订单数量
     *
     * 返回三个关键数量：
     * - toBeConfirmed: 待接单数量（status=2）
     * - confirmed: 待派送/已接单数量（status=3）
     * - deliveryInProgress: 派送中数量（status=4）
     *
     * 【使用场景】：管理端首页/订单列表页的状态Tab角标显示
     */
    @GetMapping("/statistics")
    @ApiOperation("各个状态的订单数量统计")
    public Result<OrderStatisticsVO> statistics() {
        OrderStatisticsVO orderStatisticsVO = orderService.statistics();
        return Result.success(orderStatisticsVO);
    }

    /**
     * 【拒单】 - 拒绝接单（仅限待接单状态）
     *
     * 业务规则：
     * 1. 只有状态为「待接单(2)」的订单才能拒单
     * 2. 如果用户已支付，需要调用微信退款接口
     * 3. 拒单后订单状态变为「已取消(6)」
     *
     * @param ordersRejectionDTO 包含 id 和 rejectionReason
     */
    @PutMapping("/rejection")
    @ApiOperation("拒单")
    public Result rejection(@RequestBody OrdersRejectionDTO ordersRejectionDTO) throws Exception {
        orderService.rejection(ordersRejectionDTO);
        return Result.success();
    }

    /**
     * 【管理员取消订单】 - 任意状态可取消
     *
     * 与用户取消不同：
     * - 用户取消：只能在待付款(1)和待接单(2)状态取消
     * - 管理员取消：任意状态都可以取消（权限更大）
     *
     * 业务规则：
     * 1. 如果用户已支付，需要退款
     * 2. 取消后状态变为「已取消(6)」
     *
     * @param ordersCancelDTO 包含 id 和 cancelReason
     */
    @PutMapping("/cancel")
    @ApiOperation("取消订单")
    public Result cancel(@RequestBody OrdersCancelDTO ordersCancelDTO) throws Exception {
        orderService.cancel(ordersCancelDTO);
        return Result.success();
    }

    /**
     * 【派送订单】 - 从已接单到派送中
     *
     * 状态转换：已接单(3) → 派送中(4)
     * 前置条件：订单必须存在且状态为「已接单(3)」
     *
     * @param id 订单ID（路径参数）
     */
    @PutMapping("/delivery/{id}")
    @ApiOperation("派送订单")
    public Result delivery(@PathVariable("id") Long id) {
        orderService.delivery(id);
        return Result.success();
    }

    /**
     * 【完成订单】 - 从派送中到已完成
     *
     * 状态转换：派送中(4) → 已完成(5)
     * 前置条件：订单必须存在且状态为「派送中(4)」
     * 副作用：记录送达时间 deliveryTime
     *
     * @param id 订单ID（路径参数）
     */
    @PutMapping("/complete/{id}")
    @ApiOperation("完成订单")
    public Result complete(@PathVariable("id") Long id) {
        orderService.complete(id);
        return Result.success();
    }
}
