package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 密码错误异常
 */
public class PasswordErrorException extends BaseException {

    public PasswordErrorException() {
        super(ErrorCode.PASSWORD_ERROR);
    }

    public PasswordErrorException(String msg) {
        super(ErrorCode.PASSWORD_ERROR, msg);
    }
}
