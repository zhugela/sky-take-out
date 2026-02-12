package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 订单模块业务异常
 */
public class OrderBusinessException extends BaseException {

    public OrderBusinessException() {
        super(ErrorCode.ORDER_STATUS_ERROR);
    }

    public OrderBusinessException(String msg) {
        super(ErrorCode.ORDER_STATUS_ERROR, msg);
    }

    public OrderBusinessException(ErrorCode errorCode) {
        super(errorCode);
    }

    public OrderBusinessException(ErrorCode errorCode, String msg) {
        super(errorCode, msg);
    }
}
