package com.yaswanth.nag;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.yaswanth.nag.CaptureController.CaptureRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

/** Runs against a throwaway Postgres, so Docker must be running. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@Testcontainers
class CaptureControllerTest {
    @Container
    @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @Autowired
    private CaptureStore store;
    @Autowired
    private JdbcClient jdbc;
    private CaptureController controller;

    @BeforeEach
    void startEmpty() {
        jdbc.sql("TRUNCATE captures").update();
        controller = new CaptureController(store, "secret");
    }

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

    @Test
    void aNewStoreStillSeesOldCaptures() {
        controller.capture("secret", new CaptureRequest("laundry", "mac"));
        assertEquals("laundry", new CaptureStore(jdbc).latest().get(0).text());
    }

    @Test
    void dropsCharactersPostgresCannotStore() {
        controller.capture("secret", new CaptureRequest("lau\0ndry", null));
        assertEquals("laundry", store.latest().get(0).text());
        assertEquals("unknown", store.latest().get(0).source());
    }
}
