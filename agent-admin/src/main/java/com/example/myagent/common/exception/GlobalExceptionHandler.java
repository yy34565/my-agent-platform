package com.example.myagent.common.exception;

import com.example.myagent.common.pojo.CommonResult;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.bind.support.WebExchangeBindException;
import org.springframework.web.reactive.resource.NoResourceFoundException;

/**
 * WebFlux 全局异常处理器：统一包装成 CommonResult
 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ServiceException.class)
    public CommonResult<?> serviceExceptionHandler(ServiceException ex) {
        log.info("[serviceExceptionHandler] 业务异常: code={}, msg={}", ex.getCode(), ex.getMessage());
        return CommonResult.error(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(ServerException.class)
    public CommonResult<?> serverExceptionHandler(ServerException ex) {
        log.error("[serverExceptionHandler] 系统异常: code={}, msg={}", ex.getCode(), ex.getMessage(), ex);
        return CommonResult.error(ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(WebExchangeBindException.class)
    public CommonResult<?> bindExceptionHandler(WebExchangeBindException ex) {
        String msg = ex.getFieldError() != null ? ex.getFieldError().getDefaultMessage() : "参数校验不通过";
        log.warn("[bindExceptionHandler] 参数校验异常: {}", msg);
        return CommonResult.error(400, msg);
    }

    @ExceptionHandler(NoResourceFoundException.class)
    public CommonResult<?> noResourceFoundHandler(NoResourceFoundException ex) {
        log.debug("[noResourceFoundHandler] 静态资源不存在: {}", ex.getMessage());
        return CommonResult.error(404, "资源不存在");
    }

    @ExceptionHandler(Exception.class)
    public CommonResult<?> defaultExceptionHandler(Exception ex) {
        log.error("[defaultExceptionHandler] 系统未知异常: ", ex);
        return CommonResult.error(500, "系统内部错误: " + ex.getMessage());
    }
}
