package cn.bridge.common.web;

import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ErrorCode;

public record Result<T>(int code, String message, T data) {

    private static final String SUCCESS_MESSAGE = "success";

    public static Result<Void> success() {
        return new Result<>(CommonErrorCodeEnum.COMMON_SUCCESS.getCode(), SUCCESS_MESSAGE, null);
    }

    public static <T> Result<T> success(T data) {
        return new Result<>(CommonErrorCodeEnum.COMMON_SUCCESS.getCode(), SUCCESS_MESSAGE, data);
    }

    public static <T> Result<T> fail(ErrorCode errorCode, String message) {
        return new Result<>(errorCode.getCode(), message, null);
    }

    public boolean isSuccess() {
        return code == CommonErrorCodeEnum.COMMON_SUCCESS.getCode();
    }
}
