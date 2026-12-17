package com.badminton.mes.module.wage.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.badminton.mes.common.mq.ReportApprovedEvent;
import com.badminton.mes.module.wage.controller.vo.WageWorkRecordImportReqVO;
import com.badminton.mes.module.wage.controller.vo.WageWorkRecordImportRespVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class WageWorkRecordMqListenerTest {

    @Test
    @DisplayName("WageWorkRecordMqListener 消费事件并透传 operatorId，不依赖 SecurityContextHolder")
    void importsRecordWithExplicitOperatorId() {
        WageWorkRecordService recordService = mock(WageWorkRecordService.class);
        when(recordService.importRecords(org.mockito.ArgumentMatchers.any(), eq(88L)))
                .thenReturn(new WageWorkRecordImportRespVO(1, 0));

        WageWorkRecordMqListener listener = new WageWorkRecordMqListener(recordService);
        ReportApprovedEvent event = ReportApprovedEvent.create(88L);
        event.setSourceReportId(500L);
        event.setEmployeeId(12L);
        event.setWorkOrderId(30L);
        event.setProcessId(40L);
        event.setProductId(50L);
        event.setWorkDate(LocalDate.of(2026, 11, 29));
        event.setQualifiedQuantity(new BigDecimal("100"));
        event.setDefectQuantity(new BigDecimal("2"));
        event.setAuditTime(LocalDateTime.of(2026, 11, 29, 19, 0, 0));

        listener.onReportApproved(event);

        ArgumentCaptor<WageWorkRecordImportReqVO> captor = ArgumentCaptor.forClass(WageWorkRecordImportReqVO.class);
        verify(recordService).importRecords(captor.capture(), eq(88L));
        var item = captor.getValue().getRecords().get(0);
        assertThat(item.getSourceReportId()).isEqualTo(500L);
        assertThat(item.getApproved()).isTrue();
        assertThat(item.getQualifiedQuantity()).isEqualByComparingTo("100");
    }
}
