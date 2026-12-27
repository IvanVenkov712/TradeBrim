# Known risks

## Reuse of an event ID for a different order approval

Each `eventId` identifies one immutable event. A producer must preserve both the ID and the payload when redelivering that event. Execution stores only the ID and processing timestamp in `processed_events`. When an ID has already been processed, the listener skips execution before it reaches the checks against stored order data. [Event registration](../src/main/java/com/tradebrim/execution/repository/ProcessedEventRepository.java) · [Approval processing](../src/main/java/com/tradebrim/execution/service/OrderExecutionEventService.java)

If a producer reuses a processed ID for an approval with a different payload that passes validation, Execution silently skips it. An approval for another order can be missed, or a conflict in the details of an already executed order can go undetected.
