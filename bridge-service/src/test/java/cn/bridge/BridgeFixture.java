package cn.bridge;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.context.MessageSource;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.common.Slf4jNotifier;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;

import cn.bridge.common.config.JacksonConfig;
import cn.bridge.service.config.BridgeProperties;
import cn.bridge.service.config.GatewayProperties;
import cn.bridge.service.config.OutboundHttpConfig;
import cn.bridge.service.config.OutboundProperties;
import cn.bridge.service.config.TestConfig;
import cn.bridge.service.integration.logto.LogtoClient;
import cn.bridge.service.integration.logto.LogtoDirectoryApi;
import cn.bridge.service.integration.sub2api.Sub2ApiAdminApi;
import cn.bridge.service.integration.sub2api.Sub2ApiClient;
import cn.bridge.service.service.AuthIdentityBinder;
import cn.bridge.service.service.GatewayJwtVerifier;
import cn.bridge.service.service.GatewayRelayService;
import cn.bridge.service.service.UserKeyResolver;
import cn.bridge.service.service.UserProvisioner;

import tools.jackson.databind.json.JsonMapper;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.equalTo;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.put;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;

public abstract class BridgeFixture {

    public static final JsonMapper JSON = new JacksonConfig().jsonMapper();
    public static final String EMAIL = "test@example.com";
    public static final String ADMIN_EMAIL = "admin@example.com";
    public static final String ADMIN_PASSWORD = "admin-pass";
    public static final String FORWARD_SECRET = "please-change-me-secret-32-chars";
    public static final String IMPERSONATION_SECRET = "please-change-me-secret-32-chars";
    public static final String PROVISIONED_KEY = "please-change-me-secret-32-chars";
    public static final String EXISTING_KEY = "please-change-me-secret-32-chars";
    public static final String OIDC_ISSUER = "https://idp.example.com/oidc";

    public WireMockServer server;
    public BridgeProperties bridge;
    public GatewayProperties gateway;
    public OutboundProperties outbound;
    public RestClient controlRestClient;
    public RestClient dataRestClient;
    public Sub2ApiClient sub2api;
    public LogtoClient logto;
    public UserProvisioner provisioner;
    public UserKeyResolver resolver;
    public GatewayRelayService relayService;
    public MessageSourceAccessor messages;

    private ClientHttpRequestFactory controlFactory;
    private ClientHttpRequestFactory dataFactory;
    private PoolingHttpClientConnectionManager connectionManager;

    @BeforeEach
    void setUpBridgeFixture() {
        server = new WireMockServer(WireMockConfiguration.options().dynamicPort().notifier(new Slf4jNotifier(false)));
        server.start();
        stubSub2ApiDefaults();
        stubLogtoDefaults();
        rebuildComponents(env());
    }

    @AfterEach
    void tearDownBridgeFixture() {
        if (connectionManager != null) {
            connectionManager.close();
        }
        server.stop();
    }

    public final void rebuildComponents(Map<String, String> env) {
        bridge = TestConfig.bridge(env);
        gateway = TestConfig.gateway(env);
        outbound = TestConfig.outbound(env);
        OutboundHttpConfig httpConfig = new OutboundHttpConfig();
        if (connectionManager != null) {
            connectionManager.close();
        }
        connectionManager = httpConfig.outboundConnectionManager(outbound);
        controlFactory = httpConfig.controlRequestFactory(connectionManager, outbound);
        dataFactory = httpConfig.dataRequestFactory(connectionManager, outbound);
        RestClient.Builder builder = RestClient.builder();
        controlRestClient = builder.clone().requestFactory(controlFactory).build();
        dataRestClient = builder.clone().requestFactory(dataFactory).build();
        Sub2ApiAdminApi adminApi = HttpServiceProxyFactory
                .builderFor(RestClientAdapter.create(controlRestClient.mutate()
                        .baseUrl(bridge.getSub2apiUrl())
                        .defaultStatusHandler(status -> true, (request, response) -> { })
                        .build()))
                .build().createClient(Sub2ApiAdminApi.class);
        LogtoDirectoryApi directoryApi = HttpServiceProxyFactory
                .builderFor(RestClientAdapter.create(controlRestClient.mutate()
                        .baseUrl(bridge.getLogtoApiBaseUrl()).build()))
                .build().createClient(LogtoDirectoryApi.class);
        Clock clock = Clock.systemUTC();
        messages = new MessageSourceAccessor(testMessageSource());
        sub2api = new Sub2ApiClient(adminApi, bridge, gateway, outbound, JSON, clock);
        logto = new LogtoClient(controlRestClient, directoryApi, bridge, outbound, clock);
        AuthIdentityBinder binder = new AuthIdentityBinder(sub2api, logto, bridge);
        provisioner = new UserProvisioner(sub2api, binder, bridge, messages);
        resolver = new UserKeyResolver(sub2api, provisioner, gateway, clock);
        relayService = new GatewayRelayService(dataRestClient, new GatewayJwtVerifier(bridge), resolver,
                bridge, gateway, outbound, JSON);
    }

