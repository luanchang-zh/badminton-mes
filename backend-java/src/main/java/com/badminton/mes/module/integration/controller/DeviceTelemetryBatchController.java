package com.badminton.mes.module.integration.controller;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.badminton.mes.common.core.CommonResult;
import com.badminton.mes.common.core.GlobalErrorCodeConstants;
import com.badminton.mes.common.exception.ServiceException;
import com.badminton.mes.common.json.Fastjson2Codec;
import com.badminton.mes.common.security.RequiresRoles;
import com.badminton.mes.common.security.RoleCodeConstants;
import com.badminton.mes.module.integration.controller.vo.DeviceBatchParseRespVO;
import com.badminton.mes.module.integration.controller.vo.DeviceBatchParseRespVO.ItemError;
import com.badminton.mes.module.integration.controller.vo.DeviceCountWriteReqVO;
import com.badminton.mes.module.integration.controller.vo.IntegrationWriteResultRespVO;
import com.badminton.mes.module.integration.service.DeviceCountWriteCommandService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.apache.commons.lang3.StringUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 设备批量原始报文接入控制器（基于 Fastjson2 高性能解析）。
 */
@RestController
@RequestMapping("/api/integration/device_counts")
@RequiresRoles({RoleCodeConstants.ADMIN, RoleCodeConstants.PMC})
public class DeviceTelemetryBatchController {

    private static final int MAX_BATCH_SIZE = 500;
    private static final String FAILED_STATUS = "FAILED";

    private final DeviceCountWriteCommandService deviceCountWriteCommandService;
    private final Validator validator;

    public DeviceTelemetryBatchController(DeviceCountWriteCommandService deviceCountWriteCommandService,
                                          Validator validator) {
        this.deviceCountWriteCommandService = deviceCountWriteCommandService;
        this.validator = validator;
    }

    /**
     * 批量解析并幂等写入设备累计计数原始报文。
     *
     * <p>支持直接提交 JSON 数组 {@code [...]} 或包装对象 {@code {"records": [...]}}。
     *
     * @param rawPayload 原始 JSON 请求体
     * @return 批量处理结果汇总
     */
    @PostMapping("/batch_raw")
    public CommonResult<DeviceBatchParseRespVO> ingestBatchRaw(@RequestBody String rawPayload) {
        if (StringUtils.isBlank(rawPayload)) {
            throw new ServiceException(GlobalErrorCodeConstants.PARAM_ERROR, "批量设备报文不能为空");
        }
        JSONArray records = extractRecords(rawPayload);
        if (records == null || records.isEmpty()) {
            throw new ServiceException(GlobalErrorCodeConstants.PARAM_ERROR, "未在报文中解析到设备计数记录");
        }
        if (records.size() > MAX_BATCH_SIZE) {
            throw new ServiceException(GlobalErrorCodeConstants.PARAM_ERROR,
                    "单批设备报文数量不能超过 " + MAX_BATCH_SIZE + " 条");
        }

        List<IntegrationWriteResultRespVO> results = new ArrayList<>(records.size());
        List<ItemError> errors = new ArrayList<>();
        int successCount = 0;

        for (int i = 0; i < records.size(); i++) {
            JSONObject itemObj = records.getJSONObject(i);
            if (itemObj == null) {
                errors.add(new ItemError(i, null, "报文项必须是 JSON 对象"));
                continue;
            }
            String itemSnapshot = itemObj.toJSONString();
            String externalKey = StringUtils.trimToNull(itemObj.getString("externalKey"));
            DeviceCountWriteReqVO reqVO;
            try {
                reqVO = itemObj.to(DeviceCountWriteReqVO.class);
            } catch (RuntimeException ex) {
                errors.add(new ItemError(i, externalKey, "报文字段类型解析失败: " + ex.getMessage()));
                continue;
            }
            Set<ConstraintViolation<DeviceCountWriteReqVO>> violations = validator.validate(reqVO);
            if (!violations.isEmpty()) {
                String msg = violations.stream()
                        .map(ConstraintViolation::getMessage)
                        .sorted()
                        .collect(Collectors.joining("; "));
                errors.add(new ItemError(i, externalKey, msg));
                continue;
            }

            try {
                IntegrationWriteResultRespVO writeResult =
                        deviceCountWriteCommandService.writeDeviceCount(reqVO, itemSnapshot);
                results.add(writeResult);
                if (FAILED_STATUS.equalsIgnoreCase(writeResult.getStatus())) {
                    errors.add(new ItemError(i, reqVO.getExternalKey(), writeResult.getMessage()));
                } else {
                    successCount++;
                }
            } catch (ServiceException ex) {
                errors.add(new ItemError(i, reqVO.getExternalKey(), ex.getMessage()));
            }
        }

        DeviceBatchParseRespVO respVO = new DeviceBatchParseRespVO();
        respVO.setTotalCount(records.size());
        respVO.setSuccessCount(successCount);
        respVO.setFailedCount(records.size() - successCount);
        respVO.setResults(results);
        respVO.setErrors(errors);
        return CommonResult.success(respVO);
    }

    private JSONArray extractRecords(String rawPayload) {
        try {
            Object parsed = Fastjson2Codec.parseTree(rawPayload);
            if (parsed instanceof JSONArray directArray) {
                return directArray;
            }
            if (parsed instanceof JSONObject) {
                Object extracted = Fastjson2Codec.extractPath(rawPayload, "$.records");
                return Fastjson2Codec.asJsonArray(extracted);
            }
            return null;
        } catch (JSONException ex) {
            throw new ServiceException(GlobalErrorCodeConstants.PARAM_ERROR, "设备报文 JSON 格式非法");
        }
    }
}
