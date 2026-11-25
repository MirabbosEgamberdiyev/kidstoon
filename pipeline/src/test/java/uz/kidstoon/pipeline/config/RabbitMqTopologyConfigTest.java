package uz.kidstoon.pipeline.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import uz.kidstoon.common.messaging.PipelineQueues;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RabbitMqTopologyConfigTest {

    @Test
    @DisplayName("P1-20: Listener container factories apply configurer settings and enforce prefetch=1 for heavy stages")
    @SuppressWarnings("unchecked")
    void shouldApplyConfigurerAndEnforcePrefetchOneOnHeavyFactory() {
        RabbitMqTopologyConfig config = new RabbitMqTopologyConfig();
        ObjectProvider<SimpleRabbitListenerContainerFactoryConfigurer> provider = mock(ObjectProvider.class);
        SimpleRabbitListenerContainerFactoryConfigurer configurer = mock(SimpleRabbitListenerContainerFactoryConfigurer.class);
        ConnectionFactory cf = mock(ConnectionFactory.class);
        when(provider.getIfAvailable()).thenReturn(configurer);

        Jackson2JsonMessageConverter converter = new Jackson2JsonMessageConverter();

        SimpleRabbitListenerContainerFactory standard = config.rabbitListenerContainerFactory(provider, cf, converter);
        verify(configurer).configure(standard, cf);
        assertThat(standard).isNotNull();

        SimpleRabbitListenerContainerFactory heavy = config.heavyStageRabbitListenerContainerFactory(provider, cf, converter);
        verify(configurer).configure(heavy, cf);
        assertThat(heavy).extracting("prefetchCount").isEqualTo(1);
        assertThat(heavy).extracting("acknowledgeMode").isEqualTo(AcknowledgeMode.MANUAL);
    }

    @Test
    @DisplayName("P0-9: Retry queues must dead-letter back into primary pipeline exchange")
    void shouldConfigureRetryQueuesWithPrimaryDeadLetterExchange() {
        RabbitMqTopologyConfig config = new RabbitMqTopologyConfig();
        Queue scriptRetry = config.scriptRetryQueue();
        assertThat(scriptRetry.getName()).isEqualTo(PipelineQueues.QUEUE_SCRIPT_RETRY);
        assertThat(scriptRetry.getArguments())
                .containsEntry("x-dead-letter-exchange", PipelineQueues.PIPELINE_EXCHANGE)
                .containsEntry("x-dead-letter-routing-key", PipelineQueues.RK_SCRIPT);
    }
}
