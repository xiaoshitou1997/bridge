package cn.bridge.service.service;

import java.util.Locale;
import java.util.regex.Pattern;

import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;

import com.auth0.jwt.JWT;
import com.auth0.jwt.JWTVerifier;
import com.auth0.jwt.algorithms.Algorithm;
import com.auth0.jwt.exceptions.JWTVerificationException;
import com.auth0.jwt.interfaces.DecodedJWT;

import cn.bridge.common.error.Asserts;
import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;
import cn.bridge.service.config.BridgeProperties;

@Component
public final class GatewayJwtVerifier {

    private static final Pattern EMAIL = Pattern.compile("[^\\s@\\p{Cntrl}]+@[^\\s@\\p{Cntrl}]+");
    private static final String OPENWEBUI_ISSUER = "open-webui";
    private static final long CLOCK_LEEWAY_SECONDS = 30;
    private static final int EMAIL_MAX_LENGTH = 254;

    private final JWTVerifier verifier;

    public GatewayJwtVerifier(BridgeProperties bridge) {
        this.verifier = JWT.require(Algorithm.HMAC256(bridge.getForwardJwtSecret()))
                .withIssuer(OPENWEBUI_ISSUER)
                .acceptLeeway(CLOCK_LEEWAY_SECONDS)
                .build();
    }

    public String verifiedEmail(String headerValue) {
        if (StringUtils.isBlank(headerValue)) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        }
        try {
            DecodedJWT jwt = verifier.verify(headerValue.trim());
            String email = StringUtils.trimToEmpty(jwt.getClaim("email").asString()).toLowerCase(Locale.ROOT);
            Asserts.isTrue(email.length() <= EMAIL_MAX_LENGTH && EMAIL.matcher(email).matches(),
                    CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
            return email;
        } catch (JWTVerificationException invalidToken) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_UNAUTHORIZED);
        }
    }
}
