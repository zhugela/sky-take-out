package com.sky.exception;

import com.sky.constant.ErrorCode;

/**
 * 地址簿业务异常
 */
public class AddressBookBusinessException extends BaseException {

    public AddressBookBusinessException() {
        super(ErrorCode.ADDRESS_EMPTY_ERROR);
    }

    public AddressBookBusinessException(String msg) {
        super(ErrorCode.ADDRESS_EMPTY_ERROR, msg);
    }
}
