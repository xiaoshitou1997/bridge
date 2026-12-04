package cn.bridge.service.integration.logto;

import java.util.Map;

import org.junit.jupiter.api.Test;

import cn.bridge.BridgeFixture;
import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LogtoClientTest extends BridgeFixture {

    @Test
    void enabledReflectsConfiguration() {
        assertThat(logto.isEnabled()).isTrue();
        Map<String, String> stripped = env();
        stripped.remove("BRIDGE_LOGTO_CLIENT_SECRET");
        rebuildComponents(stripped);
        assertThat(logto.isEnabled()).isFalse();
    }

    @Test
    void mintsTokenAndFindsSubjectByEmail() {
        assertThat(logto.findSubjectByEmail(EMAIL)).isEqualTo("sub-123");
        server.verify(postRequestedFor(urlPathEqualTo("/oidc/token"))
                .withHeader("Content-Type", containing("application/x-www-form-urlencoded"))
                .withRequestBody(containing("grant_type=client_credentials"))
                .withRequestBody(containing("scope=all")));
        server.verify(getRequestedFor(urlPathEqualTo("/api/users"))
                .withHeader("Authorization", equalTo("Bearer logto-access")));
    }

    @Test
    void cachesTokenAcrossCalls() {
        assertThat(logto.findSubjectByEmail(EMAIL)).isEqualTo("sub-123");
        assertThat(logto.findSubjectByEmail(EMAIL)).isEqualTo("sub-123");
        server.verify(1, postRequestedFor(urlPathEqualTo("/oidc/token")));
    }

    @Test
    void returnsNullWhenNoExactEmailMatch() {
        assertThat(logto.findSubjectByEmail("other@example.com")).isNull();
    }

    @Test
    void returnsNullWhenDirectoryEmpty() {
        server.stubFor(get(urlPathEqualTo("/api/users")).atPriority(1)
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("[]")));
        assertThat(logto.findSubjectByEmail(EMAIL)).isNull();
    }

    @Test
    void tokenFailureNormalizesToServiceUnavailable() {
        server.stubFor(post(urlPathEqualTo("/oidc/token")).atPriority(1)
                .willReturn(aResponse().withStatus(500)));
        assertThatThrownBy(() -> logto.findSubjectByEmail(EMAIL))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE));
    }

    @Test
    void searchFailureNormalizesToServiceUnavailable() {
        server.stubFor(get(urlPathEqualTo("/api/users")).atPriority(1)
                .willReturn(aResponse().withStatus(500)));
        assertThatThrownBy(() -> logto.findSubjectByEmail(EMAIL))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE));
    }

    @Test
    void malformedTokenPayloadFailsClosed() {
        server.stubFor(post(urlPathEqualTo("/oidc/token")).atPriority(1)
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"expires_in\":3600}")));
        assertThatThrownBy(() -> logto.findSubjectByEmail(EMAIL))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE));
    }

    @Test
    void disabledClientFailsClosed() {
        Map<String, String> stripped = env();
        stripped.remove("BRIDGE_LOGTO_CLIENT_ID");
        rebuildComponents(stripped);
        assertThatThrownBy(() -> logto.findSubjectByEmail(EMAIL))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE));
    }
}
