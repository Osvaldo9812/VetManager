package com.vetmanager.security;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.function.LongSupplier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Bounded, per-instance fixed window; a trusted edge limiter is still required for a cluster. */
@Component
@Profile("mysql")
class RequestRateLimiter {
    private final Map<String,Integer> counts = new HashMap<>();
    private final LongSupplier clock;
    private final int apiLimit, sessionLimit, capacity;
    private long start;
    @org.springframework.beans.factory.annotation.Autowired
    RequestRateLimiter(@Value("${vet.security.api-per-minute:1800}") int apiLimit,
            @Value("${vet.security.session-per-minute:120}") int sessionLimit) {
        this(apiLimit, sessionLimit, 10_000, System::nanoTime);
    }
    RequestRateLimiter(int apiLimit, int sessionLimit, int capacity, LongSupplier clock) {
        if (apiLimit < 1 || sessionLimit < 1 || capacity < 1) throw new IllegalArgumentException("Límites inválidos");
        this.apiLimit=apiLimit; this.sessionLimit=sessionLimit; this.capacity=capacity; this.clock=clock; start=clock.getAsLong();
    }
    synchronized boolean allow(String address, boolean session) {
        long now=clock.getAsLong();
        if(now-start >= Duration.ofMinutes(1).toNanos()) { counts.clear(); start=now; }
        String key=(session?"session:":"api:")+address;
        if((!counts.containsKey(key)&&counts.size()>=capacity)||counts.getOrDefault(key,0)>=(session?sessionLimit:apiLimit))return false;
        counts.merge(key,1,Integer::sum);return true;
    }
}
