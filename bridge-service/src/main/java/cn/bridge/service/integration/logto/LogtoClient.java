package cn.bridge.service.integration.logto;

import java.time.Clock;
import java.util.List;
import java.util.Locale;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import cn.bridge.common.error.Asserts;
import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;
import cn.bridge.service.config.BridgeProperties;
import cn.bridge.service.config.OutboundProperties;

@Component
public final class LogtoClient {

    private static final Logger log = LoggerFactory.getLogger(LogtoClient.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String CLIENT_CREDENTIALS_GRANT = "client_credentials";

    private final RestClient controlRestClient;
    private final LogtoDirectoryApi directoryApi;
    private final BridgeProperties bridge;
    private final OutboundProperties outbound;
    private final Clock clock;

    private volatile String directoryToken;
    private volatile long directoryTokenExpiresAtMillis;

    public LogtoClient(RestClient controlRestClient, LogtoDirectoryApi directoryApi, BridgeProperties bridge,
                       OutboundProperties outbound, Clock clock) {
        this.controlRestClient = controlRestClient;
        this.directoryApi = directoryApi;
        this.bridge = bridge;
        this.outbound = outbound;
        this.clock = clock;
    }

    public boolean isEnabled() {
        return StringUtils.isNotBlank(bridge.getLogtoApiBaseUrl())
                && StringUtils.isNotBlank(bridge.getLogtoTokenEndpoint())
                && StringUtils.isNotBlank(bridge.getLogtoClientId())
                && StringUtils.isNotBlank(bridge.getLogtoClientSecret())
                && StringUtils.isNotBlank(bridge.getLogtoResource());
    }

    public String findSubjectByEmail(String email) {
        Asserts.isTrue(isEnabled(), CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE);
        String token = obtainDirectoryToken();
        List<UserItem> users = searchUsers(token, email);
        String target = email.trim().toLowerCase(Locale.ROOT);
        for (UserItem user : users) {
            if (StringUtils.isNotBlank(user.id())
                    && target.equals(StringUtils.lowerCase(StringUtils.trimToEmpty(user.primaryEmail())))) {
                return user.id();
            }
        }
        return null;
    }

    private String obtainDirectoryToken() {
        String token = directoryToken;
        if (token != null
                && clock.millis() < directoryTokenExpiresAtMillis - outbound.getTokenRefreshAhead().toMillis()) {
            return token;
        }
        synchronized (this) {
            if (directoryToken != null
                    && clock.millis() < directoryTokenExpiresAtMillis - outbound.getTokenRefreshAhead().toMillis()) {
                return directoryToken;
            }
            CreateTokenResponse minted = mintDirectoryToken();
            directoryToken = minted.accessToken();
            directoryTokenExpiresAtMillis = clock.millis() + minted.expiresInSeconds() * 1000L;
            return directoryToken;
        }
    }

    private CreateTokenResponse mintDirectoryToken() {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("grant_type", CLIENT_CREDENTIALS_GRANT);
        form.add("client_id", bridge.getLogtoClientId());
        form.add("client_secret", bridge.getLogtoClientSecret());
        form.add("resource", bridge.getLogtoResource());
        if (StringUtils.isNotBlank(bridge.getLogtoScope())) {
            form.add("scope", bridge.getLogtoScope());
        }
        CreateTokenResponse token;
        try {
            token = controlRestClient.post()
                    .uri(bridge.getLogtoTokenEndpoint())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(CreateTokenResponse.class);
        } catch (RestClientException unavailable) {
            log.warn("Logto token endpoint unreachable: {}", unavailable.getMessage());
            throw new ServiceException(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE);
        }
        if (token == null || StringUtils.isBlank(token.accessToken()) || token.expiresInSeconds() <= 0) {
            log.warn("Logto token endpoint returned unexpected payload");
            throw new ServiceException(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE);
        }
        return token;
    }

    private List<UserItem> searchUsers(String token, String email) {
        try {
            List<UserItem> users = directoryApi.searchUsers(BEARER_PREFIX + token, email.trim()).getBody();
            return Asserts.notNull(users, CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE);
        } catch (RestClientException unavailable) {
            log.warn("Logto user search failed: {}", unavailable.getMessage());
            throw new ServiceException(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE);
        }
    }
}
