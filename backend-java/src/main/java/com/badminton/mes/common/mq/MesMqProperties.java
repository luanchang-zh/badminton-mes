package com.badminton.mes.common.mq;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * RabbitMQ 异步事件开关与重试配置属性。
 */
@Data
@Component
@ConfigurationProperties(prefix = "mes.mq")
public class MesMqProperties {

    /** 默认关闭，确保未启动 RabbitMQ 时全部单测与单机环境无阻塞通过。 */
    private boolean enabled = false;

    /** 消费者最大重试次数（含首次投递）。 */
    private int retryMaxAttempts = 3;

    /** 重试初始退避间隔（毫秒）。 */
    private long retryInitialIntervalMs = 1000L;
}
