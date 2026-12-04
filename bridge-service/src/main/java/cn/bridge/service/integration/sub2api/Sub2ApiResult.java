package cn.bridge.service.integration.sub2api;

import org.springframework.http.HttpStatusCode;

import cn.bridge.common.error.Asserts;
import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;
import cn.bridge.service.service.GatewayErrorCodeEnum;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class Sub2ApiResult {

    private static final int ENVELOPE_SUCCESS_CODE = 0;
    private static final int HTTP_TOO_MANY_REQUESTS = 429;
    private static final int HTTP_UNAUTHORIZED = 401;
    private static final int HTTP_FORBIDDEN = 403;

    private final HttpStatusCode status;
    private final String retryAfter;
    private final JsonNode root;
    private final JsonMapper json;

    Sub2ApiResult(HttpStatusCode status, String retryAfter, JsonNode root, JsonMapper json) {
        this.status = status;
        this.retryAfter = retryAfter;
        this.root = root;
        this.json = json;
    }

    boolean isSuccessful() {
        JsonNode code = root.path("code");
        return status.is2xxSuccessful()
                && code.isIntegralNumber() && code.canConvertToInt()
                && code.intValue() == ENVELOPE_SUCCESS_CODE
                && root.hasNonNull("data");
    }

    HttpStatusCode status() {
        return status;
    }

    JsonNode data() {
        if (!isSuccessful()) {
            throw mappedFailure();
        }
        return root.get("data");
    }

    <T> T data(Class<T> type) {
        JsonNode data = data();
        Asserts.isTrue(data.isObject(), CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
        try {
            return json.treeToValue(data, type);
        } catch (JacksonException malformed) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
        }
    }

    ServiceException mappedFailure() {
        int code = status.value();
        if (code == HTTP_TOO_MANY_REQUESTS) {
            return new ServiceException(GatewayErrorCodeEnum.GATEWAY_SUB2API_RATE_LIMITED, retryAfter);
        }
        if (code == HTTP_UNAUTHORIZED) {
            return new ServiceException(GatewayErrorCodeEnum.GATEWAY_SUB2API_CREDENTIALS_INVALID);
        }
        if (code == HTTP_FORBIDDEN) {
            return new ServiceException(GatewayErrorCodeEnum.GATEWAY_SUB2API_KEY_DISABLED);
        }
        return new ServiceException(CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
    }
}
