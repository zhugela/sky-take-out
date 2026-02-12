package com.sky.exception;

import com.sky.constant.ErrorCode;
import lombok.Getter;

/**
 * 业务异常基类
 * 
 * 支持错误码体系，所有业务异常都应继承此类
 */
@Getter
public class BaseException extends RuntimeException {

    /**
     * 错误码
     */
    private final int code;

    /**
     * 默认构造：系统异常
     */
    public BaseException() {
        super(ErrorCode.SYSTEM_ERROR.getMessage());
        this.code = ErrorCode.SYSTEM_ERROR.getCode();
    }

    /**
     * 自定义消息，使用默认系统错误码
     */
    public BaseException(String msg) {
        super(msg);
        this.code = ErrorCode.SYSTEM_ERROR.getCode();
    }

    /**
     * 使用错误码枚举构造
     */
    public BaseException(ErrorCode errorCode) {
        super(errorCode.getMessage());
        this.code = errorCode.getCode();
    }

    /**
     * 使用错误码枚举 + 自定义消息
     */
    public BaseException(ErrorCode errorCode, String msg) {
        super(msg);
        this.code = errorCode.getCode();
    }

    /**
     * 使用自定义错误码 + 消息
     */
    public BaseException(int code, String msg) {
        super(msg);
        this.code = code;
    }
}
