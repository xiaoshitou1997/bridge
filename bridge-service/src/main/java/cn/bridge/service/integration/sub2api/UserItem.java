package cn.bridge.service.integration.sub2api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserItem(long id, String email) {
}
