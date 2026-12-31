package com.demo.cicd.api.config;

import com.demo.cicd.core.queue.QueueConstants;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * 日志实时推送的 MQ 声明（api 侧消费 cicd.log.queue）。
 * 与 worker 侧 RabbitConfig 声明相同的交换机/队列参数，两边幂等，不冲突。
 */
@Configuration
public class LogRabbitConfig {

    @Bean
    public DirectExchange cicdExchange() {
        return new DirectExchange(QueueConstants.EXCHANGE, true, false);
    }

    @Bean
    public Queue logQueue() {
        Map<String, Object> args = new HashMap<>();
        args.put("x-message-ttl", 60000);
        args.put("x-max-length", 50000);
        return QueueBuilder.durable("cicd.log.queue").withArguments(args).build();
    }

    @Bean
    public Binding logBinding(Queue logQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(logQueue).to(cicdExchange).with(QueueConstants.ROUTING_LOG);
    }

    @Bean
    public Queue serviceLogDataQueue() {
        return QueueBuilder.durable("service.log.data.queue").build();
    }

    @Bean
    public Queue serviceLogCmdQueue() {
        return QueueBuilder.durable("service.log.cmd.queue").build();
    }

    @Bean
    public Binding serviceLogDataBinding(Queue serviceLogDataQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(serviceLogDataQueue).to(cicdExchange).with(QueueConstants.ROUTING_LOG_DATA);
    }

    @Bean
    public Binding serviceLogCmdBinding(Queue serviceLogCmdQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(serviceLogCmdQueue).to(cicdExchange).with(QueueConstants.ROUTING_LOG_CMD);
    }
}
