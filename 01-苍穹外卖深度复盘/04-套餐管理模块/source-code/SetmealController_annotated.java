/**
 * 套餐管理 Controller - 带详细注释版本
 * 
 * 【核心职责】
 * 1. 接收前端请求，参数校验
 * 2. 调用 Service 层处理业务逻辑
 * 3. 管理缓存清理策略
 * 4. 返回统一格式响应
 * 
 * 【技术亮点】
 * - Spring Cache 注解管理缓存
 * - RESTful API 设计
 * - Swagger 接口文档
 */
package com.sky.controller.admin;

import com.sky.dto.SetmealDTO;
import com.sky.dto.SetmealPageQueryDTO;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.SetmealService;
import com.sky.vo.SetmealVO;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@Api(tags = "套餐管理")  // Swagger 文档分组
@RequestMapping("/admin/setmeal")
@Slf4j
public class SetmealController {

    @Autowired
    private SetmealService setmealService;

    /**
     * 新增套餐
     * 
     * 【业务流程】
     * 1. 接收 SetmealDTO（包含套餐基本信息 + 套餐菜品关联列表）
     * 2. 调用 Service 层保存（事务操作：同时插入套餐表和关联表）
     * 3. 清除该分类的缓存
     * 
     * 【缓存策略】
     * - @CacheEvict(key = "#setmealDTO.categoryId")
     * - 只清除该分类的缓存，而不是全部
     * - 缓存 key 示例：setmealCache::11（分类ID为11）
     * 
     * 【改进点】
     * - 应该添加 @Valid 注解启用参数校验
     * - SetmealDTO 应添加 @NotBlank、@NotNull 等校验注解
     */
    @PostMapping
    @ApiOperation("新增套餐")
    @CacheEvict(cacheNames = "setmealCache", key = "#setmealDTO.categoryId")
    public Result save(@RequestBody SetmealDTO setmealDTO) {
        // 思考：为什么新增套餐只清除该分类的缓存？
        // 答：新增的套餐只会影响其所属分类的套餐列表，不影响其他分类
        setmealService.save(setmealDTO);
        return Result.success();
    }

    /**
     * 批量删除套餐
     * 
     * 【业务流程】
     * 1. 接收要删除的套餐ID列表
     * 2. 校验：起售中的套餐不能删除
     * 3. 删除套餐表数据
     * 4. 删除套餐菜品关联表数据
     * 5. 清除所有套餐缓存
     * 
     * 【缓存策略】
     * - @CacheEvict(allEntries = true)
     * - 清除所有套餐缓存，因为不知道被删除的套餐属于哪些分类
     * 
     * 【参数说明】
     * - @RequestParam List<Long> ids
     * - 前端传递格式：?ids=1,2,3 或 ?ids=1&ids=2&ids=3
     * - Spring 会自动转换为 List
     */
    @DeleteMapping
    @ApiOperation("批量删除套餐")
    @CacheEvict(cacheNames = "setmealCache", allEntries = true)
    public Result delete(@RequestParam List<Long> ids) {
        // 思考：为什么删除要清除所有缓存？
        // 答：批量删除可能涉及多个分类，逐个清除太麻烦，直接全部清除更简单
        setmealService.deleteBatch(ids);
        return Result.success();
    }

    /**
     * 修改套餐
     * 
     * 【业务流程】
     * 1. 接收修改后的套餐数据
     * 2. 更新套餐主表
     * 3. 删除原有的套餐菜品关联
     * 4. 重新插入新的套餐菜品关联
     * 5. 清除所有套餐缓存
     * 
     * 【为什么先删后插？】
     * - 套餐菜品关联可能增加、删除、修改
     * - 逐条比对更新太复杂
     * - 直接删除再插入更简单高效
     */
    @PutMapping
    @ApiOperation("修改套餐")
    @CacheEvict(cacheNames = "setmealCache", allEntries = true)
    public Result update(@RequestBody SetmealDTO setmealDTO) {
        // 思考：为什么修改要清除所有缓存？
        // 答：修改可能改变套餐的分类，需要清除新旧两个分类的缓存
        setmealService.update(setmealDTO);
        return Result.success();
    }

    /**
     * 套餐起售停售
     * 
     * 【业务流程 - 起售】
     * 1. 查询套餐包含的所有菜品
     * 2. 校验：是否有停售的菜品
     * 3. 有停售菜品则抛出 SetmealEnableFailedException
     * 4. 无停售菜品则更新状态为起售
     * 
     * 【业务流程 - 停售】
     * 1. 直接更新状态为停售（无需校验）
     * 
     * 【与菜品模块的联动】
     * - 菜品停售时，会自动停售包含该菜品的所有套餐
     * - 套餐起售时，必须确保所有菜品都是起售状态
     * 
     * 【改进点】
     * - status 应添加 @Min(0) @Max(1) 校验
     * - id 应添加 @NotNull 校验
     * - 应该检查套餐是否存在
     */
    @PostMapping("/status/{status}")
    @ApiOperation("套餐起售停售")
    @CacheEvict(cacheNames = "setmealCache", allEntries = true)
    public Result startOrStop(@PathVariable Integer status, Long id) {
        // 思考：为什么起售需要校验菜品状态，停售不需要？
        // 答：起售的套餐要保证用户能正常购买所有菜品
        //     停售只是下架套餐，不影响菜品本身
        setmealService.startOrStop(status, id);
        return Result.success();
    }

    /**
     * 分页查询套餐
     * 
     * 【查询参数】
     * - page: 页码
     * - pageSize: 每页条数
     * - name: 套餐名称（模糊查询）
     * - categoryId: 分类ID
     * - status: 状态（0停售/1起售）
     * 
     * 【实现方式】
     * - 使用 PageHelper 分页插件
     * - 动态 SQL 拼接查询条件
     * 
     * 【注意】
     * - 分页查询不使用缓存，因为查询条件多样
     * - 如果要加缓存，key 设计会很复杂
     */
    @GetMapping("/page")
    @ApiOperation("分页查询套餐")
    public Result<PageResult> page(SetmealPageQueryDTO setmealPageQueryDTO) {
        log.info("分页查询套餐参数: {}", setmealPageQueryDTO);
        PageResult pageResult = setmealService.pageQuery(setmealPageQueryDTO);
        return Result.success(pageResult);
    }
}


