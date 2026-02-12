package com.sky.controller.admin;

import com.sky.constant.StatusConstant;
import com.sky.context.BaseContext;
import com.sky.result.Result;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import java.time.LocalDateTime;

/**
 * 管理端 - 店铺状态Controller
 */
@RestController("adminShopController")
@RequestMapping("/admin/shop")
@Api(tags = "店铺相关接口")
@Slf4j
@Validated  // 启用参数校验
public class ShopController {

    public static final String KEY = "SHOP_STATUS";

    @Autowired
    private RedisTemplate redisTemplate;

    /**
     * 设置店铺的营业状态
     * @param status 状态值：0=打烊，1=营业
     * @return Result
     */
    @PutMapping("/{status}")
    @ApiOperation("设置店铺的营业状态")
    public Result setStatus(
            @PathVariable("status")
            @Min(value = 0, message = "状态值只能为0或1")
            @Max(value = 1, message = "状态值只能为0或1")
            Integer status) {
        
        // 获取当前操作人
        Long currentUserId = BaseContext.getCurrentId();
        
        // 获取旧状态
        Integer oldStatus = (Integer) redisTemplate.opsForValue().get(KEY);
        
        // 设置新状态
        redisTemplate.opsForValue().set(KEY, status);
        
        // 详细日志记录
        log.info("【店铺状态变更】操作人ID: {}, 旧状态: {}, 新状态: {}, 时间: {}", 
                currentUserId,
                oldStatus == null ? "未设置" : (StatusConstant.ENABLE.equals(oldStatus) ? "营业中" : "打烊中"),
                StatusConstant.ENABLE.equals(status) ? "营业中" : "打烊中",
                LocalDateTime.now());
        
        return Result.success();
    }

    /**
     * 获取店铺的营业状态
     * @return Result<Integer> 状态值：0=打烊，1=营业
     */
    @GetMapping("/status")
    @ApiOperation("获取店铺的营业状态")
    public Result<Integer> getStatus() {
        Integer status = (Integer) redisTemplate.opsForValue().get(KEY);
        
        // 空值防御：默认为打烊状态
        if (status == null) {
            status = StatusConstant.DISABLE;
            log.warn("店铺状态未初始化，返回默认值：打烊中");
        } else {
            log.info("获取到店铺的营业状态为：{}", 
                    StatusConstant.ENABLE.equals(status) ? "营业中" : "打烊中");
        }
        
        return Result.success(status);
    }
}
