package com.sky.controller.user;

import com.sky.constant.StatusConstant;
import com.sky.entity.Dish;
import com.sky.result.Result;
import com.sky.service.DishService;
import com.sky.vo.DishVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 用户端 - 菜品浏览接口
 * 使用 Redis 缓存菜品数据，减少数据库查询
 */
@RestController("userDishController")
@RequestMapping("/user/dish")
@Slf4j
@Api(tags = "C端-菜品浏览接口")
public class DishController {

    @Autowired
    private DishService dishService;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate; // 【改进点1】添加泛型，避免unchecked警告

    /**
     * 根据分类id查询菜品（带口味）
     * 缓存策略：先查Redis → 命中直接返回 → 未命中查DB并写入Redis
     *
     * @param categoryId 分类id
     * @return 菜品列表（含口味）
     */
    @GetMapping("/list")
    @ApiOperation("根据分类id查询菜品")
    @SuppressWarnings("unchecked")
    public Result<List<DishVO>> list(Long categoryId) {
        // 【改进点2】校验categoryId参数
        if (categoryId == null) {
            log.warn("查询菜品失败，分类id为空");
            return Result.error("分类id不能为空");
        }

        // 1. 构造Redis key，规则：dish_分类id
        String key = "dish_" + categoryId;

        // 2. 查询Redis缓存
        List<DishVO> list = (List<DishVO>) redisTemplate.opsForValue().get(key);
        if (list != null && !list.isEmpty()) { // 【改进点3】用isEmpty()替代size()>0
            log.debug("缓存命中, key={}, size={}", key, list.size());
            return Result.success(list);
        }

        // 3. 缓存未命中，查询数据库
        Dish dish = new Dish();
        dish.setCategoryId(categoryId);
        dish.setStatus(StatusConstant.ENABLE); // 只查询起售中的菜品

        list = dishService.listWithFlavor(dish);
        log.debug("缓存未命中, 查询数据库, key={}, size={}", key, list.size());

        // 4. 将查询结果写入Redis缓存
        redisTemplate.opsForValue().set(key, list);

        return Result.success(list);
    }
}
