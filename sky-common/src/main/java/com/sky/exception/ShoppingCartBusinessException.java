package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 购物车业务异常
 */
public class ShoppingCartBusinessException extends BaseException {

    public ShoppingCartBusinessException() {
        super(ErrorCode.SHOPPING_CART_EMPTY_ERROR);
    }

    public ShoppingCartBusinessException(String msg) {
        super(ErrorCode.SHOPPING_CART_EMPTY_ERROR, msg);
    }
}
