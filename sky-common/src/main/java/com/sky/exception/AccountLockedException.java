package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 账号被锁定异常
 */
public class AccountLockedException extends BaseException {

    public AccountLockedException() {
        super(ErrorCode.ACCOUNT_LOCKED_ERROR);
    }

    public AccountLockedException(String msg) {
        super(ErrorCode.ACCOUNT_LOCKED_ERROR, msg);
    }
}
