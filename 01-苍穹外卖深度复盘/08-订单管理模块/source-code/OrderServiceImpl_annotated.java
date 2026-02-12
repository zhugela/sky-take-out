package com.sky.service.impl;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import com.sky.Websocket.WebSocketServer;
import com.sky.constant.MessageConstant;
import com.sky.context.BaseContext;
import com.sky.dto.*;
import com.sky.entity.*;
import com.sky.exception.AddressBookBusinessException;
import com.sky.exception.OrderBusinessException;
import com.sky.exception.ShoppingCartBusinessException;
import com.sky.mapper.*;
import com.sky.result.PageResult;
import com.sky.service.OrderService;
import com.sky.utils.WeChatPayUtil;
import com.sky.vo.OrderPaymentVO;
import com.sky.vo.OrderStatisticsVO;
import com.sky.vo.OrderSubmitVO;
import com.sky.vo.OrderVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 订单服务实现类
 *
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 * 这是整个项目中【最复杂】的Service，涵盖：
 * - 用户端：下单、支付、查询、取消、再来一单、催单
 * - 管理端：搜索、统计、拒单、取消、派送、完成
 * - 支付回调：paySuccess
 * 共计 13 个核心方法
 * ━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━━
 *
 * 【依赖关系】：
 * - OrderMapper: 订单表CRUD
 * - OrderDetailMapper: 订单明细表CRUD
 * - ShoppingCartMapper: 购物车（下单时清空，再来一单时写入）
 * - UserMapper: 查询用户信息（支付时获取openid）
 * - AddressBookMapper: 查询收货地址（下单时）
 * - WeChatPayUtil: 微信支付工具类
 * - WebSocketServer: WebSocket推送（来单提醒/催单）
 *
 * 【订单状态常量】（定义在 Orders 实体类中）：
 * PENDING_PAYMENT(1) → TO_BE_CONFIRMED(2) → CONFIRMED(3)
 *    → DELIVERY_IN_PROGRESS(4) → COMPLETED(5)
 * 任意状态可转为 CANCELLED(6)
 */
@Service
@Slf4j
public class OrderServiceImpl implements OrderService {

    @Autowired
    private OrderMapper orderMapper;
    @Autowired
    private OrderDetailMapper orderDetailMapper;
    @Autowired
    private ShoppingCartMapper shoppingCartMapper;
    @Autowired
    private UserMapper userMapper;
    @Autowired
    private AddressBookMapper addressBookMapper;
    @Autowired
    private WeChatPayUtil weChatPayUtil;
    @Autowired
    private WebSocketServer webSocketServer;

    // ==================== 用户端方法 ====================

    /**
     * 【用户下单】 - 购物车 → 订单 + 订单明细
     *
     * 【完整流程】：
     * ┌──────────────────────────────────────────────────┐
     * │ 1. 校验收货地址是否存在                            │
     * │ 2. 查询当前用户购物车，校验非空                     │
     * │ 3. 构造 Orders 对象（BeanUtils拷贝 + 手动补充字段） │
     * │ 4. 插入订单表（useGeneratedKeys 回填 ID）          │
     * │ 5. 遍历购物车 → 构造 OrderDetail 列表              │
     * │ 6. 批量插入订单明细表                               │
     * │ 7. 清空当前用户购物车                               │
     * │ 8. 构造并返回 OrderSubmitVO                        │
     * └──────────────────────────────────────────────────┘
     *
     * 【⚠️ 已知问题】：
     * 1. 订单号用 System.currentTimeMillis()，高并发下可能重复
     * 2. 没有校验商品库存/菜品状态
     * 3. 没有校验金额（前端传的金额未做后端验证）
     */
    @Transactional  // ✅ 事务保证：订单表 + 明细表 + 清购物车 原子操作
    public OrderSubmitVO submitOrder(OrdersSubmitDTO ordersSubmitDTO) {
        // 1. 校验收货地址
        AddressBook addressBook = addressBookMapper.getById(ordersSubmitDTO.getAddressBookId());
        if (addressBook == null) {
            throw new AddressBookBusinessException(MessageConstant.ADDRESS_BOOK_IS_NULL);
        }

        // 2. 查询购物车（通过 userId 定位当前用户的购物车）
        Long userId = BaseContext.getCurrentId();
        ShoppingCart shoppingCart = new ShoppingCart();
        shoppingCart.setUserId(userId);
        List<ShoppingCart> shoppingCartList = shoppingCartMapper.list(shoppingCart);
        if (shoppingCartList == null || shoppingCartList.size() == 0) {
            throw new ShoppingCartBusinessException(MessageConstant.SHOPPING_CART_IS_NULL);
        }

        // 3. 构造订单对象
        Orders order = new Orders();
        BeanUtils.copyProperties(ordersSubmitDTO, order);  // 拷贝：addressBookId, payMethod, remark等
        order.setPhone(addressBook.getPhone());            // 从地址簿补充收货信息
        order.setAddress(addressBook.getDetail());
        order.setConsignee(addressBook.getConsignee());
        order.setNumber(String.valueOf(System.currentTimeMillis()));  // ⚠️ 并发不安全
        order.setUserId(userId);
        order.setStatus(Orders.PENDING_PAYMENT);           // 初始状态：待付款
        order.setPayStatus(Orders.UN_PAID);                // 支付状态：未支付
        order.setOrderTime(LocalDateTime.now());

        // 4. 插入订单表（MyBatis useGeneratedKeys 回填 order.id）
        orderMapper.insert(order);

        // 5. 构造订单明细列表
        List<OrderDetail> orderDetailList = new ArrayList<>();
        for (ShoppingCart cart : shoppingCartList) {
            OrderDetail orderDetail = new OrderDetail();
            BeanUtils.copyProperties(cart, orderDetail);   // 拷贝：name, dishId, setmealId, number, amount, image
            orderDetail.setOrderId(order.getId());         // 关联订单ID（依赖主键回填）
            orderDetailList.add(orderDetail);
        }

        // 6. 批量插入订单明细
        orderDetailMapper.insertBatch(orderDetailList);

        // 7. 清空购物车
        shoppingCartMapper.deleteByUserId(userId);

        // 8. 返回结果
        return OrderSubmitVO.builder()
                .id(order.getId())
                .orderNumber(order.getNumber())
                .orderAmount(order.getAmount())
                .orderTime(order.getOrderTime())
                .build();
    }

