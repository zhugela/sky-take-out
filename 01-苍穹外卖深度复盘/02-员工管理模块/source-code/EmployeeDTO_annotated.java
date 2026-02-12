/**
 * ============================================================
 * 文件: EmployeeDTO.java
 * 模块: 员工新增/编辑请求参数
 * 路径: sky-pojo/src/main/java/com/sky/dto/
 * ============================================================
 * 
 * 【DTO作用】
 * 1. 只接收前端需要传的字段
 * 2. 添加校验注解保证参数合法性
 * 3. 与Entity解耦，更安全
 * 
 * 【DTO vs Entity】
 * 
 * EmployeeDTO（前端传入）:
 * - id（编辑时传）
 * - username, name, phone, sex, idNumber
 * 
 * Employee（数据库表）:
 * - id, username, name, phone, sex, idNumber
 * - password（DTO没有，用默认值）
 * - status（DTO没有，用默认值）
 * - createTime, updateTime, createUser, updateUser（系统自动填充）
 */
package com.sky.dto;

import lombok.Data;

import javax.validation.constraints.NotBlank;
import javax.validation.constraints.Pattern;
import javax.validation.constraints.Size;
import java.io.Serializable;

@Data
public class EmployeeDTO implements Serializable {

    /**
     * 员工ID
     * 
     * 新增时：不传（后端自动生成）
     * 编辑时：必传（用于定位更新哪条记录）
     * 
     * 注意：这里没有加@NotNull，因为新增时不需要
     * 如果要区分新增和编辑的校验规则，可以用校验分组（groups）
     */
    private Long id;

    /**
     * 用户名（登录账号）
     * 
     * @NotBlank: 不能为null、空字符串、纯空格
     * @Size: 长度限制2-20位
     * 
     * 数据库约束：唯一索引（idx_username）
     * 重复时会抛出DuplicateKeyException → 40902
     */
    @NotBlank(message = "用户名不能为空")
    @Size(min = 2, max = 20, message = "用户名长度应在2-20位之间")
    private String username;

    /**
     * 员工姓名（显示名称）
     * 
     * 区分 username（登录用）和 name（显示用）
     * 例如：username=zhangsan, name=张三
     */
    @NotBlank(message = "姓名不能为空")
    private String name;

    /**
     * 手机号
     * 
     * @Pattern: 正则表达式校验
     * 规则：1开头，第二位是3-9，后面9位数字
     * 匹配：13xxxxxxxxx, 15xxxxxxxxx, 18xxxxxxxxx 等
     * 
     * 正则解析：
     * ^     : 开始
     * 1     : 第一位是1
     * [3-9] : 第二位是3-9
     * \\d{9}: 后面9位数字
     * $     : 结束
     */
    @NotBlank(message = "手机号不能为空")
    @Pattern(regexp = "^1[3-9]\\d{9}$", message = "手机号格式不正确")
    private String phone;

    /**
     * 性别
     * 
     * 存储值："1"男 / "2"女
     * 
     * 思考：为什么用String而不是Integer？
     * 可能的原因：
     * 1. 前端传的是字符串
     * 2. 兼容历史数据
     * 
     * 更好的做法：使用枚举类型，并加上@Pattern限制
     */
    @NotBlank(message = "性别不能为空")
    private String sex;

    /**
     * 身份证号
     * 
     * 正则规则：17位数字 + 1位数字/X/x
     * 
     * 正则解析：
     * ^        : 开始
     * \\d{17}  : 前17位数字
     * [\\dXx]  : 第18位是数字或X或x
     * $        : 结束
     * 
     * 注意：这只是格式校验，没有校验身份证的校验位是否正确
     * 完整校验需要根据身份证算法计算校验位
     */
    @NotBlank(message = "身份证号不能为空")
    @Pattern(regexp = "^\\d{17}[\\dXx]$", message = "身份证号格式不正确")
    private String idNumber;
}

/**
 * ============================================================
 * 【常用校验注解】
 * ============================================================
 * 
 * 空值校验：
 * @NotNull    - 不能为null（可以是空字符串）
 * @NotBlank   - 不能为null、空字符串、纯空格（只能用于String）
 * @NotEmpty   - 不能为null或空（用于String、集合、数组）
 * 
 * 长度校验：
 * @Size(min=2, max=20)  - 字符串/集合长度范围
 * @Length(min=2, max=20) - Hibernate Validator提供，功能同@Size
 * 
 * 数值校验：
 * @Min(1)     - 最小值
 * @Max(100)   - 最大值
 * @Range(min=1, max=100) - 范围
 * @Positive   - 必须是正数
 * @Negative   - 必须是负数
 * 
 * 格式校验：
 * @Pattern(regexp="...")  - 正则匹配
 * @Email     - 邮箱格式
 * @URL       - URL格式
 * 
 * 日期校验：
 * @Past      - 必须是过去的日期
 * @Future    - 必须是未来的日期
 * 
 * ============================================================
 * 【校验分组】
 * ============================================================
 * 
 * 场景：新增时id不需要，编辑时id必须
 * 
 * // 1. 定义分组接口
 * public interface CreateGroup {}
 * public interface UpdateGroup {}
 * 
 * // 2. 在DTO中指定分组
 * @NotNull(groups = UpdateGroup.class, message = "编辑时ID不能为空")
 * private Long id;
 * 
 * // 3. Controller中指定使用哪个分组
 * @PostMapping
 * public Result save(@Validated(CreateGroup.class) @RequestBody EmployeeDTO dto) {}
 * 
 * @PutMapping
 * public Result update(@Validated(UpdateGroup.class) @RequestBody EmployeeDTO dto) {}
 * 
 * ============================================================
 * 【自定义校验注解】
 * ============================================================
 * 
 * // 1. 定义注解
 * @Target({ElementType.FIELD})
 * @Retention(RetentionPolicy.RUNTIME)
 * @Constraint(validatedBy = PhoneValidator.class)
 * public @interface Phone {
 *     String message() default "手机号格式不正确";
 *     Class<?>[] groups() default {};
 *     Class<? extends Payload>[] payload() default {};
 * }
 * 
 * // 2. 实现校验器
 * public class PhoneValidator implements ConstraintValidator<Phone, String> {
 *     @Override
 *     public boolean isValid(String value, ConstraintValidatorContext context) {
 *         if (value == null) return true;  // null由@NotBlank处理
 *         return value.matches("^1[3-9]\\d{9}$");
 *     }
 * }
 * 
 * // 3. 使用
 * @Phone
 * private String phone;
 */


