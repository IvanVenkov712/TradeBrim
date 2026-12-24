package ivan.tradebrim.portfolio.messaging;

import org.springframework.kafka.support.JacksonMapperUtils;
import org.springframework.kafka.support.serializer.JacksonJsonDeserializer;
import tools.jackson.databind.DeserializationFeature;

public class KafkaValueDeserializer extends JacksonJsonDeserializer<Object> {
    public KafkaValueDeserializer() {
        super(JacksonMapperUtils.enhancedJsonMapper().rebuild()
            .disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT)
            .build());
    }
}
