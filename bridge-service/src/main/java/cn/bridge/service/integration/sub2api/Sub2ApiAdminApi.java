package cn.bridge.service.integration.sub2api;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.service.annotation.GetExchange;
import org.springframework.web.service.annotation.HttpExchange;
import org.springframework.web.service.annotation.PostExchange;
import org.springframework.web.service.annotation.PutExchange;

import tools.jackson.databind.JsonNode;

@HttpExchange(accept = "application/json")
public interface Sub2ApiAdminApi {

    @PostExchange(value = "/api/v1/auth/login", contentType = "application/json")
    ResponseEntity<JsonNode> login(@RequestBody JsonNode credentials);

    @PostExchange(value = "/api/v1/admin/users", contentType = "application/json")
    ResponseEntity<JsonNode> createUser(@RequestHeader("Authorization") String bearerToken,
                                        @RequestBody JsonNode user);

    @GetExchange("/api/v1/admin/users")
    ResponseEntity<JsonNode> searchUsers(@RequestHeader("Authorization") String bearerToken,
                                         @RequestParam("search") String search,
                                         @RequestParam("page") int page,
                                         @RequestParam("page_size") int pageSize);

    @GetExchange("/api/v1/admin/users/{userId}/api-keys")
    ResponseEntity<JsonNode> listUserKeys(@RequestHeader("Authorization") String bearerToken,
                                          @PathVariable long userId,
                                          @RequestParam("page") int page,
                                          @RequestParam("page_size") int pageSize);

    @PostExchange(value = "/api/v1/keys", contentType = "application/json")
    ResponseEntity<JsonNode> createKey(@RequestHeader("Authorization") String bearerToken,
                                       @RequestBody JsonNode key);

    @PostExchange(value = "/api/v1/admin/users/{userId}/auth-identities", contentType = "application/json")
    ResponseEntity<JsonNode> bindAuthIdentity(@RequestHeader("Authorization") String bearerToken,
                                              @PathVariable long userId,
                                              @RequestBody JsonNode identity);

    @PutExchange(value = "/api/v1/admin/users/{userId}", contentType = "application/json")
    ResponseEntity<JsonNode> updateUser(@RequestHeader("Authorization") String bearerToken,
                                        @PathVariable long userId,
                                        @RequestBody JsonNode patch);
}
