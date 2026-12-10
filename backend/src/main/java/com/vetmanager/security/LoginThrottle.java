package com.vetmanager.security;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("mysql")
class LoginThrottle {

    private static final long WINDOW = TimeUnit.MINUTES.toNanos(1);
    private static final int MAX_KEYS = 10_000;
    private final Map<String, Integer> counts = new HashMap<>();
    private long windowStart = System.nanoTime();

    synchronized boolean allow(String address, String login) {
        long now = System.nanoTime();
        if (now - windowStart >= WINDOW) {
            counts.clear();
            windowStart = now;
        }
        String account = "account:" + Normalizer.normalize(login.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT);
        String origin = "ip:" + address;
        if (counts.size() >= MAX_KEYS || counts.getOrDefault(account, 0) >= 10
                || counts.getOrDefault(origin, 0) >= 60) {
            return false;
        }
        counts.merge(account, 1, Integer::sum);
        counts.merge(origin, 1, Integer::sum);
        return true;
    }
}
