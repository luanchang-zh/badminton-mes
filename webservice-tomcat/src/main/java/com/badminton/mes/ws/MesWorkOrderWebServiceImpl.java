package com.badminton.mes.ws;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import com.badminton.mes.ws.client.BackendApiClient;
import jakarta.jws.WebService;

/**
 * 羽毛球 MES 工单 Web Service 实现（部署于外置 Tomcat 10.1）。
 *
 * <p>职责边界：只读查询走从库；写操作只做 SOAP→HTTP 协议适配，确保本地事务与幂等约束不分裂。
 */
@WebService(
        serviceName = "MesWorkOrderService",
        portName = "MesWorkOrderPort",
        targetNamespace = "http://ws.mes.badminton.com/",
        endpointInterface = "com.badminton.mes.ws.MesWorkOrderWebService")
public class MesWorkOrderWebServiceImpl implements MesWorkOrderWebService {

    private final BackendApiClient backendApiClient;
    private final String dbUrl;
    private final String dbUser;
    private final String dbPass;

    static {
        try {
            Class.forName("com.mysql.cj.jdbc.Driver");
        } catch (ClassNotFoundException ignored) {
            // 单元测试或无驱动场景下由 DriverManager 正常报错
        }
    }

    public MesWorkOrderWebServiceImpl() {
        this(
                new BackendApiClient(),
                envOrDefault("MES_DB_URL",
                        "jdbc:mysql://mysql-slave:3306/badminton_mes?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai"),
                envOrDefault("MES_DB_USERNAME", "mes"),
                envOrDefault("MES_DB_PASSWORD", "change-me"));
    }

    MesWorkOrderWebServiceImpl(BackendApiClient backendApiClient, String dbUrl, String dbUser, String dbPass) {
        this.backendApiClient = backendApiClient;
        this.dbUrl = dbUrl;
        this.dbUser = dbUser;
        this.dbPass = dbPass;
    }

    @Override
    public WorkOrderStatusResp queryWorkOrderStatus(String workOrderNo) {
        WorkOrderStatusResp resp = new WorkOrderStatusResp();
        if (workOrderNo == null || workOrderNo.isBlank()) {
            resp.setFound(false);
            resp.setMessage("工单号不能为空");
            return resp;
        }
        String trimmedNo = workOrderNo.trim();
        String sql = "SELECT work_order_no, product_name, batch_no, plan_quantity, finish_quantity, order_status "
                + "FROM prod_work_order WHERE work_order_no = ? AND is_deleted = 0 LIMIT 1";
        try (Connection conn = DriverManager.getConnection(dbUrl, dbUser, dbPass);
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, trimmedNo);
            try (ResultSet rs = stmt.executeQuery()) {
                if (!rs.next()) {
                    resp.setFound(false);
                    resp.setWorkOrderNo(trimmedNo);
                    resp.setMessage("未找到工单: " + trimmedNo);
                    return resp;
                }
                int status = rs.getInt("order_status");
                resp.setFound(true);
                resp.setWorkOrderNo(rs.getString("work_order_no"));
                resp.setProductName(rs.getString("product_name"));
                resp.setBatchNo(rs.getString("batch_no"));
                resp.setPlanQuantity(rs.getInt("plan_quantity"));
                resp.setFinishQuantity(rs.getInt("finish_quantity"));
                resp.setOrderStatus(status);
                resp.setStatusLabel(mapStatusLabel(status));
                resp.setMessage("OK");
                return resp;
            }
        } catch (SQLException ex) {
            resp.setFound(false);
            resp.setWorkOrderNo(trimmedNo);
            resp.setMessage("从库查询工单失败: " + ex.getMessage());
            return resp;
        }
    }

    @Override
    public WorkOrderCreateResp createWorkOrder(WorkOrderCreateReq request) {
        return backendApiClient.forwardCreateWorkOrder(request);
    }

    private static String mapStatusLabel(int status) {
        return switch (status) {
            case 0 -> "已创建";
            case 1 -> "已下达";
            case 2 -> "生产中";
            case 3 -> "暂停";
            case 4 -> "已完工";
            case 5 -> "已关闭";
            case 6 -> "已作废";
            default -> "未知(" + status + ")";
        };
    }

    private static String envOrDefault(String key, String fallback) {
        String val = System.getenv(key);
        return val == null || val.isBlank() ? fallback : val.trim();
    }
}
