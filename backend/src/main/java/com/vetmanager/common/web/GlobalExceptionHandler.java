package com.vetmanager.common.web;

import java.util.ArrayList;
import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.ElementKind;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.ConcurrencyFailureException;
import com.vetmanager.common.validation.BusinessRuleException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private static final String INVALID = "Revisa los campos indicados.";

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<ValidationError> errors = new ArrayList<>();
        exception.getBindingResult().getFieldErrors().forEach(error ->
                errors.add(new ValidationError(error.getField(), "VALOR_INVALIDO")));
        exception.getBindingResult().getGlobalErrors().forEach(error ->
                errors.add(new ValidationError(null, "COMBINACION_INVALIDA")));
        return validationProblem(request, headers, errors);
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException exception,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        if (exception.isForReturnValue()) {
            return handleExceptionInternal(exception, null, headers, status, request);
        }
        List<ValidationError> errors = exception.getParameterValidationResults().stream()
                .map(ParameterValidationResult::getMethodParameter)
                .map(parameter -> new ValidationError(parameter.getParameterName(), "VALOR_INVALIDO"))
                .toList();
        return validationProblem(request, headers, errors);
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException exception, WebRequest request) {
        boolean returnValue=exception.getConstraintViolations().stream().anyMatch(v->{for(var node:v.getPropertyPath())if(node.getKind()==ElementKind.RETURN_VALUE)return true;return false;});
        if(returnValue)return handleExceptionInternal(exception,null,HttpHeaders.EMPTY,HttpStatus.INTERNAL_SERVER_ERROR,request);
        return validationProblem(request,HttpHeaders.EMPTY,List.of(new ValidationError(null,"COMBINACION_INVALIDA")));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> integrity(DataIntegrityViolationException exception,WebRequest request){return conflict("CONFLICTO_INTEGRIDAD","La operación contradice una relación o restricción de los datos. Revisa y recarga antes de continuar.",request);}

    @ExceptionHandler(org.springframework.jdbc.UncategorizedSQLException.class)
    ResponseEntity<Object> databaseCheck(org.springframework.jdbc.UncategorizedSQLException exception,WebRequest request){
        // Connector/J reports MySQL CHECK violations as HY000/3819, outside Spring's integrity mapping.
        if(exception.getSQLException().getErrorCode()==3819)return conflict("CONFLICTO_INTEGRIDAD","La operación contradice una restricción de los datos. Revisa los valores antes de continuar.",request);
        return handleExceptionInternal(exception,null,HttpHeaders.EMPTY,HttpStatus.INTERNAL_SERVER_ERROR,request);
    }

    @ExceptionHandler(ConcurrencyFailureException.class)
    ResponseEntity<Object> concurrency(ConcurrencyFailureException exception,WebRequest request){return conflict("CONFLICTO_CONCURRENCIA","Los datos cambiaron o están siendo modificados. Recarga y conserva la clave original al reintentar una operación.",request);}

    @ExceptionHandler(BusinessRuleException.class)
    ResponseEntity<Object> business(BusinessRuleException exception,WebRequest request){var status=HttpStatus.valueOf(exception.status());return new ResponseEntity<>(ApiProblems.create(status,exception.code(),exception.getMessage(),servletRequest(request)),problemHeaders(HttpHeaders.EMPTY),status);}

    private ResponseEntity<Object> conflict(String code,String message,WebRequest request){return new ResponseEntity<>(ApiProblems.create(HttpStatus.CONFLICT,code,message,servletRequest(request)),problemHeaders(HttpHeaders.EMPTY),HttpStatus.CONFLICT);}

    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleUnexpected(Exception exception, WebRequest request) {
        return handleExceptionInternal(exception, null, HttpHeaders.EMPTY, HttpStatus.INTERNAL_SERVER_ERROR, request);
    }

    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception exception, Object body, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        HttpStatus httpStatus = HttpStatus.resolve(status.value());
        if (httpStatus == null) {
            httpStatus = HttpStatus.INTERNAL_SERVER_ERROR;
        }
        if (httpStatus.is5xxServerError()) {
            LOG.error("Fallo HTTP: status={}, exceptionType={}", httpStatus.value(), exception.getClass().getName());
        }
        ProblemDetail problem = ApiProblems.create(httpStatus, httpStatus.name(),
                httpStatus.is5xxServerError() ? "Ocurrió un error al procesar la solicitud."
                        : "La solicitud no se puede procesar.",
                servletRequest(request));
        return super.handleExceptionInternal(exception, problem, problemHeaders(headers), httpStatus, request);
    }

    private ResponseEntity<Object> validationProblem(WebRequest request, HttpHeaders headers,
            List<ValidationError> errors) {
        HttpStatus status = HttpStatus.UNPROCESSABLE_ENTITY;
        ProblemDetail problem = ApiProblems.create(status, "VALIDACION_FALLIDA", INVALID, servletRequest(request));
        problem.setProperty("errors", errors);
        return new ResponseEntity<>(problem, problemHeaders(headers), status);
    }

    private HttpServletRequest servletRequest(WebRequest request) {
        return ((ServletWebRequest) request).getRequest();
    }

    private HttpHeaders problemHeaders(HttpHeaders original) {
        HttpHeaders headers = new HttpHeaders();
        headers.addAll(original);
        headers.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        headers.setCacheControl("no-store");
        return headers;
    }

    record ValidationError(String field, String code) {
    }
}
