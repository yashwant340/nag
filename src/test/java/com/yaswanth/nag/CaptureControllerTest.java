package com.yaswanth.nag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.yaswanth.nag.CaptureController.CaptureRequest;
import org.junit.jupiter.api.Test;

class CaptureControllerTest {
    private final CaptureStore store = new CaptureStore();
    private final CaptureController controller = new CaptureController(store, "secret");

    @Test
    void savesWhatWasSaid() {
        var reply = controller.capture("secret", new CaptureRequest(" text ABC before 10pm ", "mac"));
        assertEquals(201, reply.getStatusCode().value());
        assertEquals("Got it: text ABC before 10pm", reply.getBody());
        assertEquals("text ABC before 10pm", store.latest().get(0).text());
    }

    @Test
    void rejectsWrongOrMissingToken() {
        assertEquals(401, controller.capture("nope", new CaptureRequest("hi", "mac")).getStatusCode().value());
        assertEquals(401, controller.capture(null, new CaptureRequest("hi", "mac")).getStatusCode().value());
        assertEquals(0, store.latest().size());
    }

    @Test
    void refusesToStartWithBlankToken() {
        assertThrows(IllegalArgumentException.class, () -> new CaptureController(store, ""));
        assertThrows(IllegalArgumentException.class, () -> new CaptureController(store, "  "));
    }

    @Test
    void rejectsEmptySpeech() {
        assertEquals(400, controller.capture("secret", new CaptureRequest("  ", "mac")).getStatusCode().value());
        assertEquals(400, controller.capture("secret", new CaptureRequest(null, "mac")).getStatusCode().value());
    }

    @Test
    void newestComesFirst() {
        controller.capture("secret", new CaptureRequest("one", "mac"));
        controller.capture("secret", new CaptureRequest("two", "iphone"));
        assertEquals("two", store.latest().get(0).text());
    }
}
