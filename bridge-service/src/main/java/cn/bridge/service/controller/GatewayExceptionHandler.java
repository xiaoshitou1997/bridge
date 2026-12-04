package cn.bridge.service.controller;

import java.io.IOException;
import java.util.Locale;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ErrorCode;
import cn.bridge.common.error.ServiceException;
import cn.bridge.common.web.Result;
import cn.bridge.service.service.GatewayErrorCodeEnum;

import jakarta.servlet.http.HttpServletResponse;

@RestControllerAdvice(assignableTypes = GatewayController.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public final class GatewayExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GatewayExceptionHandler.class);

    private final MessageSourceAccessor messages;

    public GatewayExceptionHandler(MessageSourceAccessor messages) {
        this.messages = messages;
    }

    @ExceptionHandler(ServiceException.class)
    public Result<Void> onRelayFailure(ServiceException failure, HttpServletResponse response) throws IOException {
        if (response.isCommitted()) {
            throw new IOException("Gateway response interrupted", failure);
        }
        if (failure.getErrorCode() == GatewayErrorCodeEnum.GATEWAY_SUB2API_RATE_LIMITED) {
            String retryAfter = firstTextArg(failure.getArgs());
            if (StringUtils.isNotBlank(retryAfter)) {
                response.setHeader(HttpHeaders.RETRY_AFTER, retryAfter);
            }
        }
        log.warn("Gateway relay failure: code={}", failure.getErrorCode().getCode());
        return respond(response, failure.getErrorCode(), failure.getArgs());
    }

    @ExceptionHandler(IOException.class)
    public Result<Void> onStreamInterrupted(IOException failure, HttpServletResponse response) throws IOException {
        if (response.isCommitted()) {
            throw failure;
        }
        log.warn("Gateway stream interrupted: {}", failure.getMessage());
        return respond(response, CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> onUnexpectedFailure(Exception failure, HttpServletResponse response) throws IOException {
        if (response.isCommitted()) {
            throw new IOException("Gateway response interrupted", failure);
        }
        log.error("Unexpected gateway failure", failure);
        return respond(response, CommonErrorCodeEnum.COMMON_INTERNAL_ERROR);
    }

    private Result<Void> respond(HttpServletResponse response, ErrorCode errorCode, Object... args) {
        response.setStatus(errorCode.getStatus().value());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        Locale locale = LocaleContextHolder.getLocale();
        return Result.fail(errorCode, messages.getMessage(errorCode.getMessage(), args, locale));
    }

    private static String firstTextArg(Object[] args) {
        return args.length > 0 && args[0] instanceof String text ? text : null;
    }
}
