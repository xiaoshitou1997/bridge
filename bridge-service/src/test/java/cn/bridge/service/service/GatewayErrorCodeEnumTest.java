package cn.bridge.service.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ErrorCode;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayErrorCodeEnumTest {

    @Test
    void codesRunSequentiallyInDedicatedGatewayDomain() {
        for (GatewayErrorCodeEnum errorCode : GatewayErrorCodeEnum.values()) {
            assertThat(errorCode.getCode()).isEqualTo(101000 + errorCode.ordinal() + 1);
            assertThat(errorCode.getStatus()).isNotNull();
        }
    }

    @Test
    void constantNamesCarryModulePrefix() {
        for (GatewayErrorCodeEnum errorCode : GatewayErrorCodeEnum.values()) {
            assertThat(errorCode.name()).startsWith("GATEWAY_");
        }
    }

    @Test
    void messageKeysDeriveByFixedRule() {
        assertThat(GatewayErrorCodeEnum.GATEWAY_USER_NOT_PROVISIONED.getMessage())
                .isEqualTo("error.gateway.user-not-provisioned.message");
        assertThat(GatewayErrorCodeEnum.GATEWAY_SUB2API_RATE_LIMITED.getMessage())
                .isEqualTo("error.gateway.sub2-api-rate-limited.message");
        for (GatewayErrorCodeEnum errorCode : GatewayErrorCodeEnum.values()) {
            assertThat(errorCode.getMessage()).isEqualTo(errorCode.getLocaleKey() + ".message");
            assertThat(errorCode.getLocaleKey()).startsWith("error.gateway.");
        }
    }

    @Test
    void codesUniqueAcrossAllErrorEnums() {
        List<ErrorCode> all = new ArrayList<>(Arrays.asList(GatewayErrorCodeEnum.values()));
        all.addAll(Arrays.asList(CommonErrorCodeEnum.values()));
        Set<Integer> codes = new HashSet<>();
        for (ErrorCode errorCode : all) {
            assertThat(codes.add(errorCode.getCode()))
                    .as("duplicate error code: %s", errorCode.getCode())
                    .isTrue();
        }
    }

    @Test
    void universalDomainStaysInSegment100() {
        for (CommonErrorCodeEnum errorCode : CommonErrorCodeEnum.values()) {
            assertThat(errorCode.getCode() / 1000).isEqualTo(100);
        }
    }

    @Test
    void noBusinessSideCatchAllConstant() {
        assertThat(GatewayErrorCodeEnum.values()).extracting(Enum::name)
                .doesNotContain("INTERNAL_ERROR", "OPERATION_FAILED", "REQUEST_FAILED", "BIZ_ERROR");
    }
}
