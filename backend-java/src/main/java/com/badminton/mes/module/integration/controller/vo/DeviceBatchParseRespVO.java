package com.badminton.mes.module.integration.controller.vo;

import java.util.List;

import lombok.Data;

/**
 * 设备批量原始报文解析与幂等写入汇总响应。
 */
@Data
public class DeviceBatchParseRespVO {

    /** 报文总条数。 */
    private int totalCount;

    /** 成功写入（含幂等重复命中）条数。 */
    private int successCount;

    /** 校验或业务处理失败条数。 */
    private int failedCount;

    /** 逐条写入结果明细。 */
    private List<IntegrationWriteResultRespVO> results = List.of();

    /** 失败条目详情。 */
    private List<ItemError> errors = List.of();

    /** 单条报文失败记录。 */
    @Data
    public static class ItemError {
        private int index;
        private String externalKey;
        private String message;

        public ItemError() {
        }

        public ItemError(int index, String externalKey, String message) {
            this.index = index;
            this.externalKey = externalKey;
            this.message = message;
        }
    }
}
