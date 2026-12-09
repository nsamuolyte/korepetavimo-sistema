package lt.ispk.korepetavimosistema.ai;

import java.io.IOException;
import java.io.ByteArrayInputStream;
import java.util.zip.ZipInputStream;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import java.util.List;
import java.util.Locale;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.core.io.Resource;

final class AiText {
    private static final int MAX_TEXT = 240_000;
    private AiText() { }

    static final class LimitExceeded extends IOException {
        LimitExceeded() { super("DI dokumento apdorojimo limitas viršytas"); }
    }

    private static String bounded(String text) throws IOException {
        if (text.length() > MAX_TEXT) { throw new LimitExceeded(); }
        return text;
    }

    private static final int MAX_FILE = 20 * 1024 * 1024;
    private static final int MAX_EXPANDED = 40 * 1024 * 1024;
    private static final int MAX_ENTRIES = 128;

    static String extract(Resource resource, String name) throws IOException {
        if (resource.contentLength() > MAX_FILE) { throw new LimitExceeded(); }
        try (var input = resource.getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_FILE + 1);
            if (bytes.length > MAX_FILE) { throw new LimitExceeded(); }
            String lower = name.toLowerCase(Locale.ROOT);
            return lower.endsWith(".zip") ? archive(bytes) : document(bytes, lower);
        }
    }

    private static String document(byte[] bytes, String lower) throws IOException {
        if (lower.endsWith(".pdf")) {
            try (var document = Loader.loadPDF(bytes)) {
                if (document.getNumberOfPages() > 300) { throw new LimitExceeded(); }
                StringBuilder out = new StringBuilder();
                var stripper = new PDFTextStripper();
                for (int page = 1; page <= document.getNumberOfPages(); page++) {
                    stripper.setStartPage(page); stripper.setEndPage(page);
                    String text = stripper.getText(document);
                    if (!text.isBlank()) { out.append("\n[Puslapis ").append(page).append("]\n").append(text); }
                    if (out.length() > MAX_TEXT) { throw new LimitExceeded(); }
                }
                return out.toString();
            }
        }
        if (lower.endsWith(".docx")) {
            validateOfficeArchive(bytes);
            try (var document = new XWPFDocument(new ByteArrayInputStream(bytes));
                 var extractor = new XWPFWordExtractor(document)) {
                return bounded(extractor.getText());
            }
        }
        if (lower.endsWith(".doc")) {
            try (var document = new HWPFDocument(new ByteArrayInputStream(bytes));
                 var extractor = new WordExtractor(document)) {
                return bounded(extractor.getText());
            }
        }
        if (lower.endsWith(".txt")) {
            if (bytes.length > MAX_TEXT * 4) { throw new LimitExceeded(); }
            return bounded(AiUtf8.decode(bytes));
        }
        return "";
    }

    /** No extraction to disk, no recursive ZIP processing, and all entries count toward limits. */
    private static String archive(byte[] bytes) throws IOException {
        StringBuilder out = new StringBuilder();
        int remaining = MAX_EXPANDED;
        int count = 0;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            java.util.zip.ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (++count > MAX_ENTRIES) { throw new LimitExceeded(); }
                int limit = Math.min(remaining, MAX_FILE);
                byte[] content = zip.readNBytes(limit + 1);
                if (content.length > limit) { throw new LimitExceeded(); }
                remaining -= content.length;
                if (!entry.isDirectory()) {
                    String name = entry.getName().replace('\\', '/');
                    String lower = name.toLowerCase(Locale.ROOT);
                    // Nested ZIPs and executable/unknown formats are intentionally ignored.
                    String text = document(content, lower);
                    if (!text.isBlank()) {
                        String filename = name.substring(name.lastIndexOf('/') + 1)
                                .replaceAll("[\\p{Cntrl}]", " ");
                        out.append("\n[Failas: ").append(AiPrivacy.limit(filename, 150)).append("]\n").append(text);
                        if (out.length() > MAX_TEXT) { throw new LimitExceeded(); }
                    }
                }
                zip.closeEntry();
            }
        }
        return out.toString();
    }

    private static void validateOfficeArchive(byte[] bytes) throws IOException {
        int count = 0;
        int remaining = MAX_EXPANDED;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            byte[] buffer = new byte[8192];
            while (zip.getNextEntry() != null) {
                if (++count > 512) { throw new LimitExceeded(); }
                int read;
                while ((read = zip.read(buffer)) != -1) {
                    remaining -= read;
                    if (remaining < 0) { throw new LimitExceeded(); }
                }
                zip.closeEntry();
            }
        }
    }

    static List<String> chunks(String input) {
        String text = input.replace('\u0000', ' ').strip();
        if (text.isBlank()) { return List.of(); }
        return org.springframework.ai.transformer.splitter.TokenTextSplitter.builder()
                .withChunkSize(500).withMinChunkLengthToEmbed(1).build()
                .apply(List.of(new org.springframework.ai.document.Document(text)))
                .stream().map(org.springframework.ai.document.Document::getText)
                .filter(part -> part != null && !part.isBlank()).toList();
    }
}
