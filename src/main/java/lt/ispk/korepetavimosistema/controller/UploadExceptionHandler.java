package lt.ispk.korepetavimosistema.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.support.RequestContextUtils;

/**
 * Per didelis failas (> 20 MB, NFR-VI6) atmetamas dar prieš controllerį.
 * Vietoj klaidos puslapio grąžiname naudotoją į tą pačią formą su paaiškinimu (VIR-P4).
 */
@ControllerAdvice
public class UploadExceptionHandler {

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String tooLarge(HttpServletRequest request) {
        FlashMap flash = RequestContextUtils.getOutputFlashMap(request);
        flash.put("error", "Failas per didelis – leidžiama įkelti iki 20 MB.");
        String referer = request.getHeader("Referer");
        boolean sameSite = referer != null && referer.contains("://" + request.getServerName());
        return "redirect:" + (sameSite ? referer : "/dashboard");
    }
}
