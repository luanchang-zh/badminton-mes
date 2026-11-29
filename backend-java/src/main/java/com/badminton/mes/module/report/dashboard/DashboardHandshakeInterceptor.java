package com.badminton.mes.module.report.dashboard;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.badminton.mes.common.security.LoginSessionReader;
import com.badminton.mes.common.security.LoginUser;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

/**
 * 原生 WebSocket (/ws/dashboard) 握手鉴权拦截器。
 */
@Component
public class DashboardHandshakeInterceptor implements HandshakeInterceptor {

    public static final String ATTR_LOGIN_USER = "dashboardLoginUser";
    private static final String BEARER_PREFIX = "Bearer ";

    private final LoginSessionReader sessionReader;
    private final boolean authDisabled;

    public DashboardHandshakeInterceptor(
            LoginSessionReader sessionReader,
            @Value("${mes.security.auth-disabled:false}") boolean authDisabled) {
        this.sessionReader = sessionReader;
        this.authDisabled = authDisabled;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response,
                                   WebSocketHandler wsHandler, Map<String, Object> attributes) {
        if (authDisabled) {
            LoginUser debugUser = new LoginUser();
            debugUser.setUserId(0L);
            debugUser.setUserNo("dev-screen");
            debugUser.setUserName("本地大屏调试");
            debugUser.setRoleCodes(List.of("ADMIN"));
            attributes.put(ATTR_LOGIN_USER, debugUser);
            return true;
        }

        String token = extractToken(request);
        if (StringUtils.isBlank(token)) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        Optional<LoginUser> resolved = sessionReader.resolve(token);
        if (resolved.isEmpty()) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        attributes.put(ATTR_LOGIN_USER, resolved.get());
        return true;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response,
                               WebSocketHandler wsHandler, Exception exception) {
    }

    private String extractToken(ServerHttpRequest request) {
        if (request instanceof ServletServerHttpRequest servletRequest) {
            String queryToken = StringUtils.trimToNull(servletRequest.getServletRequest().getParameter("token"));
            if (queryToken != null) {
                return queryToken;
            }
        }
        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith(BEARER_PREFIX)) {
            return StringUtils.trimToNull(authHeader.substring(BEARER_PREFIX.length()));
        }
        return null;
    }
}
