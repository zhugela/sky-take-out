package com.sky.controller.user;

import com.sky.dto.OrdersPaymentDTO;
import com.sky.dto.OrdersSubmitDTO;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.OrderService;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.vo.OrderVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

/**
 * 【用户端】订单控制器
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 核心职责：用户下单、支付、查询、取消、催单等操作
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *
 * 接口汇总（7个）：
 * ┌──────────────┬────────┬────────────────────────────────┐
 * │ 功能          │ 方法   │ 路径                            │
 * ├──────────────┼────────┼────────────────────────────────┤
 * │ 用户下单      │ POST   │ /user/order/submit              │
 * │ 订单支付      │ PUT    │ /user/order/payment             │
 * │ 历史订单查询  │ GET    │ /user/order/historyOrders       │
 * │ 订单详情      │ GET    │ /user/order/orderDetail/{id}    │
 * │ 取消订单      │ PUT    │ /user/order/cancel/{id}         │
 * │ 再来一单      │ POST   │ /user/order/repetition/{id}     │
 * │ 催单          │ GET    │ /user/order/reminder/{id}       │
 * └──────────────┴────────┴────────────────────────────────┘
 *
 * 【订单生命周期（用户视角）】：
 *   下单 → 待付款(1) → 支付 → 待接单(2) → ... → 已完成(5)
 *                  └→ 取消 → 已取消(6)
 *                           └→ 取消(待接单时退款) → 已取消(6)
 */
@RestController("userOrderController")  // 指定Bean名称，避免和admin端冲突
@RequestMapping("/user/order")
@Slf4j
@Api(tags = "C端订单接口")
public class OrderController {

    @Autowired
    private OrderService orderService;

    /**
     * 【用户下单】 - 将购物车转化为订单
     *
     * 核心流程：
     * 1. 校验收货地址是否存在
     * 2. 校验购物车是否为空
     * 3. 构造订单数据并插入 orders 表
     * 4. 将购物车商品逐条插入 order_detail 表
     * 5. 清空当前用户的购物车
     * 6. 返回订单摘要信息
     *
     * 【技术要点】：
     * - 使用 @Transactional 保证下单原子性
     * - 订单号使用 System.currentTimeMillis()（有并发风险）
     * - 初始状态：待付款(1)，支付状态：未支付(0)
     */
    @PostMapping("/submit")
    @ApiOperation("用户下单")
    public Result<OrderSubmitVO> submit(@RequestBody OrdersSubmitDTO ordersSubmitDTO) {
        log.info("用户下单：{}", ordersSubmitDTO);
        OrderSubmitVO orderSubmitVO = orderService.submitOrder(ordersSubmitDTO);
        return Result.success(orderSubmitVO);
    }

    /**
     * 【订单支付】 - 调用微信支付生成预支付单
     *
     * 流程：
     * 1. 获取当前用户信息（openid）
     * 2. 调用微信支付统一下单接口
     * 3. 返回预支付参数给前端（前端拉起支付）
     *
     * 【注意】：
     * - 支付金额写死了 0.01 元（测试用），实际应使用订单金额
     * - 支付成功后由微信回调 PayNotifyController.paySuccessNotify()
     */
    @PutMapping("/payment")
    @ApiOperation("订单支付")
    public Result<OrderPaymentVO> payment(@RequestBody OrdersPaymentDTO ordersPaymentDTO) throws Exception {
        log.info("订单支付：{}", ordersPaymentDTO);
        OrderPaymentVO orderPaymentVO = orderService.payment(ordersPaymentDTO);
        log.info("生成预支付交易单：{}", orderPaymentVO);
        return Result.success(orderPaymentVO);
    }

    /**
     * 【历史订单查询】 - 用户分页查询自己的订单
     *
     * 【设计要点】：
     * - 使用简单参数而非DTO（page, pageSize, status）
     * - Service层内部组装 OrdersPageQueryDTO 并设置当前用户ID
     * - 每个订单附带订单明细列表（OrderDetail）
     * - 支持按状态筛选（status为可选参数）
     */
    @GetMapping("/historyOrders")
    @ApiOperation("历史订单查询")
    public Result<PageResult> historyOrders(int page, int pageSize, Integer status) {
        log.info("历史订单查询：{}, {}, {}", page, pageSize, status);
        PageResult pageResult = orderService.historyOrders(page, pageSize, status);
        return Result.success(pageResult);
    }

    /**
     * 【查询订单详情】 - 根据订单ID查询详情
     *
     * 返回内容：
     * - 订单基本信息（Orders字段）
     * - 订单明细列表（List<OrderDetail>）
     *
     * 【缺陷】：没有校验该订单是否属于当前用户（越权风险）
     */
    @GetMapping("/orderDetail/{id}")
    @ApiOperation("查询订单详细")
    public Result<OrderVO> details(@PathVariable("id") Long id) {
        OrderVO orderVO = orderService.details(id);
        return Result.success(orderVO);
    }

    /**
     * 【用户取消订单】 - 仅限待付款/待接单状态
     *
     * 业务规则：
     * - 待付款(1)：直接取消，无需退款
     * - 待接单(2)：取消并退款
     * - 其他状态(>2)：抛异常，不允许取消
     */
    @PutMapping("/cancel/{id}")
    @ApiOperation("取消订单")
    public Result cancel(@PathVariable("id") Long id) throws Exception {
        orderService.userCancelById(id);
        return Result.success();
    }

    /**
     * 【再来一单】 - 将历史订单的商品重新加入购物车
     *
     * 流程：
     * 1. 查询原订单的所有明细
     * 2. 将明细转换为购物车对象（BeanUtils.copyProperties 排除 id 字段）
     * 3. 批量插入购物车
     *
     * 【注意】：不是直接重新下单，而是加入购物车让用户确认后再下单
     */
    @PostMapping("/repetition/{id}")
    @ApiOperation("再来一单")
    public Result repetition(@PathVariable Long id) {
        orderService.repetition(id);
        return Result.success();
    }

    /**
     * 【用户催单】 - 通过WebSocket推送催单通知到管理端
     *
     * 流程：
     * 1. 校验订单是否存在
     * 2. 通过 WebSocket 群发消息到所有管理端客户端
     *
     * 消息格式：{"type": 2, "orderId": xxx, "status": 2}
     * - type=1 表示来单提醒
     * - type=2 表示用户催单
     *
     * 【注意】：使用 GET 而非 POST，催单是幂等操作
     */
    @GetMapping("/reminder/{id}")
    @ApiOperation("用户催单")
    public Result reminder(@PathVariable("id") Long id) {
        orderService.reminder(id);
        return Result.success();
    }
}
