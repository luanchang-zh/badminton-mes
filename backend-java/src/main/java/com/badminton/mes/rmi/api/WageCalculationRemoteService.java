package com.badminton.mes.rmi.api;

import java.rmi.Remote;
import java.rmi.RemoteException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * 计件单价核算 Java RMI 远程服务契约接口。
 */
public interface WageCalculationRemoteService extends Remote {

    String BIND_NAME = "WageCalculationRemoteService";

    /** 计算结算明细和批次合计（纯计算卸载，不写任何业务表）。 */
    RmiWageCalculationResponseDTO calculatePieceRate(
            Long settlementId,
            List<RmiWorkRecordDTO> records,
            LocalDate periodStart,
            LocalDate periodEnd) throws RemoteException;

    /** 查询指定工序与周期内生效的计件规则（直连 MySQL 主库）。 */
    List<RmiPieceRateRuleDTO> queryPieceRateRules(
            Set<Long> processIds,
            LocalDate periodStart,
            LocalDate periodEnd) throws RemoteException;
}
