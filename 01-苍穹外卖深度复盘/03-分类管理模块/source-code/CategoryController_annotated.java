/**
 * ============================================================
 * 文件: CategoryController.java
 * 模块: 分类管理REST接口
 * 路径: sky-server/src/main/java/com/sky/controller/admin/
 * ============================================================
 * 
 * 【接口清单】
 * POST   /admin/category              新增分类
 * GET    /admin/category/page         分页查询
 * PUT    /admin/category              修改分类
 * DELETE /admin/category              删除分类（有关联校验）
 * POST   /admin/category/status/{s}   启用/禁用
 * GET    /admin/category/list         按类型查询（下拉框数据源）
 * 
 * 【与员工模块的区别】
 * - 多了"删除"接口（员工用禁用代替删除）
 * - 多了"按类型查询"接口（给菜品/套餐模块提供数据）
 * - 删除需要校验关联数据（菜品、套餐）
 */
package com.sky.controller.admin;

import com.sky.dto.CategoryDTO;
import com.sky.dto.CategoryPageQueryDTO;
import com.sky.entity.Category;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.CategoryService;
import io.swagger.annotations.Api;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/admin/category")
@Api(tags = "分类相关接口")  // Swagger文档分组
@Slf4j
public class CategoryController {

    @Autowired
    private CategoryService categoryService;

    // ==================== 新增分类 ====================
    
    /**
     * 新增分类
     * 
     * 请求方式: POST
     * 请求路径: /admin/category
     * 请求体: {"type": 1, "name": "川菜", "sort": 1}
     * 
     * 【业务规则】
     * - type=1 表示菜品分类，type=2 表示套餐分类
     * - 新增分类默认状态为禁用(0)，需手动启用
     * - name有唯一约束，重复会返回40902
     * 
     * 【改进点】
     * 当前代码没有@Valid校验，建议添加：
     * - @NotNull(message = "分类类型不能为空")
     * - @NotBlank(message = "分类名称不能为空")
     * - @Min(value = 0, message = "排序号不能为负数")
     */
    @PostMapping
    @ApiOperation("新增分类")
    public Result<String> save(@RequestBody CategoryDTO categoryDTO) {
        log.info("新增分类：{}", categoryDTO);
        categoryService.save(categoryDTO);
        return Result.success();
    }

    // ==================== 分页查询 ====================
    
    /**
     * 分类分页查询
     * 
     * 请求方式: GET
     * 请求路径: /admin/category/page
     * 请求参数: page, pageSize, name(可选), type(可选)
     * 
     * 【与员工分页的区别】
     * - 多了type参数，可以只查菜品分类或套餐分类
     * - 排序规则不同：先按sort升序，再按create_time降序
     * 
     * 【请求示例】
     * GET /admin/category/page?page=1&pageSize=10&type=1
     * → 查询第1页的菜品分类
     */
    @GetMapping("/page")
    @ApiOperation("分类分页查询")
    public Result<PageResult> page(CategoryPageQueryDTO categoryPageQueryDTO) {
        log.info("分页查询：{}", categoryPageQueryDTO);
        PageResult pageResult = categoryService.pageQuery(categoryPageQueryDTO);
        return Result.success(pageResult);
    }

    // ==================== 删除分类（核心亮点）====================
    
    /**
     * 删除分类
     * 
     * 请求方式: DELETE
     * 请求路径: /admin/category?id=1
     * 
     * 【核心逻辑 - 删除前校验】
     * 1. 检查该分类下是否有菜品 → 有则返回40903
     * 2. 检查该分类下是否有套餐 → 有则返回40903
     * 3. 都没有才允许删除
     * 
     * 【为什么这样设计？】
     * - 数据完整性：避免菜品/套餐的category_id指向不存在的分类
     * - 用户友好：明确告知"分类下有菜品，不能删除"
     * - 业务约束：必须先删除或转移关联数据
     * 
     * 【与员工模块的区别】
     * 员工不允许删除（用禁用代替），分类允许删除但需校验
     */
    @DeleteMapping
    @ApiOperation("删除分类")
    public Result<String> deleteById(Long id) {
        log.info("删除分类：{}", id);
        categoryService.deleteById(id);
        return Result.success();
        // 如果有关联数据，Service会抛出DeletionNotAllowedException
        // GlobalExceptionHandler捕获后返回：
        // {"code": 40903, "msg": "当前分类下有菜品，不能删除"}
    }

    // ==================== 修改分类 ====================
    
    /**
     * 修改分类
     * 
     * 请求方式: PUT
     * 请求路径: /admin/category
     * 请求体: {"id": 1, "type": 1, "name": "湘菜", "sort": 2}
     * 
     * 【可修改字段】
     * - type: 分类类型
     * - name: 分类名称
     * - sort: 排序号
     * 
     * 【注意】
     * status不通过这个接口修改，有专门的启用/禁用接口
     */
    @PutMapping
    @ApiOperation("修改分类")
    public Result<String> update(@RequestBody CategoryDTO categoryDTO) {
        categoryService.update(categoryDTO);
        return Result.success();
    }

    // ==================== 启用/禁用分类 ====================
    
    /**
     * 启用/禁用分类
     * 
     * 请求方式: POST
     * 请求路径: /admin/category/status/{status}?id=1
     * 
     * 【业务影响】
     * - 禁用分类后，用户端APP不展示该分类
     * - 该分类下的菜品/套餐也不会展示给用户
     * 
     * 【与员工禁用的区别】
     * - 员工禁用：影响后台登录
     * - 分类禁用：影响用户端展示
     */
    @PostMapping("/status/{status}")
    @ApiOperation("启用禁用分类")
    public Result<String> startOrStop(
            @PathVariable("status") Integer status,  // 0禁用 1启用
            Long id) {
        categoryService.startOrStop(status, id);
        return Result.success();
    }

    // ==================== 按类型查询（下拉框数据源）====================
    
    /**
     * 根据类型查询分类
     * 
     * 请求方式: GET
     * 请求路径: /admin/category/list?type=1
     * 
     * 【使用场景】
     * - 新增菜品时，下拉框显示所有"菜品分类"(type=1)
     * - 新增套餐时，下拉框显示所有"套餐分类"(type=2)
     * - 不传type则返回所有类型的分类
     * 
     * 【注意】
     * 只返回启用状态(status=1)的分类
     * 禁用的分类不会出现在下拉框中
     */
    @GetMapping("/list")
    @ApiOperation("根据类型查询分类")
    public Result<List<Category>> list(Integer type) {
        List<Category> list = categoryService.list(type);
        return Result.success(list);
        // 返回示例：
        // [
        //   {"id": 1, "name": "川菜", "type": 1, "sort": 1},
        //   {"id": 2, "name": "粤菜", "type": 1, "sort": 2}
        // ]
    }
}


