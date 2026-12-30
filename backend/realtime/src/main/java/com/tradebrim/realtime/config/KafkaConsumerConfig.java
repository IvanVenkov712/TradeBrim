package com.tradebrim.realtime.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.kafka.annotation.KafkaListenerConfigurer;
import org.springframework.kafka.config.KafkaListenerEndpointRegistrar;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;

@Configuration
@EnableKafka
public class KafkaConsumerConfig implements KafkaListenerConfigurer {
    private final LocalValidatorFactoryBean validator;

    public KafkaConsumerConfig(LocalValidatorFactoryBean validator) {
        this.validator = validator;
    }

    @Override
    public void configureKafkaListeners(KafkaListenerEndpointRegistrar registrar) {
        registrar.setValidator(validator);
    }

    @Bean
    public DefaultErrorHandler kafkaErrorHandler(
        @Value("${app.kafka.error-handling.backoff.interval-ms}") long intervalMs,
        @Value("${app.kafka.error-handling.backoff.max-attempts}") long maxAttempts
    ) {
        return new DefaultErrorHandler(new FixedBackOff(intervalMs, maxAttempts));
    }
}
