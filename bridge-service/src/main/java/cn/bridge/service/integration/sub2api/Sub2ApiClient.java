package cn.bridge.service.integration.sub2api;

import java.time.Clock;
import java.util.Locale;
import java.util.function.Supplier;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import cn.bridge.common.error.Asserts;
import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;
import cn.bridge.service.config.BridgeProperties;
import cn.bridge.service.config.GatewayProperties;
import cn.bridge.service.config.OutboundProperties;
import cn.bridge.service.service.GatewayErrorCodeEnum;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

@Component
public final class Sub2ApiClient {

    private static final Logger log = LoggerFactory.getLogger(Sub2ApiClient.class);
    private static final String BEARER_PREFIX = "Bearer ";
    private static final long CREATION_REJECTED = -1;

    private final Sub2ApiAdminApi adminApi;
    private final BridgeProperties bridge;
    private final GatewayProperties gateway;
    private final OutboundProperties outbound;
    private final JsonMapper json;
    private final Clock clock;

    private volatile String adminToken;
    private volatile long adminTokenExpiresAtMillis;

    public Sub2ApiClient(Sub2ApiAdminApi adminApi, BridgeProperties bridge, GatewayProperties gateway,
                         OutboundProperties outbound, JsonMapper json, Clock clock) {
        this.adminApi = adminApi;
        this.bridge = bridge;
        this.gateway = gateway;
        this.outbound = outbound;
        this.json = json;
        this.clock = clock;
    }

