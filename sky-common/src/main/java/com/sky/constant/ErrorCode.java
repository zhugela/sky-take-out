package com.sky.constant;

import lombok.Getter;

/**
 * 统一错误码枚举
 * 
 * 错误码设计规范：
 * - 1     : 成功
 * - 40000 : 参数非法
 * - 40100 : 未登录/Token过期
 * - 40300 : 无权限
 * - 40400 : 资源不存在
 * - 40900 : 业务冲突（如账号重复）
 * - 50000 : 服务器内部异常
 */
@Getter
public enum ErrorCode {

    // ========== 成功 ==========
    SUCCESS(1, "操作成功"),

    // ========== 客户端错误 4xxxx ==========
    PARAMS_ERROR(40000, "参数非法"),
    PARAMS_NULL_ERROR(40001, "请求参数为空"),
    PARAMS_FORMAT_ERROR(40002, "参数格式错误"),
    
    NOT_LOGIN_ERROR(40100, "未登录"),
    TOKEN_EXPIRED_ERROR(40101, "登录已过期"),
    TOKEN_INVALID_ERROR(40102, "无效的登录凭证"),
    
    NO_AUTH_ERROR(40300, "无权限"),
    FORBIDDEN_ERROR(40301, "禁止访问"),
    ACCOUNT_LOCKED_ERROR(40302, "账号已被锁定"),
    LOGIN_LIMIT_ERROR(40303, "登录失败次数过多，请5分钟后再试"),

    NOT_FOUND_ERROR(40400, "请求资源不存在"),
    ACCOUNT_NOT_FOUND_ERROR(40401, "账号不存在"),
    ORDER_NOT_FOUND_ERROR(40402, "订单不存在"),

    CONFLICT_ERROR(40900, "业务冲突"),
    ACCOUNT_EXIST_ERROR(40901, "账号已存在"),
    DATA_DUPLICATE_ERROR(40902, "数据重复"),
    DELETE_NOT_ALLOWED_ERROR(40903, "数据关联中，不允许删除"),

    // ========== 业务错误 41xxx ==========
    PASSWORD_ERROR(41001, "密码错误"),
    LOGIN_FAILED_ERROR(41002, "登录失败"),
    DISH_ON_SALE_ERROR(41009, "起售中的菜品不能删除"),
    SETMEAL_ON_SALE_ERROR(41010, "起售中的套餐不能删除"),

    UPLOAD_FAILED_ERROR(41003, "文件上传失败"),
    PASSWORD_EDIT_FAILED_ERROR(41004, "密码修改失败"),
    ORDER_STATUS_ERROR(41005, "订单状态错误"),
    SHOPPING_CART_EMPTY_ERROR(41006, "购物车为空"),
    ADDRESS_EMPTY_ERROR(41007, "收货地址为空"),
    SETMEAL_ENABLE_FAILED_ERROR(41008, "套餐启售失败"),
    
    // ========== 分类相关错误 411xx ==========
    CATEGORY_NAME_EXIST_ERROR(41101, "分类名称已存在"),
    CATEGORY_HAS_DISH_ON_SALE_ERROR(41102, "该分类下有在售菜品，无法禁用"),
    CATEGORY_HAS_SETMEAL_ON_SALE_ERROR(41103, "该分类下有在售套餐，无法禁用"),
    CATEGORY_NOT_FOUND_ERROR(41104, "分类不存在"),
    
    // ========== 套餐相关错误 412xx ==========
    SETMEAL_NOT_FOUND_ERROR(41201, "套餐不存在"),
    SETMEAL_NAME_EXIST_ERROR(41202, "套餐名称已存在"),
    SETMEAL_HAS_DISABLED_DISH_ERROR(41203, "套餐内包含停售菜品，无法起售"),
    SETMEAL_ON_SALE_DELETE_ERROR(41204, "起售中的套餐不能删除"),
    
    // ========== 菜品相关错误 413xx ==========
    DISH_NOT_FOUND_ERROR(41301, "菜品不存在"),
    DISH_NAME_EXIST_ERROR(41302, "菜品名称已存在"),
    DISH_ON_SALE_DELETE_ERROR(41303, "起售中的菜品不能删除"),
    DISH_RELATED_BY_SETMEAL_ERROR(41304, "菜品被套餐关联，不能删除"),
    
    // ========== 地址簿相关错误 414xx ==========
    ADDRESS_NOT_FOUND_ERROR(41401, "地址不存在"),
    ADDRESS_ACCESS_DENIED_ERROR(41402, "无权操作该地址"),
    ADDRESS_CONSIGNEE_EMPTY_ERROR(41403, "收货人不能为空"),
    ADDRESS_PHONE_EMPTY_ERROR(41404, "手机号不能为空"),
    ADDRESS_DETAIL_EMPTY_ERROR(41405, "详细地址不能为空"),
    ADDRESS_DEFAULT_DELETE_ERROR(41406, "默认地址不能直接删除，请先更换默认地址"),

    // ========== 微信登录相关错误 415xx ==========
    WX_CODE_EMPTY_ERROR(41501, "微信授权码不能为空"),
    WX_LOGIN_FAILED_ERROR(41502, "微信登录失败"),
    WX_API_ERROR(41503, "微信接口调用失败"),

    // ========== 服务端错误 5xxxx ==========
    SYSTEM_ERROR(50000, "系统内部异常"),
    DATABASE_ERROR(50001, "数据库异常"),
    THIRD_PARTY_ERROR(50002, "第三方服务异常");

    /**
     * 错误码
     */
    private final int code;

    /**
     * 错误信息
     */
    private final String message;

    ErrorCode(int code, String message) {
        this.code = code;
        this.message = message;
    }
}

