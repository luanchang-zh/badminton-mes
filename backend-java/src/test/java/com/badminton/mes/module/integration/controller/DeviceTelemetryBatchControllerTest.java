package com.badminton.mes.module.integration.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.badminton.mes.common.core.CommonResult;
import com.badminton.mes.common.exception.ServiceException;
import com.badminton.mes.module.integration.controller.vo.DeviceBatchParseRespVO;
import com.badminton.mes.module.integration.controller.vo.IntegrationWriteResultRespVO;
import com.badminton.mes.module.integration.service.DeviceCountWriteCommandService;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DeviceTelemetryBatchControllerTest {

    private DeviceCountWriteCommandService commandService;
    private DeviceTelemetryBatchController controller;

    @BeforeEach
    void setUp() {
        commandService = mock(DeviceCountWriteCommandService.class);
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        controller = new DeviceTelemetryBatchController(commandService, validator);
    }

    @Test
    @DisplayName("Fastjson2 批量报文支持包装对象解析并区分成功与校验失败行")
    void ingestBatchRawParsesWrappedRecordsAndTracksErrors() {
        IntegrationWriteResultRespVO okResult = new IntegrationWriteResultRespVO();
        okResult.setLogId(101L);
        okResult.setStatus("SUCCESS");
        okResult.setBusinessNo("DC-001");
        when(commandService.writeDeviceCount(any(), anyString())).thenReturn(okResult);

        String rawJson = """
                {
                  "records": [
                    {
                      "sourceSystem": "PLC_LINE1",
                      "externalKey": "KEY-001",
                      "equipmentCode": "EQ-001",
                      "dispatchNo": "DISP-001",
                      "processCode": "PROC-01",
                      "collectTime": "2026-11-29 17:20:00",
                      "countValue": 120
                    },
                    {
                      "sourceSystem": "PLC_LINE1",
                      "externalKey": "KEY-BAD",
                      "equipmentCode": "",
                      "dispatchNo": "DISP-001",
                      "processCode": "PROC-01",
                      "collectTime": "2026-11-29 17:21:00",
                      "countValue": 130
                    }
                  ]
                }
                """;

        CommonResult<DeviceBatchParseRespVO> resp = controller.ingestBatchRaw(rawJson);
        assertThat(resp.getCode()).isEqualTo("00000");
        DeviceBatchParseRespVO data = resp.getData();
        assertThat(data.getTotalCount()).isEqualTo(2);
        assertThat(data.getSuccessCount()).isEqualTo(1);
        assertThat(data.getFailedCount()).isEqualTo(1);
        assertThat(data.getErrors()).hasSize(1);
        assertThat(data.getErrors().get(0).getExternalKey()).isEqualTo("KEY-BAD");
        verify(commandService, times(1)).writeDeviceCount(any(), anyString());
    }

    @Test
    @DisplayName("Fastjson2 批量报文支持直接 JSON 数组输入")
    void ingestBatchRawSupportsDirectArray() {
        IntegrationWriteResultRespVO okResult = new IntegrationWriteResultRespVO();
        okResult.setStatus("DUPLICATE");
        when(commandService.writeDeviceCount(any(), anyString())).thenReturn(okResult);

        String arrayJson = """
                [
                  {
                    "sourceSystem": "PLC_LINE2",
                    "externalKey": "KEY-002",
                    "equipmentCode": "EQ-002",
                    "dispatchNo": "DISP-002",
                    "processCode": "PROC-02",
                    "collectTime": "2026-11-29 17:25:00",
                    "countValue": 300
                  }
                ]
                """;

        CommonResult<DeviceBatchParseRespVO> resp = controller.ingestBatchRaw(arrayJson);
        assertThat(resp.getData().getTotalCount()).isEqualTo(1);
        assertThat(resp.getData().getSuccessCount()).isEqualTo(1);
        assertThat(resp.getData().getFailedCount()).isEqualTo(0);
    }

    @Test
    @DisplayName("非法 JSON 报文抛出参数异常")
    void ingestBatchRawRejectsInvalidJson() {
        assertThatThrownBy(() -> controller.ingestBatchRaw("{invalid json"))
                .isInstanceOf(ServiceException.class);
    }
}
