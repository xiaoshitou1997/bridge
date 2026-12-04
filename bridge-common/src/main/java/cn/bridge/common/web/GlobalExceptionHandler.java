package cn.bridge.common.web;

import java.util.List;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.http.HttpHeaders;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ErrorCode;
import cn.bridge.common.error.ServiceException;

import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final MessageSourceAccessor messageSourceAccessor;

    public GlobalExceptionHandler(MessageSourceAccessor messageSourceAccessor) {
        this.messageSourceAccessor = messageSourceAccessor;
    }

    @ExceptionHandler(ServiceException.class)
    public Result<Void> handleServiceException(HttpServletResponse response, ServiceException e) {
        return render(response, e.getErrorCode(), e.getArgs());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public Result<List<ValidationError>> handleValidation(HttpServletResponse response,
            MethodArgumentNotValidException e) {
        response.setStatus(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getStatus().value());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        Locale locale = LocaleContextHolder.getLocale();
        List<ValidationError> errors = e.getBindingResult().getFieldErrors().stream()
                .map(fe -> new ValidationError(fe.getField(), messageSourceAccessor.getMessage(fe, locale)))
                .toList();
        return new Result<>(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode(),
                messageSourceAccessor.getMessage(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getMessage(),
                        (Object[]) null, locale),
                errors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public Result<List<ValidationError>> handleConstraintViolation(HttpServletResponse response,
            ConstraintViolationException e) {
        response.setStatus(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getStatus().value());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        List<ValidationError> errors = e.getConstraintViolations().stream()
                .map(v -> new ValidationError(v.getPropertyPath().toString(), v.getMessage()))
                .toList();
        return new Result<>(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode(),
                messageSourceAccessor.getMessage(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getMessage(),
                        (Object[]) null, LocaleContextHolder.getLocale()),
                errors);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public Result<Void> handleNotFound(HttpServletResponse response, Exception e) {
        return render(response, CommonErrorCodeEnum.COMMON_NOT_FOUND);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public Result<Void> handleMethodNotAllowed(HttpServletResponse response,
            HttpRequestMethodNotSupportedException e) {
        return render(response, CommonErrorCodeEnum.COMMON_METHOD_NOT_ALLOWED);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public Result<Void> handleUnsupportedMediaType(HttpServletResponse response,
            HttpMediaTypeNotSupportedException e) {
        return render(response, CommonErrorCodeEnum.COMMON_UNSUPPORTED_MEDIA_TYPE);
    }

    @ExceptionHandler(Exception.class)
    public Result<Void> handleUnexpected(HttpServletResponse response, Exception e) {
        if (e instanceof ErrorResponse errorResponse && errorResponse.getStatusCode().is4xxClientError()) {
            return render(response, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        }
        log.error("unhandled exception", e);
        return render(response, CommonErrorCodeEnum.COMMON_INTERNAL_ERROR);
    }

    private Result<Void> render(HttpServletResponse response, ErrorCode errorCode, Object... args) {
        response.setStatus(errorCode.getStatus().value());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        Locale locale = LocaleContextHolder.getLocale();
        return Result.fail(errorCode, messageSourceAccessor.getMessage(errorCode.getMessage(), args, locale));
    }
}
