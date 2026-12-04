package cn.bridge.service.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import lombok.Data;

@Data
@Validated
@ConfigurationProperties(prefix = "bridge.gateway")
public class GatewayProperties {

    @NotNull private DataSize maxBodySize;

    @NotNull private Duration keyCacheTtl;

    @Positive private int maxCatalogPages;

    @Positive private int catalogPageSize;
}
