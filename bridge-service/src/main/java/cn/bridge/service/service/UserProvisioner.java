package cn.bridge.service.service;

import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.support.MessageSourceAccessor;
import org.springframework.stereotype.Component;

import cn.bridge.common.error.ServiceException;
import cn.bridge.service.config.BridgeProperties;
import cn.bridge.service.integration.sub2api.CreateUser;
import cn.bridge.service.integration.sub2api.Sub2ApiClient;

@Component
public final class UserProvisioner {

    private static final String PASSWORD_DOMAIN = "bridge.sub2api.user.v1:";
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final String PROVISION_NOTE = "bridge auto-provision";
    private static final int USERNAME_MAX = 24;
    private static final int DIGEST_LENGTH = 8;

    private static final Logger log = LoggerFactory.getLogger(UserProvisioner.class);

    private final Sub2ApiClient sub2api;
    private final AuthIdentityBinder identityBinder;
    private final BridgeProperties bridge;
    private final MessageSourceAccessor messages;
    private final ConcurrentHashMap<String, Object> locks = new ConcurrentHashMap<>();

    public UserProvisioner(Sub2ApiClient sub2api, AuthIdentityBinder identityBinder, BridgeProperties bridge,
                           MessageSourceAccessor messages) {
        this.sub2api = sub2api;
        this.identityBinder = identityBinder;
        this.bridge = bridge;
        this.messages = messages;
    }

    public String ensureKey(String email) {
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        Object lock = locks.computeIfAbsent(normalized, key -> new Object());
        synchronized (lock) {
            return doEnsureKey(normalized);
        }
    }

    private String doEnsureKey(String normalized) {
        long userId = findOrCreateUser(normalized);
        identityBinder.bindIfEnabled(normalized, userId);
        try {
            return sub2api.getUserKey(userId);
        } catch (ServiceException missingKey) {
            if (missingKey.getErrorCode() != GatewayErrorCodeEnum.GATEWAY_USER_NOT_PROVISIONED) {
                throw missingKey;
            }
        }
        String password = derivedPassword(normalized);
        String accessToken = loginUserWithSelfHeal(normalized, userId, password);
        return sub2api.createUserKey(accessToken, keyName(), bridge.getDefaultGroupId());
    }

    private long findOrCreateUser(String normalized) {
        try {
            return sub2api.getUserIdByEmail(normalized);
        } catch (ServiceException missingUser) {
            if (missingUser.getErrorCode() != GatewayErrorCodeEnum.GATEWAY_USER_NOT_PROVISIONED) {
                throw missingUser;
            }
        }
        long userId = sub2api.createUser(new CreateUser(normalized, derivedPassword(normalized),
                derivedUsername(normalized), PROVISION_NOTE));
        if (userId < 0) {
            return sub2api.getUserIdByEmail(normalized);
        }
        return userId;
    }

    private String loginUserWithSelfHeal(String normalized, long userId, String password) {
        try {
            return sub2api.loginUser(normalized, password);
        } catch (ServiceException loginFailure) {
            if (loginFailure.getErrorCode() != GatewayErrorCodeEnum.GATEWAY_SUB2API_CREDENTIALS_INVALID
                    || isBootstrapAdmin(normalized)) {
                throw loginFailure;
            }
        }
        log.warn("Provisioner self-heal: sub2api password drifted for user {} ({}), resetting to derived value",
                userId, normalized);
        sub2api.resetUserPassword(userId, password);
        return sub2api.loginUser(normalized, password);
    }

    private boolean isBootstrapAdmin(String normalized) {
        return normalized.equals(bridge.getAdminEmail().trim().toLowerCase(Locale.ROOT));
    }

    private String keyName() {
        return messages.getMessage(ProvisionTextEnum.KEY_NAME.getLocaleKey() + ".label");
    }

    String derivedPassword(String normalizedEmail) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(hmac(normalizedEmail));
    }

    String derivedUsername(String normalizedEmail) {
        String local = normalizedEmail.split("@", 2)[0].replaceAll("[^a-z0-9_]", "_");
        local = local.replaceAll("_+", "_").replaceAll("^_+|_+$", "");
        if (local.isEmpty() || !local.matches("[a-z0-9_].*")) {
            local = "u" + local;
        }
        String digest = HexFormat.of().formatHex(hmac(normalizedEmail)).substring(0, DIGEST_LENGTH);
        int localBudget = USERNAME_MAX - digest.length() - 1;
        String username = local.length() > localBudget ? local.substring(0, localBudget) : local;
        return username + "_" + digest;
    }

    private byte[] hmac(String normalizedEmail) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(bridge.getImpersonationSecret().getBytes(StandardCharsets.UTF_8),
                    HMAC_ALGORITHM));
            return mac.doFinal((PASSWORD_DOMAIN + normalizedEmail).getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException unavailable) {
            throw new IllegalStateException("HMAC derivation unavailable", unavailable);
        }
    }
}
