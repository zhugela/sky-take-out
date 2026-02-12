package com.sky.result;

import com.sky.constant.ErrorCode;
import lombok.Data;

import java.io.Serializable;

/**
 * 后端统一返回结果
 * 
 * 响应格式：
 * {
 *   "code": 1,           // 1=成功，其他=失败（见ErrorCode枚举）
 *   "msg": "操作成功",    // 提示信息
 *   "data": {...}        // 业务数据
 * }
 * 
 * @param <T> 数据类型
 */
@Data
public class Result<T> implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * 状态码：1成功，其它数字为失败
     */
    private Integer code;

    /**
     * 提示信息
     */
    private String msg;

    /**
     * 返回数据
     */
    private T data;

    // ==================== 成功响应 ====================

    /**
     * 成功响应（无数据）
     */
    public static <T> Result<T> success() {
        Result<T> result = new Result<>();
        result.code = ErrorCode.SUCCESS.getCode();
        result.msg = ErrorCode.SUCCESS.getMessage();
        return result;
    }

    /**
     * 成功响应（带数据）
     */
    public static <T> Result<T> success(T data) {
        Result<T> result = new Result<>();
        result.code = ErrorCode.SUCCESS.getCode();
        result.msg = ErrorCode.SUCCESS.getMessage();
        result.data = data;
        return result;
    }

    /**
     * 成功响应（带数据和自定义消息）
     */
    public static <T> Result<T> success(T data, String msg) {
        Result<T> result = new Result<>();
        result.code = ErrorCode.SUCCESS.getCode();
        result.msg = msg;
        result.data = data;
        return result;
    }

    // ==================== 失败响应 ====================

    /**
     * 失败响应（仅消息，默认系统错误码）
     * @deprecated 推荐使用 error(ErrorCode) 或 error(ErrorCode, String)
     */
    @Deprecated
    public static <T> Result<T> error(String msg) {
        Result<T> result = new Result<>();
        result.code = ErrorCode.SYSTEM_ERROR.getCode();
        result.msg = msg;
        return result;
    }

    /**
     * 失败响应（使用错误码枚举）
     */
    public static <T> Result<T> error(ErrorCode errorCode) {
        Result<T> result = new Result<>();
        result.code = errorCode.getCode();
        result.msg = errorCode.getMessage();
        return result;
    }

    /**
     * 失败响应（错误码枚举 + 自定义消息）
     */
    public static <T> Result<T> error(ErrorCode errorCode, String msg) {
        Result<T> result = new Result<>();
        result.code = errorCode.getCode();
        result.msg = msg;
        return result;
    }

    /**
     * 失败响应（自定义错误码 + 消息）
     */
    public static <T> Result<T> error(int code, String msg) {
        Result<T> result = new Result<>();
        result.code = code;
        result.msg = msg;
        return result;
    }

    // ==================== 辅助方法 ====================

    /**
     * 判断是否成功
     */
    public boolean isSuccess() {
        return ErrorCode.SUCCESS.getCode() == this.code;
    }
}
