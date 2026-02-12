package com.sky.controller.user;

import com.sky.constant.StatusConstant;
import com.sky.result.Result;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;

/**
 * 用户端 - 店铺状态Controller（只读）
 */
@RestController("userShopController")
@RequestMapping("/user/shop")
@Api(tags = "店铺相关接口")
@Slf4j
public class ShopController {

    public static final String KEY = "SHOP_STATUS";

    @Autowired
    private RedisTemplate redisTemplate;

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
