package cn.bridge.service.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Locale;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import cn.bridge.common.error.Asserts;
import cn.bridge.common.error.CommonErrorCodeEnum;
import cn.bridge.common.error.ServiceException;
import cn.bridge.common.util.HttpBodyUtils;
import cn.bridge.service.config.BridgeProperties;
import cn.bridge.service.config.GatewayProperties;
import cn.bridge.service.config.OutboundProperties;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Service
public final class GatewayRelayService {

    private static final Logger log = LoggerFactory.getLogger(GatewayRelayService.class);
    private static final String USER_JWT_HEADER = "X-OpenWebUI-User-Jwt";
    private static final String PATH_PREFIX = "/v1/";
    private static final String MODELS_PATH = "/v1/models";
    private static final String BEARER_PREFIX = "Bearer ";
    private static final String CATALOG_DATA_FIELD = "data";
    private static final String MODEL_ID_FIELD = "id";
    private static final String IMAGE_MODEL_PREFIX = "gpt-image-";
    private static final String IMAGE_MODEL_FAMILY = "dall-e";
    private static final int HTTP_UNAUTHORIZED = 401;
    private static final int COPY_BUFFER_BYTES = 8192;

    private final RestClient dataRestClient;
    private final GatewayJwtVerifier verifier;
    private final UserKeyResolver resolver;
    private final BridgeProperties bridge;
    private final GatewayProperties gateway;
    private final OutboundProperties outbound;
    private final JsonMapper json;

    public GatewayRelayService(RestClient dataRestClient, GatewayJwtVerifier verifier, UserKeyResolver resolver,
                               BridgeProperties bridge, GatewayProperties gateway, OutboundProperties outbound,
                               JsonMapper json) {
        this.dataRestClient = dataRestClient;
        this.verifier = verifier;
        this.resolver = resolver;
        this.bridge = bridge;
        this.gateway = gateway;
        this.outbound = outbound;
        this.json = json;
    }

    public void relay(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String email = verifier.verifiedEmail(request.getHeader(USER_JWT_HEADER));
        byte[] body = HttpMethod.POST.matches(request.getMethod())
                ? HttpBodyUtils.readLimited(request.getInputStream(), gateway.getMaxBodySize().toBytes(),
                        GatewayErrorCodeEnum.GATEWAY_REQUEST_BODY_TOO_LARGE)
                : null;
        RelayExchange exchange = new RelayExchange(request, pathAndQuery(request), body);
        String key = resolver.resolve(email);
        try (ClientHttpResponse upstream = exchangeWithKeyRetry(exchange, key, email)) {
            if (isModelsCatalog(request, exchange.pathAndQuery()) && isCatalogFilterActive()) {
                relayFilteredCatalog(upstream, response);
                return;
            }
            relayVerbatim(upstream, response);
        }
    }

    private ClientHttpResponse exchangeWithKeyRetry(RelayExchange exchange, String key, String email) {
        ClientHttpResponse upstream = execute(exchange, key);
        try {
            if (upstream.getStatusCode().value() == HTTP_UNAUTHORIZED) {
                upstream.close();
                resolver.invalidate(email);
                return execute(exchange, resolver.resolve(email));
            }
            return upstream;
        } catch (IOException closeFailure) {
            upstream.close();
            throw new ServiceException(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE);
        } catch (RuntimeException failure) {
            upstream.close();
            throw failure;
        }
    }

    private ClientHttpResponse execute(RelayExchange exchange, String key) {
        try {
            HttpServletRequest request = exchange.request();
            RestClient.RequestBodyUriSpec spec = dataRestClient.method(HttpMethod.valueOf(request.getMethod()));
            spec.uri(bridge.getSub2apiUrl() + exchange.pathAndQuery())
                    .header(HttpHeaders.AUTHORIZATION, BEARER_PREFIX + key)
                    .header(HttpHeaders.ACCEPT,
                            StringUtils.defaultIfBlank(request.getHeader(HttpHeaders.ACCEPT),
                                    MediaType.APPLICATION_JSON_VALUE));
            if (exchange.body() != null) {
                spec.contentType(MediaType.parseMediaType(StringUtils.defaultIfBlank(request.getContentType(),
                                MediaType.APPLICATION_JSON_VALUE)))
                        .body(exchange.body());
            }
            return spec.exchange((req, res) -> res, false);
        } catch (RestClientException unreachable) {
            log.warn("Sub2API data plane unreachable on {}: {}", exchange.pathAndQuery(), unreachable.getMessage());
            throw new ServiceException(CommonErrorCodeEnum.COMMON_SERVICE_UNAVAILABLE);
        }
    }

