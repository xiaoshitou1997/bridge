package cn.bridge.service.integration.sub2api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record KeyItem(long id, String key, KeyStatusEnum status) {
}
