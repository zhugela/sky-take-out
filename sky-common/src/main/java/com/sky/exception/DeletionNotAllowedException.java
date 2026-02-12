package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 禁止删除异常（数据关联中不允许删除）
 */
public class DeletionNotAllowedException extends BaseException {

    public DeletionNotAllowedException() {
        super(ErrorCode.DELETE_NOT_ALLOWED_ERROR);
    }

    public DeletionNotAllowedException(String msg) {
        super(ErrorCode.DELETE_NOT_ALLOWED_ERROR, msg);
    }
}
