package cn.bridge.common.error;

import java.util.List;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AssertsTest {

    @Test
    void isTruePassesThroughOnConditionMet() {
        Asserts.isTrue(true, CommonErrorCodeEnum.COMMON_PARAM_INVALID);
    }

    @Test
    void isTrueThrowsServiceExceptionWithCodeAndArgs() {
        assertThatThrownBy(() -> Asserts.isTrue(false, CommonErrorCodeEnum.COMMON_PARAM_INVALID, "fieldName"))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> {
                    ServiceException failure = (ServiceException) thrown;
                    assertThat(failure.getErrorCode()).isEqualTo(CommonErrorCodeEnum.COMMON_PARAM_INVALID);
                    assertThat(failure.getArgs()).containsExactly("fieldName");
                });
    }

    @Test
    void notNullReturnsOriginalValue() {
        String value = "present";
        assertThat(Asserts.notNull(value, CommonErrorCodeEnum.COMMON_INTERNAL_ERROR)).isSameAs(value);
    }

    @Test
    void notNullThrowsOnMissingValue() {
        assertThatThrownBy(() -> Asserts.notNull(null, CommonErrorCodeEnum.COMMON_INTERNAL_ERROR))
                .isInstanceOf(ServiceException.class);
    }

    @Test
    void notEmptyReturnsOriginalCollection() {
        List<String> values = List.of("a");
        assertThat(Asserts.notEmpty(values, CommonErrorCodeEnum.COMMON_PARAM_INVALID)).isSameAs(values);
    }

    @Test
    void notEmptyThrowsOnEmptyCollection() {
        assertThatThrownBy(() -> Asserts.notEmpty(List.of(), CommonErrorCodeEnum.COMMON_PARAM_INVALID))
                .isInstanceOf(ServiceException.class);
    }
}
