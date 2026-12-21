package com.yaswanth.nag;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CaptureController {
    private static final int MAX_LENGTH = 500;

    private final CaptureStore store;
    private final byte[] token;

    public CaptureController(CaptureStore store, @Value("${nag.token}") String token) {
        if (token.isBlank()) {
            throw new IllegalArgumentException("nag.token is blank. Set NAG_TOKEN to a real value.");
        }
        this.store = store;
        this.token = token.getBytes(StandardCharsets.UTF_8);
    }

    public record CaptureRequest(String text, String source) {
    }

    /** Replies in plain text so the Shortcut can show it as it is. */
    @PostMapping("/captures")
    public ResponseEntity<String> capture(
            @RequestHeader(name = "X-Nag-Token", required = false) String sentToken,
            @RequestBody CaptureRequest request) {
        if (!tokenMatches(sentToken)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Wrong or missing token");
        }
        String text = request.text() == null ? "" : request.text().strip();
        if (text.isEmpty()) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("I didn't hear anything");
        }
        if (text.length() > MAX_LENGTH) {
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body("Too long, keep it under 500 characters");
        }
        String source = request.source() == null ? "unknown" : request.source().strip();
        Capture saved = store.add(text, source);
        return ResponseEntity.status(HttpStatus.CREATED).body("Got it: " + saved.text());
    }

    /** The list has no login yet, so only this Mac may read it. */
    @GetMapping("/captures")
    public ResponseEntity<List<Capture>> list(HttpServletRequest request) throws UnknownHostException {
        if (!InetAddress.getByName(request.getRemoteAddr()).isLoopbackAddress()) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(null);
        }
        return ResponseEntity.status(HttpStatus.OK).body(store.latest());
    }

    private boolean tokenMatches(String sent) {
        return sent != null && MessageDigest.isEqual(token, sent.getBytes(StandardCharsets.UTF_8));
    }
}
