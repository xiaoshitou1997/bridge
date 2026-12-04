package cn.bridge.service.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Properties;
import java.util.Set;

import org.junit.jupiter.api.Test;

import cn.bridge.common.error.CommonErrorCodeEnum;

import static org.assertj.core.api.Assertions.assertThat;

class MessageBundleCompletenessTest {

    @Test
    void everyErrorCodeHasBothLocales() throws IOException {
        Properties zh = load("messages_zh_CN.properties");
        Properties en = load("messages_en_US.properties");
        for (GatewayErrorCodeEnum errorCode : GatewayErrorCodeEnum.values()) {
            assertThat(zh.getProperty(errorCode.getMessage()))
                    .as("zh-CN missing %s", errorCode.getMessage()).isNotBlank();
            assertThat(en.getProperty(errorCode.getMessage()))
                    .as("en-US missing %s", errorCode.getMessage()).isNotBlank();
        }
        for (CommonErrorCodeEnum errorCode : CommonErrorCodeEnum.values()) {
            if (errorCode == CommonErrorCodeEnum.COMMON_SUCCESS) {
                continue;
            }
            assertThat(zh.getProperty(errorCode.getMessage()))
                    .as("zh-CN missing %s", errorCode.getMessage()).isNotBlank();
            assertThat(en.getProperty(errorCode.getMessage()))
                    .as("en-US missing %s", errorCode.getMessage()).isNotBlank();
        }
    }

    @Test
    void bundlesHaveIdenticalKeySets() throws IOException {
        Set<String> zh = load("messages_zh_CN.properties").stringPropertyNames();
        Set<String> en = load("messages_en_US.properties").stringPropertyNames();
        assertThat(zh).isEqualTo(en);
    }

    @Test
    void everyKeyTracesToEnumDerivedFamilies() throws IOException {
        Properties zh = load("messages_zh_CN.properties");
        Set<String> expected = new HashSet<>();
        for (CommonErrorCodeEnum errorCode : CommonErrorCodeEnum.values()) {
            if (errorCode != CommonErrorCodeEnum.COMMON_SUCCESS) {
                expected.add(errorCode.getMessage());
            }
        }
        for (GatewayErrorCodeEnum errorCode : GatewayErrorCodeEnum.values()) {
            expected.add(errorCode.getMessage());
        }
        expected.add(ProvisionTextEnum.KEY_NAME.getLocaleKey() + ".label");
        assertThat(zh.stringPropertyNames()).isEqualTo(expected);
        for (String key : zh.stringPropertyNames()) {
            assertThat(key.endsWith(".message") || key.endsWith(".label"))
                    .as("attribute suffix must be from the shared word list: %s", key).isTrue();
        }
    }

    private static Properties load(String resource) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = MessageBundleCompletenessTest.class.getClassLoader()
                .getResourceAsStream(resource)) {
            assertThat(input).as("bundle %s exists", resource).isNotNull();
            properties.load(new InputStreamReader(input, StandardCharsets.UTF_8));
        }
        return properties;
    }
}
