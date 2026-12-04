package cn.bridge.service.config;

import java.time.Clock;

import org.apache.commons.lang3.StringUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.support.RestClientAdapter;
import org.springframework.web.service.invoker.HttpServiceProxyFactory;

import cn.bridge.service.integration.logto.LogtoDirectoryApi;
import cn.bridge.service.integration.sub2api.Sub2ApiAdminApi;

@Configuration
public class HttpInterfaceConfig {

    @Bean
    public Clock systemClock() {
        return Clock.systemUTC();
    }

    @Bean
    public Sub2ApiAdminApi sub2ApiAdminApi(RestClient controlRestClient, BridgeProperties bridge) {
        RestClient scoped = controlRestClient.mutate()
                .baseUrl(bridge.getSub2apiUrl())
                .defaultStatusHandler(status -> true, (request, response) -> { })
                .build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(scoped))
                .build()
                .createClient(Sub2ApiAdminApi.class);
    }

    @Bean
    public LogtoDirectoryApi logtoDirectoryApi(RestClient controlRestClient, BridgeProperties bridge) {
        RestClient scoped = controlRestClient.mutate()
                .baseUrl(StringUtils.defaultIfBlank(bridge.getLogtoApiBaseUrl(), bridge.getSub2apiUrl()))
                .build();
        return HttpServiceProxyFactory.builderFor(RestClientAdapter.create(scoped))
                .build()
                .createClient(LogtoDirectoryApi.class);
    }
}
