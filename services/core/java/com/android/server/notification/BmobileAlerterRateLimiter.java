/*
 * SPDX-FileCopyrightText: 2026 BMobile / LineageOS contributors
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.server.notification;

import android.util.ArrayMap;

import java.util.ArrayDeque;

/**
 * Simple in-memory rate limiter for vendor SystemUI alert banners.
 */
final class BmobileAlerterRateLimiter {

    private static final int MAX_EVENTS = 3;
    private static final long WINDOW_MS = 30_000L;
    private static final long COALESCE_MS = 5_000L;

    private final ArrayMap<String, ArrayDeque<Long>> mEvents = new ArrayMap<>();
    private final ArrayMap<String, CoalesceEntry> mLastPayload = new ArrayMap<>();

    boolean allow(String packageName, String textKey) {
        final long now = System.currentTimeMillis();
        synchronized (this) {
            CoalesceEntry last = mLastPayload.get(packageName);
            if (last != null && textKey != null && textKey.equals(last.textKey)
                    && now - last.timestampMs < COALESCE_MS) {
                return false;
            }
            ArrayDeque<Long> queue = mEvents.get(packageName);
            if (queue == null) {
                queue = new ArrayDeque<>();
                mEvents.put(packageName, queue);
            }
            while (!queue.isEmpty() && now - queue.peekFirst() > WINDOW_MS) {
                queue.removeFirst();
            }
            if (queue.size() >= MAX_EVENTS) {
                return false;
            }
            queue.addLast(now);
            mLastPayload.put(packageName, new CoalesceEntry(textKey, now));
            return true;
        }
    }

    private static final class CoalesceEntry {
        final String textKey;
        final long timestampMs;

        CoalesceEntry(String textKey, long timestampMs) {
            this.textKey = textKey;
            this.timestampMs = timestampMs;
        }
    }
}
