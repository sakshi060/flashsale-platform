package com.sakshi.flashsale.order;

import org.springframework.stereotype.Component;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

// One timer, tagged by outcome and reason: its count gives orders per second, its buckets give p50/p99
@Component
public class OrderMetrics {

    private static final String NO_REASON = "none";

    private final MeterRegistry registry;

    public OrderMetrics(MeterRegistry registry) {
        this.registry = registry;
    }

    public Timer.Sample start() {
        return Timer.start(registry);
    }

    public void placed(Timer.Sample sample) {
        stop(sample, "placed", NO_REASON);
    }

    public void replayed(Timer.Sample sample) {
        stop(sample, "replayed", NO_REASON);
    }

    public void rejected(Timer.Sample sample, String reason) {
        stop(sample, "rejected", reason);
    }

    public void failed(Timer.Sample sample) {
        stop(sample, "error", NO_REASON);
    }

    private void stop(Timer.Sample sample, String outcome, String reason) {
        sample.stop(Timer.builder("flashsale.orders")
                .description("Order placement attempts by outcome")
                .tag("outcome", outcome)        // a handful of fixed values: low cardinality
                .tag("reason", reason)
                .publishPercentileHistogram()   // buckets, so percentiles can be combined across pods
                .register(registry));           // returns the existing timer if one with these tags exists
    }
}