    /**
     * 【订单支付】 - 调用微信支付生成预支付交易单
     *
     * 【⚠️ 问题】：
     * 1. 支付金额写死 0.01 元，应使用订单实际金额
     * 2. 未校验订单状态是否为待付款
     * 3. 未校验订单号是否属于当前用户
     */
    public OrderPaymentVO payment(OrdersPaymentDTO ordersPaymentDTO) throws Exception {
        Long userId = BaseContext.getCurrentId();
        User user = userMapper.selectById(userId);

        // 调用微信支付接口
        JSONObject jsonObject = weChatPayUtil.pay(
                ordersPaymentDTO.getOrderNumber(),  // 商户订单号
                new BigDecimal(0.01),               // ⚠️ 写死0.01，应改为实际金额
                "苍穹外卖订单",                       // 商品描述
                user.getOpenid()                    // 用户的微信openid
        );

        if (jsonObject.getString("code") != null && jsonObject.getString("code").equals("ORDERPAID")) {
            throw new OrderBusinessException("该订单已支付");
        }

        OrderPaymentVO vo = jsonObject.toJavaObject(OrderPaymentVO.class);
        vo.setPackageStr(jsonObject.getString("package"));
        return vo;
    }

    /**
     * 【支付成功回调处理】 - 微信支付回调触发
     *
     * 状态变化：待付款(1) → 待接单(2)
     * 同时通过 WebSocket 推送「来单提醒」到管理端
     *
     * 消息格式：{"type": 1, "orderId": xxx, "content": "订单号xxx"}
     *
     * 【⚠️ 严重问题】：
     * - BaseContext.getCurrentId() 在回调场景下可能为null！
     *   因为回调来自微信服务器，不经过JWT拦截器，ThreadLocal中没有userId
     * - 应该直接通过订单号查询，不需要userId
     */
    public void paySuccess(String outTradeNo) {
        Long userId = BaseContext.getCurrentId();  // ⚠️ 回调场景可能为null

        // 根据订单号和用户ID查询订单
        Orders ordersDB = orderMapper.getByNumberAndUserId(outTradeNo, userId);

        // 更新订单状态
        Orders orders = Orders.builder()
                .id(ordersDB.getId())
                .status(Orders.TO_BE_CONFIRMED)    // 待付款 → 待接单
                .payStatus(Orders.PAID)            // 未支付 → 已支付
                .checkoutTime(LocalDateTime.now()) // 记录结账时间
                .build();
        orderMapper.update(orders);

        // WebSocket推送来单提醒
        Map map = new HashMap();
        map.put("type", 1);                       // type=1 来单提醒
        map.put("orderId", orders.getId());
        map.put("content", "订单号" + outTradeNo);
        webSocketServer.sendToAllClient(JSON.toJSONString(map));
    }

