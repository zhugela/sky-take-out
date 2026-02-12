package com.sky.utils;

import com.sky.constant.ErrorCode;
import com.sky.exception.BaseException;

/**
 * 异常抛出工具类
 * 
 * 让业务代码更简洁：
 * ThrowUtils.throwIf(user == null, ErrorCode.ACCOUNT_NOT_FOUND_ERROR);
 * ThrowUtils.throwIf(cart.isEmpty(), ErrorCode.SHOPPING_CART_EMPTY_ERROR, "请先添加商品");
 */
public class ThrowUtils {

    private ThrowUtils() {
    }

    /**
     * 条件成立则抛出异常
     *
     * @param condition 条件
     * @param errorCode 错误码
     */
    public static void throwIf(boolean condition, ErrorCode errorCode) {
        if (condition) {
            throw new BaseException(errorCode);
        }
    }

    /**
     * 条件成立则抛出异常（自定义消息）
     *
     * @param condition 条件
     * @param errorCode 错误码
     * @param message   自定义消息
     */
    public static void throwIf(boolean condition, ErrorCode errorCode, String message) {
        if (condition) {
            throw new BaseException(errorCode, message);
        }
    }

    /**
     * 条件成立则抛出异常（指定异常类型）
     *
     * @param condition        条件
     * @param runtimeException 异常实例
     */
    public static void throwIf(boolean condition, RuntimeException runtimeException) {
        if (condition) {
            throw runtimeException;
        }
    }

    /**
     * 对象为空则抛出异常
     *
     * @param object    对象
     * @param errorCode 错误码
     */
    public static void throwIfNull(Object object, ErrorCode errorCode) {
        throwIf(object == null, errorCode);
    }

    /**
     * 对象为空则抛出异常（自定义消息）
     *
     * @param object    对象
     * @param errorCode 错误码
     * @param message   自定义消息
     */
    public static void throwIfNull(Object object, ErrorCode errorCode, String message) {
        throwIf(object == null, errorCode, message);
    }

    /**
     * 字符串为空或空白则抛出异常
     *
     * @param str       字符串
     * @param errorCode 错误码
     */
    public static void throwIfBlank(String str, ErrorCode errorCode) {
        throwIf(str == null || str.trim().isEmpty(), errorCode);
    }

    /**
     * 字符串为空或空白则抛出异常（自定义消息）
     *
     * @param str       字符串
     * @param errorCode 错误码
     * @param message   自定义消息
     */
    public static void throwIfBlank(String str, ErrorCode errorCode, String message) {
        throwIf(str == null || str.trim().isEmpty(), errorCode, message);
    }
}

