package manitto.backend.global.exception;


import static manitto.backend.global.exception.ErrorCode.NOT_FOUND_PATH;

import com.mongodb.MongoConnectionPoolClearedException;
import com.mongodb.MongoException;
import com.mongodb.MongoServerUnavailableException;
import com.mongodb.MongoSocketException;
import com.mongodb.MongoTimeoutException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import manitto.backend.global.dto.response.ErrorResponse;
import manitto.backend.global.dto.response.result.ParameterData;
import manitto.backend.global.dto.response.result.ServerErrorData;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.UncategorizedMongoDbException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;


@Slf4j
@RequiredArgsConstructor
@RestControllerAdvice
public class ExceptionAdvice {

    // MongoDB 8.0.38 error_codes.yml의 RetriableError 분류
    private static final Set<Integer> RETRIABLE_MONGO_ERROR_CODES = Set.of(
            6, 7, 89, 91, 134, 189, 262, 317, 358, 384, 402, 407, 412, 462,
            9001, 10107, 11600, 11602, 13435, 13436, 50915, 91331);

    /**
     * 등록되지 않은 예외
     */
    @ExceptionHandler(Exception.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    protected ErrorResponse<ServerErrorData> handleUntrackedException(Exception e) {
        log.error("[UNTRACKED ERROR] class: [{}], message: [{}]",
                e.getClass().getSimpleName(),
                e.getMessage(),
                e);

        ServerErrorData serverErrorData = ServerErrorData.builder()
                .errorClass(e.getClass().toString())
                .errorMessage(e.getMessage())
                .build();
        return ErrorResponse.of(ErrorCode.SERVER_UNTRACKED_ERROR, serverErrorData);
    }

    /**
     * MongoDB 예외
     */
    @ExceptionHandler({DataAccessResourceFailureException.class, UncategorizedMongoDbException.class})
    public ResponseEntity<ErrorResponse<?>> handleMongoDbException(DataAccessException e) {
        // 재시도하면 성공할 수 있는 오류는 503으로 응답
        if (isRetriable(e)) {
            log.warn("[DB UNAVAILABLE] class: [{}], message: [{}]",
                    e.getClass().getSimpleName(),
                    e.getMessage());
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(ErrorResponse.of(ErrorCode.DB_UNAVAILABLE));
        }
        return ResponseEntity.internalServerError().body(handleUntrackedException(e));
    }

    // 드라이버와 Spring이 예외를 감싸거나 다른 타입으로 바꾸므로 원인을 따라가며 오류 코드와 드라이버 예외로 판별
    private boolean isRetriable(Throwable e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof MongoSocketException
                    || cause instanceof MongoTimeoutException
                    || cause instanceof MongoConnectionPoolClearedException
                    || cause instanceof MongoServerUnavailableException) {
                return true;
            }
            if (cause instanceof MongoException mongoException
                    && RETRIABLE_MONGO_ERROR_CODES.contains(mongoException.getCode())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 파라미터 검증 예외
     */
    @ExceptionHandler({MethodArgumentNotValidException.class})
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public ErrorResponse<List<ParameterData>> handleValidationExceptions(MethodArgumentNotValidException e) {
        log.info("[PARAMETER VALIDATION EXCEPTION] class: [{}], message: [{}], localizedMessage: [{}]",
                e.getClass().getSimpleName(),
                e.getMessage(),
                e.getLocalizedMessage());

        List<ParameterData> list = new ArrayList<>();

        BindingResult bindingResult = e.getBindingResult();
        for (FieldError fieldError : bindingResult.getFieldErrors()) {
            ParameterData parameterData = ParameterData.builder()
                    .key(fieldError.getField())
                    .value(fieldError.getRejectedValue() == null ? null : fieldError.getRejectedValue().toString())
                    .reason(fieldError.getDefaultMessage())
                    .build();
            list.add(parameterData);
        }

        return ErrorResponse.of(ErrorCode.PARAMETER_VALIDATION_ERROR, list);
    }

    /**
     * 파라미터 문법 예외
     */
    @ExceptionHandler({HttpMessageNotReadableException.class})
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public ErrorResponse<String> handleHttpMessageParsingExceptions(HttpMessageNotReadableException e) {
        log.info("[PARAMETER GRAMMAR EXCEPTION] class: [{}], message: [{}]",
                e.getClass().getSimpleName(),
                e.getMessage());

        return ErrorResponse.of(ErrorCode.PARAMETER_GRAMMAR_ERROR);
    }

    /**
     * 매개변수 타입 예외
     */
    @ExceptionHandler({MethodArgumentTypeMismatchException.class})
    @ResponseStatus(HttpStatus.UNPROCESSABLE_CONTENT)
    public ErrorResponse<String> handleHttpMessageParsingExceptions(MethodArgumentTypeMismatchException e) {
        log.info("[METHOD ARGUMENT TYPE EXCEPTION] class: [{}], message: [{}]",
                e.getClass().getSimpleName(),
                e.getMessage());

        return ErrorResponse.of(ErrorCode.INVALID_PARAMETER, e.getMessage());
    }

    /**
     * 커스텀 예외
     */
    @ExceptionHandler(CustomException.class)
    public ResponseEntity<ErrorResponse<Object>> handleCustomExceptions(CustomException e) {
        ErrorCode errorCode = e.getErrorCode();

        if (e.getOriginException() != null) {
            log.error("[ORIGIN ERROR] class: [{}], message: [{}], localizedMessage: [{}]",
                    e.getOriginException().getClass().getSimpleName(),
                    e.getOriginException().getMessage(),
                    e.getOriginException().getLocalizedMessage(),
                    e.getOriginException());
        }
        log.info("[CUSTOM EXCEPTION] class: [{}], message: [{}]",
                e.getClass().getSimpleName(),
                errorCode.getMessage());

        ErrorResponse<Object> body = ErrorResponse.of(errorCode, e.getAdditionalInfo());
        HttpStatus httpStatus = HttpStatus.valueOf(errorCode.getHttpCode());
        return new ResponseEntity<>(body, httpStatus);
    }

    /**
     * 경로 존재하지 않음
     */
    @ExceptionHandler(NoHandlerFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public ResponseEntity<ErrorResponse<String>> handleInvalidPathExceptions(NoHandlerFoundException e) {
        ErrorResponse<String> body = ErrorResponse.of(NOT_FOUND_PATH, e.getMessage());
        HttpStatus httpStatus = HttpStatus.valueOf(NOT_FOUND_PATH.getHttpCode());
        return new ResponseEntity<>(body, httpStatus);
    }

    /**
     * 존재하지 않는 리소스
     */
    @ExceptionHandler(NoResourceFoundException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    protected ErrorResponse<ServerErrorData> handleInvalidResourceExceptions(NoResourceFoundException e) {
        log.warn("[NOT EXIST RESOURCE ERROR] class: [{}], message: [{}]",
                e.getClass().getSimpleName(),
                e.getMessage());
        return ErrorResponse.of(ErrorCode.SERVER_UNTRACKED_ERROR);
    }

}