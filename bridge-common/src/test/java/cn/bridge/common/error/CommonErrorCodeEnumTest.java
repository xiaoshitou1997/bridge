package cn.bridge.common.error;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CommonErrorCodeEnumTest {

    @Test
    void catalogCodesMatchUniversalDomainAllocation() {
        assertThat(CommonErrorCodeEnum.COMMON_SUCCESS.getCode()).isEqualTo(100000);
        assertThat(CommonErrorCodeEnum.COMMON_INTERNAL_ERROR.getCode()).isEqualTo(100001);
        assertThat(CommonErrorCodeEnum.COMMON_PARAM_INVALID.getCode()).isEqualTo(100002);
        assertThat(CommonErrorCodeEnum.COMMON_UNAUTHORIZED.getCode()).isEqualTo(100003);
        assertThat(CommonErrorCodeEnum.COMMON_SESSION_EXPIRED.getCode()).isEqualTo(100004);
        assertThat(CommonErrorCodeEnum.COMMON_LOGIN_FAILED.getCode()).isEqualTo(100005);
        assertThat(CommonErrorCodeEnum.COMMON_FORBIDDEN.getCode()).isEqualTo(100006);
        assertThat(CommonErrorCodeEnum.COMMON_NOT_FOUND.getCode()).isEqualTo(100007);
        assertThat(CommonErrorCodeEnum.COMMON_METHOD_NOT_ALLOWED.getCode()).isEqualTo(100008);
        assertThat(CommonErrorCodeEnum.COMMON_UNSUPPORTED_MEDIA_TYPE.getCode()).isEqualTo(100009);
        assertThat(CommonErrorCodeEnum.COMMON_TOO_MANY_REQUESTS.getCode()).isEqualTo(100010);
        assertThat(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE.getCode()).isEqualTo(100011);
        assertThat(CommonErrorCodeEnum.COMMON_CONFLICT.getCode()).isEqualTo(100012);
        assertThat(CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID.getCode()).isEqualTo(100013);
    }

    @Test
    void allCodesStayInUniversalDomainWithHttpStatus() {
        for (CommonErrorCodeEnum errorCode : CommonErrorCodeEnum.values()) {
            assertThat(errorCode.getCode()).isBetween(100000, 100013);
            assertThat(errorCode.getCode() / 1000).isEqualTo(100);
            assertThat(errorCode.getStatus()).isNotNull();
        }
    }

    @Test
    void codesAreUniqueWithinEnum() {
        Set<Integer> codes = new HashSet<>();
        Arrays.stream(CommonErrorCodeEnum.values()).map(CommonErrorCodeEnum::getCode).forEach(codes::add);
        assertThat(codes).hasSize(CommonErrorCodeEnum.values().length);
    }

    @Test
    void messageKeysDeriveByFixedRule() {
        assertThat(CommonErrorCodeEnum.COMMON_INTERNAL_ERROR.getLocaleKey())
                .isEqualTo("error.common.internal-error");
        assertThat(CommonErrorCodeEnum.COMMON_SESSION_EXPIRED.getLocaleKey())
                .isEqualTo("error.common.session-expired");
        assertThat(CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID.getMessage())
                .isEqualTo("error.common.upstream-invalid.message");
        for (CommonErrorCodeEnum errorCode : CommonErrorCodeEnum.values()) {
            assertThat(errorCode.getMessage()).isEqualTo(errorCode.getLocaleKey() + ".message");
            assertThat(errorCode.getLocaleKey()).startsWith("error.common.");
        }
    }
}
