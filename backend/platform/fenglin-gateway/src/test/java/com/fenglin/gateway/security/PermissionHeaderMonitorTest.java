package com.fenglin.gateway.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class PermissionHeaderMonitorTest {

    @Test
    void triggersWhenCountOrBytesExceeded() {
        PermissionHeaderMonitor monitor = new PermissionHeaderMonitor(100, 10, 60_000);

        assertThat(monitor.exceeds(10, 100)).isFalse();
        assertThat(monitor.exceeds(11, 100)).isTrue();
        assertThat(monitor.exceeds(10, 101)).isTrue();
    }

    @Test
    void checkDoesNotThrowAndCanBeCalledRepeatedly() {
        PermissionHeaderMonitor monitor = new PermissionHeaderMonitor(10, 1, 60_000);

        assertThatCode(() -> {
            monitor.check(1L, 2L, 2, 20);
            monitor.check(1L, 2L, 2, 20);
            monitor.check(1L, 2L, 0, 0);
        }).doesNotThrowAnyException();
    }
}