    public Map<String, String> env() {
        Map<String, String> env = new HashMap<>();
        env.put("BRIDGE_SUB2API_URL", server.baseUrl());
        env.put("BRIDGE_ADMIN_EMAIL", ADMIN_EMAIL);
        env.put("BRIDGE_ADMIN_PASSWORD", ADMIN_PASSWORD);
        env.put("BRIDGE_FORWARD_JWT_SECRET", FORWARD_SECRET);
        env.put("BRIDGE_SUB2API_IMPERSONATION_SECRET", IMPERSONATION_SECRET);
        env.put("BRIDGE_SUB2API_OIDC_ISSUER", OIDC_ISSUER);
        env.put("BRIDGE_AUTO_BIND", "true");
        env.put("BRIDGE_LOGTO_API_BASE_URL", server.baseUrl());
        env.put("BRIDGE_LOGTO_TOKEN_ENDPOINT", server.baseUrl() + "/oidc/token");
        env.put("BRIDGE_LOGTO_CLIENT_ID", "test-logto-client");
        env.put("BRIDGE_LOGTO_CLIENT_SECRET", "test-logto-secret-0123456789");
        env.put("BRIDGE_LOGTO_RESOURCE", "https://default.logto.app/api");
        env.put("BRIDGE_LOGTO_SCOPE", "all");
        return env;
    }

    public void stubExistingUserWithKey() {
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users"))
                .willReturn(okJson("{\"items\":[{\"id\":1,\"email\":\"" + EMAIL + "\"}],\"pages\":1}")));
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users/1/api-keys"))
                .willReturn(okJson("{\"items\":[{\"id\":42,\"key\":\"" + EXISTING_KEY
                        + "\",\"status\":\"active\"}],\"pages\":1}")));
    }

    public void stubNoUserNoKey() {
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users"))
                .willReturn(okJson("{\"items\":[],\"pages\":1}")));
        server.stubFor(get(urlPathEqualTo("/api/v1/admin/users/1/api-keys"))
                .willReturn(okJson("{\"items\":[],\"pages\":1}")));
    }

    private MessageSource testMessageSource() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasename("messages");
        source.setDefaultEncoding("UTF-8");
        source.setUseCodeAsDefaultMessage(false);
        return source;
    }

    private void stubSub2ApiDefaults() {
        server.stubFor(post(urlPathEqualTo("/api/v1/auth/login"))
                .withRequestBody(com.github.tomakehurst.wiremock.client.WireMock.containing(ADMIN_PASSWORD))
                .atPriority(1)
                .willReturn(okJson("{\"access_token\":\"admin-access\",\"refresh_token\":\"refresh\","
                        + "\"expires_in\":3600}")));
        server.stubFor(post(urlPathEqualTo("/api/v1/auth/login"))
                .willReturn(okJson("{\"access_token\":\"user-access\",\"refresh_token\":\"refresh\","
                        + "\"expires_in\":3600}")));
        server.stubFor(post(urlPathEqualTo("/api/v1/admin/users"))
                .withHeader("Authorization", equalTo("Bearer admin-access"))
                .willReturn(okJson("{\"id\":1,\"email\":\"" + EMAIL + "\"}")));
        server.stubFor(post(urlPathEqualTo("/api/v1/keys"))
                .withHeader("Authorization", equalTo("Bearer user-access"))
                .willReturn(okJson("{\"id\":7,\"key\":\"" + PROVISIONED_KEY + "\",\"status\":\"active\"}")));
        server.stubFor(post(urlPathEqualTo("/api/v1/admin/users/1/auth-identities"))
                .withHeader("Authorization", equalTo("Bearer admin-access"))
                .willReturn(okJson("{}")));
        server.stubFor(put(urlPathEqualTo("/api/v1/admin/users/1"))
                .withHeader("Authorization", equalTo("Bearer admin-access"))
                .willReturn(okJson("{\"id\":1}")));
        stubExistingUserWithKey();
        server.stubFor(get(urlPathEqualTo("/v1/models"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"object\":\"list\",\"data\":[{\"id\":\"gpt-image-2\"},{\"id\":\"gpt-test\"},"
                                + "{\"id\":\"dall-e-3\"},{\"id\":\"sensenova-u1.5-lite\"}]}")));
        server.stubFor(post(urlPathEqualTo("/v1/chat/completions"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"choices\":[{\"message\":{\"role\":\"assistant\",\"content\":\"ok\"}}]}")));
        server.stubFor(get(urlPathEqualTo("/v1/models")).withQueryParam("refresh", equalTo("true"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"object\":\"list\",\"data\":[{\"id\":\"gpt-test\"}]}")));
    }

    private void stubLogtoDefaults() {
        server.stubFor(post(urlPathEqualTo("/oidc/token"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("{\"access_token\":\"logto-access\",\"expires_in\":3600}")));
        server.stubFor(get(urlPathEqualTo("/api/users"))
                .willReturn(aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                        .withBody("[{\"id\":\"sub-123\",\"primaryEmail\":\"" + EMAIL + "\"}]")));
    }

    private static com.github.tomakehurst.wiremock.client.ResponseDefinitionBuilder okJson(String data) {
        return aResponse().withStatus(200).withHeader("Content-Type", "application/json")
                .withBody("{\"code\":0,\"data\":" + data + "}");
    }
}
