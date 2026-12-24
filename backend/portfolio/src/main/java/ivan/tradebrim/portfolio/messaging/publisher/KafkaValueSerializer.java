package ivan.tradebrim.portfolio.messaging.publisher;

import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.springframework.kafka.support.serializer.DelegatingByTypeSerializer;
import org.springframework.kafka.support.serializer.JacksonJsonSerializer;

import java.util.Map;

public class KafkaValueSerializer extends DelegatingByTypeSerializer {
    public KafkaValueSerializer() {
        super(Map.of(
            byte[].class, new ByteArraySerializer(),
            Object.class, new JacksonJsonSerializer<>()
        ), true);
    }
}
