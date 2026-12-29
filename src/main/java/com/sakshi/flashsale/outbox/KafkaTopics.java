package com.sakshi.flashsale.outbox;

// Topic names in one place, shared by the producer, the consumer and the tests
public final class KafkaTopics {

    public static final String ORDER_PLACED = "order-placed";
    public static final String ORDER_PLACED_DLT = ORDER_PLACED + ".DLT";    // poison messages end up here

    private KafkaTopics() {
    }
}