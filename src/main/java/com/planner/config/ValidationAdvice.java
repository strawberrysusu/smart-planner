package com.planner.config;

import com.planner.common.InvalidField;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
class ValidationAdvice {
    record Detail(String field, String message) {}
    record InvalidRequest(String message, List<Detail> details) {}

    @ExceptionHandler(InvalidField.class)
    ResponseEntity<InvalidRequest> invalid(InvalidField error) {
        return ResponseEntity.badRequest().body(new InvalidRequest(error.getMessage(),
                List.of(new Detail(error.field(), error.getMessage()))));
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    ResponseEntity<InvalidRequest> missing(MissingServletRequestParameterException error) {
        return invalid(new InvalidField(error.getParameterName(), "필수 값을 입력해 주세요."));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<InvalidRequest> mismatch(MethodArgumentTypeMismatchException error) {
        return invalid(new InvalidField(error.getName(), "값의 형식을 확인해 주세요."));
    }
}
