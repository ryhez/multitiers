package com.multitiers.client;

import com.multitiers.MultiTiers;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** Logs an error that was caught while rendering: one entry per kind, not one per frame. */
public final class LogOnce {
    private static final Set<String> LOGGED = ConcurrentHashMap.newKeySet();

    private LogOnce() {}

    public static void warn(String action, Throwable error) {
        StackTraceElement[] stack = error.getStackTrace();
        String kind = action + error.getClass().getName() + (stack.length == 0 ? "" : stack[0]);
        if (LOGGED.add(kind)) MultiTiers.LOGGER.warn("{} failed; further errors of this kind are not logged", action, error);
    }
}
