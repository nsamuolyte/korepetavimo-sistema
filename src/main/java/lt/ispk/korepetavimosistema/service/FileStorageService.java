package lt.ispk.korepetavimosistema.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * Mokymosi medžiagos ir pateiktų darbų failų saugojimas diske (NFR-VI6).
 * Leidžiami formatai: PDF, TXT, ZIP, DOC, DOCX; didžiausias dydis – 20 MB.
 */
@Service
public class FileStorageService {

    public static final String MATERIALS = "materials";
    public static final String SUBMISSIONS = "submissions";

    public static final long MAX_FILE_SIZE = 20L * 1024 * 1024;
    public static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "txt", "zip", "doc", "docx");

    private static final int MAX_NAME_LENGTH = 200;
    private static final Logger log = LoggerFactory.getLogger(FileStorageService.class);

    private final Path root;

    public FileStorageService(@Value("${app.uploads.dir:uploads}") String uploadsDir) {
        this.root = Paths.get(uploadsDir).toAbsolutePath().normalize();
    }

    /** Patikrina ir išsaugo naudotojo įkeltą failą. */
    public StoredFile store(MultipartFile file, String folder) {
        if (file == null || file.isEmpty()) {
            throw new LearningException("Pasirinkite failą.");
        }
        validateSize(file.getSize());
        String original = cleanName(file.getOriginalFilename());
        String extension = requireAllowedExtension(original);
        String storedName = UUID.randomUUID() + "." + extension;

        Path target = prepareTarget(folder, storedName);
        try (InputStream in = file.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("Nepavyko išsaugoti failo " + original, e);
        }
        return new StoredFile(original, storedName, contentTypeOf(file.getContentType()), file.getSize());
    }

    /** Išsaugo failą iš baitų masyvo (naudojama demonstraciniams duomenims). */
    public StoredFile storeBytes(String folder, String originalName, byte[] content, String contentType) {
        validateSize(content.length);
        String original = cleanName(originalName);
        String extension = requireAllowedExtension(original);
        String storedName = UUID.randomUUID() + "." + extension;
        try {
            Files.write(prepareTarget(folder, storedName), content);
        } catch (IOException e) {
            throw new UncheckedIOException("Nepavyko išsaugoti failo " + original, e);
        }
        return new StoredFile(original, storedName, contentTypeOf(contentType), content.length);
    }

    public Resource load(String folder, String storedName) {
        Path path = resolve(folder, storedName);
        if (!Files.isReadable(path)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Failas nerastas");
        }
        return new FileSystemResource(path);
    }

    public void delete(String folder, String storedName) {
        if (storedName == null) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(folder, storedName));
        } catch (IOException e) {
            log.warn("Nepavyko ištrinti failo {}/{}: {}", folder, storedName, e.getMessage());
        }
    }

    // ---------- Pagalbiniai metodai ----------

    private static void validateSize(long size) {
        if (size > MAX_FILE_SIZE) {
            throw new LearningException("Failas per didelis – leidžiama įkelti iki 20 MB.");
        }
    }

    private static String requireAllowedExtension(String fileName) {
        String extension = extension(fileName);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new LearningException(
                    "Netinkamas failo formatas. Leidžiami formatai: PDF, TXT, ZIP, DOC, DOCX.");
        }
        return extension;
    }

    private Path prepareTarget(String folder, String storedName) {
        Path target = resolve(folder, storedName);
        try {
            Files.createDirectories(target.getParent());
        } catch (IOException e) {
            throw new UncheckedIOException("Nepavyko sukurti aplanko " + target.getParent(), e);
        }
        return target;
    }

    /** Kelias saugyklos viduje; neleidžia išeiti už jos ribų („../“). */
    private Path resolve(String folder, String storedName) {
        Path path = root.resolve(folder).resolve(storedName).normalize();
        if (!path.startsWith(root)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Neteisingas failo kelias");
        }
        return path;
    }

    static String cleanName(String name) {
        if (name == null || name.isBlank()) {
            return "failas";
        }
        String normalized = name.replace('\\', '/');
        String base = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
        if (base.isEmpty()) {
            return "failas";
        }
        return base.length() > MAX_NAME_LENGTH ? base.substring(base.length() - MAX_NAME_LENGTH) : base;
    }

    static String extension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 ? "" : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String contentTypeOf(String contentType) {
        return contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType;
    }

    /** Žmogui suprantamas failo dydis, pvz. „1,2 MB“. */
    public static String humanSize(Long bytes) {
        if (bytes == null) {
            return "";
        }
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024L * 1024) {
            return String.format(Locale.forLanguageTag("lt-LT"), "%.0f KB", bytes / 1024.0);
        }
        return String.format(Locale.forLanguageTag("lt-LT"), "%.1f MB", bytes / (1024.0 * 1024));
    }
}
