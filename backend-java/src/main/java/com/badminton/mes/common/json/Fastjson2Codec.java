package com.badminton.mes.common.json;

import java.util.List;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONPath;
import com.alibaba.fastjson2.JSONWriter;
import org.apache.commons.lang3.StringUtils;

/**
 * Fastjson2 高性能序列化与报文解析工具。
 *
 * <p>与默认 Jackson 3（负责标准 REST API DTO 契约）双轨分工：本工具专职处理
 * 实时数据大屏高频 WebSocket 推送序列化与外部设备批量原始 JSON 报文解析。
 */
public final class Fastjson2Codec {

    private static final String DEFAULT_DATE_FORMAT = "yyyy-MM-dd HH:mm:ss";

    private Fastjson2Codec() {
    }

    /**
     * 将对象序列化为 JSON 字符串（统一 {@code yyyy-MM-dd HH:mm:ss} 日期格式）。
     *
     * @param value 待序列化对象
     * @return JSON 字符串；入参为 null 时返回 {@code "null"}
     */
    public static String toJsonString(Object value) {
        return JSON.toJSONString(value, DEFAULT_DATE_FORMAT, JSONWriter.Feature.WriteMapNullValue);
    }

    /**
     * 将 JSON 字符串反序列化为指定类型对象。
     *
     * @param json JSON 字符串
     * @param type 目标类
     * @param <T>  目标类型
     * @return 解析结果；空串返回 null
     */
    public static <T> T parseObject(String json, Class<T> type) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        return JSON.parseObject(json, type);
    }

    /**
     * 将 JSON 数组字符串反序列化为指定元素列表。
     *
     * @param json        JSON 数组字符串
     * @param elementType 元素类型
     * @param <T>         元素泛型
     * @return 解析后的不可空列表
     */
    public static <T> List<T> parseArray(String json, Class<T> elementType) {
        if (StringUtils.isBlank(json)) {
            return List.of();
        }
        List<T> parsed = JSON.parseArray(json, elementType);
        return parsed == null ? List.of() : parsed;
    }

    /**
     * 解析原始文本为 JSONObject 或 JSONArray。
     *
     * @param json 原始 JSON 文本
     * @return 解析后的 JSON 树节点
     */
    public static Object parseTree(String json) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        return JSON.parse(json);
    }

    /**
     * 基于 JSONPath 从原始报文中提取节点或列表。
     *
     * @param json     原始 JSON 文本
     * @param jsonPath JSONPath 表达式（如 {@code $.records}）
     * @return 命中的值，未命中或入参为空返回 null
     */
    public static Object extractPath(String json, String jsonPath) {
        if (StringUtils.isBlank(json) || StringUtils.isBlank(jsonPath)) {
            return null;
        }
        return JSONPath.eval(JSON.parse(json), jsonPath);
    }

    /**
     * 将已解析的节点（JSONArray / JSONObject）安全转为 JSONArray。
     *
     * @param node 节点对象
     * @return JSONArray，若非数组节点返回 null
     */
    public static JSONArray asJsonArray(Object node) {
        if (node instanceof JSONArray array) {
            return array;
        }
        return null;
    }

    /**
     * 判断文本是否为合法的 JSON 对象或数组。
     *
     * @param json 待校验文本
     * @return true 合法 JSON
     */
    public static boolean isValidJson(String json) {
        if (StringUtils.isBlank(json)) {
            return false;
        }
        try {
            Object parsed = JSON.parse(json);
            return parsed instanceof JSONObject || parsed instanceof JSONArray;
        } catch (JSONException ex) {
            return false;
        }
    }
}
