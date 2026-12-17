package com.badminton.mes.rmi.server;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import com.badminton.mes.rmi.api.RmiPieceRateRuleDTO;

/** 计件规则只读提供器（生产直连 MySQL 主库，测试可注入内存规则）。 */
@FunctionalInterface
public interface PieceRateRuleProvider {

    List<RmiPieceRateRuleDTO> findCandidates(Set<Long> processIds, LocalDate periodStart, LocalDate periodEnd);
}
