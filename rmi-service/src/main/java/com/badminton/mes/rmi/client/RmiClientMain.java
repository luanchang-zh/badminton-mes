package com.badminton.mes.rmi.client;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import com.badminton.mes.rmi.api.RmiPieceRateRuleDTO;
import com.badminton.mes.rmi.api.WageCalculationRemoteService;
import org.apache.commons.lang3.StringUtils;

/** 独立 RMI 烟雾测试客户端。 */
public final class RmiClientMain {

    private RmiClientMain() {
    }

    public static void main(String[] args) throws Exception {
        String host = StringUtils.defaultIfBlank(System.getenv("RMI_SERVER_HOST"), "127.0.0.1");
        int port = Integer.parseInt(StringUtils.defaultIfBlank(System.getenv("RMI_PORT"), "11099"));
        Registry registry = LocateRegistry.getRegistry(host, port);
        WageCalculationRemoteService rawStub =
                (WageCalculationRemoteService) registry.lookup(WageCalculationRemoteService.BIND_NAME);
        WageCalculationRemoteService proxy =
                RmiInvocationMonitor.wrap(WageCalculationRemoteService.class, rawStub);

        List<RmiPieceRateRuleDTO> rules = proxy.queryPieceRateRules(
                Set.of(1L, 2L), LocalDate.now().minusDays(30), LocalDate.now());
        System.out.println("查询到主库生效计件规则数: " + rules.size());
    }
}
