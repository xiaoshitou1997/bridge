package cn.bridge.common.web;

import org.apache.commons.lang3.StringUtils;

import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.BeanProperty;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;
import tools.jackson.databind.ser.std.StdSerializer;

public final class SensitiveSerializer extends StdSerializer<String> {

    private static final String MASK = "*";

    private final SensitiveType type;

    public SensitiveSerializer() {
        this(null);
    }

    private SensitiveSerializer(SensitiveType type) {
        super(String.class);
        this.type = type;
    }

    @Override
    public ValueSerializer<?> createContextual(SerializationContext context, BeanProperty property) {
        Sensitive annotation = property == null ? null : property.getAnnotation(Sensitive.class);
        return new SensitiveSerializer(annotation == null ? null : annotation.value());
    }

    @Override
    public void serialize(String value, JsonGenerator generator, SerializationContext context) {
        generator.writeString(mask(value, type));
    }

    static String mask(String value, SensitiveType type) {
        if (StringUtils.isEmpty(value) || type == null) {
            return value;
        }
        return switch (type) {
            case PHONE -> keepEnds(value, 3, 4);
            case ID_CARD -> keepEnds(value, 6, 4);
            case NAME -> value.charAt(0) + MASK.repeat(Math.max(value.length() - 1, 1));
            case EMAIL -> emailMask(value);
            case BANK_CARD -> bankCardMask(value);
        };
    }

    private static String keepEnds(String value, int prefixLength, int suffixLength) {
        if (value.length() <= prefixLength + suffixLength) {
            return value;
        }
        int maskedLength = value.length() - prefixLength - suffixLength;
        return value.substring(0, prefixLength) + MASK.repeat(maskedLength)
                + value.substring(value.length() - suffixLength);
    }

    private static String emailMask(String value) {
        int at = StringUtils.indexOf(value, '@');
        if (at <= 0) {
            return value;
        }
        return value.charAt(0) + MASK.repeat(3) + value.substring(at);
    }

    private static String bankCardMask(String value) {
        if (value.length() <= 4) {
            return value;
        }
        return MASK.repeat(value.length() - 4) + value.substring(value.length() - 4);
    }
}
