package com.badminton.mes.module.report.dashboard;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/**
 * 实时数据大屏原生 WebSocket 端点配置。
 *
 * <p>独立注册 {@code /ws/dashboard}，与现有基于 STOMP 的 {@code /ws/report/kanban} 彻底解耦并存。
 */
@Configuration
@EnableWebSocket
public class DashboardWebSocketConfig implements WebSocketConfigurer {

    private final DashboardWebSocketHandler webSocketHandler;
    private final DashboardHandshakeInterceptor handshakeInterceptor;

    public DashboardWebSocketConfig(DashboardWebSocketHandler webSocketHandler,
                                    DashboardHandshakeInterceptor handshakeInterceptor) {
        this.webSocketHandler = webSocketHandler;
        this.handshakeInterceptor = handshakeInterceptor;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(webSocketHandler, "/ws/dashboard")
                .addInterceptors(handshakeInterceptor)
                .setAllowedOriginPatterns("*");
    }
}
