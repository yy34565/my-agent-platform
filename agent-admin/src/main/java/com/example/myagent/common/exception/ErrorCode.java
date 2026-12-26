package com.example.myagent.common.exception;

import lombok.Data;

/**
 * 错误码对象
 */
@Data
public class ErrorCode {

    private final Integer code;
    private final String msg;

    public ErrorCode(Integer code, String msg) {
        this.code = code;
        this.msg = msg;
    }
}
