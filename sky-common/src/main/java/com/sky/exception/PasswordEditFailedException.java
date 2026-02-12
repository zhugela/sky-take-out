package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 密码修改失败异常
 */
public class PasswordEditFailedException extends BaseException {

    public PasswordEditFailedException() {
        super(ErrorCode.PASSWORD_EDIT_FAILED_ERROR);
    }

    public PasswordEditFailedException(String msg) {
        super(ErrorCode.PASSWORD_EDIT_FAILED_ERROR, msg);
    }
}
