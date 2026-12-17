package com.badminton.mes.rmi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import com.badminton.mes.rmi.api.RmiPieceRateRuleDTO;
import com.badminton.mes.rmi.api.RmiWageCalculationResponseDTO;
import com.badminton.mes.rmi.api.RmiWorkRecordDTO;
import com.badminton.mes.rmi.api.WageCalculationRemoteService;
import com.badminton.mes.rmi.client.RmiInvocationMonitor;
import com.badminton.mes.rmi.server.PieceRateRuleProvider;
import com.badminton.mes.rmi.server.WageCalculationRemoteServiceImpl;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WageCalculationRemoteServiceImplTest {

    @Test
    @DisplayName("产品专用规则优先且经 RMI Registry + 动态代理调用结果精确一致")
    void calculatesViaRealRmiAndDynamicProxy() throws Exception {
        RmiPieceRateRuleDTO generic = new RmiPieceRateRuleDTO();
        generic.setRuleId(1L);
        generic.setProcessId(10L);
        generic.setProductId(null);
        generic.setUnitPriceBasis(20_000L);
        generic.setDefectDeductionRate(1_000);
        generic.setEffectiveStart(LocalDate.of(2026, 1, 1));

        RmiPieceRateRuleDTO specific = new RmiPieceRateRuleDTO();
        specific.setRuleId(2L);
        specific.setProcessId(10L);
        specific.setProductId(100L);
        specific.setUnitPriceBasis(25_000L);
        specific.setDefectDeductionRate(1_000);
        specific.setEffectiveStart(LocalDate.of(2026, 1, 1));

        PieceRateRuleProvider provider = (processIds, start, end) -> List.of(generic, specific);
        WageCalculationRemoteServiceImpl impl = new WageCalculationRemoteServiceImpl(provider);

        int testPort = 21099;
        Registry registry = LocateRegistry.createRegistry(testPort);
        registry.rebind(WageCalculationRemoteService.BIND_NAME, impl);

        try {
            Registry clientReg = LocateRegistry.getRegistry("127.0.0.1", testPort);
            WageCalculationRemoteService stub =
                    (WageCalculationRemoteService) clientReg.lookup(WageCalculationRemoteService.BIND_NAME);
            WageCalculationRemoteService proxy =
                    RmiInvocationMonitor.wrap(WageCalculationRemoteService.class, stub);

            RmiWorkRecordDTO rec = new RmiWorkRecordDTO();
            rec.setWorkRecordId(501L);
            rec.setSourceReportId(9001L);
            rec.setEmployeeId(7L);
            rec.setWorkDate(LocalDate.of(2026, 11, 29));
            rec.setWorkOrderId(300L);
            rec.setProcessId(10L);
            rec.setProductId(100L);
            rec.setQualifiedQuantity(BigDecimal.TEN);
            rec.setDefectQuantity(BigDecimal.ONE);

            RmiWageCalculationResponseDTO resp = proxy.calculatePieceRate(
                    88L, List.of(rec), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30));
            assertThat(resp.getAmountTotal()).isEqualTo(247_500L);
            assertThat(resp.getDetails()).hasSize(1);
            assertThat(resp.getDetails().get(0).getRuleId()).isEqualTo(2L);
            assertThat(proxy.queryPieceRateRules(Set.of(10L), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                    .hasSize(2);
        } finally {
            UnicastRemoteObject.unexportObject(impl, true);
        }
    }

    @Test
    @DisplayName("未匹配到有效计件规则时抛出 RemoteException")
    void throwsWhenNoRuleMatched() throws Exception {
        WageCalculationRemoteServiceImpl impl = new WageCalculationRemoteServiceImpl((p, s, e) -> List.of());
        RmiWorkRecordDTO rec = new RmiWorkRecordDTO();
        rec.setSourceReportId(999L);
        rec.setProcessId(10L);
        rec.setProductId(100L);
        rec.setWorkDate(LocalDate.of(2026, 11, 29));

        try {
            assertThatThrownBy(() -> impl.calculatePieceRate(
                    1L, List.of(rec), LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 30)))
                    .isInstanceOf(RemoteException.class)
                    .hasMessageContaining("SETTLEMENT_RULE_MISSING");
        } finally {
            UnicastRemoteObject.unexportObject(impl, true);
        }
    }
}
