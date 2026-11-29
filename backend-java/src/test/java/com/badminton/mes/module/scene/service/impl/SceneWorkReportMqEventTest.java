package com.badminton.mes.module.scene.service.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import com.badminton.mes.common.mq.DomainEventPublisher;
import com.badminton.mes.common.mq.ReportApprovedEvent;
import com.badminton.mes.common.security.LoginUser;
import com.badminton.mes.common.security.SecurityContextHolder;
import com.badminton.mes.module.barcode.service.BarcodeSceneService;
import com.badminton.mes.module.production.service.WorkOrderExecutionSummaryService;
import com.badminton.mes.module.scene.controller.vo.SceneProductionParameterRespVO;
import com.badminton.mes.module.scene.controller.vo.SceneWorkReportSubmitReqVO;
import com.badminton.mes.module.scene.dal.entity.SceneDispatchDetailEntity;
import com.badminton.mes.module.scene.dal.entity.SceneProductionTaskEntity;
import com.badminton.mes.module.scene.dal.entity.SceneWorkReportEntity;
import com.badminton.mes.module.scene.dal.repository.SceneDispatchDetailRepository;
import com.badminton.mes.module.scene.dal.repository.SceneProductionTaskRepository;
import com.badminton.mes.module.scene.dal.repository.SceneWorkReportRepository;
import com.badminton.mes.module.scene.service.SceneDataScopeService;
import com.badminton.mes.module.scene.service.SceneProductionParameterService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SceneWorkReportMqEventTest {

    private SceneWorkReportRepository reportRepository;
    private SceneProductionTaskRepository taskRepository;
    private SceneDispatchDetailRepository detailRepository;
    private SceneDataScopeService dataScopeService;
    private SceneProductionParameterService parameterService;
    private BarcodeSceneService barcodeSceneService;
    private WorkOrderExecutionSummaryService summaryService;
    private DomainEventPublisher domainEventPublisher;
    private SceneWorkReportTransactionalService service;

    @BeforeEach
    void setUp() {
        reportRepository = mock(SceneWorkReportRepository.class);
        taskRepository = mock(SceneProductionTaskRepository.class);
        detailRepository = mock(SceneDispatchDetailRepository.class);
        dataScopeService = mock(SceneDataScopeService.class);
        parameterService = mock(SceneProductionParameterService.class);
        barcodeSceneService = mock(BarcodeSceneService.class);
        summaryService = mock(WorkOrderExecutionSummaryService.class);
        domainEventPublisher = mock(DomainEventPublisher.class);
        service = new SceneWorkReportTransactionalService(
                reportRepository, taskRepository, detailRepository,
                dataScopeService, parameterService, barcodeSceneService,
                summaryService, domainEventPublisher);

        LoginUser user = new LoginUser();
        user.setUserId(88L);
        SecurityContextHolder.set("mq-report-test-token", user);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clear();
    }

    @Test
    @DisplayName("现场报工提交成功后通过 publishAfterCommit 发布冻结格式的 ReportApprovedEvent")
    void submitPublishesReportApprovedEventAfterCommit() {
        SceneWorkReportSubmitReqVO reqVO = new SceneWorkReportSubmitReqVO();
        reqVO.setRequestNo("REQ-MQ-001");
        reqVO.setDispatchDetailId(10L);
        reqVO.setInputQuantity(100);
        reqVO.setGoodQuantity(96);
        reqVO.setDefectQuantity(4);
        reqVO.setReworkQuantity(1);
        reqVO.setReportTime(LocalDateTime.of(2026, 11, 29, 18, 30, 0));

        SceneDispatchDetailEntity detail = new SceneDispatchDetailEntity();
        detail.setId(10L);
        detail.setTaskId(20L);
        detail.setProcessId(30L);
        detail.setDetailStatus(1);
        detail.setPaused(false);
        detail.setGoodQuantity(0);
        detail.setDefectQuantity(0);

        SceneProductionTaskEntity task = new SceneProductionTaskEntity();
        task.setId(20L);
        task.setWorkOrderId(40L);
        task.setProductId(50L);
        task.setWorkshopId(60L);
        task.setLineId(70L);
        task.setPlanQuantity(500);
        task.setInputQuantity(0);
        task.setGoodQuantity(0);
        task.setDefectQuantity(0);
        task.setReworkQuantity(0);
        task.setTaskStatus(3);

        SceneProductionParameterRespVO paramResp = new SceneProductionParameterRespVO();
        paramResp.setParamValue("0");

        when(reportRepository.findByRequestNoAndDeletedFalse("REQ-MQ-001")).thenReturn(Optional.empty());
        when(detailRepository.findByIdAndDeletedFalse(10L)).thenReturn(Optional.of(detail));
        when(taskRepository.findByIdAndDeletedFalseForUpdate(20L)).thenReturn(Optional.of(task));
        when(reportRepository.findByTaskIdAndDeletedFalse(20L)).thenReturn(List.of());
        when(parameterService.getEffectiveParameter(any())).thenReturn(paramResp);
        when(reportRepository.saveAndFlush(any(SceneWorkReportEntity.class))).thenAnswer(inv -> {
            SceneWorkReportEntity e = inv.getArgument(0);
            e.setId(999L);
            return e;
        });

        Long reportId = service.submit(reqVO, 1);
        assertThat(reportId).isEqualTo(999L);

        ArgumentCaptor<ReportApprovedEvent> captor = ArgumentCaptor.forClass(ReportApprovedEvent.class);
        verify(domainEventPublisher).publishAfterCommit(captor.capture());
        verify(summaryService).adjustReportedQuantities(40L, 100, 4, 1);

        ReportApprovedEvent event = captor.getValue();
        assertThat(event.getSourceReportId()).isEqualTo(999L);
        assertThat(event.getOperatorId()).isEqualTo(88L);
        assertThat(event.getEmployeeId()).isEqualTo(88L);
        assertThat(event.getWorkOrderId()).isEqualTo(40L);
        assertThat(event.getTaskId()).isEqualTo(20L);
        assertThat(event.getDispatchDetailId()).isEqualTo(10L);
        assertThat(event.getProcessId()).isEqualTo(30L);
        assertThat(event.getProductId()).isEqualTo(50L);
        assertThat(event.getWorkshopId()).isEqualTo(60L);
        assertThat(event.getLineId()).isEqualTo(70L);
        assertThat(event.getQualifiedQuantity()).isEqualByComparingTo("96");
        assertThat(event.getDefectQuantity()).isEqualByComparingTo("4");
        assertThat(event.getWorkDate()).isEqualTo(reqVO.getReportTime().toLocalDate());
    }
}
