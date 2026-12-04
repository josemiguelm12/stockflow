package com.stockflow.identity.adapter.in.web;

import com.stockflow.audit.application.AuditAccessDeniedException;
import com.stockflow.audit.application.InvalidAuditQueryException;
import com.stockflow.identity.application.AdminActorNotAuthorizedException;
import com.stockflow.identity.application.AdminConflictException;
import com.stockflow.identity.application.EmailAlreadyRegisteredException;
import com.stockflow.identity.application.InvalidActivationTokenException;
import com.stockflow.identity.application.InvalidCurrentPasswordException;
import com.stockflow.identity.application.InvalidInputException;
import com.stockflow.identity.application.InvalidPasswordResetTokenException;
import com.stockflow.identity.application.UserNotFoundException;
import com.stockflow.inventory.application.PurchaseOrderActorNotAuthorizedException;
import com.stockflow.inventory.application.PurchaseOrderNotFoundException;
import com.stockflow.inventory.application.PurchaseOrderPermissionDeniedException;
import com.stockflow.inventory.domain.InvalidPurchaseOrderTransitionException;
import com.stockflow.inventory.domain.PurchaseOrderSupplierRequiredException;
import com.stockflow.notification.application.NotificationNotFoundException;
import com.stockflow.inventory.application.InvalidPurchaseOrderQueryException;
import com.stockflow.permission.application.InvalidPermissionQueryException;
import com.stockflow.permission.application.PermissionAlreadyGrantedException;
import com.stockflow.permission.application.PermissionActorNotAuthorizedException;
import com.stockflow.permission.application.PermissionRequestNotFoundException;
import com.stockflow.permission.application.PermissionSelfResolutionException;
import com.stockflow.permission.domain.InvalidPermissionRequestException;
import com.stockflow.permission.domain.InvalidPermissionRequestTransitionException;
import com.stockflow.document.application.DocumentAccessDeniedException;
import com.stockflow.document.application.DocumentActorNotAuthorizedException;
import com.stockflow.document.application.DocumentContentMissingException;
import com.stockflow.document.application.DocumentNotFoundException;
import com.stockflow.document.application.DocumentStorageException;
import com.stockflow.document.domain.InvalidDocumentException;
import com.stockflow.document.application.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.List;
import java.util.Map;

