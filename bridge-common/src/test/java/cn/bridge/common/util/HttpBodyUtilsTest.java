package cn.bridge.common.util;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class HttpBodyUtilsTest {

    @Test
    void readsBodyWithinLimit() throws IOException {
        byte[] body = "hello".getBytes(StandardCharsets.UTF_8);
        byte[] read = HttpBodyUtils.readLimited(new ByteArrayInputStream(body), 10,
                CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        assertThat(read).isEqualTo(body);
    }

    @Test
    void readsBodyExactlyAtLimit() throws IOException {
        byte[] body = "12345".getBytes(StandardCharsets.UTF_8);
        assertThat(HttpBodyUtils.readLimited(new ByteArrayInputStream(body), 5,
                CommonErrorCodeEnum.COMMON_PARAM_INVALID)).isEqualTo(body);
    }

    @Test
    void rejectsBodyOverLimitWithGivenErrorCode() {
        byte[] body = "123456".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> HttpBodyUtils.readLimited(new ByteArrayInputStream(body), 5,
                CommonErrorCodeEnum.COMMON_PARAM_INVALID))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_PARAM_INVALID));
    }

    @Test
    void emptyBodyReadsAsEmptyArray() throws IOException {
        assertThat(HttpBodyUtils.readLimited(new ByteArrayInputStream(new byte[0]), 0,
                CommonErrorCodeEnum.COMMON_PARAM_INVALID)).isEmpty();
    }
}