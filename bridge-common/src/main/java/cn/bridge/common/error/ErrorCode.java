package cn.bridge.common.error;

import org.springframework.http.HttpStatus;

import cn.bridge.common.i18n.LocaleKeys;
import cn.bridge.common.i18n.Localizable;

public interface ErrorCode extends Localizable {

    HttpStatus getStatus();

    int getCode();

    @Override
    default String getLocaleKey() {
        return LocaleKeys.baseKey("error", (Enum<?>) this);
    }

    default String getMessage() {
        return getLocaleKey() + ".message";
    }
}
