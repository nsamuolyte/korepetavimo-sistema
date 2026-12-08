package lt.ispk.korepetavimosistema.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lt.ispk.korepetavimosistema.service.ErrorLogService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Component;
import org.springframework.web.ErrorResponse;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;

/**
 * Perima kiekvieną neapdorotą valdiklio išimtį ir įrašo ją į klaidų žurnalą (NFR-AP2).
 * Grąžina null, todėl toliau klaida apdorojama įprastai (rodomas error.html).
 * Naudotojo klaidos (4xx: nerastas puslapis, draudžiama prieiga, blogi duomenys)
 * į žurnalą neįrašomos – registruojamos tik sistemos veikimo klaidos (5xx).
 */
@Component
public class ErrorLoggingResolver implements HandlerExceptionResolver, Ordered {

    private static final Logger LOG = LoggerFactory.getLogger(ErrorLoggingResolver.class);
    private static final int SERVER_ERROR = 500;

    private final ErrorLogService errorLogService;

    public ErrorLoggingResolver(ErrorLogService errorLogService) {
        this.errorLogService = errorLogService;
    }

    @Override
    public ModelAndView resolveException(HttpServletRequest request, HttpServletResponse response,
                                         Object handler, Exception ex) {
        if (isServerError(ex)) {
            try {
                errorLogService.record(ex, request, handler);
            } catch (RuntimeException logFailure) {
                LOG.warn("Nepavyko įrašyti klaidos į žurnalą: {}", logFailure.getMessage());
            }
        }
        return null;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    static boolean isServerError(Exception ex) {
        if (ex instanceof AccessDeniedException
                || ex instanceof AuthenticationException
                || ex instanceof TypeMismatchException
                || ex instanceof HttpMessageNotReadableException) {
            return false;
        }
        if (ex instanceof ErrorResponse errorResponse) {
            return errorResponse.getStatusCode().is5xxServerError();
        }
        ResponseStatus annotation = AnnotatedElementUtils.findMergedAnnotation(ex.getClass(), ResponseStatus.class);
        if (annotation != null) {
            return annotation.code().value() >= SERVER_ERROR;
        }
        return true;
    }
}
