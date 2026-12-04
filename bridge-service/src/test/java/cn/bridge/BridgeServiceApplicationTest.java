package cn.bridge;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.Date;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;

import static org.assertj.core.api.Assertions.assertThat;

class BridgeServiceApplicationTest extends BridgeFixture {

    private final HttpClient http = HttpClient.newHttpClient();
    private ConfigurableApplicationContext app;

    @AfterEach
    void closeApp() {
        if (app != null) {
            app.close();
        }
    }

    private String validJwt() {
        return JWT.create().withIssuer("open-webui").withClaim("email", EMAIL)
                .withIssuedAt(Date.from(Instant.now()))
                .withExpiresAt(Date.from(Instant.now().plusSeconds(300)))
                .sign(Algorithm.HMAC256(FORWARD_SECRET));
    }

    @Test
    void embeddedServiceStartsAndRelaysGatewayTraffic() throws Exception {
        app = new SpringApplicationBuilder(BridgeServiceApplication.class)
                .run("--server.port=0", "--server.address=127.0.0.1",
                        "--bridge.sub2api-url=" + server.baseUrl(),
                        "--bridge.logto-api-base-url=" + server.baseUrl(),
                        "--bridge.logto-token-endpoint=" + server.baseUrl() + "/oidc/token",
                        "--bridge.admin-email=" + ADMIN_EMAIL,
                        "--bridge.admin-password=" + ADMIN_PASSWORD,
                        "--bridge.forward-jwt-secret=" + FORWARD_SECRET,
                        "--bridge.impersonation-secret=" + IMPERSONATION_SECRET);
        int port = ((ServletWebServerApplicationContext) app).getWebServer().getPort();
        String base = "http://127.0.0.1:" + port;

        assertThat(get(base + "/actuator/health/liveness").statusCode()).isEqualTo(200);
        assertThat(get(base + "/actuator/health/readiness").statusCode()).isEqualTo(200);

        HttpResponse<String> relayed = http.send(HttpRequest.newBuilder(URI.create(base + "/v1/models"))
                .header("X-OpenWebUI-User-Jwt", validJwt()).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(relayed.statusCode()).isEqualTo(200);
        assertThat(relayed.body()).contains("gpt-test").doesNotContain("gpt-image-2");

        HttpResponse<String> unauthenticated = get(base + "/v1/models");
        assertThat(unauthenticated.statusCode()).isEqualTo(401);
        assertThat(unauthenticated.body()).contains("100003");
        assertThat(unauthenticated.headers().firstValue("X-Request-Id")).isPresent();

        HttpResponse<String> notFound = get(base + "/no-such-path");
        assertThat(notFound.statusCode()).isEqualTo(404);
        assertThat(notFound.body()).contains("100007");

        HttpResponse<String> apiDocs = get(base + "/v3/api-docs");
        assertThat(apiDocs.statusCode()).isEqualTo(200);
        assertThat(apiDocs.body()).contains("/v1/**");

        assertThat(get(base + "/actuator/prometheus").statusCode()).isEqualTo(200);
    }

    @Test
    void errorMessagesRenderByRequestLocale() throws Exception {
        app = new SpringApplicationBuilder(BridgeServiceApplication.class)
                .run("--server.port=0", "--server.address=127.0.0.1",
                        "--bridge.sub2api-url=" + server.baseUrl(),
                        "--bridge.logto-api-base-url=" + server.baseUrl(),
                        "--bridge.logto-token-endpoint=" + server.baseUrl() + "/oidc/token",
                        "--bridge.admin-email=" + ADMIN_EMAIL,
                        "--bridge.admin-password=" + ADMIN_PASSWORD,
                        "--bridge.forward-jwt-secret=" + FORWARD_SECRET,
                        "--bridge.impersonation-secret=" + IMPERSONATION_SECRET);
        int port = ((ServletWebServerApplicationContext) app).getWebServer().getPort();
        String base = "http://127.0.0.1:" + port;

        HttpResponse<String> zh = http.send(HttpRequest.newBuilder(URI.create(base + "/v1/models"))
                .header("Accept-Language", "zh-CN").GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(zh.body()).contains("认证凭据缺失或无效");

        HttpResponse<String> en = http.send(HttpRequest.newBuilder(URI.create(base + "/v1/models"))
                .header("Accept-Language", "en-US").GET().build(), HttpResponse.BodyHandlers.ofString());
        assertThat(en.body()).contains("Missing or invalid credentials");
    }

    private HttpResponse<String> get(String url) throws Exception {
        return http.send(HttpRequest.newBuilder(URI.create(url)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }
}