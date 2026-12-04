package cn.bridge.service.config;

import java.io.IOException;

import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.DefaultHttpRequestRetryStrategy;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClientBuilder;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.HttpRequest;
import org.apache.hc.core5.http.HttpResponse;
import org.apache.hc.core5.http.protocol.HttpContext;
import org.apache.hc.core5.util.TimeValue;
import org.apache.hc.core5.util.Timeout;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class OutboundHttpConfig {

    private static final long STALE_CONNECTION_CHECK_SECONDS = 1;
    private static final long CONTROL_RETRY_INTERVAL_MILLIS = 200;

    @Bean(destroyMethod = "close")
    public PoolingHttpClientConnectionManager outboundConnectionManager(OutboundProperties outbound) {
        ConnectionConfig connectionConfig = ConnectionConfig.custom()
                .setConnectTimeout(Timeout.ofMilliseconds(outbound.getConnectTimeout().toMillis()))
                .setValidateAfterInactivity(TimeValue.ofSeconds(STALE_CONNECTION_CHECK_SECONDS))
                .build();
        return PoolingHttpClientConnectionManagerBuilder.create()
                .setMaxConnTotal(outbound.getPoolMaxTotal())
                .setMaxConnPerRoute(outbound.getPoolMaxPerRoute())
                .setDefaultConnectionConfig(connectionConfig)
                .build();
    }

    @Bean
    public ClientHttpRequestFactory controlRequestFactory(PoolingHttpClientConnectionManager outboundConnectionManager,
                                                          OutboundProperties outbound) {
        RequestConfig requestConfig = RequestConfig.custom()
                .setResponseTimeout(Timeout.ofMilliseconds(outbound.getControlResponseTimeout().toMillis()))
                .build();
        CloseableHttpClient client = baseClientBuilder(outboundConnectionManager, outbound)
                .setDefaultRequestConfig(requestConfig)
                .setRetryStrategy(new ConnectionFailureRetryStrategy(outbound.getControlMaxRetries()))
                .build();
        return new HttpComponentsClientHttpRequestFactory(client);
    }

    @Bean
    public ClientHttpRequestFactory dataRequestFactory(PoolingHttpClientConnectionManager outboundConnectionManager,
                                                       OutboundProperties outbound) {
        RequestConfig requestConfig = RequestConfig.custom()
                .setResponseTimeout(Timeout.ofMilliseconds(outbound.getDataResponseTimeout().toMillis()))
                .build();
        CloseableHttpClient client = baseClientBuilder(outboundConnectionManager, outbound)
                .setDefaultRequestConfig(requestConfig)
                .disableAutomaticRetries()
                .build();
        return new HttpComponentsClientHttpRequestFactory(client);
    }

    @Bean
    public RestClient controlRestClient(RestClient.Builder builder, ClientHttpRequestFactory controlRequestFactory) {
        return builder.clone()
                .requestFactory(controlRequestFactory)
                .build();
    }

    @Bean
    public RestClient dataRestClient(RestClient.Builder builder, ClientHttpRequestFactory dataRequestFactory) {
        return builder.clone()
                .requestFactory(dataRequestFactory)
                .build();
    }

    private static HttpClientBuilder baseClientBuilder(PoolingHttpClientConnectionManager connectionManager,
                                                       OutboundProperties outbound) {
        return HttpClientBuilder.create()
                .setConnectionManager(connectionManager)
                .setConnectionManagerShared(true)
                .disableRedirectHandling()
                .disableCookieManagement()
                .disableContentCompression()
                .evictIdleConnections(TimeValue.ofMilliseconds(outbound.getPoolIdleEviction().toMillis()))
                .evictExpiredConnections();
    }

    private static final class ConnectionFailureRetryStrategy extends DefaultHttpRequestRetryStrategy {

        private ConnectionFailureRetryStrategy(int maxRetries) {
            super(maxRetries, TimeValue.ofMilliseconds(CONTROL_RETRY_INTERVAL_MILLIS));
        }

        @Override
        public boolean retryRequest(HttpResponse response, int execCount, HttpContext context) {
            return false;
        }

        @Override
        public boolean retryRequest(HttpRequest request, IOException exception, int execCount, HttpContext context) {
            return super.retryRequest(request, exception, execCount, context);
        }
    }
}
