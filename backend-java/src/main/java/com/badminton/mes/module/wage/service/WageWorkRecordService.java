package com.badminton.mes.module.wage.service;

import com.badminton.mes.common.core.PageResult;
import com.badminton.mes.module.wage.controller.vo.WageWorkRecordImportReqVO;
import com.badminton.mes.module.wage.controller.vo.WageWorkRecordImportRespVO;
import com.badminton.mes.module.wage.controller.vo.WageWorkRecordPageReqVO;
import com.badminton.mes.module.wage.controller.vo.WageWorkRecordRespVO;

/** 已审核报工计件快照服务。 */
public interface WageWorkRecordService {
    /** 幂等导入已审核报工（从当前登录会话获取操作人）。 */
    WageWorkRecordImportRespVO importRecords(WageWorkRecordImportReqVO reqVO);

    /** 幂等导入已审核报工（供 MQ 消费端显式传入操作人，不依赖 ThreadLocal）。 */
    WageWorkRecordImportRespVO importRecords(WageWorkRecordImportReqVO reqVO, Long operatorId);
    /** 分页查询计件报工快照。 */
    PageResult<WageWorkRecordRespVO> getRecordPage(WageWorkRecordPageReqVO reqVO);
}
