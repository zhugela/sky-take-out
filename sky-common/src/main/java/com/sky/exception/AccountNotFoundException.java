package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 账号不存在异常
 */
public class AccountNotFoundException extends BaseException {

    public AccountNotFoundException() {
        super(ErrorCode.ACCOUNT_NOT_FOUND_ERROR);
    }

    public AccountNotFoundException(String msg) {
        super(ErrorCode.ACCOUNT_NOT_FOUND_ERROR, msg);
    }
}
