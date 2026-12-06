package com.badminton.mes.rmi.server;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.concurrent.CountDownLatch;

import com.badminton.mes.rmi.api.WageCalculationRemoteService;
import org.apache.commons.lang3.StringUtils;

/**
 * 计件核算 RMI 独立进程启动入口（绑定端口 1099 / 容器映射 11099，直连 MySQL 主库）。
 */
public final class RmiServerMain {

    private RmiServerMain() {
    }

    public static void main(String[] args) throws Exception {
        String serverHost = StringUtils.defaultIfBlank(
                System.getProperty("java.rmi.server.hostname"),
                StringUtils.defaultIfBlank(System.getenv("RMI_SERVER_HOST"), "127.0.0.1"));
        System.setProperty("java.rmi.server.hostname", serverHost);

        int port = Integer.parseInt(StringUtils.defaultIfBlank(System.getenv("RMI_PORT"), "1099"));
        String dbUrl = StringUtils.defaultIfBlank(
                System.getenv("MES_DB_URL"),
                "jdbc:mysql://127.0.0.1:13307/badminton_mes?allowPublicKeyRetrieval=true&useSSL=false&serverTimezone=Asia/Shanghai");
        String dbUser = StringUtils.defaultIfBlank(System.getenv("MES_DB_USERNAME"), "mes");
        String dbPass = StringUtils.defaultString(System.getenv("MES_DB_PASSWORD"), "change-me");

        PieceRateRuleJdbcDao ruleDao = new PieceRateRuleJdbcDao(dbUrl, dbUser, dbPass);
        WageCalculationRemoteService remoteService = new WageCalculationRemoteServiceImpl(ruleDao);
        Registry registry = LocateRegistry.createRegistry(port);
        registry.rebind(WageCalculationRemoteService.BIND_NAME, remoteService);

        System.out.printf("[RMI Server] 已启动: host=%s, port=%d, bind=%s (数据源: MASTER)%n",
                serverHost, port, WageCalculationRemoteService.BIND_NAME);
        new CountDownLatch(1).await();
    }
}
