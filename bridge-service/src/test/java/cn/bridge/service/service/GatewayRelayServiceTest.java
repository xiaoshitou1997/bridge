package cn.bridge.service.service;

import cn.bridge.BridgeFixture;
import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.github.tomakehurst.wiremock.stubbing.Scenario;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GatewayRelayServiceTest extends BridgeFixture {

    private static final String JWT_HEADER = "X-OpenWebUI-User-Jwt";

    private String validJwt() {
        return JWT.create().withIssuer("open-webui").withClaim("email", EMAIL)
                .withIssuedAt(Date.from(Instant.now()))
                .withExpiresAt(Date.from(Instant.now().plusSeconds(300)))
                .sign(Algorithm.HMAC256(FORWARD_SECRET));
    }

    private MockHttpServletRequest getRequest(String uri) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
        request.setRequestURI(uri);
        request.addHeader(JWT_HEADER, validJwt());
        return request;
    }

    @Test
    void relaysModelsWithUserActiveKeyAndHidesImageModels() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        relayService.relay(getRequest("/v1/models"), response);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).contains("gpt-test").doesNotContain("gpt-image-2")
                .doesNotContain("dall-e-3");
        server.verify(getRequestedFor(urlPathEqualTo("/v1/models"))
                .withHeader("Authorization", equalTo("Bearer " + EXISTING_KEY)));
        server.verify(0, getRequestedFor(urlPathEqualTo("/v1/models"))
                .withHeader(JWT_HEADER, equalTo(validJwt())));
    }

    @Test
    void catalogKeepsImageModelsWhenAutoHideOff() throws Exception {
        Map<String, String> off = env();
        off.put("BRIDGE_HIDE_IMAGE_MODELS", "false");
        rebuildComponents(off);
        MockHttpServletResponse response = new MockHttpServletResponse();
        relayService.relay(getRequest("/v1/models"), response);
        assertThat(response.getContentAsString()).contains("gpt-image-2").contains("gpt-test");
    }

    @Test
    void allowlistOverridesAutoHide() throws Exception {
        Map<String, String> filtered = env();
        filtered.put("BRIDGE_VISIBLE_MODELS", "gpt-test,gpt-image-2");
        rebuildComponents(filtered);
        MockHttpServletResponse response = new MockHttpServletResponse();
        relayService.relay(getRequest("/v1/models"), response);
        assertThat(response.getContentAsString()).contains("gpt-test").contains("gpt-image-2")
                .doesNotContain("sensenova");
    }

    @Test
    void catalogErrorPassesThroughUnfiltered() throws Exception {
        server.stubFor(get(urlPathEqualTo("/v1/models")).atPriority(1)
                .willReturn(aResponse().withStatus(500).withBody("{\"error\":\"boom\"}")));
        MockHttpServletResponse response = new MockHttpServletResponse();
        relayService.relay(getRequest("/v1/models"), response);
        assertThat(response.getStatus()).isEqualTo(500);
        assertThat(response.getContentAsString()).contains("boom");
    }

    @Test
    void missingJwtFailsClosed() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/v1/models");
        request.setRequestURI("/v1/models");
        assertThatThrownBy(() -> relayService.relay(request, new MockHttpServletResponse()))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_UNAUTHORIZED));
    }

    @Test
    void unknownUserAutoProvisionsAndRelays() throws Exception {
        stubNoUserNoKey();
        MockHttpServletResponse response = new MockHttpServletResponse();
        relayService.relay(getRequest("/v1/models"), response);
        assertThat(response.getStatus()).isEqualTo(200);
        server.verify(1, postRequestedFor(urlPathEqualTo("/api/v1/admin/users")));
        server.verify(getRequestedFor(urlPathEqualTo("/v1/models"))
                .withHeader("Authorization", equalTo("Bearer " + PROVISIONED_KEY)));
    }

    @Test
    void postChatCompletionRelaysBodyAndKey() throws Exception {
        String body = "{\"model\":\"gpt-test\",\"messages\":[{\"role\":\"user\",\"content\":\"hi\"}]}";
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/chat/completions");
        request.setRequestURI("/v1/chat/completions");
        request.addHeader(JWT_HEADER, validJwt());
        request.setContentType("application/json");
        request.setContent(body.getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        relayService.relay(request, response);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString()).contains("\"ok\"");
        server.verify(postRequestedFor(urlPathEqualTo("/v1/chat/completions"))
                .withHeader("Authorization", equalTo("Bearer " + EXISTING_KEY))
                .withRequestBody(equalTo(body)));
    }

    @Test
    void upstream401InvalidatesCacheAndRetriesOnce() throws Exception {
        server.stubFor(post(urlPathEqualTo("/v1/chat/completions"))
                .inScenario("revoked").whenScenarioStateIs(Scenario.STARTED)
                .willSetStateTo("Retried")
                .willReturn(aResponse().withStatus(401).withHeader("Content-Type", "application/json")
                        .withBody("{\"error\":{\"message\":\"revoked\"}}")));
        server.stubFor(post(urlPathEqualTo("/v1/chat/completions"))
                .inScenario("revoked").whenScenarioStateIs("Retried")
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"choices\":[]}")));
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/chat/completions");
        request.setRequestURI("/v1/chat/completions");
        request.addHeader(JWT_HEADER, validJwt());
        request.setContentType("application/json");
        request.setContent("{}".getBytes(StandardCharsets.UTF_8));
        MockHttpServletResponse response = new MockHttpServletResponse();
        relayService.relay(request, response);
        assertThat(response.getStatus()).isEqualTo(200);
        server.verify(2, postRequestedFor(urlPathEqualTo("/v1/chat/completions")));
    }

    @Test
    void queryStringsArePreserved() throws Exception {
        MockHttpServletRequest request = getRequest("/v1/models");
        request.setQueryString("refresh=true");
        relayService.relay(request, new MockHttpServletResponse());
        server.verify(getRequestedFor(urlPathEqualTo("/v1/models"))
                .withQueryParam("refresh", equalTo("true")));
    }

    @Test
    void oversizedBodyFailsClosed() {
        Map<String, String> tiny = env();
        tiny.put("BRIDGE_GATEWAY_MAX_BODY_SIZE", "4B");
        rebuildComponents(tiny);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/chat/completions");
        request.setRequestURI("/v1/chat/completions");
        request.addHeader(JWT_HEADER, validJwt());
        request.setContent("0123456789".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> relayService.relay(request, new MockHttpServletResponse()))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(GatewayErrorCodeEnum.GATEWAY_REQUEST_BODY_TOO_LARGE));
    }

    @Test
    void adminUnavailableFailsClosed() {
        server.stubFor(post(urlPathEqualTo("/api/v1/auth/login")).atPriority(1)
                .willReturn(aResponse().withStatus(401).withHeader("Content-Type", "application/json")
                        .withBody("{}")));
        assertThatThrownBy(() -> relayService.relay(getRequest("/v1/models"), new MockHttpServletResponse()))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE));
    }
}
