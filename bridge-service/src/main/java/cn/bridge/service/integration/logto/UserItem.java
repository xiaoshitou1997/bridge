package cn.bridge.service.integration.logto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record UserItem(String id, String primaryEmail) {
}
