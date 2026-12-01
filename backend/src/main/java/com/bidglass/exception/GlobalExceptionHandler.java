package com.bidglass.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.async.AsyncRequestTimeoutException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Global exception handler — maps domain exceptions to consistent JSON error responses.
 * // CONCEPT [P3: try/catch/finally, throw vs throws] — centralised exception-to-HTTP mapping
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(InvalidBidException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidBid(InvalidBidException ex) {
        return errorResponse(HttpStatus.BAD_REQUEST, ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(AuctionClosedException.class)
    public ResponseEntity<Map<String, Object>> handleClosed(AuctionClosedException ex) {
        return errorResponse(HttpStatus.CONFLICT, ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(AuctionNotFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNotFound(AuctionNotFoundException ex) {
        return errorResponse(HttpStatus.NOT_FOUND, ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(UnauthorizedActionException.class)
    public ResponseEntity<Map<String, Object>> handleForbidden(UnauthorizedActionException ex) {
        return errorResponse(HttpStatus.FORBIDDEN, ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(InvalidImportDataException.class)
    public ResponseEntity<Map<String, Object>> handleImportError(InvalidImportDataException ex) {
        return errorResponse(HttpStatus.BAD_REQUEST, ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(AuctionException.class)
    public ResponseEntity<Map<String, Object>> handleAuctionException(AuctionException ex) {
        HttpStatus status = switch (ex.getCode()) {
            case "UNAUTHENTICATED" -> HttpStatus.UNAUTHORIZED;
            case "FORBIDDEN" -> HttpStatus.FORBIDDEN;
            case "NOT_FOUND" -> HttpStatus.NOT_FOUND;
            case "AUCTION_CLOSED", "CONFLICT" -> HttpStatus.CONFLICT;
            default -> HttpStatus.BAD_REQUEST;
        };
        return errorResponse(status, ex.getCode(), ex.getMessage());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        List<Map<String, String>> fieldErrors = ex.getBindingResult().getFieldErrors().stream()
                .map(fe -> Map.of("field", fe.getField(), "message", fe.getDefaultMessage() != null ? fe.getDefaultMessage() : "Invalid value"))
                .toList();

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of(
                "timestamp", Instant.now().toString(),
                "status", 400,
                "code", "VALIDATION_ERROR",
                "message", "Validation failed",
                "fieldErrors", fieldErrors
        ));
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleMaxSize(MaxUploadSizeExceededException ex) {
        return errorResponse(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "File size exceeds the 2 MB limit.");
    }

    @ExceptionHandler(AsyncRequestTimeoutException.class)
    public ResponseEntity<Map<String, Object>> handleAsyncTimeout(
            AsyncRequestTimeoutException ex, HttpServletRequest request, HttpServletResponse response) {
        return sseOrInternalError(request, response);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGeneral(
            Exception ex, HttpServletRequest request, HttpServletResponse response) {
        return sseOrInternalError(request, response);
    }

    private ResponseEntity<Map<String, Object>> sseOrInternalError(
            HttpServletRequest request, HttpServletResponse response) {
        if (isSseResponse(request, response)) {
            // A stream may already be committed as text/event-stream; never serialize JSON into it.
            if (!response.isCommitted()) {
                return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).build();
            }
            return null;
        }
        // Don't expose internal details to clients
        return errorResponse(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL", "Something went wrong. Please try again.");
    }

    private boolean isSseResponse(HttpServletRequest request, HttpServletResponse response) {
        String contentType = response != null ? response.getContentType() : null;
        String accept = request != null ? request.getHeader("Accept") : null;
        String path = request != null ? request.getRequestURI() : null;
        return (contentType != null && contentType.toLowerCase(Locale.ROOT).startsWith("text/event-stream"))
                || (accept != null && accept.toLowerCase(Locale.ROOT).contains("text/event-stream"))
                || (path != null && path.endsWith("/stream"));
    }

    private ResponseEntity<Map<String, Object>> errorResponse(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(Map.of(
                "timestamp", Instant.now().toString(),
                "status", status.value(),
                "code", code,
                "message", message,
                "fieldErrors", List.of()
        ));
    }
}
