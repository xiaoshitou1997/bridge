package cn.bridge.service.config;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.common.Slf4jNotifier;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import com.github.tomakehurst.wiremock.http.Fault;
import com.github.tomakehurst.wiremock.stubbing.Scenario;

import java.util.HashMap;

import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.getRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OutboundHttpConfigTest {

    private WireMockServer server;
    private PoolingHttpClientConnectionManager connectionManager;
    private RestClient controlClient;
    private RestClient dataClient;

    @BeforeEach
    void setUp() {
        server = new WireMockServer(WireMockConfiguration.options().dynamicPort().notifier(new Slf4jNotifier(false)));
        server.start();
        OutboundProperties outbound = TestConfig.outbound(new HashMap<>());
        OutboundHttpConfig config = new OutboundHttpConfig();
        connectionManager = config.outboundConnectionManager(outbound);
        ClientHttpRequestFactory controlFactory = config.controlRequestFactory(connectionManager, outbound);
        ClientHttpRequestFactory dataFactory = config.dataRequestFactory(connectionManager, outbound);
        controlClient = RestClient.builder().requestFactory(controlFactory).build();
        dataClient = RestClient.builder().requestFactory(dataFactory).build();
    }

    @AfterEach
    void tearDown() {
        connectionManager.close();
        server.stop();
    }

    @Test
    void dataPlaneDoesNotRetryConnectionFault() {
        server.stubFor(get(urlPathEqualTo("/probe"))
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        assertThatThrownBy(() -> dataClient.get().uri(server.baseUrl() + "/probe")
                .retrieve().toBodilessEntity())
                .isInstanceOf(ResourceAccessException.class);
        server.verify(1, getRequestedFor(urlPathEqualTo("/probe")));
    }

    @Test
    void controlPlaneRetriesConnectionFault() {
        server.stubFor(get(urlPathEqualTo("/probe"))
                .inScenario("reset").whenScenarioStateIs(Scenario.STARTED)
                .willSetStateTo("Recovered")
                .willReturn(aResponse().withFault(Fault.CONNECTION_RESET_BY_PEER)));
        server.stubFor(get(urlPathEqualTo("/probe"))
                .inScenario("reset").whenScenarioStateIs("Recovered")
                .willReturn(aResponse().withStatus(200)));
        assertThat(controlClient.get().uri(server.baseUrl() + "/probe")
                .retrieve().toBodilessEntity().getStatusCode().value()).isEqualTo(200);
        server.verify(2, getRequestedFor(urlPathEqualTo("/probe")));
    }
}
