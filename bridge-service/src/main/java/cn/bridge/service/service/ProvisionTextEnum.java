package cn.bridge.service.service;

import cn.bridge.common.i18n.LocaleKeys;
import cn.bridge.common.i18n.Localizable;

public enum ProvisionTextEnum implements Localizable {

    KEY_NAME;

    @Override
    public String getLocaleKey() {
        return LocaleKeys.baseKey("dict", this);
    }
}
