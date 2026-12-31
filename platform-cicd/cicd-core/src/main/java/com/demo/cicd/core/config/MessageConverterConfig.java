package com.demo.cicd.core.config;

import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MQ 消息体统一使用 JSON（api 与 worker 共用）。
 *
 * <p>默认的 SimpleMessageConverter 会把消息体写成 Java 序列化字节，消费者侧需要放行
 * 反序列化白名单，跨模块升级也容易炸；这里统一换成 Jackson，两侧都按 JSON 收发。</p>
 */
@Configuration
public class MessageConverterConfig {

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
