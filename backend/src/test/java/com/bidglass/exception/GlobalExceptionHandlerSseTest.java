package com.bidglass.exception;

import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GlobalExceptionHandlerSseTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new TestAsyncAndSseController())
                .setControllerAdvice(handler)
                .build();
    }

    @Test
    void generalSseFailureDoesNotProduceJsonForStartedStream() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/activity/stream");
        request.addHeader("Accept", "text/event-stream");
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setContentType("text/event-stream");
        response.setCommitted(true);

        var result = handler.handleGeneral(new IllegalStateException("disconnected"), request, response);

        assertNull(result);
        assertEquals(0, response.getContentAsByteArray().length);
    }

    @Test
    void asyncTimeoutForSseRequestReturnsEmptyServiceUnavailableResponse() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/activity/stream");
        request.addHeader("Accept", "text/event-stream");
        MockHttpServletResponse response = new MockHttpServletResponse();

        var result = handler.handleAsyncTimeout(new AsyncRequestTimeoutException(), request, response);

        assertNotNull(result);
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, result.getStatusCode());
        assertNull(result.getBody());
    }

    @Test
    void asyncTimeoutForNonSseRequestPreservesJsonInternalErrorResponse() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/orders/export");
        request.addHeader("Accept", "application/json");
        MockHttpServletResponse response = new MockHttpServletResponse();

        var result = handler.handleAsyncTimeout(new AsyncRequestTimeoutException(), request, response);

        assertNotNull(result);
        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, result.getStatusCode());
        assertNotNull(result.getBody());
        assertEquals(500, result.getBody().get("status"));
        assertEquals("INTERNAL", result.getBody().get("code"));
        assertEquals("Something went wrong. Please try again.", result.getBody().get("message"));
    }

    @Test
    void springMvcHandlesSseAsyncTimeoutWithoutJsonBody() throws Exception {
        MvcResult initial = mockMvc.perform(get("/api/test/stream").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(request().asyncStarted())
                .andReturn();

        triggerAsyncTimeout(initial);

        mockMvc.perform(asyncDispatch(initial))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(""));
    }

    @Test
    void springMvcHandlesNonSseAsyncTimeoutWithStandardJsonError() throws Exception {
        MvcResult initial = mockMvc.perform(get("/api/test/async-json").accept(MediaType.APPLICATION_JSON))
                .andExpect(request().asyncStarted())
                .andReturn();

        triggerAsyncTimeout(initial);

        mockMvc.perform(asyncDispatch(initial))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL"))
                .andExpect(jsonPath("$.message").value("Something went wrong. Please try again."));
    }

    @Test
    void springMvcHandlesGeneralExceptionOnSseEndpointWithoutJsonBody() throws Exception {
        mockMvc.perform(get("/api/test/broken/stream").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isServiceUnavailable())
                .andExpect(content().string(""));
    }

    @Test
    void springMvcHandlesExceptionAfterSseStreamCommittedWithoutAppendingJson() throws Exception {
        mockMvc.perform(get("/api/test/committed/stream").accept(MediaType.TEXT_EVENT_STREAM))
                .andExpect(status().isOk())
                .andExpect(content().string("data:connected\n\n"));
    }

    @Test
    void springMvcHandlesGeneralExceptionOnJsonEndpointWithStandardJsonError() throws Exception {
        mockMvc.perform(get("/api/test/broken-json").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.status").value(500))
                .andExpect(jsonPath("$.code").value("INTERNAL"));
    }

    private static void triggerAsyncTimeout(MvcResult mvcResult) throws Exception {
        MockAsyncContext asyncContext = (MockAsyncContext) mvcResult.getRequest().getAsyncContext();
        AsyncEvent event = new AsyncEvent(asyncContext);
        for (AsyncListener listener : asyncContext.getListeners()) {
            listener.onTimeout(event);
        }
    }

    @RestController
    static class TestAsyncAndSseController {

        @GetMapping(value = "/api/test/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        public SseEmitter sseEndpoint() {
            return new SseEmitter(5_000L);
        }

        @GetMapping(value = "/api/test/async-json", produces = MediaType.APPLICATION_JSON_VALUE)
        public DeferredResult<Map<String, String>> asyncJsonEndpoint() {
            return new DeferredResult<>(5_000L);
        }

        @GetMapping(value = "/api/test/broken/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        public SseEmitter brokenSseEndpoint() {
            throw new IllegalStateException("stream initialization failed");
        }

        @GetMapping(value = "/api/test/committed/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
        public SseEmitter committedSseEndpoint(HttpServletResponse response) throws Exception {
            response.setContentType(MediaType.TEXT_EVENT_STREAM_VALUE);
            response.getWriter().write("data:connected\n\n");
            response.flushBuffer();
            throw new IllegalStateException("client disconnected mid-stream");
        }

        @GetMapping(value = "/api/test/broken-json", produces = MediaType.APPLICATION_JSON_VALUE)
        public Map<String, String> brokenJsonEndpoint() {
            throw new IllegalStateException("unexpected JSON endpoint failure");
        }
    }
}
