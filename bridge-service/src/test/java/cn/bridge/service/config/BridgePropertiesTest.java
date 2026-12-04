package cn.bridge.service.config;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import cn.bridge.BridgeFixture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class BridgePropertiesTest {

    private Map<String, String> env() {
        Map<String, String> env = new HashMap<>();
        env.put("BRIDGE_SUB2API_URL", "http://127.0.0.1:1");
        env.put("BRIDGE_ADMIN_EMAIL", BridgeFixture.ADMIN_EMAIL);
        env.put("BRIDGE_ADMIN_PASSWORD", BridgeFixture.ADMIN_PASSWORD);
        env.put("BRIDGE_FORWARD_JWT_SECRET", BridgeFixture.FORWARD_SECRET);
        env.put("BRIDGE_SUB2API_IMPERSONATION_SECRET", BridgeFixture.IMPERSONATION_SECRET);
        return env;
    }

    @Test
    void validConfigurationBinds() {
        BridgeProperties bound = TestConfig.bridge(env());
        assertThat(bound.getSub2apiUrl()).isEqualTo("http://127.0.0.1:1");
        assertThat(bound.getAdminEmail()).isEqualTo(BridgeFixture.ADMIN_EMAIL);
        assertThat(bound.getDefaultGroupId()).isEqualTo(1);
        assertThat(bound.isHideImageModels()).isTrue();
        assertThat(bound.isAutoBind()).isTrue();
    }

    @Test
    void groupOverrideBinds() {
        Map<String, String> overridden = env();
        overridden.put("BRIDGE_DEFAULT_GROUP_ID", "3");
        assertThat(TestConfig.bridge(overridden).getDefaultGroupId()).isEqualTo(3);
    }

    @Test
    void visibleModelsBindAsListWithTrimming() {
        assertThat(TestConfig.bridge(env()).getVisibleModels()).isEmpty();
        Map<String, String> listed = env();
        listed.put("BRIDGE_VISIBLE_MODELS", "model-a,model-b");
        assertThat(TestConfig.bridge(listed).getVisibleModels()).isEqualTo(List.of("model-a", "model-b"));
    }

    @Test
    void hideImageModelsToggleBinds() {
        Map<String, String> off = env();
        off.put("BRIDGE_HIDE_IMAGE_MODELS", "false");
        assertThat(TestConfig.bridge(off).isHideImageModels()).isFalse();
    }

    @Test
    void invalidToggleRejected() {
        Map<String, String> invalid = env();
        invalid.put("BRIDGE_HIDE_IMAGE_MODELS", "banana");
        assertThatThrownBy(() -> TestConfig.bridge(invalid)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void missingRequiredSettingsRejected() {
        for (String key : new String[] {"BRIDGE_ADMIN_EMAIL", "BRIDGE_ADMIN_PASSWORD",
                "BRIDGE_FORWARD_JWT_SECRET", "BRIDGE_SUB2API_IMPERSONATION_SECRET"}) {
            Map<String, String> invalid = env();
            invalid.remove(key);
            assertThatThrownBy(() -> TestConfig.bridge(invalid)).isInstanceOf(RuntimeException.class);
        }
    }

    @Test
    void weakSecretsRejected() {
        Map<String, String> weakForward = env();
        weakForward.put("BRIDGE_FORWARD_JWT_SECRET", "short");
        assertThatThrownBy(() -> TestConfig.bridge(weakForward)).isInstanceOf(RuntimeException.class);
        Map<String, String> weakImpersonation = env();
        weakImpersonation.put("BRIDGE_SUB2API_IMPERSONATION_SECRET", "short");
        assertThatThrownBy(() -> TestConfig.bridge(weakImpersonation)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void invalidGroupRejected() {
        Map<String, String> invalid = env();
        invalid.put("BRIDGE_DEFAULT_GROUP_ID", "0");
        assertThatThrownBy(() -> TestConfig.bridge(invalid)).isInstanceOf(RuntimeException.class);
    }

    @Test
    void logtoSettingsBindAsOptional() {
        BridgeProperties bound = TestConfig.bridge(env());
        assertThat(bound.getLogtoApiBaseUrl()).isEmpty();
        assertThat(bound.getLogtoClientId()).isEmpty();
        assertThat(bound.getLogtoResource()).isEqualTo("https://default.logto.app/api");
        assertThat(bound.getSub2apiOidcIssuer()).isEmpty();
    }

    @Test
    void gatewayAndOutboundDefaultsBind() {
        GatewayProperties gateway = TestConfig.gateway(env());
        assertThat(gateway.getMaxBodySize().toBytes()).isEqualTo(32L * 1024 * 1024);
        assertThat(gateway.getKeyCacheTtl()).hasMinutes(5);
        assertThat(gateway.getMaxCatalogPages()).isEqualTo(100);
        OutboundProperties outbound = TestConfig.outbound(env());
        assertThat(outbound.getConnectTimeout()).hasSeconds(10);
        assertThat(outbound.getControlResponseTimeout()).hasSeconds(20);
        assertThat(outbound.getDataResponseTimeout()).hasMinutes(5);
        assertThat(outbound.getMaxResponseBytes()).isEqualTo(2L * 1024 * 1024);
    }
}