    String obtainAdminToken() {
        String token = adminToken;
        if (isTokenFresh(token)) {
            return token;
        }
        synchronized (this) {
            if (isTokenFresh(adminToken)) {
                return adminToken;
            }
            LoginResponse tokens;
            try {
                tokens = login(bridge.getAdminEmail(), bridge.getAdminPassword()).data(LoginResponse.class);
            } catch (ServiceException loginFailure) {
                adminToken = null;
                log.warn("Sub2API admin login failed: {}", loginFailure.getErrorCode().getCode());
                throw new ServiceException(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE);
            }
            Asserts.isTrue(StringUtils.isNotBlank(tokens.accessToken()), CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
            Asserts.isTrue(tokens.expiresInSeconds() > 0, CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
            adminToken = tokens.accessToken();
            adminTokenExpiresAtMillis = clock.millis() + tokens.expiresInSeconds() * 1000L;
            return adminToken;
        }
    }

    public String loginUser(String email, String password) {
        LoginResponse tokens = login(email, password).data(LoginResponse.class);
        Asserts.isTrue(StringUtils.isNotBlank(tokens.accessToken()), CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
        return tokens.accessToken();
    }

    public long createUser(CreateUser create) {
        ObjectNode body = json.createObjectNode();
        body.put("email", create.email())
                .put("password", create.password())
                .put("username", create.username())
                .put("notes", create.notes())
                .put("role", "user");
        Sub2ApiResult envelope = call(() -> adminApi.createUser(bearer(obtainAdminToken()), body));
        if (envelope.isSuccessful()) {
            long id = envelope.data().path("id").asLong(0);
            return id > 0 ? id : CREATION_REJECTED;
        }
        if (isAuthFailure(envelope)) {
            throw envelope.mappedFailure();
        }
        return CREATION_REJECTED;
    }

    public String createUserKey(String userAccessToken, String keyName, long groupId) {
        ObjectNode body = json.createObjectNode();
        body.put("name", keyName).put("group_id", groupId);
        JsonNode data = call(() -> adminApi.createKey(BEARER_PREFIX + userAccessToken, body)).data();
        String key = data.path("key").asText("");
        Asserts.isTrue(StringUtils.isNotBlank(key), CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
        return key;
    }

    public void bindAuthIdentity(long userId, IdentityBinding binding) {
        ObjectNode body = json.createObjectNode();
        body.put("provider_type", binding.providerType())
                .put("provider_key", binding.providerKey())
                .put("provider_subject", binding.providerSubject())
                .put("issuer", binding.issuer());
        body.putObject("metadata").put("bound_by", binding.boundBy());
        Sub2ApiResult envelope = call(() -> adminApi.bindAuthIdentity(bearer(obtainAdminToken()), userId, body));
        if (envelope.isSuccessful()) {
            return;
        }
        if (envelope.status().value() == HttpStatus.CONFLICT.value()) {
            throw new ServiceException(GatewayErrorCodeEnum.GATEWAY_IDENTITY_CONFLICT);
        }
        throw envelope.mappedFailure();
    }

    public void resetUserPassword(long userId, String newPassword) {
        ObjectNode body = json.createObjectNode();
        body.put("password", newPassword);
        Sub2ApiResult envelope = call(() -> adminApi.updateUser(bearer(obtainAdminToken()), userId, body));
        if (!envelope.isSuccessful()) {
            throw envelope.mappedFailure();
        }
    }

    public long getUserIdByEmail(String email) {
        String token = bearer(obtainAdminToken());
        String target = email.trim().toLowerCase(Locale.ROOT);
        for (int page = 1; page <= gateway.getMaxCatalogPages(); page++) {
            final int currentPage = page;
            SearchUsersResponse userPage = call(
                    () -> adminApi.searchUsers(token, email.trim(), currentPage, gateway.getCatalogPageSize()))
                    .data(SearchUsersResponse.class);
            validatePage(userPage.pages(), userPage.items() != null);
            for (UserItem user : userPage.items()) {
                if (user.id() > 0 && target.equals(StringUtils.lowerCase(StringUtils.trimToEmpty(user.email())))) {
                    return user.id();
                }
            }
            if (page >= userPage.pages()) {
                break;
            }
        }
        throw new ServiceException(GatewayErrorCodeEnum.GATEWAY_USER_NOT_PROVISIONED);
    }

    public String getUserKey(long userId) {
        String token = bearer(obtainAdminToken());
        long bestId = Long.MAX_VALUE;
        String bestKey = null;
        for (int page = 1; page <= gateway.getMaxCatalogPages(); page++) {
            final int currentPage = page;
            ListKeysResponse keyPage = call(
                    () -> adminApi.listUserKeys(token, userId, currentPage, gateway.getCatalogPageSize()))
                    .data(ListKeysResponse.class);
            validatePage(keyPage.pages(), keyPage.items() != null);
            for (KeyItem key : keyPage.items()) {
                if (key.id() > 0 && key.status() == KeyStatusEnum.ACTIVE
                        && StringUtils.isNotBlank(key.key()) && key.id() < bestId) {
                    bestId = key.id();
                    bestKey = key.key();
                }
            }
            if (page >= keyPage.pages()) {
                break;
            }
        }
        if (bestKey == null) {
            throw new ServiceException(GatewayErrorCodeEnum.GATEWAY_USER_NOT_PROVISIONED);
        }
        return bestKey;
    }

    private boolean isTokenFresh(String token) {
        return token != null
                && clock.millis() < adminTokenExpiresAtMillis - outbound.getTokenRefreshAhead().toMillis();
    }

    private Sub2ApiResult login(String email, String password) {
        ObjectNode body = json.createObjectNode();
        body.put("email", email).put("password", password);
        return call(() -> adminApi.login(body));
    }

    private Sub2ApiResult call(Supplier<ResponseEntity<JsonNode>> request) {
        ResponseEntity<JsonNode> response;
        try {
            response = request.get();
        } catch (RestClientException transportFailure) {
            log.warn("Sub2API control plane call failed: {}", transportFailure.getMessage());
            throw new ServiceException(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE);
        }
        JsonNode root = response.getBody();
        Asserts.notNull(root, CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
        return new Sub2ApiResult(response.getStatusCode(),
                response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER), root, json);
    }

    private void validatePage(int pages, boolean itemsPresent) {
        Asserts.isTrue(itemsPresent && pages >= 1 && pages <= gateway.getMaxCatalogPages(),
                CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
    }

    private static boolean isAuthFailure(Sub2ApiResult envelope) {
        int status = envelope.status().value();
        return status == HttpStatus.UNAUTHORIZED.value() || status == HttpStatus.FORBIDDEN.value();
    }

    private static String bearer(String token) {
        return BEARER_PREFIX + token;
    }
}
