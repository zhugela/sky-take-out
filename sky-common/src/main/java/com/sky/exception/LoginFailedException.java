package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 登录失败异常
 */
public class LoginFailedException extends BaseException {

    public LoginFailedException() {
        super(ErrorCode.LOGIN_FAILED_ERROR);
    }

    public LoginFailedException(String msg) {
        super(ErrorCode.LOGIN_FAILED_ERROR, msg);
    }
}
