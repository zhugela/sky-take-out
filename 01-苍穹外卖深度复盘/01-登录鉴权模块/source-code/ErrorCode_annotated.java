/**
 * ============================================================
 * 文件: ErrorCode.java
 * 模块: 统一错误码枚举
 * 路径: sky-common/src/main/java/com/sky/constant/
 * ============================================================
 * 
 * 【设计原则】
 * 1. 错误码全局唯一，便于排查问题
 * 2. 错误码分段，一眼看出错误类型
 * 3. 与HTTP状态码对应但不完全相同
 * 
 * 【错误码分段规范】
 * 
 * | 范围        | 含义              | 示例                    |
 * |------------|------------------|------------------------|
 * | 1          | 成功              | 操作成功                 |
 * | 40000-40099 | 参数错误          | 参数非法、参数为空        |
 * | 40100-40199 | 认证错误          | 未登录、Token过期        |
 * | 40300-40399 | 权限错误          | 无权限、账号锁定          |
 * | 40400-40499 | 资源不存在         | 账号不存在、订单不存在    |
 * | 40900-40999 | 业务冲突          | 账号重复、数据重复        |
 * | 41000-41999 | 业务错误          | 密码错误、状态错误        |
 * | 50000-50999 | 服务端错误         | 系统异常、数据库异常      |
 * 
 * 【与HTTP状态码对比】
 * | 错误码 | HTTP状态码 | 说明                    |
 * |-------|-----------|------------------------|
 * | 40000 | 400       | Bad Request            |
 * | 40100 | 401       | Unauthorized           |
 * | 40300 | 403       | Forbidden              |
 * | 40400 | 404       | Not Found              |
 * | 40900 | 409       | Conflict               |
 * | 50000 | 500       | Internal Server Error  |
 */
package com.sky.constant;

import lombok.Getter;

@Getter  // Lombok自动生成getter方法
public enum ErrorCode {

    // ==================== 成功 ====================
    SUCCESS(1, "操作成功"),
    // 前端判断：if (response.code === 1) { 成功 }

    // ==================== 参数错误 4xxxx ====================
    /**
     * 通用参数错误
     * 触发场景：@Valid校验失败
     * 处理位置：GlobalExceptionHandler.handleMethodArgumentNotValidException()
     */
    PARAMS_ERROR(40000, "参数非法"),
    
    /**
     * 参数为空
     * 触发场景：@NotBlank/@NotNull校验失败
     */
    PARAMS_NULL_ERROR(40001, "请求参数为空"),
    
    /**
     * 参数格式错误
     * 触发场景：@Pattern/@Email等格式校验失败
     */
    PARAMS_FORMAT_ERROR(40002, "参数格式错误"),
    
    // ==================== 认证错误 401xx ====================
    /**
     * 未登录
     * 触发场景：请求未携带Token
     * 处理位置：JwtTokenAdminInterceptor
     */
    NOT_LOGIN_ERROR(40100, "未登录"),
    
    /**
     * Token已过期
     * 触发场景：JWT的exp字段 < 当前时间
     * 处理位置：JwtTokenAdminInterceptor (ExpiredJwtException)
     */
    TOKEN_EXPIRED_ERROR(40101, "登录已过期"),
    
    /**
     * Token无效
     * 触发场景：JWT签名错误/格式错误
     * 处理位置：JwtTokenAdminInterceptor (SignatureException)
     */
    TOKEN_INVALID_ERROR(40102, "无效的登录凭证"),
    
    // ==================== 权限错误 403xx ====================
    /**
     * 无权限
     * 触发场景：用户角色不足
     */
    NO_AUTH_ERROR(40300, "无权限"),
    FORBIDDEN_ERROR(40301, "禁止访问"),
    
    /**
     * 账号被锁定
     * 触发场景：employee.status = 0
     * 处理位置：EmployeeServiceImpl.login()
     */
    ACCOUNT_LOCKED_ERROR(40302, "账号已被锁定"),

    // ==================== 资源不存在 404xx ====================
    NOT_FOUND_ERROR(40400, "请求资源不存在"),
    
