package com.example.myagent.common.exception;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 系统内部异常
 */
@Data
@EqualsAndHashCode(callSuper = true)
public final class ServerException extends RuntimeException {

    private Integer code;
    private String message;

    public ServerException(ErrorCode errorCode) {
        this.code = errorCode.getCode();
        this.message = errorCode.getMsg();
    }

    public ServerException(Integer code, String message) {
        this.code = code;
        this.message = message;
    }
}
