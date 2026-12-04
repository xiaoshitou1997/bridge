package cn.bridge.service.service;

import java.time.Instant;
import java.util.Date;

import org.junit.jupiter.api.Test;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;

import cn.bridge.BridgeFixture;
import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GatewayJwtVerifierTest extends BridgeFixture {

    private GatewayJwtVerifier verifier() {
        return new GatewayJwtVerifier(bridge);
    }

    private String mint(String email, Instant expiresAt, String secret, String issuer) {
        return JWT.create().withIssuer(issuer).withClaim("email", email)
                .withIssuedAt(Date.from(Instant.now())).withExpiresAt(Date.from(expiresAt))
                .sign(Algorithm.HMAC256(secret));
    }

    @Test
    void validTokenYieldsNormalizedEmail() {
        String token = mint("Test@Example.com", Instant.now().plusSeconds(300),
                BridgeFixture.FORWARD_SECRET, "open-webui");
        assertThat(verifier().verifiedEmail(token)).isEqualTo(BridgeFixture.EMAIL);
    }

    @Test
    void missingHeaderFailsClosed() {
        assertThatThrownBy(() -> verifier().verifiedEmail(null))
                .isInstanceOf(ServiceException.class)
                .satisfies(thrown -> assertThat(((ServiceException) thrown).getErrorCode())
                        .isEqualTo(CommonErrorCodeEnum.COMMON_UNAUTHORIZED));
    }

    @Test
    void blankHeaderFailsClosed() {
        assertThatThrownBy(() -> verifier().verifiedEmail("   "))
                .isInstanceOf(ServiceException.class);
    }

    @Test
    void forgedSignatureFailsClosed() {
        String forged = mint(BridgeFixture.EMAIL, Instant.now().plusSeconds(300),
                "attacker-secret-0123456789abcdef", "open-webui");
        assertThatThrownBy(() -> verifier().verifiedEmail(forged))
                .isInstanceOf(ServiceException.class);
    }

    @Test
    void expiredTokenFailsClosed() {
        String expired = mint(BridgeFixture.EMAIL, Instant.now().minusSeconds(300),
                BridgeFixture.FORWARD_SECRET, "open-webui");
        assertThatThrownBy(() -> verifier().verifiedEmail(expired))
                .isInstanceOf(ServiceException.class);
    }

    @Test
    void wrongIssuerFailsClosed() {
        String other = mint(BridgeFixture.EMAIL, Instant.now().plusSeconds(300),
                BridgeFixture.FORWARD_SECRET, "someone-else");
        assertThatThrownBy(() -> verifier().verifiedEmail(other))
                .isInstanceOf(ServiceException.class);
    }

    @Test
    void malformedEmailClaimFailsClosed() {
        String badEmail = mint("not-an-email", Instant.now().plusSeconds(300),
                BridgeFixture.FORWARD_SECRET, "open-webui");
        assertThatThrownBy(() -> verifier().verifiedEmail(badEmail))
                .isInstanceOf(ServiceException.class);
    }
}