    /**
     * 账号不存在
     * 触发场景：用户名查询为空
     * 处理位置：EmployeeServiceImpl.login()
     */
    ACCOUNT_NOT_FOUND_ERROR(40401, "账号不存在"),
    ORDER_NOT_FOUND_ERROR(40402, "订单不存在"),

    // ==================== 业务冲突 409xx ====================
    CONFLICT_ERROR(40900, "业务冲突"),
    
    /**
     * 账号已存在
     * 触发场景：注册/新增时用户名重复
     * 处理位置：GlobalExceptionHandler (DuplicateKeyException)
     */
    ACCOUNT_EXIST_ERROR(40901, "账号已存在"),
    
    /**
     * 数据重复
     * 触发场景：唯一约束冲突
     * 处理位置：GlobalExceptionHandler (SQLIntegrityConstraintViolationException)
     */
    DATA_DUPLICATE_ERROR(40902, "数据重复"),
    DELETE_NOT_ALLOWED_ERROR(40903, "数据关联中，不允许删除"),

    // ==================== 业务错误 41xxx ====================
    /**
     * 密码错误
     * 触发场景：BCrypt.matches()返回false
     * 处理位置：EmployeeServiceImpl.login()
     */
    PASSWORD_ERROR(41001, "密码错误"),
    LOGIN_FAILED_ERROR(41002, "登录失败"),
    UPLOAD_FAILED_ERROR(41003, "文件上传失败"),
    PASSWORD_EDIT_FAILED_ERROR(41004, "密码修改失败"),
    ORDER_STATUS_ERROR(41005, "订单状态错误"),
    SHOPPING_CART_EMPTY_ERROR(41006, "购物车为空"),
    ADDRESS_EMPTY_ERROR(41007, "收货地址为空"),
    SETMEAL_ENABLE_FAILED_ERROR(41008, "套餐启售失败"),
    DISH_ON_SALE_ERROR(41009, "起售中的菜品不能删除"),
    SETMEAL_ON_SALE_ERROR(41010, "起售中的套餐不能删除"),

    // ==================== 服务端错误 5xxxx ====================
    /**
     * 系统内部异常
     * 触发场景：未捕获的RuntimeException
     * 处理位置：GlobalExceptionHandler.handleRuntimeException()
     */
    SYSTEM_ERROR(50000, "系统内部异常"),
    DATABASE_ERROR(50001, "数据库异常"),
    THIRD_PARTY_ERROR(50002, "第三方服务异常");

    /**
     * 错误码
     */
    private final int code;

    /**
     * 错误信息（默认值，可被覆盖）
     */
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}

/**
 * ============================================================
 * 【使用示例】
 * ============================================================
 * 
 * 1. 在异常中使用
 *    throw new BaseException(ErrorCode.PASSWORD_ERROR);
 *    throw new BaseException(ErrorCode.PARAMS_ERROR, "用户名格式不正确");
 * 
 * 2. 在Result中使用
 *    return Result.error(ErrorCode.NOT_LOGIN_ERROR);
 *    return Result.error(ErrorCode.DATA_DUPLICATE_ERROR, "'admin' 已存在");
 * 
 * 3. 在拦截器中使用
 *    writeErrorResponse(response, ErrorCode.TOKEN_EXPIRED_ERROR, "登录已过期");
 * 
 * ============================================================
 * 【前端处理示例】
 * ============================================================
 * 
 * axios.interceptors.response.use(
 *   response => {
 *     const { code, msg, data } = response.data;
 *     
 *     if (code === 1) {
 *       return data;  // 成功
 *     }
 *     
 *     // 错误处理
 *     switch (code) {
 *       case 40100:
 *       case 40101:
 *       case 40102:
 *         // 未登录或Token过期，跳转登录页
 *         router.push('/login');
 *         break;
 *       case 40300:
 *         // 无权限
 *         Message.error('您没有权限执行此操作');
 *         break;
 *       default:
 *         // 显示错误信息
 *         Message.error(msg || '操作失败');
 *     }
 *     
 *     return Promise.reject(new Error(msg));
 *   }
 * );
 */


