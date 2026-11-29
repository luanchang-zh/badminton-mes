package com.badminton.mes.common.json;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class Fastjson2CodecTest {

    static class SampleDto {
        private String code;
        private LocalDateTime time;

        public String getCode() {
            return code;
        }

        public void setCode(String code) {
            this.code = code;
        }

        public LocalDateTime getTime() {
            return time;
        }

        public void setTime(LocalDateTime time) {
            this.time = time;
        }
    }

    @Test
    @DisplayName("Fastjson2 序列化支持统一日期格式并可反序列化数组与 JSONPath")
    void serializeAndParseWorkCorrectly() {
        SampleDto dto = new SampleDto();
        dto.setCode("EQ-01");
        dto.setTime(LocalDateTime.of(2026, 11, 29, 17, 30, 0));

        String json = Fastjson2Codec.toJsonString(dto);
        assertThat(json).contains("EQ-01").contains("2026-11-29 17:30:00");
        assertThat(Fastjson2Codec.isValidJson(json)).isTrue();
        assertThat(Fastjson2Codec.isValidJson("{bad")).isFalse();

        SampleDto parsed = Fastjson2Codec.parseObject(json, SampleDto.class);
        assertThat(parsed.getCode()).isEqualTo("EQ-01");
        assertThat(parsed.getTime()).isEqualTo(LocalDateTime.of(2026, 11, 29, 17, 30, 0));

        String wrapped = Fastjson2Codec.toJsonString(Map.of("records", List.of(dto)));
        var array = Fastjson2Codec.asJsonArray(Fastjson2Codec.extractPath(wrapped, "$.records"));
        assertThat(array).hasSize(1);

        List<SampleDto> list = Fastjson2Codec.parseArray(array.toJSONString(), SampleDto.class);
        assertThat(list).hasSize(1);
        assertThat(list.get(0).getCode()).isEqualTo("EQ-01");
    }
}
