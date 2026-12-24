package ivan.tradebrim.portfolio.config;

import ivan.tradebrim.portfolio.config.properties.KafkaProperties;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
@EnableConfigurationProperties(KafkaProperties.class)
@RequiredArgsConstructor
public class KafkaErrorHandlerConfig {
    private final KafkaProperties properties;

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
        KafkaTemplate<?, ?> kafkaTemplate) {

        var recoverer = new DeadLetterPublishingRecoverer(
            kafkaTemplate,
            (record, exception) -> new TopicPartition(
                record.topic() + properties.errorHandling().dltTopicPostfix(),
                record.partition()
            )
        );

        recoverer.setFailIfSendResultIsError(true);

        return new DefaultErrorHandler(
            recoverer,
            new FixedBackOff(
                properties.errorHandling().backoff().intervalMs(),
                properties.errorHandling().backoff().maxAttempts()
            )
        );
    }
}
