package com.badminton.mes.ws.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.badminton.mes.ws.WorkOrderCreateReq;
import com.badminton.mes.ws.WorkOrderCreateResp;

/**
 * SOAP → HTTP/JSON 协议适配客户端（转发至主后端 /api/integration/work_orders）。
 */
public class BackendApiClient {

    private final HttpClient httpClient;
    private final String backendBaseUrl;
    private final String defaultToken;

    public BackendApiClient() {
        this(
                envOrDefault("MES_BACKEND_API_BASE", "http://backend-1:8080"),
                envOrDefault("MES_BACKEND_API_TOKEN", ""));
    }

    public BackendApiClient(String backendBaseUrl, String defaultToken) {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.backendBaseUrl = backendBaseUrl.endsWith("/")
                ? backendBaseUrl.substring(0, backendBaseUrl.length() - 1)
                : backendBaseUrl;
        this.defaultToken = defaultToken == null ? "" : defaultToken.trim();
    }

    public WorkOrderCreateResp forwardCreateWorkOrder(WorkOrderCreateReq req) {
        WorkOrderCreateResp resp = new WorkOrderCreateResp();
        if (req == null) {
            resp.setSuccess(false);
            resp.setCode("A0400");
            resp.setMessage("工单创建请求不能为空");
            return resp;
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("sourceSystem", blankToDefault(req.getSourceSystem(), "ERP_SOAP"));
        body.put("externalWorkOrderNo", req.getExternalWorkOrderNo());
        body.put("productCode", req.getProductCode());
        body.put("workshopCode", req.getWorkshopCode());
        body.put("batchNo", req.getBatchNo());
        body.put("bomId", req.getBomId());
        body.put("routingId", req.getRoutingId());
        body.put("customerId", req.getCustomerId());
        body.put("planQuantity", req.getPlanQuantity());
        body.put("priority", req.getPriority() == null ? 5 : req.getPriority());
        body.put("planStartTime", req.getPlanStartTime());
        body.put("planEndTime", req.getPlanEndTime());

        String payload = JSON.toJSONString(body);
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(backendBaseUrl + "/api/integration/work_orders"))
                .timeout(Duration.ofSeconds(15))
                .header("Content-Type", "application/json; charset=UTF-8")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8));

        String token = req.getBearerToken() != null && !req.getBearerToken().isBlank()
                ? req.getBearerToken().trim()
                : defaultToken;
        if (!token.isEmpty()) {
            builder.header("Authorization", token.startsWith("Bearer ") ? token : "Bearer " + token);
        }

        try {
            HttpResponse<String> httpResp = httpClient.send(
                    builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            JSONObject json = JSON.parseObject(httpResp.body());
            if (json == null) {
                resp.setSuccess(false);
                resp.setCode("HTTP_" + httpResp.statusCode());
                resp.setMessage("主后端返回非 JSON 响应: " + httpResp.body());
                return resp;
            }
            String code = json.getString("code");
            resp.setCode(code);
            resp.setSuccess("00000".equals(code));
            JSONObject data = json.getJSONObject("data");
            if (data != null) {
                resp.setStatus(data.getString("status"));
                resp.setBusinessId(data.getLong("businessId"));
                resp.setBusinessNo(data.getString("businessNo"));
                resp.setMessage(data.getString("message"));
            } else {
                resp.setMessage(json.getString("message"));
            }
            return resp;
        } catch (Exception ex) {
            resp.setSuccess(false);
            resp.setCode("B0500");
            resp.setMessage("转发主后端失败: " + ex.getMessage());
            return resp;
        }
    }

    private static String envOrDefault(String key, String fallback) {
        String val = System.getenv(key);
        return val == null || val.isBlank() ? fallback : val.trim();
    }

    private static String blankToDefault(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}
