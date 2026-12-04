package cn.bridge.common.i18n;

import org.junit.jupiter.api.Test;

import cn.bridge.common.error.CommonErrorCodeEnum;

import static org.assertj.core.api.Assertions.assertThat;

class LocaleKeysTest {

    @Test
    void errorCodeKeyStripsFamilySuffixAndSemanticPrefix() {
        assertThat(CommonErrorCodeEnum.COMMON_SESSION_EXPIRED.getLocaleKey())
                .isEqualTo("error.common.session-expired");
    }

    @Test
    void messageAttributeAppendsToBaseKey() {
        assertThat(CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID.getMessage())
                .isEqualTo("error.common.upstream-invalid.message");
    }

    @Test
    void dictKeyDerivesSemanticNameAndKebabValue() {
        assertThat(LocaleKeys.baseKey("dict", SampleStatusEnum.ACTIVE)).isEqualTo("dict.sample-status.active");
        assertThat(LocaleKeys.baseKey("dict", SampleStatusEnum.PARTIALLY_READY))
                .isEqualTo("dict.sample-status.partially-ready");
        assertThat(LocaleKeys.dictName(SampleStatusEnum.class)).isEqualTo("sample-status");
    }

    private enum SampleStatusEnum implements Localizable {
        ACTIVE, PARTIALLY_READY;

        @Override
        public String getLocaleKey() {
            return LocaleKeys.baseKey("dict", this);
        }
    }
}
