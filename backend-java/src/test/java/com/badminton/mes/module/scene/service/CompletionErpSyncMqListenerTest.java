package com.badminton.mes.module.scene.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import com.badminton.mes.common.exception.ServiceException;
import com.badminton.mes.common.mq.CompletionOrderApprovedEvent;
import com.badminton.mes.common.mq.DomainEventPublisher;
import com.badminton.mes.common.mq.MesMqProperties;
import com.badminton.mes.common.security.LoginUser;
import com.badminton.mes.common.security.SecurityContextHolder;
import com.badminton.mes.module.integration.service.CompletionOrderPublishService;
import com.badminton.mes.module.production.service.WorkOrderExecutionSummaryService;
import com.badminton.mes.module.scene.constants.SceneErrorCodeConstants;
import com.badminton.mes.module.scene.controller.vo.SceneCompletionAuditReqVO;
import com.badminton.mes.module.scene.dal.entity.SceneCompletionOrderEntity;
import com.badminton.mes.module.scene.dal.entity.SceneProductionTaskEntity;
import com.badminton.mes.module.scene.dal.repository.SceneCompletionOrderRepository;
import com.badminton.mes.module.scene.dal.repository.SceneCompletionSyncRecordRepository;
import com.badminton.mes.module.scene.dal.repository.SceneProductionTaskRepository;
import com.badminton.mes.module.scene.service.impl.SceneCompletionOrderServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CompletionErpSyncMqListenerTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clear();
    }

    @Test
    @DisplayName("完工单审核通过且启用 MQ 时，afterCommit 发布 CompletionOrderApprovedEvent")
    void auditPublishesCompletionEventWhenMqEnabled() {
        SceneCompletionOrderRepository orderRepo = mock(SceneCompletionOrderRepository.class);
        SceneCompletionSyncRecordRepository syncRepo = mock(SceneCompletionSyncRecordRepository.class);
        SceneProductionTaskRepository taskRepo = mock(SceneProductionTaskRepository.class);
        SceneDataScopeService scopeSvc = mock(SceneDataScopeService.class);
        CompletionSyncClient syncClient = mock(CompletionSyncClient.class);
        CompletionSyncResultService resultSvc = mock(CompletionSyncResultService.class);
        WorkOrderExecutionSummaryService summarySvc = mock(WorkOrderExecutionSummaryService.class);
        CompletionOrderPublishService publishSvc = mock(CompletionOrderPublishService.class);
        DomainEventPublisher publisher = mock(DomainEventPublisher.class);
        MesMqProperties props = new MesMqProperties();
        props.setEnabled(true);

        SceneCompletionOrderServiceImpl service = new SceneCompletionOrderServiceImpl(
                orderRepo, syncRepo, taskRepo, scopeSvc, syncClient, resultSvc,
                summarySvc, publishSvc, publisher, props);

        SceneCompletionOrderEntity order = new SceneCompletionOrderEntity();
        order.setId(77L);
        order.setFinishNo("WG-20261129-01");
        order.setTaskId(10L);
        order.setWorkOrderId(20L);
        order.setProductId(30L);
        order.setBatchNo("B01");
        order.setFinishQuantity(100);
        order.setGoodQuantity(98);
        order.setDefectQuantity(2);
        order.setFinishStatus(1);

        SceneProductionTaskEntity task = new SceneProductionTaskEntity();
        task.setId(10L);
        task.setPlanQuantity(200);
        task.setFinishQuantity(0);

        when(orderRepo.findByIdAndDeletedFalseForUpdate(77L)).thenReturn(Optional.of(order));
        when(taskRepo.findByIdAndDeletedFalseForUpdate(10L)).thenReturn(Optional.of(task));

        LoginUser user = new LoginUser();
        user.setUserId(66L);
        SecurityContextHolder.set("completion-mq-test", user);

        SceneCompletionAuditReqVO reqVO = new SceneCompletionAuditReqVO();
        reqVO.setApproved(true);
        reqVO.setRemark("OK");

        service.audit(77L, reqVO);

        ArgumentCaptor<CompletionOrderApprovedEvent> captor =
                ArgumentCaptor.forClass(CompletionOrderApprovedEvent.class);
        verify(publisher).publishAfterCommit(captor.capture());
        assertThat(captor.getValue().getCompletionOrderId()).isEqualTo(77L);
        assertThat(captor.getValue().getIdempotencyKey()).isEqualTo("FINISH:WG-20261129-01:ERP");
        verify(publishSvc).publishApproved(any());
    }

    @Test
    @DisplayName("CompletionErpSyncMqListener 调用 syncFromMq 并在失败时上抛异常以触发重试与 DLQ")
    void listenerCallsSyncFromMqAndPropagatesFailure() {
        SceneCompletionOrderService orderService = mock(SceneCompletionOrderService.class);
        CompletionErpSyncMqListener listener = new CompletionErpSyncMqListener(orderService);

        CompletionOrderApprovedEvent event = CompletionOrderApprovedEvent.create(66L);
        event.setCompletionOrderId(77L);
        event.setFinishNo("WG-01");

        listener.onCompletionApproved(event);
        verify(orderService).syncFromMq(77L);

        doThrow(new ServiceException(SceneErrorCodeConstants.COMPLETION_SYNC_FAILED))
                .when(orderService).syncFromMq(77L);
        assertThatThrownBy(() -> listener.onCompletionApproved(event))
                .isInstanceOf(ServiceException.class);
    }
}
