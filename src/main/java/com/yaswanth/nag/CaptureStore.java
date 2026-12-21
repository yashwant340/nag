package com.yaswanth.nag;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

import org.springframework.stereotype.Component;

/** Keeps the latest captures in memory. */
@Component
public class CaptureStore {
    private static final int MAX = 200;

    private final Deque<Capture> captures = new ArrayDeque<>();
    private long nextId = 1;

    public synchronized Capture add(String text, String source) {
        Capture capture = new Capture(nextId++, text, source, Instant.now());
        captures.addFirst(capture);
        if (captures.size() > MAX) {
            captures.removeLast();
        }
        return capture;
    }

    /** Newest first. */
    public synchronized List<Capture> latest() {
        return List.copyOf(captures);
    }
}
