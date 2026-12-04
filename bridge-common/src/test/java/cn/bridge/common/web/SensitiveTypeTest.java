package cn.bridge.common.web;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class SensitiveTypeTest {

    @Test
    void phoneKeepsFirstThreeAndLastFour() {
        assertThat(SensitiveSerializer.mask("13812345678", SensitiveType.PHONE)).isEqualTo("138****5678");
    }

    @Test
    void idCardKeepsFirstSixAndLastFour() {
        assertThat(SensitiveSerializer.mask("110101199001011234", SensitiveType.ID_CARD))
                .isEqualTo("110101********1234");
    }

    @Test
    void nameKeepsSurnameOnly() {
        assertThat(SensitiveSerializer.mask("张三丰", SensitiveType.NAME)).isEqualTo("张**");
    }

    @Test
    void emailKeepsFirstCharAndDomain() {
        assertThat(SensitiveSerializer.mask("user@example.com", SensitiveType.EMAIL))
                .isEqualTo("u***@example.com");
    }

    @Test
    void bankCardKeepsLastFour() {
        assertThat(SensitiveSerializer.mask("6222021234567890", SensitiveType.BANK_CARD))
                .isEqualTo("************7890");
    }

    @Test
    void shortAndMissingValuesPassThroughUnmasked() {
        assertThat(SensitiveSerializer.mask("123", SensitiveType.PHONE)).isEqualTo("123");
        assertThat(SensitiveSerializer.mask("7890", SensitiveType.BANK_CARD)).isEqualTo("7890");
        assertThat(SensitiveSerializer.mask(null, SensitiveType.PHONE)).isNull();
        assertThat(SensitiveSerializer.mask("plain", null)).isEqualTo("plain");
    }
}
