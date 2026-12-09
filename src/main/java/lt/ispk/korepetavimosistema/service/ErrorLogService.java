package lt.ispk.korepetavimosistema.service;

import jakarta.servlet.http.HttpServletRequest;
import lt.ispk.korepetavimosistema.model.ErrorLog;
import lt.ispk.korepetavimosistema.repository.ErrorLogRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.server.ResponseStatusException;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.security.Principal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Sistemos veikimo klaidų žurnalas (US-A06, NFR-AP2).
 * Kiekviena klaida įrašoma su laiku, tipu ir komponentu, kuriame ji įvyko.
 */
@Service
public class ErrorLogService {

    private static final String APP_PACKAGE = "lt.ispk.korepetavimosistema";
    private static final int MAX_MESSAGE = 1000;
    private static final int MAX_PATH = 500;
    private static final int MAX_SHORT = 255;
    private static final int MAX_STACK = 4000;
    private static final int HOURS_IN_DAY = 24;

    private final ErrorLogRepository errorLogRepository;

    public ErrorLogService(ErrorLogRepository errorLogRepository) {
        this.errorLogRepository = errorLogRepository;
    }

    /**
     * Įrašo klaidą. Komponentas – pirmoji sistemos klasė klaidos steke;
     * jei tokios nėra – užklausą apdorojęs valdiklis.
     */
    @Transactional
    public ErrorLog record(Throwable ex, HttpServletRequest request, Object handler) {
        ErrorLog log = new ErrorLog();
        log.setType(cut(ex.getClass().getSimpleName(), MAX_SHORT));
        log.setMessage(cut(ex.getMessage() == null ? "(be pranešimo)" : ex.getMessage(), MAX_MESSAGE));

        StackTraceElement frame = firstAppFrame(ex);
        if (frame != null) {
            log.setComponent(simpleName(frame.getClassName()));
            log.setSource(cut(simpleName(frame.getClassName()) + "." + frame.getMethodName()
                    + ":" + frame.getLineNumber(), MAX_SHORT));
        } else if (handler instanceof HandlerMethod method) {
            log.setComponent(method.getBeanType().getSimpleName());
            log.setSource(method.getBeanType().getSimpleName() + "." + method.getMethod().getName());
        } else {
            log.setComponent("Nežinomas");
        }

        if (request != null) {
            log.setHttpMethod(request.getMethod());
            log.setRequestPath(cut(request.getRequestURI(), MAX_PATH));
            Principal principal = request.getUserPrincipal();
            log.setUsername(principal == null ? null : cut(principal.getName(), MAX_SHORT));
        }
        log.setStackTrace(cut(stackTrace(ex), MAX_STACK));
        return errorLogRepository.save(log);
    }

    /** DI tiekėjo klaidos: be užklausų, dokumentų, API atsakymų ir raktų. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void recordAiFailure(String component, String type) {
        ErrorLog log = new ErrorLog();
        log.setType(cut(type, MAX_SHORT));
        log.setComponent(cut(component, MAX_SHORT));
        log.setMessage("DI operacija nepavyko. Techninės detalės neįtraukiamos dėl privatumo.");
        errorLogRepository.save(log);
    }

    public List<ErrorLog> list(String type) {
        return type == null || type.isBlank()
                ? errorLogRepository.findTop100ByOrderByOccurredAtDesc()
                : errorLogRepository.findTop100ByTypeOrderByOccurredAtDesc(type);
    }

    public List<String> types() {
        return errorLogRepository.findDistinctTypes();
    }

    public long countLast24Hours() {
        return errorLogRepository.countByOccurredAtAfter(LocalDateTime.now().minusHours(HOURS_IN_DAY));
    }

    public ErrorLog get(Long id) {
        return errorLogRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Klaidos įrašas nerastas"));
    }

    private static StackTraceElement firstAppFrame(Throwable ex) {
        for (StackTraceElement element : ex.getStackTrace()) {
            if (element.getClassName().startsWith(APP_PACKAGE)) {
                return element;
            }
        }
        return null;
    }

    /** Pašalina paketą ir Spring sugeneruotų proxy klasių priedus (pvz. $$SpringCGLIB$$0). */
    private static String simpleName(String className) {
        String name = className.substring(className.lastIndexOf('.') + 1);
        int proxy = name.indexOf('$');
        return proxy > 0 ? name.substring(0, proxy) : name;
    }

    private static String stackTrace(Throwable ex) {
        StringWriter writer = new StringWriter();
        ex.printStackTrace(new PrintWriter(writer));
        return writer.toString();
    }

    private static String cut(String value, int max) {
        if (value == null || value.length() <= max) {
            return value;
        }
        return value.substring(0, max);
    }
}
