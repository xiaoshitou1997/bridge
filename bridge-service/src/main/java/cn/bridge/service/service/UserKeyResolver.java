package cn.bridge.service.service;

import java.time.Clock;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.stereotype.Component;

import cn.bridge.common.error.ServiceException;
import cn.bridge.service.config.GatewayProperties;
import cn.bridge.service.integration.sub2api.Sub2ApiClient;

@Component
public final class UserKeyResolver {

    private final Sub2ApiClient sub2api;
    private final UserProvisioner provisioner;
    private final GatewayProperties gateway;
    private final Clock clock;
    private final ConcurrentHashMap<String, CachedKey> cache = new ConcurrentHashMap<>();

    public UserKeyResolver(Sub2ApiClient sub2api, UserProvisioner provisioner, GatewayProperties gateway,
                           Clock clock) {
        this.sub2api = sub2api;
        this.provisioner = provisioner;
        this.gateway = gateway;
        this.clock = clock;
    }

    public String resolve(String email) {
        String normalized = email.toLowerCase(Locale.ROOT);
        long now = clock.millis();
        CachedKey cached = cache.get(normalized);
        if (cached != null && cached.expiresAtMillis() > now) {
            return cached.key();
        }
        try {
            long userId = sub2api.getUserIdByEmail(normalized);
            return sub2api.getUserKey(userId);
        } catch (ServiceException missing) {
            if (missing.getErrorCode() != GatewayErrorCodeEnum.GATEWAY_USER_NOT_PROVISIONED) {
                throw missing;
            }
        }
        String key = provisioner.ensureKey(normalized);
        cache.put(normalized, new CachedKey(key, now + gateway.getKeyCacheTtl().toMillis()));
        return key;
    }

    public void invalidate(String email) {
        cache.remove(email.toLowerCase(Locale.ROOT));
    }
}
