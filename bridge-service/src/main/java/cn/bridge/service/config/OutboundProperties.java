package cn.bridge.service.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import lombok.Data;

@Data
@Validated
@ConfigurationProperties(prefix = "bridge.outbound")
public class OutboundProperties {

    @NotNull private Duration connectTimeout;

    @NotNull private Duration controlResponseTimeout;

    @NotNull private Duration dataResponseTimeout;

    @Positive private int controlMaxRetries;

    @Positive private int poolMaxTotal;

    @Positive private int poolMaxPerRoute;

    @NotNull private Duration poolIdleEviction;

    @NotNull private Duration tokenRefreshAhead;

    @Positive private long maxResponseBytes;
}
