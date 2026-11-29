package com.badminton.mes.ws;

import jakarta.servlet.ServletConfig;
import jakarta.xml.ws.Endpoint;
import org.apache.cxf.BusFactory;
import org.apache.cxf.transport.servlet.CXFNonSpringServlet;

/**
 * 无 Spring 依赖的 Apache CXF Servlet，负责在 Tomcat 10.1 中发布 /services/workOrder 端点。
 */
public class MesWsCxfServlet extends CXFNonSpringServlet {
    private static final long serialVersionUID = 1L;

    @Override
    protected void loadBus(ServletConfig sc) {
        super.loadBus(sc);
        BusFactory.setDefaultBus(getBus());
        Endpoint.publish("/workOrder", new MesWorkOrderWebServiceImpl());
    }
}
