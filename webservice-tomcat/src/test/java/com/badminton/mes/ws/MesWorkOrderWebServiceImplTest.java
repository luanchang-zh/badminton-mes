package com.badminton.mes.ws;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.badminton.mes.ws.client.BackendApiClient;
import org.junit.jupiter.api.Test;

class MesWorkOrderWebServiceImplTest {

    @Test
    void rejectsBlankWorkOrderNo() {
        MesWorkOrderWebServiceImpl svc = new MesWorkOrderWebServiceImpl(
                new BackendApiClient("http://127.0.0.1:18091", ""),
                "jdbc:mysql://127.0.0.1:13308/badminton_mes", "mes", "change-me");
        WorkOrderStatusResp resp = svc.queryWorkOrderStatus("  ");
        assertFalse(resp.isFound());
        assertEquals("工单号不能为空", resp.getMessage());
    }

    @Test
    void delegatesCreateWorkOrderToBackendApiClient() {
        BackendApiClient stubClient = new BackendApiClient("http://127.0.0.1:18091", "") {
            @Override
            public WorkOrderCreateResp forwardCreateWorkOrder(WorkOrderCreateReq req) {
                WorkOrderCreateResp r = new WorkOrderCreateResp();
                r.setSuccess(true);
                r.setCode("00000");
                r.setStatus("SUCCESS");
                r.setBusinessNo("WO-SOAP-001");
                return r;
            }
        };
        MesWorkOrderWebServiceImpl svc = new MesWorkOrderWebServiceImpl(
                stubClient, "jdbc:mysql://127.0.0.1:13308/badminton_mes", "mes", "change-me");
        WorkOrderCreateResp resp = svc.createWorkOrder(new WorkOrderCreateReq());
        assertTrue(resp.isSuccess());
        assertEquals("WO-SOAP-001", resp.getBusinessNo());
    }
}
