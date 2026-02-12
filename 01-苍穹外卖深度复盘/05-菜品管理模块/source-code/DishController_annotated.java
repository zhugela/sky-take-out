package com.sky.controller.admin;

import com.sky.constant.StatusConstant;
import com.sky.dto.DishDTO;
import com.sky.dto.DishPageQueryDTO;
import com.sky.entity.Dish;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.DishService;
import com.sky.vo.DishVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Set;

/**
 * 🍲 菜品管理 Controller
 * 
 * 【核心职责】
 * - 接收前端请求，调用 Service 处理业务
 * - 管理 Redis 缓存（手动清除策略）
 * 
 * 【缓存策略】
 * - 缓存Key设计：dish_{categoryId}，按分类缓存菜品列表
 * - 新增菜品：只清除该分类的缓存
 * - 修改/删除/状态变更：清除所有菜品缓存（dish_*）
 * 
 * 【与套餐模块缓存对比】
 * - 套餐模块：使用 Spring Cache 注解（@CacheEvict）
 * - 菜品模块：使用 RedisTemplate 手动管理
 * - 区别：手动管理更灵活，注解方式更简洁
 */
@RestController
@RequestMapping("/admin/dish")
@Api(tags = "菜品相关接口")
@Slf4j
public class DishController {

    @Autowired
    private DishService dishService;
    
    @Autowired
    private RedisTemplate redisTemplate;
    
    /**
     * 🧹 清理缓存数据（通用方法）
     * 
     * 【实现原理】
     * 1. 使用 keys 命令匹配所有符合 pattern 的 key
     * 2. 批量删除匹配到的 key
     * 
     * 【注意事项】
     * - keys 命令在生产环境慎用，数据量大时会阻塞 Redis
     * - 生产环境建议使用 SCAN 命令替代
     * 
     * @param pattern 匹配模式，如 "dish_*" 或 "dish_1"
     */
    private void cleanCache(String pattern) {
        // 获取所有匹配的 key
        Set keys = redisTemplate.keys(pattern);
        // 批量删除
        redisTemplate.delete(keys);
    }
    
    /**
     * ➕ 新增菜品
     * 
     * 【业务流程】
     * 1. 调用 Service 保存菜品和口味数据
     * 2. 清除该分类的缓存（因为只影响一个分类）
     * 
     * 【缓存策略】
     * - 只清除 dish_{categoryId} 这一个 key
     * - 不需要清除所有缓存，因为新增只影响一个分类
     * 
     * 【改进空间】
     * - 缺少 @Valid 注解，参数未校验
     * - 价格可以传负数，名称可以为空
     */
    @PostMapping
    @ApiOperation("新增菜品")
    public Result save(@RequestBody DishDTO dishDTO) {
        log.info("新增菜品：{}", dishDTO);
        
        // 1. 保存菜品和口味（事务操作）
        dishService.saveWithFlavor(dishDTO);

        // 2. 清理该分类的缓存
        String key = "dish_" + dishDTO.getCategoryId();
        cleanCache(key);
        
        return Result.success();
    }

    /**
     * 📄 菜品分页查询
     * 
     * 【查询条件】
     * - page：页码
     * - pageSize：每页大小
     * - name：菜品名称（模糊查询）
     * - categoryId：分类ID
     * - status：状态
     * 
     * 【技术实现】
     * - 使用 PageHelper 分页插件
     * - 返回带分类名称的 DishVO 列表
     */
    @GetMapping("/page")
    @ApiOperation("菜品分页查询")
    public Result<PageResult> page(DishPageQueryDTO dishPageQueryDTO) {
        log.info("菜品分页查询:{}", dishPageQueryDTO);
        PageResult pageResult = dishService.pageQuery(dishPageQueryDTO);
        return Result.success(pageResult);
    }
    
