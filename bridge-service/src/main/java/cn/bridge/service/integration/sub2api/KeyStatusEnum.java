package cn.bridge.service.integration.sub2api;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum KeyStatusEnum {

    ACTIVE("active"),
    DISABLED("disabled"),
    UNKNOWN("");

    private final String wireValue;

    KeyStatusEnum(String wireValue) {
        this.wireValue = wireValue;
    }

    @JsonValue
    public String wireValue() {
        return wireValue;
    }

    @JsonCreator
    public static KeyStatusEnum fromWireValue(String value) {
        for (KeyStatusEnum status : values()) {
            if (status.wireValue.equalsIgnoreCase(value)) {
                return status;
            }
        }
        return UNKNOWN;
    }
}
