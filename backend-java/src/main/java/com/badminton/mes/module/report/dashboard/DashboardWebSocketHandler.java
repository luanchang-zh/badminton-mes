package com.badminton.mes.module.report.dashboard;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.badminton.mes.common.json.Fastjson2Codec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

/**
 * 原生 WebSocket (/ws/dashboard) 连接管理与文本消息广播器。
 */
@Component
public class DashboardWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(DashboardWebSocketHandler.class);

    private final DashboardSnapshotService snapshotService;
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();

    public DashboardWebSocketHandler(DashboardSnapshotService snapshotService) {
        this.snapshotService = snapshotService;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        // 广播也按会话加锁，避免并发报工的增量先于连接首帧到达。
        synchronized (session) {
            sendInitialSnapshot(session);
        }
    }

    private void sendInitialSnapshot(WebSocketSession session) {
        sessions.put(session.getId(), session);
        try {
            DashboardOverviewRespVO overview = snapshotService.getOverview();
            DashboardWsMessage message = new DashboardWsMessage();
            message.setType("FULL");
            message.setTriggerSource("CONNECT");
            message.setVersion(overview.getVersion());
            message.setServerTime(LocalDateTime.now());
            message.setChangedSections(List.of("kpiSummary", "processOutputs", "hourlyTrends",
                    "defectReasons", "equipmentOee", "regionalFlows"));
            message.setData(Map.of(
                    "kpiSummary", overview.getKpiSummary(),
                    "processOutputs", overview.getProcessOutputs(),
                    "hourlyTrends", overview.getHourlyTrends(),
                    "defectReasons", overview.getDefectReasons(),
                    "equipmentOee", overview.getEquipmentOee(),
                    "regionalFlows", overview.getRegionalFlows()
            ));
            sendText(session, Fastjson2Codec.toJsonString(message));
        } catch (Exception ex) {
            log.warn("大屏连接初始快照推送失败 sessionId={}: {}", session.getId(), ex.getMessage());
            closeFailedSession(session);
        }
    }

    private void closeFailedSession(WebSocketSession session) {
        sessions.remove(session.getId(), session);
        try {
            if (session.isOpen()) session.close(CloseStatus.SERVER_ERROR);
        } catch (IOException ex) {
            log.debug("大屏连接关闭失败 sessionId={}", session.getId(), ex);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String payload = message.getPayload();
        if ("PING".equalsIgnoreCase(payload == null ? "" : payload.trim())) {
            sendText(session, "PONG");
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) {
        sessions.remove(session.getId());
        log.debug("大屏 WebSocket 传输异常 sessionId={}: {}", session.getId(), exception.getMessage());
    }

    /** 向所有在线大屏会话广播 JSON 负载。 */
    public int broadcastJson(String jsonPayload) {
        int delivered = 0;
        for (Map.Entry<String, WebSocketSession> entry : sessions.entrySet()) {
            WebSocketSession session = entry.getValue();
            if (!session.isOpen()) {
                sessions.remove(entry.getKey());
                continue;
            }
            if (sendText(session, jsonPayload)) {
                delivered++;
            }
        }
        return delivered;
    }

    public int activeSessionCount() {
        return sessions.size();
    }

    private boolean sendText(WebSocketSession session, String text) {
        synchronized (session) {
            if (!session.isOpen()) {
                return false;
            }
            try {
                session.sendMessage(new TextMessage(text));
                return true;
            } catch (IOException | IllegalStateException ex) {
                closeFailedSession(session);
                return false;
            }
        }
    }
}
