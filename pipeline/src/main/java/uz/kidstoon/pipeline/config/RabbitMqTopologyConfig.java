package uz.kidstoon.pipeline.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import uz.kidstoon.common.messaging.PipelineQueues;
import uz.kidstoon.common.tracing.RabbitMQTraceContextAccessor;

import java.util.Map;

@Slf4j
@Configuration
public class RabbitMqTopologyConfig {

    public static final String PIPELINE_EXCHANGE = PipelineQueues.PIPELINE_EXCHANGE;
    public static final String PIPELINE_RETRY_EXCHANGE = PipelineQueues.PIPELINE_RETRY_EXCHANGE;
    public static final String PIPELINE_DLX = PipelineQueues.PIPELINE_DLX;

    // Stage Queues
    public static final String QUEUE_SCRIPT = PipelineQueues.QUEUE_SCRIPT;
    public static final String QUEUE_CHARACTERS = PipelineQueues.QUEUE_CHARACTERS;
    public static final String QUEUE_MUSIC = PipelineQueues.QUEUE_MUSIC;
    public static final String QUEUE_IMAGES = PipelineQueues.QUEUE_IMAGES;
    public static final String QUEUE_CLIPS = PipelineQueues.QUEUE_CLIPS;
    public static final String QUEUE_RENDER = PipelineQueues.QUEUE_RENDER;
    public static final String QUEUE_DISTRIBUTION = PipelineQueues.QUEUE_DISTRIBUTION;
    public static final String QUEUE_JOB_STATUS = PipelineQueues.QUEUE_JOB_STATUS;

    // Routing Keys
    public static final String RK_SCRIPT = PipelineQueues.RK_SCRIPT;
    public static final String RK_CHARACTERS = PipelineQueues.RK_CHARACTERS;
    public static final String RK_MUSIC = PipelineQueues.RK_MUSIC;
    public static final String RK_IMAGES = PipelineQueues.RK_IMAGES;
    public static final String RK_CLIPS = PipelineQueues.RK_CLIPS;
    public static final String RK_RENDER = PipelineQueues.RK_RENDER;
    public static final String RK_DISTRIBUTION = PipelineQueues.RK_DISTRIBUTION;
    public static final String RK_JOB_STATUS = PipelineQueues.RK_JOB_STATUS;

