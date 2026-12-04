package cn.bridge.service.config;

import java.net.URI;
import java.util.List;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

@Component
public final class BridgeConfigValidator {

    private static final List<String> HTTP_SCHEMES = List.of("http", "https");
    private static final int MAX_PORT = 65535;

    public BridgeConfigValidator(BridgeProperties bridge) {
        requireExactOrigin(bridge.getSub2apiUrl(), "BRIDGE_SUB2API_URL");
        if (StringUtils.isNotBlank(bridge.getSub2apiOidcIssuer())) {
            requireAbsoluteHttpUrl(bridge.getSub2apiOidcIssuer(), "BRIDGE_SUB2API_OIDC_ISSUER");
        }
        if (StringUtils.isNotBlank(bridge.getLogtoApiBaseUrl())) {
            requireExactOrigin(bridge.getLogtoApiBaseUrl(), "BRIDGE_LOGTO_API_BASE_URL");
        }
        if (StringUtils.isNotBlank(bridge.getLogtoTokenEndpoint())) {
            requireEndpointUrlWithPath(bridge.getLogtoTokenEndpoint(), "BRIDGE_LOGTO_TOKEN_ENDPOINT");
        }
    }

    private static void requireExactOrigin(String value, String envName) {
        URI uri = parseAbsoluteHttpUrl(value, envName);
        if (uri == null) {
            throw new IllegalArgumentException(envName + " is required");
        }
        if (StringUtils.isNotEmpty(uri.getRawPath()) || uri.getPort() == 0 || uri.getPort() > MAX_PORT) {
            throw new IllegalArgumentException("Use an exact origin without a trailing slash for " + envName);
        }
    }

    private static void requireAbsoluteHttpUrl(String value, String envName) {
        if (parseAbsoluteHttpUrl(value, envName) == null) {
            throw new IllegalArgumentException(envName + " must be an absolute http(s) URL");
        }
    }

    private static void requireEndpointUrlWithPath(String value, String envName) {
        URI uri = parseAbsoluteHttpUrl(value, envName);
        if (uri == null || StringUtils.isEmpty(uri.getRawPath())) {
            throw new IllegalArgumentException("Use an absolute endpoint URL with a path for " + envName);
        }
    }

    private static URI parseAbsoluteHttpUrl(String value, String envName) {
        if (StringUtils.isBlank(value)) {
            return null;
        }
        URI uri;
        try {
            uri = URI.create(value.trim());
        } catch (IllegalArgumentException malformed) {
            throw new IllegalArgumentException("Invalid " + envName);
        }
        if (!HTTP_SCHEMES.contains(uri.getScheme()) || uri.getHost() == null
                || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("Invalid " + envName);
        }
        return uri;
    }
}