package cn.bridge.service.service;

import cn.bridge.BridgeFixture;
import cn.bridge.common.error.ServiceException;

import com.github.tomakehurst.wiremock.stubbing.Scenario;

import java.util.Map;

import org.junit.jupiter.api.Test;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.putRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserProvisionerTest extends BridgeFixture {

    @Test
    void derivedPasswordIsDeterministicAndLong() {
        String first = provisioner.derivedPassword(EMAIL);
        assertThat(provisioner.derivedPassword(EMAIL)).isEqualTo(first);
        assertThat(first.length()).isGreaterThanOrEqualTo(43);
        assertThat(provisioner.derivedPassword("other@example.com")).isNotEqualTo(first);
    }

    @Test
    void derivedPasswordDependsOnSecret() {
        String original = provisioner.derivedPassword(EMAIL);
        Map<String, String> rotated = env();
        rotated.put("BRIDGE_SUB2API_IMPERSONATION_SECRET", IMPERSONATION_SECRET + "x");
        rebuildComponents(rotated);
        assertThat(provisioner.derivedPassword(EMAIL)).isNotEqualTo(original);
    }

    @Test
    void derivedUsernameIsDeterministicAndSanitized() {
        String first = provisioner.derivedUsername("user.name+tag@example.com");
        assertThat(provisioner.derivedUsername("user.name+tag@example.com")).isEqualTo(first);
        assertThat(first).matches("[a-z0-9_]{1,15}_[0-9a-f]{8}");
        assertThat(provisioner.derivedUsername("other@example.com")).isNotEqualTo(first);
    }

    @Test
    void keyNameRendersByLocaleBundle() {
        assertThat(messages.getMessage(ProvisionTextEnum.KEY_NAME.getLocaleKey() + ".label"))
                .isNotBlank();
    }

    @Test
    void autoBindFiresAfterProvisioning() {
        stubNoUserNoKey();
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users"))
                .inScenario("provision").whenScenarioStateIs("Created")
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"items\":[{\"id\":1,\"email\":\"" + EMAIL
                                + "\"}],\"pages\":1}}")));
        server.stubFor(post(urlPathEqualTo("/api/v1/admin/users"))
                .inScenario("provision").whenScenarioStateIs(Scenario.STARTED)
                .willSetStateTo("Created")
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"id\":1}}")));
        assertThat(provisioner.ensureKey(EMAIL)).isEqualTo(PROVISIONED_KEY);
        server.verify(postRequestedFor(urlPathEqualTo("/api/v1/admin/users/1/auth-identities"))
                .withRequestBody(containing("\"provider_subject\":\"sub-123\""))
                .withRequestBody(containing("\"bound_by\":\"bridge\"")));
    }

    @Test
    void autoBindFailureDoesNotBreakProvisioning() {
        stubNoUserNoKey();
        server.stubFor(post(urlPathEqualTo("/api/v1/admin/users/1/auth-identities"))
                .willReturn(aResponse().withStatus(500)));
        assertThat(provisioner.ensureKey(EMAIL)).isEqualTo(PROVISIONED_KEY);
    }

    @Test
    void autoBindSkippedWhenDisabled() {
        Map<String, String> stripped = env();
        stripped.remove("BRIDGE_LOGTO_API_BASE_URL");
        stripped.remove("BRIDGE_LOGTO_TOKEN_ENDPOINT");
        stripped.remove("BRIDGE_SUB2API_OIDC_ISSUER");
        rebuildComponents(stripped);
        stubNoUserNoKey();
        provisioner.ensureKey(EMAIL);
        server.verify(0, postRequestedFor(urlPathEqualTo("/oidc/token")));
        server.verify(0, postRequestedFor(urlPathEqualTo("/api/v1/admin/users/1/auth-identities")));
    }

    @Test
    void selfHealRecoversPasswordDrift() {
        stubExistingUserWithKey();
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users/1/api-keys"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"items\":[],\"pages\":1}}")));
        server.stubFor(post(urlPathEqualTo("/api/v1/auth/login"))
                .withRequestBody(containing(EMAIL))
                .inScenario("drift").whenScenarioStateIs(Scenario.STARTED)
                .willSetStateTo("Healed")
                .willReturn(aResponse().withStatus(401).withHeader("Content-Type", "application/json")
                        .withBody("{}")));
        server.stubFor(post(urlPathEqualTo("/api/v1/auth/login"))
                .withRequestBody(containing(EMAIL))
                .inScenario("drift").whenScenarioStateIs("Healed")
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"access_token\":\"user-access\",\"expires_in\":3600}}")));
        assertThat(provisioner.ensureKey(EMAIL)).isEqualTo(PROVISIONED_KEY);
        server.verify(putRequestedFor(urlPathEqualTo("/api/v1/admin/users/1"))
                .withRequestBody(containing("password")));
    }

    @Test
    void selfHealSkipsBootstrapAdmin() {
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"items\":[{\"id\":1,\"email\":\"" + ADMIN_EMAIL
                                + "\"}],\"pages\":1}}")));
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users/1/api-keys"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"items\":[],\"pages\":1}}")));
        server.stubFor(post(urlPathEqualTo("/api/v1/auth/login"))
                .withRequestBody(containing(ADMIN_EMAIL))
                .withRequestBody(containing("\"password\":\""))
                .atPriority(1)
                .willReturn(aResponse().withStatus(401).withHeader("Content-Type", "application/json")
                        .withBody("{}")));
        assertThatThrownBy(() -> provisioner.ensureKey(ADMIN_EMAIL))
                .isInstanceOf(ServiceException.class);
        server.verify(0, putRequestedFor(urlPathEqualTo("/api/v1/admin/users/1")));
    }

    @Test
    void createRejectedFallsBackToLookupThenFailsClosed() {
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"items\":[],\"pages\":1}}")));
        server.stubFor(post(urlPathEqualTo("/api/v1/admin/users"))
                .willReturn(aResponse().withStatus(400).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":1,\"message\":\"email exists\"}")));
        assertThatThrownBy(() -> provisioner.ensureKey(EMAIL))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(GatewayErrorCodeEnum.GATEWAY_USER_NOT_PROVISIONED));
    }
}
