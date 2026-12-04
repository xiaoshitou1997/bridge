package cn.bridge.service.service;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import cn.bridge.common.error.ServiceException;
import cn.bridge.service.config.BridgeProperties;
import cn.bridge.service.integration.logto.LogtoClient;
import cn.bridge.service.integration.sub2api.IdentityBinding;
import cn.bridge.service.integration.sub2api.Sub2ApiClient;

@Component
public final class AuthIdentityBinder {

    private static final Logger log = LoggerFactory.getLogger(AuthIdentityBinder.class);
    private static final String OIDC_PROVIDER_TYPE = "oidc";
    private static final String BOUND_BY_BRIDGE = "bridge";

    private final Sub2ApiClient sub2api;
    private final LogtoClient logto;
    private final BridgeProperties bridge;

    public AuthIdentityBinder(Sub2ApiClient sub2api, LogtoClient logto, BridgeProperties bridge) {
        this.sub2api = sub2api;
        this.logto = logto;
        this.bridge = bridge;
    }

    public boolean isEnabled() {
        return bridge.isAutoBind() && StringUtils.isNotBlank(bridge.getSub2apiOidcIssuer()) && logto.isEnabled();
    }

    public void bindIfEnabled(String normalizedEmail, long userId) {
        if (!isEnabled()) {
            return;
        }
        try {
            String subject = logto.findSubjectByEmail(normalizedEmail);
            if (subject == null) {
                log.info("Identity bind skipped: no Logto account for {}", normalizedEmail);
                return;
            }
            String issuer = bridge.getSub2apiOidcIssuer().trim();
            sub2api.bindAuthIdentity(userId,
                    new IdentityBinding(OIDC_PROVIDER_TYPE, issuer, subject, issuer, BOUND_BY_BRIDGE));
            log.info("Identity bind ok: {} -> sub2api user {}", normalizedEmail, userId);
        } catch (ServiceException bindFailure) {
            log.warn("Identity bind failed for {} (sub2api user {}): {}",
                    normalizedEmail, userId, bindFailure.getErrorCode().getCode());
        } catch (RuntimeException unexpected) {
            log.warn("Identity bind failed for {} (sub2api user {})", normalizedEmail, userId, unexpected);
        }
    }
}
