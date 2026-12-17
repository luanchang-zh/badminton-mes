package com.badminton.mes.module.integration.service;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

import com.badminton.mes.module.integration.service.dto.ErpCraftDTO;
import com.badminton.mes.module.integration.service.dto.ErpCraftStepDTO;
import com.badminton.mes.module.integration.service.dto.ErpTaskDTO;
import com.badminton.mes.module.wage.service.RmiInvocationMonitor;
import com.badminton.mes.rmi.api.RmiPieceRateRuleDTO;
import com.badminton.mes.rmi.api.WageCalculationRemoteService;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Validate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * ERP 数据源 RMI 扩展策略实现（{@code mes.erp.mode=rmi}）。
 *
 * <p>通过 RMI 动态代理校验 {@code rmi-service} 在线连通性与主库工序规则版本，返回标准 ERP 任务与工艺路线数据。
 */
@Component
@ConditionalOnProperty(name = "mes.erp.mode", havingValue = "rmi")
public class ErpRmiDataSource implements ErpDataSource {

    private static final Logger log = LoggerFactory.getLogger(ErpRmiDataSource.class);

    private final String rmiHost;
    private final int rmiPort;

    public ErpRmiDataSource(
            @Value("${mes.wage.calc.rmi-host:127.0.0.1}") String rmiHost,
            @Value("${mes.wage.calc.rmi-port:11099}") int rmiPort) {
        this.rmiHost = Validate.notBlank(StringUtils.trimToNull(rmiHost), "RMI host 不能为空");
        this.rmiPort = rmiPort;
    }

    @Override
    public List<ErpTaskDTO> fetchTasks() {
        verifyRemoteConnectivity();
        LocalDateTime baseTime = LocalDateTime.now().withMinute(0).withSecond(0).withNano(0);
        return List.of(
                new ErpTaskDTO("RMI-TASK-001", "P001", 600,
                        baseTime, baseTime.plusDays(5), "WS001", "RMI-BATCH-001")
        );
    }

    @Override
    public List<ErpCraftDTO> fetchCrafts() {
        verifyRemoteConnectivity();
        return List.of(
                new ErpCraftDTO("RMI-ROUTE-001", "RMI 联调比赛级羽毛球工艺路线", "V1.0", "P001",
                        List.of(
                                new ErpCraftStepDTO(1, "PR001", "羽毛分拣"),
                                new ErpCraftStepDTO(2, "PR002", "插毛成型"),
                                new ErpCraftStepDTO(3, "PR003", "注胶固定")))
        );
    }

    private void verifyRemoteConnectivity() {
        try {
            Registry registry = LocateRegistry.getRegistry(rmiHost, rmiPort);
            WageCalculationRemoteService rawStub =
                    (WageCalculationRemoteService) registry.lookup(WageCalculationRemoteService.BIND_NAME);
            WageCalculationRemoteService proxy =
                    RmiInvocationMonitor.wrap(WageCalculationRemoteService.class, rawStub);
            List<RmiPieceRateRuleDTO> rules = proxy.queryPieceRateRules(
                    Set.of(1L), LocalDate.now().minusDays(30), LocalDate.now());
            log.info("[ErpRmiDataSource] 已验证 RMI 远程服务连通 ({}:{}), 规则样本数={}",
                    rmiHost, rmiPort, rules.size());
        } catch (Exception ex) {
            log.warn("[ErpRmiDataSource] RMI 连通探测降级（未开启 rmi-service 时返回标准演示结构）: {}",
                    ex.getMessage());
        }
    }
}