/** Errores consistentes en ProblemDetail: nunca incluyen valores recibidos, SQL, trazas ni secretos. */
@RestControllerAdvice
class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

    @ExceptionHandler(InvalidInputException.class)
    ProblemDetail invalidInput(InvalidInputException ex) {
        return validationProblem(List.of(Map.of("field", ex.field(), "message", ex.getMessage())));
    }

    @ExceptionHandler(InvalidAuditQueryException.class)
    ProblemDetail invalidAuditQuery(InvalidAuditQueryException ex) {
        return validationProblem(List.of(Map.of("field", ex.field(), "message", ex.getMessage())));
    }

    @ExceptionHandler(InvalidPurchaseOrderQueryException.class)
    ProblemDetail invalidPurchaseOrderQuery(InvalidPurchaseOrderQueryException ex) {
        return validationProblem(List.of(Map.of("field", ex.field(), "message", ex.getMessage())));
    }

    @ExceptionHandler(InvalidPermissionQueryException.class)
    ProblemDetail invalidPermissionQuery(InvalidPermissionQueryException ex) {
        return validationProblem(List.of(Map.of("field", ex.field(), "message", ex.getMessage())));
    }

    @ExceptionHandler(PermissionAlreadyGrantedException.class)
    ProblemDetail permissionAlreadyGranted() {
        ProblemDetail problem = adminConflict();
        problem.setDetail("The requester already holds this permission.");
        return problem;
    }

    @ExceptionHandler(AuditAccessDeniedException.class)
    ProblemDetail auditAccessDenied() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        problem.setTitle("Forbidden");
        return problem;
    }

    @ExceptionHandler(EmailAlreadyRegisteredException.class)
    ProblemDetail duplicateEmail() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle("Email already registered");
        return problem;
    }

    @ExceptionHandler(InvalidActivationTokenException.class)
    ProblemDetail invalidToken() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid activation token");
        problem.setDetail("The activation token is invalid, expired or already used.");
        return problem;
    }

    @ExceptionHandler(InvalidPasswordResetTokenException.class)
    ProblemDetail invalidPasswordResetToken() {
        // Mismo cuerpo para token desconocido, vencido, usado, invalidado, de otro propósito o de usuario no activo.
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid password reset token");
        problem.setDetail("The password reset token is invalid, expired or already used.");
        return problem;
    }

    @ExceptionHandler(UserNotFoundException.class)
    ProblemDetail userNotFound() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.NOT_FOUND);
        problem.setTitle("Not found");
        problem.setDetail("The requested resource was not found.");
        return problem;
    }

    @ExceptionHandler(AdminConflictException.class)
    ProblemDetail adminConflict() {
        // Genérico: no dice si es auto-cambio, último ADMIN o transición inválida.
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle("Conflict");
        problem.setDetail("The requested change is not allowed.");
        return problem;
    }

    @ExceptionHandler(AdminActorNotAuthorizedException.class)
    ProblemDetail adminActorNotAuthorized() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        problem.setTitle("Forbidden");
        return problem;
    }

    @ExceptionHandler(InvalidCurrentPasswordException.class)
    ProblemDetail invalidCurrentPassword() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid request");
        problem.setDetail("The password change request was rejected.");
        return problem;
    }

    @ExceptionHandler(InvalidPermissionRequestException.class)
    ProblemDetail invalidPermissionRequest() {
        return invalidRequest();
    }

    @ExceptionHandler({PermissionActorNotAuthorizedException.class, PurchaseOrderPermissionDeniedException.class,
            PurchaseOrderActorNotAuthorizedException.class})
    ProblemDetail forbidden() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.FORBIDDEN);
        problem.setTitle("Forbidden");
        return problem;
    }

    @ExceptionHandler({PermissionRequestNotFoundException.class, PurchaseOrderNotFoundException.class,
            NotificationNotFoundException.class})
    ProblemDetail resourceNotFound() {
        return userNotFound();
    }

    @ExceptionHandler({InvalidPurchaseOrderTransitionException.class, PurchaseOrderSupplierRequiredException.class})
    ProblemDetail purchaseOrderConflict() {
        // Genérico: no dice el estado actual, el destino ni si falta el proveedor.
        return adminConflict();
    }

    @ExceptionHandler({InvalidPermissionRequestTransitionException.class, PermissionSelfResolutionException.class})
    ProblemDetail permissionConflict() {
        // Genérico: no dice el estado actual ni si es auto-resolución.
        return adminConflict();
    }

    @ExceptionHandler({InvalidDocumentException.class})
    ProblemDetail invalidDocument() { return invalidRequest(); }

    @ExceptionHandler({DocumentActorNotAuthorizedException.class, DocumentAccessDeniedException.class})
    ProblemDetail documentForbidden() { return forbidden(); }

    @ExceptionHandler(DocumentNotFoundException.class)
    ProblemDetail documentNotFound() { return userNotFound(); }

    @ExceptionHandler(DocumentContentMissingException.class)
    ProblemDetail documentContentMissing() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.CONFLICT);
        problem.setTitle("Conflict");
        problem.setDetail("The requested document content is unavailable.");
        return problem;
    }

    @ExceptionHandler(DocumentStorageException.class)
    ProblemDetail documentStorageFailure() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        problem.setTitle("Internal server error");
        return problem;
    }

    @ExceptionHandler({MindeeConfigurationException.class, MindeeProviderException.class})
    ProblemDetail providerUnavailable() { ProblemDetail p=ProblemDetail.forStatus(HttpStatus.SERVICE_UNAVAILABLE); p.setTitle("Service unavailable"); return p; }
    @ExceptionHandler(MindeeTimeoutException.class)
    ProblemDetail providerTimeout() { ProblemDetail p=ProblemDetail.forStatus(HttpStatus.GATEWAY_TIMEOUT); p.setTitle("Gateway timeout"); return p; }
    @ExceptionHandler({UnsupportedFinancialDocumentException.class})
    ProblemDetail unsupportedDocument() { return invalidRequest(); }
    @ExceptionHandler({FinancialExtractionInProgressException.class})
    ProblemDetail extractionConflict() { return adminConflict(); }
    @ExceptionHandler({FinancialExtractionNotFoundException.class})
    ProblemDetail extractionNotFound() { return userNotFound(); }

    /** JSON ilegible, cuerpo ausente o valor no convertible: sin el detalle por defecto, que repite lo recibido. */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return ResponseEntity.badRequest().body(invalidRequest());
    }

    /** UUID u otro parámetro de ruta mal formado: el detalle por defecto incluye el valor recibido. */
    @Override
    protected ResponseEntity<Object> handleTypeMismatch(
            TypeMismatchException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return ResponseEntity.badRequest().body(invalidRequest());
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        List<Map<String, String>> errors = ex.getBindingResult().getFieldErrors().stream()
                .map((FieldError e) -> Map.of("field", e.getField(), "message", String.valueOf(e.getDefaultMessage())))
                .toList();
        return ResponseEntity.badRequest().body(validationProblem(errors));
    }

    @ExceptionHandler(Exception.class)
    ProblemDetail unexpected(Exception ex) {
        log.error("Unhandled error of type {}", ex.getClass().getName());
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.INTERNAL_SERVER_ERROR);
        problem.setTitle("Internal server error");
        return problem;
    }

    private static ProblemDetail invalidRequest() {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid request");
        return problem;
    }

    private static ProblemDetail validationProblem(List<Map<String, String>> errors) {
        ProblemDetail problem = ProblemDetail.forStatus(HttpStatus.BAD_REQUEST);
        problem.setTitle("Invalid request");
        problem.setProperty("errors", errors);
        return problem;
    }
}
