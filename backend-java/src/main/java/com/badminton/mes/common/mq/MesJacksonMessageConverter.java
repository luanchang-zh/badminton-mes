package com.badminton.mes.common.mq;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.amqp.support.converter.MessageConverter;
import tools.jackson.databind.ObjectMapper;

/**
 * 基于 Spring Boot 4 默认 Jackson 3 ({@code tools.jackson.databind.ObjectMapper}) 的安全 JSON 转换器。
 *
 * <p>仅允许反序列化 {@code com.badminton.mes.common.mq.*} 契约事件类，避免跨版本 Jackson 冲突与反序列化风险。
 */
public class MesJacksonMessageConverter implements MessageConverter {

    private static final Map<String, Class<?>> ALLOWED_TYPES = Map.of(
            ReportApprovedEvent.class.getName(), ReportApprovedEvent.class,
            CompletionOrderApprovedEvent.class.getName(), CompletionOrderApprovedEvent.class
    );

    private final ObjectMapper objectMapper;

    public MesJacksonMessageConverter(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public Message toMessage(Object object, MessageProperties messageProperties) throws MessageConversionException {
        try {
            byte[] bytes = objectMapper.writeValueAsBytes(object);
            messageProperties.setContentType(MessageProperties.CONTENT_TYPE_JSON);
            messageProperties.setContentEncoding(StandardCharsets.UTF_8.name());
            messageProperties.setContentLength(bytes.length);
            if (object != null) {
                messageProperties.setHeader("__TypeId__", object.getClass().getName());
            }
            return new Message(bytes, messageProperties);
        } catch (Exception ex) {
            throw new MessageConversionException("MQ 消息序列化失败", ex);
        }
    }

    @Override
    public Object fromMessage(Message message) throws MessageConversionException {
        try {
            String typeId = message.getMessageProperties().getHeader("__TypeId__");
            Class<?> targetClass = typeId == null ? Map.class : ALLOWED_TYPES.get(typeId);
            if (targetClass == null) {
                throw new MessageConversionException("未授权的 MQ 事件类型: " + typeId);
            }
            return objectMapper.readValue(message.getBody(), targetClass);
        } catch (MessageConversionException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new MessageConversionException("MQ 消息反序列化失败", ex);
        }
    }
}