    private void relayVerbatim(ClientHttpResponse upstream, HttpServletResponse response) throws IOException {
        response.setStatus(upstream.getStatusCode().value());
        copyHeader(upstream, response, HttpHeaders.CONTENT_TYPE);
        copyHeader(upstream, response, HttpHeaders.CONTENT_LENGTH);
        copyHeader(upstream, response, HttpHeaders.RETRY_AFTER);
        copyHeader(upstream, response, HttpHeaders.CACHE_CONTROL);
        try (InputStream in = upstream.getBody(); OutputStream out = response.getOutputStream()) {
            byte[] buffer = new byte[COPY_BUFFER_BYTES];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                out.flush();
            }
        }
    }

    private void relayFilteredCatalog(ClientHttpResponse upstream, HttpServletResponse response) throws IOException {
        if (!upstream.getStatusCode().is2xxSuccessful()) {
            relayVerbatim(upstream, response);
            return;
        }
        byte[] bytes = HttpBodyUtils.readLimited(upstream.getBody(), outbound.getMaxResponseBytes(),
                CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
        JsonNode root = parseCatalog(bytes);
        ObjectNode filtered = json.createObjectNode();
        for (var entry : root.properties()) {
            if (!CATALOG_DATA_FIELD.equals(entry.getKey())) {
                filtered.set(entry.getKey(), entry.getValue());
            }
        }
        ArrayNode keptModels = filtered.putArray(CATALOG_DATA_FIELD);
        for (JsonNode model : root.path(CATALOG_DATA_FIELD)) {
            if (catalogKeeps(model.path(MODEL_ID_FIELD).asText("").trim())) {
                keptModels.add(model);
            }
        }
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        byte[] payload = json.writeValueAsBytes(filtered);
        response.setContentLengthLong(payload.length);
        response.getOutputStream().write(payload);
    }

    private JsonNode parseCatalog(byte[] bytes) {
        try {
            JsonNode root = json.readTree(bytes);
            Asserts.isTrue(root != null && root.isObject() && root.path(CATALOG_DATA_FIELD).isArray(),
                    CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
            return root;
        } catch (JacksonException malformed) {
            throw new ServiceException(CommonErrorCodeEnum.COMMON_UPSTREAM_INVALID);
        }
    }

    private boolean isCatalogFilterActive() {
        return !bridge.getVisibleModels().isEmpty() || bridge.isHideImageModels();
    }

    private boolean catalogKeeps(String modelId) {
        if (!bridge.getVisibleModels().isEmpty()) {
            return bridge.getVisibleModels().contains(modelId);
        }
        if (!bridge.isHideImageModels()) {
            return true;
        }
        String lower = modelId.toLowerCase(Locale.ROOT);
        return !lower.startsWith(IMAGE_MODEL_PREFIX) && !lower.contains(IMAGE_MODEL_FAMILY);
    }

    private static boolean isModelsCatalog(HttpServletRequest request, String pathAndQuery) {
        return HttpMethod.GET.matches(request.getMethod()) && pathAndQuery.equals(MODELS_PATH);
    }

    private static String pathAndQuery(HttpServletRequest request) {
        String uri = request.getRequestURI().substring(request.getContextPath().length());
        Asserts.isTrue(uri.startsWith(PATH_PREFIX), CommonErrorCodeEnum.COMMON_PARAM_INVALID);
        String query = request.getQueryString();
        return StringUtils.isEmpty(query) ? uri : uri + "?" + query;
    }

    private static void copyHeader(ClientHttpResponse upstream, HttpServletResponse response, String name) {
        List<String> values = upstream.getHeaders().get(name);
        if (values != null) {
            for (String value : values) {
                response.addHeader(name, value);
            }
        }
    }

    private record RelayExchange(HttpServletRequest request, String pathAndQuery, byte[] body) {
    }
}
