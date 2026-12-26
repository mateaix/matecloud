package vip.mate.agent.infrastructure.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;
import vip.mate.agent.infrastructure.bridge.EdgeBridgeWebSocketHandler;

import java.util.Arrays;

@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class AgentWebSocketConfig implements WebSocketConfigurer {

    private final EdgeBridgeWebSocketHandler bridgeHandler;

    @Value("${mate.agent.bridge.allowed-origins:${MATE_CORS_ALLOWED_ORIGINS:http://localhost:3000,http://127.0.0.1:3000}}")
    private String allowedOrigins;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        String[] patterns = Arrays.stream((allowedOrigins == null ? "" : allowedOrigins).split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);
        if (patterns.length == 0) {
            patterns = new String[]{"http://localhost:3000", "http://127.0.0.1:3000"};
        }
        registry.addHandler(bridgeHandler, "/ws/agent/bridge")
                .setAllowedOriginPatterns(patterns);
    }
}