    /**
     * 【历史订单分页查询】
     *
     * 查询逻辑：
     * 1. 设置当前用户ID到查询条件（数据隔离）
     * 2. PageHelper 分页查询
     * 3. 遍历订单列表，每个订单附加其明细信息
     *
     * 【⚠️ 问题】：
     * - 变量名 Page 以大写开头，不符合Java命名规范
     * - N+1查询问题：先查订单列表，再逐个查明细
     */
    @Override
    public PageResult historyOrders(int page, int pageSize, Integer status) {
        PageHelper.startPage(page, pageSize);

        OrdersPageQueryDTO ordersPageQueryDTO = new OrdersPageQueryDTO();
        ordersPageQueryDTO.setUserId(BaseContext.getCurrentId());  // ✅ 数据隔离
        ordersPageQueryDTO.setStatus(status);

        Page<Orders> Page = orderMapper.pageQuery(ordersPageQueryDTO);  // ⚠️ 变量名大写
        List<OrderVO> list = new ArrayList<>();

        if (Page != null && Page.getTotal() > 0) {
            for (Orders orders : Page) {
                Long orderId = orders.getId();
                // ⚠️ N+1查询：每个订单单独查一次明细
                List<OrderDetail> orderDetails = orderDetailMapper.getByOrderId(orderId);

                OrderVO orderVO = new OrderVO();
                BeanUtils.copyProperties(orders, orderVO);
                orderVO.setOrderDetailList(orderDetails);
                list.add(orderVO);
            }
        }
        return new PageResult(Page.getTotal(), list);
    }

    /**
     * 【订单详情查询】
     *
     * 【⚠️ 安全问题】：
     * - 未校验该订单是否属于当前用户
     * - 用户A可以通过遍历ID查看用户B的订单详情（越权漏洞）
     */
    public OrderVO details(Long id) {
        Orders orders = orderMapper.getById(id);

        List<OrderDetail> orderDetailList = orderDetailMapper.getByOrderId(orders.getId());

        OrderVO orderVO = new OrderVO();
        BeanUtils.copyProperties(orders, orderVO);
        orderVO.setOrderDetailList(orderDetailList);
        return orderVO;
    }

    /**
     * 【用户取消订单】
     *
     * 状态约束：
     * - 待付款(1)：直接取消
     * - 待接单(2)：取消 + 退款
     * - 其他状态(>2)：禁止取消
     *
     * 【⚠️ 问题】：
     * 1. 退款金额写死 0.01，应使用实际订单金额
     * 2. 退款操作和状态更新没有在同一事务中（缺少 @Transactional）
     * 3. 取消原因写死"用户取消"，可以让用户选择原因
     */
    public void userCancelById(Long id) throws Exception {
        Orders ordersDB = orderMapper.getById(id);

        if (ordersDB == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_NOT_FOUND);
        }

