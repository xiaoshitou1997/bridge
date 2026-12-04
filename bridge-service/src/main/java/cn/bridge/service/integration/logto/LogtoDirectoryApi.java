package cn.bridge.service.integration.logto;

import java.util.List;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;

@HttpExchange(accept = "application/json")
public interface LogtoDirectoryApi {

    @GetExchange("/api/users")
    ResponseEntity<List<UserItem>> searchUsers(@RequestHeader("Authorization") String bearerToken,
                                               @RequestParam("search") String search);
}