    /**
     * 🗑️ 菜品批量删除
     * 
     * 【业务规则】
     * 1. 起售中的菜品不能删除
     * 2. 被套餐关联的菜品不能删除
     * 
     * 【缓存策略】
     * - 清除所有菜品缓存（dish_*）
     * - 因为批量删除可能涉及多个分类
     * 
     * 【改进空间】
     * - 删除失败时只返回通用提示，不知道具体是哪个菜品
     */
    @DeleteMapping
    @ApiOperation("菜品批量删除")
    public Result delete(@RequestParam List<Long> ids) {
        log.info("菜品批量删除：{}", ids);
        
        // 1. 删除菜品和口味（事务操作）
        dishService.deleteBatch(ids);

        // 2. 清理所有菜品缓存
        cleanCache("dish_*");

        return Result.success();
    }
    
    /**
     * 🔍 根据ID查询菜品（带口味数据）
     * 
     * 【使用场景】
     * - 编辑菜品时，需要回显菜品信息和口味数据
     * 
     * 【返回数据】
     * - DishVO：菜品基本信息 + 口味列表
     */
    @GetMapping("/{id}")
    @ApiOperation("根据id查询菜品")
    public Result<DishVO> getById(@PathVariable Long id) {
        log.info("根据id查询菜品：{}", id);
        DishVO dishVO = dishService.getByIdWithFlavor(id);
        return Result.success(dishVO);
    }
    
    /**
     * ✏️ 修改菜品
     * 
     * 【业务流程】
     * 1. 更新菜品基本信息
     * 2. 删除原有口味数据
     * 3. 重新插入新的口味数据
     * 
     * 【缓存策略】
     * - 清除所有菜品缓存（dish_*）
     * - 因为修改可能涉及分类变更
     */
    @PutMapping
    @ApiOperation("修改菜品")
    public Result update(@RequestBody DishDTO dishDTO) {
        log.info("修改菜品：{}", dishDTO);
        
        // 1. 更新菜品和口味
        dishService.updateWithFlavor(dishDTO);

        // 2. 清理所有菜品缓存
        cleanCache("dish_*");

        return Result.success();
    }
    
    /**
     * 📋 根据分类ID查询菜品
     * 
     * 【使用场景】
     * - 新增/修改套餐时，选择套餐包含的菜品
     * - 只返回起售中的菜品
     * 
     * 【返回数据】
     * - List<DishVO>：起售中的菜品列表（带口味数据）
     */
    @GetMapping("/list")
    @ApiOperation("根据分类id查询菜品")
    public Result<List<DishVO>> list(Long categoryId) {
        Dish dish = new Dish();
        dish.setCategoryId(categoryId);
        dish.setStatus(StatusConstant.ENABLE);  // 只查询起售中的菜品

        List<DishVO> list = dishService.listWithFlavor(dish);

        return Result.success(list);
    }
    
    /**
     * 🔄 菜品起售/停售
     * 
     * 【⚡ 核心联动逻辑】
     * - 起售：直接更新状态，无额外校验
     * - 停售：需要级联停售包含该菜品的所有套餐
     * 
     * 【为什么要级联停售套餐？】
     * - 用户看到的套餐必须是完整可售的
     * - 如果套餐内有停售菜品，用户下单会有问题
     * 
     * 【与套餐模块对比】
     * - 菜品停售 → 级联停售套餐（本方法）
     * - 套餐起售 → 校验菜品状态（SetmealServiceImpl.startOrStop）
     * 
     * 【缓存策略】
     * - 清除所有菜品缓存（dish_*）
     * 
     * 【改进空间】
     * - status 参数没有校验，可以传任意整数
     * - id 参数没有校验，可以为空
     * - 不存在的菜品ID也不会报错
     */
    @PostMapping("/status/{status}")
    @ApiOperation("菜品起售停售")
    public Result<String> startOrStop(@PathVariable Integer status, Long id) {
        // 1. 起售/停售（停售时会级联停售套餐）
        dishService.startOrStop(status, id);

        // 2. 清理所有菜品缓存
        cleanCache("dish_*");

        return Result.success();
    }

}



