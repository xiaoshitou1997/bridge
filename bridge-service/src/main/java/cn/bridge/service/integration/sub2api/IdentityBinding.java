package cn.bridge.service.integration.sub2api;

public record IdentityBinding(String providerType, String providerKey, String providerSubject,
                              String issuer, String boundBy) {
}
