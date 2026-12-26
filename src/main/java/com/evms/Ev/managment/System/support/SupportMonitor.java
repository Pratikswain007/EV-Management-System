package com.evms.Ev.managment.System.support;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@RequiredArgsConstructor
@Slf4j
class SupportMonitor {
    private final ResponseDeadlines deadlines;

    @Scheduled(fixedDelayString = "${evms.support.poll-ms:60000}")
    void monitor() {
        for (long id : deadlines.pending()) {
            try {
                deadlines.check(id);
            } catch (RuntimeException failure) {
                log.error("Unable to process support deadline for ticket {}", id, failure);
            }
        }
    }
}
