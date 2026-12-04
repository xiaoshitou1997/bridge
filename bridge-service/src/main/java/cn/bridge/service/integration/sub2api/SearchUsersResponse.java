package cn.bridge.service.integration.sub2api;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SearchUsersResponse(List<UserItem> items, int pages) {
}
