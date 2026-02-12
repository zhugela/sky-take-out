/**
 * ============================================================
 * 文件: EmployeeController.java (CRUD方法提取)
 * 模块: 员工管理REST接口
 * 路径: sky-server/src/main/java/com/sky/controller/admin/
 * ============================================================
 * 
 * 【职责】
 * 1. 接收HTTP请求
 * 2. 参数校验（@Valid触发）
 * 3. 调用Service处理业务
 * 4. 返回统一响应格式
 * 
 * 【RESTful设计规范】
 * POST   /employee      → 新增
 * GET    /employee/page → 分页查询
 * GET    /employee/{id} → 根据ID查询
 * PUT    /employee      → 更新
 * POST   /employee/status/{status} → 状态变更（非标准REST，业务需要）
 */
package com.sky.controller.admin;

import com.sky.dto.EmployeeDTO;
import com.sky.dto.EmployeePageQueryDTO;
import com.sky.entity.Employee;
import com.sky.result.PageResult;
import com.sky.result.Result;
import com.sky.service.EmployeeService;
import io.swagger.annotations.ApiOperation;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.validation.Valid;

@RestController
@RequestMapping("/admin/employee")
@Slf4j
@Validated  // 启用方法级别的参数校验（用于@PathVariable、@RequestParam）
public class EmployeeController {

    @Autowired
    private EmployeeService employeeService;

    // ==================== 新增员工 ====================
    
    /**
     * 新增员工
     * 
     * 请求方式: POST
     * 请求路径: /admin/employee
     * 请求体: EmployeeDTO (JSON)
     * 
     * 【校验规则】(定义在EmployeeDTO中)
     * - username: 非空，2-20位
     * - name: 非空
     * - phone: 非空，手机号格式
     * - sex: 非空
     * - idNumber: 非空，身份证格式
     * 
     * 【业务流程】
     * 1. @Valid触发DTO校验 → 失败返回40000
     * 2. Service处理业务逻辑
     * 3. 用户名重复 → 40902
     * 4. 成功 → code=1
     */
    @PostMapping
    @ApiOperation("新增员工")  // Swagger接口文档注解
    public Result save(
            @Valid              // 触发DTO中的校验注解
            @RequestBody        // 从请求体解析JSON
            EmployeeDTO employeeDTO) {
        
        log.info("新增员工：{}", employeeDTO);
        
        // 调用Service层
        // 思考：为什么不直接在Controller里写业务逻辑？
        // 答案：分层架构，Service可被复用（如批量导入员工也调用同一个Service）
        employeeService.save(employeeDTO);
        
        return Result.success();
        // 响应：{"code": 1, "msg": "操作成功", "data": null}
    }

    // ==================== 分页查询 ====================
    
    /**
     * 员工分页查询
     * 
     * 请求方式: GET
     * 请求路径: /admin/employee/page
     * 请求参数: page, pageSize, name(可选)
     * 
     * 【请求示例】
     * GET /admin/employee/page?page=1&pageSize=10&name=张
     * 
     * 【返回格式】
     * {
     *   "code": 1,
     *   "data": {
     *     "total": 100,
     *     "records": [{ Employee对象 }, ...]
     *   }
     * }
     */
    @GetMapping("/page")
    @ApiOperation("员工分页查询")
    public Result<PageResult> page(
            @Valid                  // 校验分页参数
            @ModelAttribute         // 从URL参数绑定到DTO
            EmployeePageQueryDTO employeePageQueryDTO) {
        
        log.info("员工分页查询，参数为：{}", employeePageQueryDTO);
        
        // 思考：为什么用@ModelAttribute而不是@RequestParam？
        // 答案：@ModelAttribute可以将多个参数自动绑定到对象，代码更简洁
        // @RequestParam需要一个个声明：page, pageSize, name
        
        PageResult pageResult = employeeService.pageQuery(employeePageQueryDTO);
        
        return Result.success(pageResult);
    }

    // ==================== 启用/禁用员工 ====================
    
    /**
     * 启用/禁用员工账号
     * 
     * 请求方式: POST
     * 请求路径: /admin/employee/status/{status}
     * 
     * 【请求示例】
     * POST /admin/employee/status/0?id=1  → 禁用ID为1的员工
     * POST /admin/employee/status/1?id=1  → 启用ID为1的员工
     * 
     * 【设计思考】
     * Q: 为什么不用 PUT /admin/employee/{id}/status?
     * A: 当前设计将status放在路径中，语义更明确
     *    不同公司有不同规范，能自圆其说即可
     */
    @PostMapping("/status/{status}")
    @ApiOperation("启用禁用员工账号")
    public Result startOrstop(
            @PathVariable Integer status,  // 从路径获取：0禁用 1启用
            Long id) {                     // 从URL参数获取
        
        log.info("启用禁用员工账号，参数为：{}，{}", status, id);
        
        // 思考：这里没有校验status只能是0或1，实际项目应该加上
        // @Min(0) @Max(1) 或 自定义校验注解
        
        employeeService.startOrStop(status, id);
        
        return Result.success();
    }

    // ==================== 根据ID查询 ====================
    
    /**
     * 根据ID查询员工
     * 
     * 请求方式: GET
     * 请求路径: /admin/employee/{id}
     * 
     * 【使用场景】
     * 编辑员工时，先调用此接口获取员工信息，回显到表单
     * 
     * 【安全注意】
     * 返回的Employee对象包含password字段
     * 实际项目应该：
     * 1. 返回VO而非Entity
     * 2. 或使用@JsonIgnore标注password字段
     */
    @GetMapping("/{id}")
    @ApiOperation("根据id查询员工")
    public Result<Employee> getById(
            @PathVariable Long id) {  // 从路径获取ID
        
        log.info("根据id查询员工，参数为：{}", id);
        
        Employee employee = employeeService.getById(id);
        
        // 思考：如果员工不存在，应该返回什么？
        // 方案1：返回null（当前实现）
        // 方案2：抛出异常，返回40400（更规范）
        
        return Result.success(employee);
    }

    // ==================== 编辑员工 ====================
    
    /**
     * 编辑员工信息
     * 
     * 请求方式: PUT
     * 请求路径: /admin/employee
     * 请求体: EmployeeDTO (必须包含id)
     * 
     * 【与新增的区别】
     * - 新增：POST，DTO.id为空
     * - 编辑：PUT，DTO.id必传
     * 
     * 【注意】
     * 当前代码没有加@Valid，可能是故意的（允许部分字段为空）
     * 但如果要求编辑时也必填所有字段，应该加上@Valid
     */
    @PutMapping
    @ApiOperation("编辑员工信息")
    public Result update(
            @RequestBody EmployeeDTO employeeDTO) {  // 注意这里没有@Valid
        
        log.info("编辑员工信息，参数为：{}", employeeDTO);
        
        employeeService.update(employeeDTO);
        
        return Result.success();
    }
}


