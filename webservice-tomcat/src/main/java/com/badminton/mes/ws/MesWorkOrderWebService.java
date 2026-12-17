package com.badminton.mes.ws;

import jakarta.jws.WebMethod;
import jakarta.jws.WebParam;
import jakarta.jws.WebService;

/**
 * 羽毛球 MES 对外暴露的 JAX-WS Web Service 契约接口（Jakarta EE 11 / Tomcat 10.1）。
 */
@WebService(
        name = "MesWorkOrderWebService",
        targetNamespace = "http://ws.mes.badminton.com/")
public interface MesWorkOrderWebService {

    /** 只读查询工单当前状态（直连 MySQL 从库）。 */
    @WebMethod
    WorkOrderStatusResp queryWorkOrderStatus(@WebParam(name = "workOrderNo") String workOrderNo);

    /** 协议适配：将 SOAP 工单写入请求转发给主后端 /api/integration/work_orders。 */
    @WebMethod
    WorkOrderCreateResp createWorkOrder(@WebParam(name = "request") WorkOrderCreateReq request);
}