    @Bean
    public MessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory, MessageConverter messageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter);
        template.setMandatory(true);
        template.setConfirmCallback((correlationData, ack, cause) -> {
            if (!ack) {
                log.error("RabbitMQ broker NACKed message correlationId={}, cause={}",
                        correlationData != null ? correlationData.getId() : "null", cause);
            }
        });
        template.setReturnsCallback(returned -> log.error(
                "RabbitMQ unroutable message returned: exchange={}, routingKey={}, replyCode={}, replyText={}",
                returned.getExchange(), returned.getRoutingKey(), returned.getReplyCode(), returned.getReplyText()
        ));
        template.setBeforePublishPostProcessors(message -> {
            RabbitMQTraceContextAccessor.injectTraceContext(message.getMessageProperties().getHeaders(), null);
            return message;
        });
        return template;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ObjectProvider<SimpleRabbitListenerContainerFactoryConfigurer> configurerProvider,
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter
    ) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        SimpleRabbitListenerContainerFactoryConfigurer configurer = configurerProvider.getIfAvailable();
        if (configurer != null) {
            configurer.configure(factory, connectionFactory);
        } else {
            factory.setConnectionFactory(connectionFactory);
        }
        factory.setMessageConverter(messageConverter);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setDefaultRequeueRejected(false);
        factory.setAfterReceivePostProcessors(message -> {
            RabbitMQTraceContextAccessor.extractAndSetTraceContext(message.getMessageProperties().getHeaders());
            return message;
        });
        return factory;
    }

    @Bean("heavyStageRabbitListenerContainerFactory")
    public SimpleRabbitListenerContainerFactory heavyStageRabbitListenerContainerFactory(
            ObjectProvider<SimpleRabbitListenerContainerFactoryConfigurer> configurerProvider,
            ConnectionFactory connectionFactory,
            MessageConverter messageConverter
    ) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        SimpleRabbitListenerContainerFactoryConfigurer configurer = configurerProvider.getIfAvailable();
        if (configurer != null) {
            configurer.configure(factory, connectionFactory);
        } else {
            factory.setConnectionFactory(connectionFactory);
        }
        factory.setMessageConverter(messageConverter);
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        factory.setDefaultRequeueRejected(false);
        factory.setPrefetchCount(1);
        factory.setConcurrentConsumers(1);
        factory.setMaxConcurrentConsumers(2);
        factory.setAfterReceivePostProcessors(message -> {
            RabbitMQTraceContextAccessor.extractAndSetTraceContext(message.getMessageProperties().getHeaders());
            return message;
        });
        return factory;
    }

    // Direct Exchanges
    @Bean
    public DirectExchange pipelineExchange() {
        return new DirectExchange(PIPELINE_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange retryExchange() {
        return new DirectExchange(PIPELINE_RETRY_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(PIPELINE_DLX, true, false);
    }

    // Helper to build stage queue with DLX configuration and max priority
    private Queue buildStageQueue(String name, String dlqRoutingKey) {
        return QueueBuilder.durable(name)
                .withArguments(Map.of(
                        "x-dead-letter-exchange", PIPELINE_DLX,
                        "x-dead-letter-routing-key", dlqRoutingKey,
                        "x-max-priority", 10
                ))
                .build();
    }

    private Queue buildRetryQueue(String retryQueueName, String primaryRoutingKey) {
        return QueueBuilder.durable(retryQueueName)
                .withArguments(Map.of(
                        "x-dead-letter-exchange", PIPELINE_EXCHANGE,
                        "x-dead-letter-routing-key", primaryRoutingKey
                ))
                .build();
    }

    private Queue buildDlq(String name) {
        return QueueBuilder.durable(name + ".dlq").build();
    }

    // 1. Script Stage
    @Bean
    public Queue scriptQueue() { return buildStageQueue(QUEUE_SCRIPT, RK_SCRIPT + ".dlq"); }
    @Bean
    public Queue scriptDlq() { return buildDlq(QUEUE_SCRIPT); }
    @Bean
    public Binding scriptBinding() { return BindingBuilder.bind(scriptQueue()).to(pipelineExchange()).with(RK_SCRIPT); }
    @Bean
    public Binding scriptDlqBinding() { return BindingBuilder.bind(scriptDlq()).to(deadLetterExchange()).with(RK_SCRIPT + ".dlq"); }

    // 2. Characters Stage
    @Bean
    public Queue charactersQueue() { return buildStageQueue(QUEUE_CHARACTERS, RK_CHARACTERS + ".dlq"); }
    @Bean
    public Queue charactersDlq() { return buildDlq(QUEUE_CHARACTERS); }
    @Bean
    public Binding charactersBinding() { return BindingBuilder.bind(charactersQueue()).to(pipelineExchange()).with(RK_CHARACTERS); }
    @Bean
    public Binding charactersDlqBinding() { return BindingBuilder.bind(charactersDlq()).to(deadLetterExchange()).with(RK_CHARACTERS + ".dlq"); }

    // 3. Music Stage
    @Bean
    public Queue musicQueue() { return buildStageQueue(QUEUE_MUSIC, RK_MUSIC + ".dlq"); }
    @Bean
    public Queue musicDlq() { return buildDlq(QUEUE_MUSIC); }
    @Bean
    public Binding musicBinding() { return BindingBuilder.bind(musicQueue()).to(pipelineExchange()).with(RK_MUSIC); }
    @Bean
    public Binding musicDlqBinding() { return BindingBuilder.bind(musicDlq()).to(deadLetterExchange()).with(RK_MUSIC + ".dlq"); }

    // 4. Images Stage
    @Bean
    public Queue imagesQueue() { return buildStageQueue(QUEUE_IMAGES, RK_IMAGES + ".dlq"); }
    @Bean
    public Queue imagesDlq() { return buildDlq(QUEUE_IMAGES); }
    @Bean
    public Binding imagesBinding() { return BindingBuilder.bind(imagesQueue()).to(pipelineExchange()).with(RK_IMAGES); }
    @Bean
    public Binding imagesDlqBinding() { return BindingBuilder.bind(imagesDlq()).to(deadLetterExchange()).with(RK_IMAGES + ".dlq"); }

    // 5. Clips Stage
    @Bean
    public Queue clipsQueue() { return buildStageQueue(QUEUE_CLIPS, RK_CLIPS + ".dlq"); }
    @Bean
    public Queue clipsDlq() { return buildDlq(QUEUE_CLIPS); }
    @Bean
    public Binding clipsBinding() { return BindingBuilder.bind(clipsQueue()).to(pipelineExchange()).with(RK_CLIPS); }
    @Bean
    public Binding clipsDlqBinding() { return BindingBuilder.bind(clipsDlq()).to(deadLetterExchange()).with(RK_CLIPS + ".dlq"); }

    // 6. Render Stage
    @Bean
    public Queue renderQueue() { return buildStageQueue(QUEUE_RENDER, RK_RENDER + ".dlq"); }
    @Bean
    public Queue renderDlq() { return buildDlq(QUEUE_RENDER); }
    @Bean
    public Binding renderBinding() { return BindingBuilder.bind(renderQueue()).to(pipelineExchange()).with(RK_RENDER); }
    @Bean
    public Binding renderDlqBinding() { return BindingBuilder.bind(renderDlq()).to(deadLetterExchange()).with(RK_RENDER + ".dlq"); }

    // 7. Distribution Stage
    @Bean
    public Queue distributionQueue() { return buildStageQueue(QUEUE_DISTRIBUTION, RK_DISTRIBUTION + ".dlq"); }
    @Bean
    public Queue distributionDlq() { return buildDlq(QUEUE_DISTRIBUTION); }
    @Bean
    public Binding distributionBinding() { return BindingBuilder.bind(distributionQueue()).to(pipelineExchange()).with(RK_DISTRIBUTION); }
    @Bean
    public Binding distributionDlqBinding() { return BindingBuilder.bind(distributionDlq()).to(deadLetterExchange()).with(RK_DISTRIBUTION + ".dlq"); }

    // 8. Job Status / SSE Progress Events Queue
    @Bean
    public Queue jobStatusQueue() { return QueueBuilder.durable(QUEUE_JOB_STATUS).build(); }
    @Bean
    public Binding jobStatusBinding() { return BindingBuilder.bind(jobStatusQueue()).to(pipelineExchange()).with(RK_JOB_STATUS); }

    // 9. Delayed TTL Retry Queues (expiration triggers dead-letter back into primary exchange)
    @Bean public Queue scriptRetryQueue() { return buildRetryQueue(PipelineQueues.QUEUE_SCRIPT_RETRY, RK_SCRIPT); }
    @Bean public Binding scriptRetryBinding() { return BindingBuilder.bind(scriptRetryQueue()).to(retryExchange()).with(PipelineQueues.RK_SCRIPT_RETRY); }

    @Bean public Queue charactersRetryQueue() { return buildRetryQueue(PipelineQueues.QUEUE_CHARACTERS_RETRY, RK_CHARACTERS); }
    @Bean public Binding charactersRetryBinding() { return BindingBuilder.bind(charactersRetryQueue()).to(retryExchange()).with(PipelineQueues.RK_CHARACTERS_RETRY); }

    @Bean public Queue musicRetryQueue() { return buildRetryQueue(PipelineQueues.QUEUE_MUSIC_RETRY, RK_MUSIC); }
    @Bean public Binding musicRetryBinding() { return BindingBuilder.bind(musicRetryQueue()).to(retryExchange()).with(PipelineQueues.RK_MUSIC_RETRY); }

    @Bean public Queue imagesRetryQueue() { return buildRetryQueue(PipelineQueues.QUEUE_IMAGES_RETRY, RK_IMAGES); }
    @Bean public Binding imagesRetryBinding() { return BindingBuilder.bind(imagesRetryQueue()).to(retryExchange()).with(PipelineQueues.RK_IMAGES_RETRY); }

    @Bean public Queue clipsRetryQueue() { return buildRetryQueue(PipelineQueues.QUEUE_CLIPS_RETRY, RK_CLIPS); }
    @Bean public Binding clipsRetryBinding() { return BindingBuilder.bind(clipsRetryQueue()).to(retryExchange()).with(PipelineQueues.RK_CLIPS_RETRY); }

    @Bean public Queue renderRetryQueue() { return buildRetryQueue(PipelineQueues.QUEUE_RENDER_RETRY, RK_RENDER); }
    @Bean public Binding renderRetryBinding() { return BindingBuilder.bind(renderRetryQueue()).to(retryExchange()).with(PipelineQueues.RK_RENDER_RETRY); }

    @Bean public Queue distributionRetryQueue() { return buildRetryQueue(PipelineQueues.QUEUE_DISTRIBUTION_RETRY, RK_DISTRIBUTION); }
    @Bean public Binding distributionRetryBinding() { return BindingBuilder.bind(distributionRetryQueue()).to(retryExchange()).with(PipelineQueues.RK_DISTRIBUTION_RETRY); }
}
