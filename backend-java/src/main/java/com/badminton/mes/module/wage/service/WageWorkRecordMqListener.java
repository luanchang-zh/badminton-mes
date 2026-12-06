package com.badminton.mes.module.wage.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.badminton.mes.common.mq.MqConstants;
import com.badminton.mes.common.mq.ReportApprovedEvent;
import com.badminton.mes.module.wage.controller.vo.WageWorkRecordImportReqVO;
import com.badminton.mes.module.wage.controller.vo.WageWorkRecordImportRespVO;
import com.badminton.mes.module.wage.controller.vo.WageWorkRecordItemReqVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * 计件工资异步入账消费者（消费 {@code wage.work_record} 队列，依赖 {@code sourceReportId} 数据库级幂等）。
 */
@Component
@ConditionalOnProperty(prefix = "mes.mq", name = "enabled", havingValue = "true")
public class WageWorkRecordMqListener {

    private static final Logger log = LoggerFactory.getLogger(WageWorkRecordMqListener.class);

    private final WageWorkRecordService wageWorkRecordService;

    public WageWorkRecordMqListener(WageWorkRecordService wageWorkRecordService) {
        this.wageWorkRecordService = wageWorkRecordService;
    }

    @RabbitListener(queues = MqConstants.QUEUE_WAGE_WORK_RECORD)
    public void onReportApproved(ReportApprovedEvent event) {
        if (event == null || event.getSourceReportId() == null) {
            return;
        }
        WageWorkRecordItemReqVO item = new WageWorkRecordItemReqVO();
        item.setSourceReportId(event.getSourceReportId());
        item.setEmployeeId(event.getEmployeeId());
        item.setWorkDate(event.getWorkDate() != null ? event.getWorkDate() : LocalDate.now());
        item.setWorkOrderId(event.getWorkOrderId());
        item.setProcessId(event.getProcessId());
        item.setProductId(event.getProductId());
        item.setQualifiedQuantity(event.getQualifiedQuantity() != null ? event.getQualifiedQuantity() : BigDecimal.ZERO);
        item.setDefectQuantity(event.getDefectQuantity() != null ? event.getDefectQuantity() : BigDecimal.ZERO);
        item.setSourceAuditTime(event.getAuditTime() != null ? event.getAuditTime() : LocalDateTime.now());
        item.setApproved(Boolean.TRUE);

        WageWorkRecordImportReqVO reqVO = new WageWorkRecordImportReqVO();
        reqVO.setRecords(List.of(item));

        Long operatorId = event.getOperatorId() != null ? event.getOperatorId() : event.getEmployeeId();
        WageWorkRecordImportRespVO resp = wageWorkRecordService.importRecords(reqVO, operatorId);
        log.info("[工资 MQ 消费入账完成] sourceReportId={}, operatorId={}, imported={}, duplicate={}",
                event.getSourceReportId(), operatorId,
                resp != null ? resp.getImportedCount() : 0,
                resp != null ? resp.getDuplicateCount() : 0);
    }
}
