package com.ai.business.exception;

import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler
{
        @ExceptionHandler(HttpMessageNotReadableException.class)
        public ResponseEntity<Map<String, String>> handleBadJson(HttpMessageNotReadableException ex)
        {
            Map<String, String> body = Map.of(
                    "error", "Malformed JSON request",
                    "details", ex.getMostSpecificCause().getMessage()
            );
            return ResponseEntity.badRequest().body(body);
        }
}
