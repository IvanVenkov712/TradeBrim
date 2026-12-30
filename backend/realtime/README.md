# Realtime

Realtime uses the same JWT issuer, audience, UUID subject and role claim as the other TradeBrim services. Run it with the `dev` profile and place Auth's public key at `keys/public.pem`. For `prod`, set `JWT_PUBLIC_KEY_PATH` to a readable resource such as `file:/keys/public.pem` and set `KAFKA_BOOTSTRAP_SERVERS`. The health endpoint is `/actuator/health`.

The Kafka consumer configuration maps the documented [event aliases](../docs/kafka-events.md) for `orders` and `portfolio-events` to local records. The default group is `realtime-service`. The `MarketPriceUpdatedEvent` contract is for the headerless `market-data` topic. A listener for that topic uses `spring.json.use.type.headers=false` and `spring.json.value.default.type=com.tradebrim.realtime.messaging.event.MarketPriceUpdatedEvent` as listener properties.

The module currently provides the consumer configuration and payload contracts. Kafka listeners and WebSocket destinations are pending.
