package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 套餐启售失败异常
 */
public class SetmealEnableFailedException extends BaseException {

    public SetmealEnableFailedException() {
        super(ErrorCode.SETMEAL_ENABLE_FAILED_ERROR);
    }

    public SetmealEnableFailedException(String msg) {
        super(ErrorCode.SETMEAL_ENABLE_FAILED_ERROR, msg);
    }
}
