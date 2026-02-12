/**
 * ============================================================
 * 文件: EmployeeLoginDTO.java
 * 模块: 员工登录请求参数
 * 路径: sky-pojo/src/main/java/com/sky/dto/
 * ============================================================
 * 
 * 【DTO设计原则】
 * DTO (Data Transfer Object) 用于接收前端请求参数
 * 
 * 1. 只包含请求需要的字段
 * 2. 添加校验注解保证参数合法性
 * 3. 添加Swagger注解用于API文档
 * 
 * 【校验注解依赖】
 * <dependency>
 *     <groupId>org.springframework.boot</groupId>
 *     <artifactId>spring-boot-starter-validation</artifactId>
 * </dependency>
 * 
 * 【校验触发】
 * Controller方法参数添加 @Valid 注解
 * @PostMapping("/login")
 * public Result login(@Valid @RequestBody EmployeeLoginDTO dto)
 */
package com.sky.dto;

import io.swagger.annotations.ApiModel;
import io.swagger.annotations.ApiModelProperty;
import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Size;
import java.io.Serializable;

@Data  // Lombok: 自动生成getter/setter/toString/equals/hashCode
@ApiModel(description = "员工登录时传递的数据模型")  // Swagger文档
public class EmployeeLoginDTO implements Serializable {

    /**
     * 用户名
     * 
     * @NotBlank: 不能为null、空字符串、纯空格
     * 
     * 校验失败时抛出 MethodArgumentNotValidException
     * 被 GlobalExceptionHandler 捕获，返回：
     * {"code": 40000, "msg": "username: 用户名不能为空"}
     */
    @ApiModelProperty("用户名")  // Swagger字段说明
    @NotBlank(message = "用户名不能为空")
    private String username;

    /**
     * 密码
     * 
     * @NotBlank: 不能为空
     * @Size(min=6): 最小长度6位
     * 
     * 多个校验注解同时生效，任一失败即返回错误
     * 
     * 常用校验注解：
     * - @NotNull: 不能为null（允许空字符串）
     * - @NotBlank: 不能为null、空字符串、纯空格（适用于String）
     * - @NotEmpty: 不能为null或空（适用于集合）
     * - @Size(min, max): 长度范围
     * - @Min/@Max: 数值范围
     * - @Pattern(regexp): 正则匹配
     * - @Email: 邮箱格式
     */
    @ApiModelProperty("密码")
    @NotBlank(message = "密码不能为空")
    @Size(min = 6, message = "密码长度不能小于6位")
    private String password;

}

/**
 * ============================================================
 * 【请求示例】
 * ============================================================
 * 
 * POST /admin/employee/login
 * Content-Type: application/json
 * 
 * {
 *     "username": "admin",
 *     "password": "123456"
 * }
 * 
 * ============================================================
 * 【校验失败响应】
 * ============================================================
 * 
 * 请求: {"username": "", "password": "123"}
 * 响应:
 * {
 *     "code": 40000,
 *     "msg": "username: 用户名不能为空; password: 密码长度不能小于6位",
 *     "data": null
 * }
 * 
 * ============================================================
 * 【@NotBlank vs @NotNull vs @NotEmpty】
 * ============================================================
 * 
 * | 注解        | null  | ""   | "  " | "abc" |
 * |------------|-------|------|------|-------|
 * | @NotNull   | ❌    | ✅   | ✅   | ✅    |
 * | @NotEmpty  | ❌    | ❌   | ✅   | ✅    |
 * | @NotBlank  | ❌    | ❌   | ❌   | ✅    |
 * 
 * 结论：String类型优先用 @NotBlank
 */