        // 状态>2（已接单/派送中/已完成/已取消）不允许取消
        if (ordersDB.getStatus() > 2) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }

        Orders orders = new Orders();
        orders.setId(ordersDB.getId());

        // 待接单状态需要退款
        if (ordersDB.getStatus().equals(Orders.TO_BE_CONFIRMED)) {
            weChatPayUtil.refund(
                    ordersDB.getNumber(),
                    ordersDB.getNumber(),
                    new BigDecimal(0.01),   // ⚠️ 退款金额写死
                    new BigDecimal(0.01));  // ⚠️ 原订单金额写死
            orders.setPayStatus(Orders.REFUND);
        }

        orders.setStatus(Orders.CANCELLED);
        orders.setCancelReason("用户取消");        // ⚠️ 取消原因写死
        orders.setCancelTime(LocalDateTime.now());
        orderMapper.update(orders);
    }

    /**
     * 【再来一单】 - 将历史订单商品重新加入购物车
     *
     * 技术亮点：
     * - 使用 Stream API + map 转换集合
     * - BeanUtils.copyProperties(x, cart, "id") 排除ID字段拷贝
     *
     * 【⚠️ 问题】：
     * - 没有清空现有购物车（会和已有商品叠加）
     * - 没有校验商品是否还在售
     */
    public void repetition(Long id) {
        Long userId = BaseContext.getCurrentId();

        List<OrderDetail> orderDetailList = orderDetailMapper.getByOrderId(id);

        // Stream API转换：OrderDetail → ShoppingCart
        List<ShoppingCart> shoppingCartList = orderDetailList.stream().map(x -> {
            ShoppingCart shoppingCart = new ShoppingCart();
            BeanUtils.copyProperties(x, shoppingCart, "id");  // 排除id字段
            shoppingCart.setUserId(userId);
            shoppingCart.setCreateTime(LocalDateTime.now());
            return shoppingCart;
        }).collect(Collectors.toList());

        shoppingCartMapper.insertBatch(shoppingCartList);
    }

    // ==================== 管理端方法 ====================

    /**
     * 【订单搜索】 - 管理端条件分页查询
     *
     * 与用户端历史订单的区别：
     * - 不限定userId（管理端可以看所有用户的订单）
     * - 返回的 OrderVO 中包含 orderDishes 字符串（如 "宫保鸡丁*3;鱼香肉丝*1;"）
     * - 用户端返回的是 orderDetailList（完整的明细列表）
     */
    public PageResult conditionSearch(OrdersPageQueryDTO ordersPageQueryDTO) {
        PageHelper.startPage(ordersPageQueryDTO.getPage(), ordersPageQueryDTO.getPageSize());

        Page<Orders> page = orderMapper.pageQuery(ordersPageQueryDTO);

        List<OrderVO> orderVOList = getOrderVOList(page);
        return new PageResult(page.getTotal(), orderVOList);
    }

    /**
     * 【辅助方法】将 Orders 列表转换为 OrderVO 列表
     *
     * 管理端需要的 orderDishes 是一个拼接字符串，
     * 而用户端需要的是完整的 orderDetailList，
     * 所以管理端搜索和用户端历史订单走不同的VO组装逻辑
     */
    private List<OrderVO> getOrderVOList(Page<Orders> page) {
        List<OrderVO> orderVOList = new ArrayList<>();

        List<Orders> ordersList = page.getResult();
        if (!CollectionUtils.isEmpty(ordersList)) {
            for (Orders orders : ordersList) {
                OrderVO orderVO = new OrderVO();
                BeanUtils.copyProperties(orders, orderVO);
                String orderDishes = getOrderDishesStr(orders);  // 拼接菜品字符串
                orderVO.setOrderDishes(orderDishes);
                orderVOList.add(orderVO);
            }
        }
        return orderVOList;
    }

    /**
     * 【辅助方法】拼接订单菜品信息为字符串
     *
     * 例如："宫保鸡丁*3;鱼香肉丝*1;糖醋里脊*2;"
     * 用于管理端订单列表的简要展示
     */
    private String getOrderDishesStr(Orders orders) {
        List<OrderDetail> orderDetailList = orderDetailMapper.getByOrderId(orders.getId());

        List<String> orderDishList = orderDetailList.stream().map(x -> {
            return x.getName() + "*" + x.getNumber() + ";";
        }).collect(Collectors.toList());

        return String.join("", orderDishList);
    }

    /**
     * 【订单状态统计】
     *
     * 三次单独查询，分别统计：
     * - 待接单(2)
     * - 已接单/待派送(3)
     * - 派送中(4)
     *
     * 【⚠️ 可优化】：三次查询可以合并为一次 CASE WHEN SQL
     */
    public OrderStatisticsVO statistics() {
        Integer toBeConfirmed = orderMapper.countStatus(Orders.TO_BE_CONFIRMED);
        Integer confirmed = orderMapper.countStatus(Orders.CONFIRMED);
        Integer deliveryInProgress = orderMapper.countStatus(Orders.DELIVERY_IN_PROGRESS);

        OrderStatisticsVO orderStatisticsVO = new OrderStatisticsVO();
        orderStatisticsVO.setToBeConfirmed(toBeConfirmed);
        orderStatisticsVO.setConfirmed(confirmed);
        orderStatisticsVO.setDeliveryInProgress(deliveryInProgress);
        return orderStatisticsVO;
    }

    /**
     * 【拒单】
     *
     * 前置条件：订单存在 且 状态为「待接单(2)」
     * 业务逻辑：
     * 1. 如果已支付 → 退款
     * 2. 设置拒单原因 + 取消时间
     * 3. 状态变更为「已取消(6)」
     *
     * 【⚠️ 问题】：
     * 1. 退款金额写死 0.01
     * 2. 拒单后 payStatus 没有更新为 REFUND
     * 3. 缺少 @Transactional（退款+状态更新应为原子操作）
     */
    public void rejection(OrdersRejectionDTO ordersRejectionDTO) throws Exception {
        Orders ordersDB = orderMapper.getById(ordersRejectionDTO.getId());

        if (ordersDB == null || !ordersDB.getStatus().equals(Orders.TO_BE_CONFIRMED)) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }

        Integer payStatus = ordersDB.getPayStatus();
        if (payStatus == Orders.PAID) {
            String refund = weChatPayUtil.refund(
                    ordersDB.getNumber(),
                    ordersDB.getNumber(),
                    new BigDecimal(0.01),      // ⚠️ 退款金额写死
                    new BigDecimal(0.01));
            log.info("申请退款：{}", refund);
        }

        // ⚠️ 缺少 orders.setPayStatus(Orders.REFUND)
        Orders orders = new Orders();
        orders.setId(ordersDB.getId());
        orders.setStatus(Orders.CANCELLED);
        orders.setRejectionReason(ordersRejectionDTO.getRejectionReason());
        orders.setCancelTime(LocalDateTime.now());
        orderMapper.update(orders);
    }

    /**
     * 【管理员取消订单】
     *
     * 与拒单的区别：不限制订单状态，任何状态都可以取消
     *
     * 【⚠️ 问题】：
     * 1. payStatus == 1 使用了魔法数字，应使用 Orders.PAID 常量
     * 2. 退款金额写死 0.01
     * 3. 没有验证订单是否存在（ordersDB可能为null导致NPE）
     * 4. 缺少 @Transactional
     */
    public void cancel(OrdersCancelDTO ordersCancelDTO) throws Exception {
        Orders ordersDB = orderMapper.getById(ordersCancelDTO.getId());

        Integer payStatus = ordersDB.getPayStatus();  // ⚠️ ordersDB可能为null
        if (payStatus == 1) {                          // ⚠️ 魔法数字，应为 Orders.PAID
            String refund = weChatPayUtil.refund(
                    ordersDB.getNumber(),
                    ordersDB.getNumber(),
                    new BigDecimal(0.01),
                    new BigDecimal(0.01));
            log.info("申请退款：{}", refund);
        }

        Orders orders = new Orders();
        orders.setId(ordersCancelDTO.getId());
        orders.setStatus(Orders.CANCELLED);
        orders.setCancelReason(ordersCancelDTO.getCancelReason());
        orders.setCancelTime(LocalDateTime.now());
        orderMapper.update(orders);
    }

    /**
     * 【派送订单】
     *
     * 状态转换：已接单(3) → 派送中(4)
     * 前置校验：订单存在 且 状态为 CONFIRMED(3)
     */
    public void delivery(Long id) {
        Orders ordersDB = orderMapper.getById(id);

        if (ordersDB == null || !ordersDB.getStatus().equals(Orders.CONFIRMED)) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }

        Orders orders = new Orders();
        orders.setId(ordersDB.getId());
        orders.setStatus(Orders.DELIVERY_IN_PROGRESS);
        orderMapper.update(orders);
    }

    /**
     * 【完成订单】
     *
     * 状态转换：派送中(4) → 已完成(5)
     * 前置校验：订单存在 且 状态为 DELIVERY_IN_PROGRESS(4)
     * 副作用：记录送达时间 deliveryTime
     */
    public void complete(Long id) {
        Orders ordersDB = orderMapper.getById(id);

        if (ordersDB == null || !ordersDB.getStatus().equals(Orders.DELIVERY_IN_PROGRESS)) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);
        }

        Orders orders = new Orders();
        orders.setId(ordersDB.getId());
        orders.setStatus(Orders.COMPLETED);
        orders.setDeliveryTime(LocalDateTime.now());
        orderMapper.update(orders);
    }

    /**
     * 【用户催单】 - WebSocket 推送催单消息
     *
     * 消息格式：{"type": 2, "orderId": xxx, "status": 2}
     *
     * 【⚠️ 问题】：
     * 1. 异常消息用了 ORDER_STATUS_ERROR 而非 ORDER_NOT_FOUND
     * 2. 没有防重复催单（用户可以无限催单）
     * 3. 没有校验订单所属用户
     * 4. 消息中的 "status" 字段写死为 TO_BE_CONFIRMED，语义不够清晰
     */
    @Override
    public void reminder(Long id) {
        Orders orders = orderMapper.getById(id);

        if (orders == null) {
            throw new OrderBusinessException(MessageConstant.ORDER_STATUS_ERROR);  // ⚠️ 应为 ORDER_NOT_FOUND
        }

        Map map = new HashMap();    // ⚠️ 未指定泛型
        map.put("type", 2);         // type=2 催单提醒
        map.put("orderId", id);
        map.put("status", Orders.TO_BE_CONFIRMED);
        webSocketServer.sendToAllClient(JSON.toJSONString(map));
    }
}
