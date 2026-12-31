package com.demo.cicd.worker.config;

import com.demo.cicd.core.queue.QueueConstants;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.HashMap;
import java.util.Map;

/**
 * 队列/交换机/死信/延迟声明。
 */
@Configuration
public class RabbitConfig {

    @Bean
    public DirectExchange cicdExchange() {
        return new DirectExchange(QueueConstants.EXCHANGE, true, false);
    }

    @Bean
    public Queue executionQueue() {
        return QueueBuilder.durable("cicd.execution.queue")
                .withArgument("x-dead-letter-exchange", QueueConstants.EXCHANGE)
                .withArgument("x-dead-letter-routing-key", "cicd.dead")
                .build();
    }

    @Bean
    public Queue resumeQueue() {
        return QueueBuilder.durable("cicd.resume.queue").build();
    }

    @Bean
    public Queue retryQueue() {
        Map<String, Object> args = new HashMap<>();
        args.put("x-message-ttl", 30000);
        args.put("x-dead-letter-exchange", QueueConstants.EXCHANGE);
        args.put("x-dead-letter-routing-key", QueueConstants.ROUTING_EXECUTION);
        return QueueBuilder.durable("cicd.retry.queue").withArguments(args).build();
    }

    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable("cicd.dead.queue").build();
    }

    @Bean
    public Queue logQueue() {
        // 实时日志队列：带 TTL + 长度上限，防止 api 掉线时无限堆积
        Map<String, Object> args = new HashMap<>();
        args.put("x-message-ttl", 60000);
        args.put("x-max-length", 50000);
        return QueueBuilder.durable("cicd.log.queue").withArguments(args).build();
    }

    @Bean
    public Queue opsCmdQueue() {
        return QueueBuilder.durable("service.ops.cmd.queue").build();
    }

    @Bean
    public Queue logCmdQueue() {
        return QueueBuilder.durable("service.log.cmd.queue").build();
    }

    @Bean
    public Queue logDataQueue() {
        return QueueBuilder.durable("service.log.data.queue").build();
    }

    @Bean
    public Binding executionBinding(Queue executionQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(executionQueue).to(cicdExchange).with(QueueConstants.ROUTING_EXECUTION);
    }

    @Bean
    public Binding resumeBinding(Queue resumeQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(resumeQueue).to(cicdExchange).with(QueueConstants.ROUTING_RESUME);
    }

    @Bean
    public Binding retryBinding(Queue retryQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(retryQueue).to(cicdExchange).with(QueueConstants.ROUTING_RETRY);
    }

    @Bean
    public Binding deadBinding(Queue deadLetterQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(deadLetterQueue).to(cicdExchange).with("cicd.dead");
    }

    @Bean
    public Binding logBinding(Queue logQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(logQueue).to(cicdExchange).with(QueueConstants.ROUTING_LOG);
    }

    @Bean
    public Binding opsCmdBinding(Queue opsCmdQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(opsCmdQueue).to(cicdExchange).with(QueueConstants.ROUTING_OPS_CMD);
    }

    @Bean
    public Binding logCmdBinding(Queue logCmdQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(logCmdQueue).to(cicdExchange).with(QueueConstants.ROUTING_LOG_CMD);
    }

    @Bean
    public Binding logDataBinding(Queue logDataQueue, DirectExchange cicdExchange) {
        return BindingBuilder.bind(logDataQueue).to(cicdExchange).with(QueueConstants.ROUTING_LOG_DATA);
    }
}
