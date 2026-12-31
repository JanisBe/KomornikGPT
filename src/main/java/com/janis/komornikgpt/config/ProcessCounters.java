package com.janis.komornikgpt.config;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;

// Process-wide counters. Concurrent requests can contribute to the same delta.
record ProcessCounters(long gcCount, long gcMillis, long minorFaults, long majorFaults) {
    static ProcessCounters read() {
        long count = -1;
        long millis = -1;
        try {
            var collectors = ManagementFactory.getGarbageCollectorMXBeans();
            if (!collectors.isEmpty()) {
                count = 0;
                millis = 0;
                for (var collector : collectors) {
                    long runs = collector.getCollectionCount();
                    long time = collector.getCollectionTime();
                    count = runs < 0 || count < 0 ? -1 : count + runs;
                    millis = time < 0 || millis < 0 ? -1 : millis + time;
                }
            }
        } catch (RuntimeException unavailable) {
            count = millis = -1;
        }
        try {
            String stat = Files.readString(Path.of("/proc/self/stat"));
            // After the process name (which may contain spaces), index zero is field 3.
            String[] fields = stat.substring(stat.lastIndexOf(')') + 2).split(" ");
            return new ProcessCounters(count, millis, Long.parseLong(fields[7]), Long.parseLong(fields[9]));
        } catch (IOException | RuntimeException unavailable) {
            return new ProcessCounters(count, millis, -1, -1);
        }
    }

    ProcessCounters since(ProcessCounters before) {
        return new ProcessCounters(delta(gcCount, before.gcCount), delta(gcMillis, before.gcMillis),
                delta(minorFaults, before.minorFaults), delta(majorFaults, before.majorFaults));
    }

    private static long delta(long current, long previous) {
        return previous < 0 || current < previous ? -1 : current - previous;
    }
}
