package com.yaswanth.nag;

import java.time.Instant;

public record Capture(long id, String text, String source, Instant receivedAt) {
}
