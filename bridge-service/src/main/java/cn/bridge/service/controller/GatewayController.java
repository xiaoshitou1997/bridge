package cn.bridge.service.controller;

import java.io.IOException;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import cn.bridge.service.service.GatewayRelayService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@RestController
public final class GatewayController {

    private final GatewayRelayService relayService;

    public GatewayController(GatewayRelayService relayService) {
        this.relayService = relayService;
    }

    @Operation(summary = "按用户换发 Sub2API /v1 查询流量（OpenAI 兼容透传）")
    @GetMapping("/v1/**")
    public void relayGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        relayService.relay(request, response);
    }

    @Operation(summary = "按用户换发 Sub2API /v1 写入流量（OpenAI 兼容透传，含 SSE 流式）")
    @PostMapping("/v1/**")
    public void relayPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        relayService.relay(request, response);
    }
}