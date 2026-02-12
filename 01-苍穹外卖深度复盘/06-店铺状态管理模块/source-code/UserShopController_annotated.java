package com.sky.controller.user;

import com.sky.result.Result;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;

/**
 * 用户端 - 店铺状态Controller
 * 
 * 【模块职责】
 * - 查询店铺营业状态（只读，不能设置）
 * - 用户端根据状态决定是否允许下单
 * 
 * 【技术要点】
 * 1. @RestController("userShopController") 指定Bean名称，避免与管理端同名Controller冲突
 * 2. 只有GET接口，没有设置接口（权限隔离）
 * 3. 这是公开接口，无需登录即可访问
 * 
 * 【请求路径】
 * - GET /user/shop/status  获取状态
 * 
 * 【与管理端对比】
 * | 对比项 | 管理端 | 用户端 |
 * |--------|--------|--------|
 * | 路径前缀 | /admin/shop | /user/shop |
 * | 设置状态 | ✅ 有 | ❌ 无 |
 * | 获取状态 | ✅ 有 | ✅ 有 |
 * | 需要登录 | ✅ 是 | ❌ 否 |
 */
@RestController("userShopController")  // 指定Bean名称，避免与adminShopController冲突
@RequestMapping("/user/shop")
@Api(tags = "店铺相关接口")
@Slf4j
public class ShopController {

    /**
     * Redis Key - 店铺状态
     * 与管理端使用相同的Key，读取同一个值
     */
    public static final String KEY = "SHOP_STATUS";

    @Autowired
    private RedisTemplate redisTemplate;

    /**
     * 获取店铺的营业状态
     * 
     * 【业务逻辑】
     * 1. 从Redis读取状态
     * 2. 返回状态值给前端
     * 3. 前端根据状态显示"营业中"或"休息中"
     * 
     * 【调用时机】
     * - 用户打开小程序首页时
     * - 用户进入下单页面时
     * 
     * 【前端处理】
     * - status=0: 显示"休息中"，禁止下单
     * - status=1: 显示"营业中"，允许下单
     * - status=null: 建议按打烊处理
     * 
     * @return Result<Integer> 状态值：0=打烊，1=营业
     */
    @GetMapping("/status")
    @ApiOperation("获取店铺的营业状态")
    public Result<Integer> getStatus() {
        // 从Redis读取状态（与管理端读取同一个Key）
        Integer status = (Integer) redisTemplate.opsForValue().get(KEY);
        
        log.info("获取到店铺的营业状态为：{}", status == 1 ? "营业中" : "打烊中");
        
        return Result.success(status);
    }
    
    /*
     * 【设计说明】
     * 
     * Q: 为什么用户端没有设置状态的接口？
     * A: 权限隔离。店铺状态只能由管理员设置，用户只能查看。
     *    如果用户能设置，就可以把店铺改成打烊，影响其他用户下单。
     * 
     * Q: 为什么不需要登录就能访问？
     * A: 店铺状态是公开信息，用户打开小程序就需要知道是否营业。
     *    如果需要登录才能查看，用户体验会很差。
     * 
     * Q: 为什么要单独建一个Controller，而不是用同一个？
     * A: 1. 路径不同：/admin/shop vs /user/shop
     *    2. 权限不同：管理端需要JWT验证，用户端不需要
     *    3. 接口不同：管理端多一个设置接口
     *    4. 清晰分离：便于维护和理解
     */
}

