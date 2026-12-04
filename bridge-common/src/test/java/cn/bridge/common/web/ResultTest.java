package cn.bridge.common.web;

import org.junit.jupiter.api.Test;

import cn.bridge.common.error.CommonErrorCodeEnum;

import static org.assertj.core.api.Assertions.assertThat;

class ResultTest {

    @Test
    void successCarriesSuccessCodeAndProtocolMessage() {
        Result<String> result = Result.success("payload");
        assertThat(result.code()).isEqualTo(100000);
        assertThat(result.message()).isEqualTo("success");
        assertThat(result.data()).isEqualTo("payload");
        assertThat(result.isSuccess()).isTrue();
    }

    @Test
    void successVoidHasNullData() {
        Result<Void> result = Result.success();
        assertThat(result.code()).isEqualTo(100000);
        assertThat(result.data()).isNull();
        assertThat(result.isSuccess()).isTrue();
    }

    @Test
    void failCarriesErrorCodeAndRenderedMessage() {
        Result<Void> result = Result.fail(CommonErrorCodeEnum.COMMON_FORBIDDEN, "没有执行该操作所需的权限");
        assertThat(result.code()).isEqualTo(100006);
        assertThat(result.message()).isEqualTo("没有执行该操作所需的权限");
        assertThat(result.data()).isNull();
        assertThat(result.isSuccess()).isFalse();
    }
}
