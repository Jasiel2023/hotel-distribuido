package com.hotel.distribuido.usuario_servicio.controller;

import com.hotel.distribuido.usuario_servicio.dto.CodigoError;
import com.hotel.distribuido.usuario_servicio.service.ReglaNegocioException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

@RestControllerAdvice
public class UsuarioHttpErrors {

    private static final Logger log = LoggerFactory.getLogger(UsuarioHttpErrors.class);

    @ExceptionHandler(ReglaNegocioException.class)
    public ResponseEntity<ErrorHttp> negocio(ReglaNegocioException exception, HttpServletRequest request) {
        CodigoError codigo = exception.getError().codigo();
        boolean login = "/api/auth/login".equals(request.getRequestURI());
        HttpStatus status = switch (codigo) {
            case NO_AUTORIZADO -> login ? HttpStatus.UNAUTHORIZED : HttpStatus.FORBIDDEN;
            case NO_ENCONTRADO -> HttpStatus.NOT_FOUND;
            case DATOS_INVALIDOS -> HttpStatus.BAD_REQUEST;
            case CORREO_DUPLICADO, CEDULA_DUPLICADA, CONFLICTO_DE_DATOS,
                    VERSION_DESACTUALIZADA, ULTIMO_ADMINISTRADOR -> HttpStatus.CONFLICT;
        };
        String error = login && codigo == CodigoError.NO_AUTORIZADO ? "UNAUTHORIZED" : codigo.name();
        return respuesta(status, error, exception.getError().mensaje(), request);
    }

    @ExceptionHandler({MethodArgumentNotValidException.class, HandlerMethodValidationException.class,
            ConstraintViolationException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<ErrorHttp> invalidos(Exception exception, HttpServletRequest request) {
        // No incluir los valores rechazados: pueden contener claves, tokens o datos personales.
        return respuesta(HttpStatus.BAD_REQUEST, "DATOS_INVALIDOS", "Solicitud invalida", request);
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public ResponseEntity<ErrorHttp> inexistente(Exception exception, HttpServletRequest request) {
        return respuesta(HttpStatus.NOT_FOUND, "NO_ENCONTRADO", "Ruta no encontrada", request);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorHttp> metodoNoPermitido(HttpRequestMethodNotSupportedException exception,
                                                       HttpServletRequest request) {
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED);
        String[] permitidos = exception.getSupportedMethods();
        if (permitidos != null) {
            builder.header(HttpHeaders.ALLOW, String.join(", ", permitidos));
        }
        return builder.body(new ErrorHttp(405, "METHOD_NOT_ALLOWED", "Metodo no permitido", request.getRequestURI()));
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorHttp> tipoNoSoportado(HttpMediaTypeNotSupportedException exception,
                                                     HttpServletRequest request) {
        return respuesta(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "Tipo de contenido no soportado", request);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorHttp> noAutenticado(AuthenticationException exception, HttpServletRequest request) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).header(HttpHeaders.WWW_AUTHENTICATE, "Bearer")
                .body(new ErrorHttp(401, "UNAUTHORIZED", "Token ausente o invalido", request.getRequestURI()));
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorHttp> denegado(AccessDeniedException exception, HttpServletRequest request) {
        return respuesta(HttpStatus.FORBIDDEN, "FORBIDDEN", "Acceso denegado", request);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorHttp> inesperado(Exception exception, HttpServletRequest request) {
        // Registrar el defecto en el servidor, sin trasladar al cliente la excepcion ni sus causas.
        log.error("Fallo inesperado al atender la solicitud de usuarios", exception);
        return respuesta(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR",
                "Error interno del servidor", request);
    }

    private ResponseEntity<ErrorHttp> respuesta(HttpStatus status, String error,
                                                String message, HttpServletRequest request) {
        return ResponseEntity.status(status)
                .body(new ErrorHttp(status.value(), error, message, request.getRequestURI()));
    }

    public record ErrorHttp(int status, String error, String message, String path) {
    }
}
