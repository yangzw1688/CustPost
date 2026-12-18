package com.kaiyun.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.rabbit.listener.MessageListenerContainer;
import org.springframework.amqp.rabbit.listener.RabbitListenerEndpointRegistry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.amqp.RabbitProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.springframework.amqp.rabbit.config.RabbitListenerConfigUtils.RABBIT_LISTENER_ENDPOINT_REGISTRY_BEAN_NAME;

@Configuration
@ConditionalOnProperty(name = "app.case-push.transport", havingValue = "rabbitmq", matchIfMissing = true)
class RabbitCasePushTransport {
    static final String LISTENER_ID = "casePushRabbitListener";
    private static final Logger log = LoggerFactory.getLogger(RabbitCasePushTransport.class);
    private final RabbitTemplate template;
    private final ObjectMapper json;
    private final RabbitProperties properties;
    private final RabbitListenerEndpointRegistry listeners;
    private final String queue;

    RabbitCasePushTransport(RabbitTemplate template, ObjectMapper json, RabbitProperties properties,
            @Qualifier(RABBIT_LISTENER_ENDPOINT_REGISTRY_BEAN_NAME) RabbitListenerEndpointRegistry listeners,
            @Value("${app.case-push.rabbit-queue:custpost.case-push}") String queue) {
        this.template = template;
        this.json = json;
        this.properties = properties;
        this.listeners = listeners;
        this.queue = queue;
    }

    /** 以 Spring AMQP 的标准 Bean 名称提供赔案监听器使用的注册表。 */
    @Bean(RABBIT_LISTENER_ENDPOINT_REGISTRY_BEAN_NAME)
    static RabbitListenerEndpointRegistry rabbitListenerEndpointRegistry() {
        return new RabbitListenerEndpointRegistry();
    }

    /** 声明用于唤醒赔案任务的持久化 RabbitMQ 队列。 */
    @Bean
    Queue casePushRabbitQueue() {
        return new Queue(queue, true);
    }

    /** 检查 Broker 地址、登录凭据及业务队列名称是否齐备。 */
    boolean isConfigured() {
        return StringUtils.hasText(properties.getHost()) && StringUtils.hasText(properties.getUsername())
                && StringUtils.hasText(properties.getPassword()) && StringUtils.hasText(queue);
    }

    /** 查找赔案监听器并在尚未运行时启动，供工作器延迟消费使用。 */
    void startListener() {
        MessageListenerContainer listener = listeners.getListenerContainer(LISTENER_ID);
        if (listener != null && !listener.isRunning()) {
            listener.start();
            log.info("RabbitMQ 消费监听已启动 queue={}", queue);
        }
    }

    /** 向队列发布持久化的任务唤醒消息，校验路由及 Broker 发布确认后返回结果。 */
    boolean publish(long caseId, String taskId) {
        CorrelationData correlation = new CorrelationData(UUID.randomUUID().toString());
        try {
            Message message = MessageBuilder.withBody(json.writeValueAsBytes(new CasePushMessage(taskId, Long.toString(caseId))))
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                    .setMessageId(taskId)
                    .build();
            template.send("", queue, message, correlation);
            boolean confirmed = correlation.getFuture().get(5, TimeUnit.SECONDS).isAck();
            if (correlation.getReturnedMessage() != null) {
                log.warn("赔案任务未路由到队列 taskId={} queue={}", taskId, queue);
                return false;
            }
            if (confirmed) {
                log.info("RabbitMQ 消息发布已确认 taskId={} caseId={} queue={}", taskId, caseId, queue);
            } else {
                log.warn("RabbitMQ 拒绝赔案任务发布 taskId={}", taskId);
            }
            return confirmed;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } catch (Exception error) {
            log.warn("赔案任务发布未确认 taskId={} type={}", taskId, error.getClass().getSimpleName());
        }
        return false;
    }
}
