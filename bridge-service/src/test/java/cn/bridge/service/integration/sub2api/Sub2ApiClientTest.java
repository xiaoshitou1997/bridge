package cn.bridge.service.integration.sub2api;

import org.junit.jupiter.api.Test;

import cn.bridge.BridgeFixture;
import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;
import cn.bridge.service.service.GatewayErrorCodeEnum;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class Sub2ApiClientTest extends BridgeFixture {

    @Test
    void adminTokenMintedOnceAndCached() {
        assertThat(sub2api.obtainAdminToken()).isEqualTo("admin-access");
        assertThat(sub2api.obtainAdminToken()).isEqualTo("admin-access");
        server.verify(1, postRequestedFor(urlPathEqualTo("/api/v1/auth/login")));
    }

    @Test
    void adminLoginFailureMapsToUnavailable() {
        server.stubFor(post(urlPathEqualTo("/api/v1/auth/login")).atPriority(1)
                .willReturn(aResponse().withStatus(401).withHeader("Content-Type", "application/json")
                        .withBody("{}")));
        assertThatThrownBy(() -> sub2api.obtainAdminToken())
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE));
    }

    @Test
    void getUserIdMatchesEmailExactly() {
        assertThat(sub2api.getUserIdByEmail(EMAIL)).isEqualTo(1);
    }

    @Test
    void getUserIdIgnoresFuzzySearchHits() {
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users")).atPriority(1)
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"items\":[{\"id\":9,\"email\":\"test@example.com.org\"}],"
                                + "\"pages\":1}}")));
        assertThatThrownBy(() -> sub2api.getUserIdByEmail(EMAIL))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(GatewayErrorCodeEnum.GATEWAY_USER_NOT_PROVISIONED));
    }

    @Test
    void getUserKeyPicksLowestActiveId() {
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users/1/api-keys")).atPriority(1)
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"items\":["
                                + "{\"id\":50,\"key\":\"sk-later\",\"status\":\"active\"},"
                                + "{\"id\":10,\"key\":\"sk-disabled\",\"status\":\"disabled\"},"
                                + "{\"id\":42,\"key\":\"sk-first\",\"status\":\"active\"}],\"pages\":1}}")));
        assertThat(sub2api.getUserKey(1)).isEqualTo("sk-first");
    }

    @Test
    void getUserKeyWithoutActiveKeyFailsWithNotProvisioned() {
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users/1/api-keys")).atPriority(1)
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"items\":[],\"pages\":1}}")));
        assertThatThrownBy(() -> sub2api.getUserKey(1))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(GatewayErrorCodeEnum.GATEWAY_USER_NOT_PROVISIONED));
    }

    @Test
    void rateLimitedMapsTo429WithRetryAfterArg() {
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users")).atPriority(1)
                .willReturn(aResponse().withStatus(429).withHeader("Retry-After", "30")
                        .withHeader("Content-Type", "application/json").withBody("{}")));
        assertThatThrownBy(() -> sub2api.getUserIdByEmail(EMAIL))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> {
                    ServiceException failure = (ServiceException) thrown;
                    assertThat(failure.getErrorCode()).isEqualTo(GatewayErrorCodeEnum.GATEWAY_SUB2API_RATE_LIMITED);
                    assertThat(failure.getArgs()).containsExactly("30");
                });
    }

    @Test
    void malformedPageShapeFailsAsUpstreamInvalid() {
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users")).atPriority(1)
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":0,\"data\":{\"items\":\"not-an-array\",\"pages\":1}}")));
        assertThatThrownBy(() -> sub2api.getUserIdByEmail(EMAIL))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID));
    }

    @Test
    void identityConflictMapsTo409() {
        server.stubFor(post(urlPathEqualTo("/api/v1/admin/users/1/auth-identities")).atPriority(1)
                .willReturn(aResponse().withStatus(409).withHeader("Content-Type", "application/json")
                        .withBody("{}")));
        assertThatThrownBy(() -> sub2api.bindAuthIdentity(1,
                new IdentityBinding("oidc", OIDC_ISSUER, "sub-123", OIDC_ISSUER, "bridge")))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(GatewayErrorCodeEnum.GATEWAY_IDENTITY_CONFLICT));
    }

    @Test
    void createUserRejectionReturnsSentinelForLookupFallback() {
        server.stubFor(post(urlPathEqualTo("/api/v1/admin/users")).atPriority(1)
                .willReturn(aResponse().withStatus(400).withHeader("Content-Type", "application/json")
                        .withBody("{\"code\":1,\"message\":\"email exists\"}")));
        assertThat(sub2api.createUser(new CreateUser(EMAIL, "pw", "user", "note"))).isEqualTo(-1);
    }
}
