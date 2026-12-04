package cn.bridge.service.service;

import org.springframework.http.HttpStatus;

import cn.bridge.common.error.ErrorCode;

import lombok.Getter;

@Getter
public enum GatewayErrorCodeEnum implements ErrorCode {

    GATEWAY_USER_NOT_PROVISIONED(HttpStatus.UNAUTHORIZED, 101001),
    GATEWAY_REQUEST_BODY_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, 101002),
    GATEWAY_SUB2API_CREDENTIALS_INVALID(HttpStatus.UNAUTHORIZED, 101003),
    GATEWAY_SUB2API_KEY_DISABLED(HttpStatus.FORBIDDEN, 101004),
    GATEWAY_SUB2API_RATE_LIMITED(HttpStatus.TOO_MANY_REQUESTS, 101005),
    GATEWAY_IDENTITY_CONFLICT(HttpStatus.CONFLICT, 101006);

    private final HttpStatus status;
    private final int code;

    GatewayErrorCodeEnum(HttpStatus status, int code) {
        this.status = status;
        this.code = code;
    }
}
