package lt.ispk.korepetavimosistema.ai;

import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.FileSystemResource;
import static org.junit.jupiter.api.Assertions.*;

class AiExtractionTest {
    @TempDir Path temp;

    @Test
    void extractTxtPdfDocx() throws Exception {
        Path txt = temp.resolve("lesson.txt");
        Files.writeString(txt, "Kvadratinės lygtys");
        assertEquals("Kvadratinės lygtys", AiText.extract(new FileSystemResource(txt), "lesson.txt"));
        Path pdf = temp.resolve("lesson.pdf");
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(); doc.addPage(page);
            try (PDPageContentStream out = new PDPageContentStream(doc, page)) {
                out.beginText(); out.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                out.newLineAtOffset(50, 700); out.showText("Algebra theorem"); out.endText();
            }
            doc.save(pdf.toFile());
        }
        String pdfText = AiText.extract(new FileSystemResource(pdf), "lesson.pdf");
        assertTrue(pdfText.contains("Algebra theorem"));
        assertTrue(pdfText.contains("[Puslapis 1]"));
        Path docx = temp.resolve("lesson.docx");
        try (XWPFDocument doc = new XWPFDocument(); var out = Files.newOutputStream(docx)) {
            doc.createParagraph().createRun().setText("Geometrija"); doc.write(out);
        }
        assertTrue(AiText.extract(new FileSystemResource(docx), "lesson.docx").contains("Geometrija"));
        assertEquals("", AiText.extract(new FileSystemResource(txt), "lesson.zip"));
    }

    @Test
    void utf8BomIsRemovedAndInvalidEncodingRejected() throws Exception {
        Path valid = temp.resolve("bom.txt");
        Files.writeString(valid, "\uFEFFLietuviškas tekstas");
        assertEquals("Lietuviškas tekstas", AiText.extract(new FileSystemResource(valid), "bom.txt"));
        Path invalid = temp.resolve("bad.txt");
        Files.write(invalid, new byte[]{(byte) 0xC3, 0x28});
        assertThrows(java.nio.charset.CharacterCodingException.class,
                () -> AiText.extract(new FileSystemResource(invalid), "bad.txt"));
    }

    @Test
    void invalidPdfAndExcessiveTextFailExplicitly() throws Exception {
        Path invalid = temp.resolve("invalid.pdf"); Files.writeString(invalid, "not pdf");
        assertThrows(java.io.IOException.class, () -> AiText.extract(new FileSystemResource(invalid), "invalid.pdf"));
        Path big = temp.resolve("large.txt"); Files.writeString(big, "a".repeat(240001));
        assertThrows(AiText.LimitExceeded.class, () -> AiText.extract(new FileSystemResource(big), "large.txt"));
    }
    @Test
    void zipExtractsSupportedDocumentsWithoutWritingEntriesToDisk() throws Exception {
        Path path = temp.resolve("lesson.zip");
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(path))) {
            zip.putNextEntry(new java.util.zip.ZipEntry("../vektoriai.txt"));
            zip.write("Vektorių suma".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
            zip.putNextEntry(new java.util.zip.ZipEntry("program.exe"));
            zip.write("NEINDEKSUOTI".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        }
        String text = AiText.extract(new FileSystemResource(path), "lesson.zip");
        assertTrue(text.contains("Vektorių suma"));
        assertTrue(text.contains("vektoriai.txt"));
        assertFalse(text.contains("NEINDEKSUOTI"));
        assertFalse(Files.exists(temp.getParent().resolve("vektoriai.txt")));
    }

    @Test
    void excessiveZipEntriesRejected() throws Exception {
        Path path = temp.resolve("many.zip");
        try (var zip = new java.util.zip.ZipOutputStream(Files.newOutputStream(path))) {
            for (int i = 0; i < 129; i++) {
                zip.putNextEntry(new java.util.zip.ZipEntry(i + ".bin"));
                zip.closeEntry();
            }
        }
        assertThrows(AiText.LimitExceeded.class, () -> AiText.extract(new FileSystemResource(path), "many.zip"));
    }
    @Test
    void extractsActualLegacyWordDocument() throws Exception {
        var resource = new org.springframework.core.io.ClassPathResource("fixtures/legacy.doc");
        String text = AiText.extract(resource, "legacy.doc");
        assertTrue(text.contains("Synthetic Word DOC fixture"));
    }
}
