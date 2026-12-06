package com.bookworm.bookstore.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;

/** Test clock: starts at {@link #BASE} (Mon 2026-12-07 10:00 IST); call {@link #reset()} in {@code @AfterEach}. */
public class MutableClock extends Clock {

    public static final Instant BASE = Instant.parse("2026-12-07T04:30:00Z");
    public static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");

    private final AtomicReference<Instant> now;
    private final ZoneId zone;

    public MutableClock() {
        this(new AtomicReference<>(BASE), ZONE);
    }

    private MutableClock(AtomicReference<Instant> now, ZoneId zone) {
        this.now = now;
        this.zone = zone;
    }

    public void advance(Duration duration) {
        now.updateAndGet(i -> i.plus(duration));
    }

    public void setInstant(Instant instant) {
        now.set(instant);
    }

    public void reset() {
        now.set(BASE);
    }

    @Override
    public ZoneId getZone() {
        return zone;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return new MutableClock(now, zone);
    }

    @Override
    public Instant instant() {
        return now.get();
    }
}
