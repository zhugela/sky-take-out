package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 用户未登录异常
 */
public class UserNotLoginException extends BaseException {

    public UserNotLoginException() {
        super(ErrorCode.NOT_LOGIN_ERROR);
    }

    public UserNotLoginException(String msg) {
        super(ErrorCode.NOT_LOGIN_ERROR, msg);
    }
}
