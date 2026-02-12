package com.sky.controller.admin;

import com.sky.result.Result;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;

/**
 * 管理端 - 店铺状态Controller
 * 
 * 【模块职责】
 * - 设置店铺营业状态（只有管理员可操作）
 * - 查询店铺营业状态
 * 
 * 【技术要点】
 * 1. 使用Redis存储状态，避免数据库查询
 * 2. @RestController("adminShopController") 指定Bean名称，避免与用户端同名Controller冲突
 * 3. 状态值：0=打烊，1=营业
 * 
 * 【请求路径】
 * - PUT /admin/shop/{status}  设置状态
 * - GET /admin/shop/status    获取状态
 */
@RestController("adminShopController")  // 指定Bean名称，避免与userShopController冲突
@RequestMapping("/admin/shop")
@Api(tags = "店铺相关接口")
@Slf4j
public class ShopController {

    /**
     * Redis Key - 店铺状态
     * 
     * 【设计说明】
     * - 整个系统只有一个店铺，用固定Key
     * - Value为Integer类型：0=打烊，1=营业
     */
    public static final String KEY = "SHOP_STATUS";

    @Autowired
    private RedisTemplate redisTemplate;

    /**
     * 设置店铺的营业状态
     * 
     * 【业务逻辑】
     * 1. 接收状态值（0或1）
     * 2. 存入Redis
     * 3. 返回成功
     * 
     * 【调用时机】
     * - 管理员点击"营业"或"打烊"按钮
     * - 通常在每天开店和打烊时操作
     * 
     * @param status 状态值：0=打烊，1=营业
     * @return Result
     */
    @PutMapping("/{status}")
    @ApiOperation("设置店铺的营业状态")
    public Result setStatus(@PathVariable Integer status) {
        // 日志记录：使用三元表达式转换为中文描述
        log.info("设置店铺的营业状态为：{}", status == 1 ? "营业中" : "打烊中");
        
        // 直接存入Redis，Key为固定值"SHOP_STATUS"
        redisTemplate.opsForValue().set(KEY, status);
        
        return Result.success();
    }

    /**
     * 获取店铺的营业状态
     * 
     * 【业务逻辑】
     * 1. 从Redis读取状态
     * 2. 返回状态值
     * 
     * 【注意事项】
     * - Redis无值时会返回null，前端需要处理
     * - 可以考虑添加空值防御，返回默认值
     * 
     * @return Result<Integer> 状态值：0=打烊，1=营业
     */
    @GetMapping("/status")
    @ApiOperation("获取店铺的营业状态")
    public Result<Integer> getStatus() {
        // 从Redis读取，需要强转为Integer
        Integer status = (Integer) redisTemplate.opsForValue().get(KEY);
        
        log.info("获取到店铺的营业状态为：{}", status == 1 ? "营业中" : "打烊中");
        
        return Result.success(status);
    }
}

