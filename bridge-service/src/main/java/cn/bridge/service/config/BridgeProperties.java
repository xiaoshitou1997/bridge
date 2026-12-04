package cn.bridge.service.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import lombok.Data;
import lombok.ToString;

@Data
@Validated
@ConfigurationProperties(prefix = "bridge")
public class BridgeProperties {

    @NotBlank private String sub2apiUrl;

    @NotBlank @Email private String adminEmail;

    @NotBlank private String adminPassword;

    @Size(min = 16) @ToString.Exclude private String forwardJwtSecret;

    @Size(min = 16) @ToString.Exclude private String impersonationSecret;

    @Positive private long defaultGroupId;

    private List<String> visibleModels;

    private boolean hideImageModels;

    private String sub2apiOidcIssuer;

    private boolean autoBind;

    private String logtoApiBaseUrl;

    private String logtoTokenEndpoint;

    private String logtoClientId;

    @ToString.Exclude private String logtoClientSecret;

    private String logtoResource;

    private String logtoScope;
}
