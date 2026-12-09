package lt.ispk.korepetavimosistema.ai;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;
import lt.ispk.korepetavimosistema.model.LearningMaterial;
import lt.ispk.korepetavimosistema.repository.LearningMaterialRepository;
import lt.ispk.korepetavimosistema.repository.ProgressNoteRepository;
import lt.ispk.korepetavimosistema.service.FileStorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class AiIndex {
    private static final Logger LOG = LoggerFactory.getLogger(AiIndex.class);
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final LearningMaterialRepository materials;
    private final ProgressNoteRepository notes;
    private final FileStorageService storage;
    private final AiGateway ai;
    private final String modelKey;
    private final double threshold;
    @Value("${app.ai.embedding-dimensions:0}")
    private int expectedDimensions;
    private final AiQueryCache queryCache = new AiQueryCache(128, 60);


    public record Hit(String title, String content, Long materialId, Long noteId, boolean lexicalOnly) {
        public Hit(String title, String content, Long materialId, Long noteId) {
            this(title, content, materialId, noteId, false);
        }
    }
    private record Extracted(String text, String state) { }
    private record Source(String key, Long materialId, Long noteId, String title, String fingerprint, List<String> names) { }

    public AiIndex(JdbcTemplate db, TransactionTemplate tx, LearningMaterialRepository materials,
                   ProgressNoteRepository notes, FileStorageService storage, AiGateway ai,
                   @Value("${app.ai.index-key:none}") String modelKey,
                   @Value("${app.ai.similarity-threshold:0.55}") double threshold) {
        this.db = db;
        this.tx = tx;
        this.materials = materials;
        this.notes = notes;
        this.storage = storage;
        this.ai = ai;
        this.modelKey = modelKey;
        this.threshold = Math.max(0, Math.min(1, threshold));
    }

    String modelKey() { return modelKey; }

    /** Keičiasi po kiekvieno šaltinio pakeitimo ir perindeksavimo dėl modelio. */
    public long revision(Long studentId) {
        if (!ai.enabled()) { return 0; }
        Long revision = db.queryForObject("SELECT COALESCE((SELECT generation FROM ai_index_jobs WHERE student_id=?),0)", Long.class, studentId);
        return revision == null ? 0 : revision;
    }

    public boolean incomplete(Long studentId) {
        if (pending(studentId)) { return true; }
        Boolean unsupported = db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ai_chunks WHERE student_id=? AND model_key=? AND source_state<>'READY')
                """, Boolean.class, studentId, modelKey);
        return Boolean.TRUE.equals(unsupported);
    }

    static final class LeaseLost extends AiUnavailable {
        LeaseLost() { super("Indeksavimo užduotis pasikeitė."); }
    }

    private void renew(Long studentId, long generation, UUID token) {
        if (Thread.currentThread().isInterrupted()) { throw new LeaseLost(); }
        int count = db.update("""
                UPDATE ai_index_jobs SET lease_until=now()+interval '5 minutes'
                WHERE student_id=? AND generation=? AND lease_token=? AND state='PROCESSING' AND lease_until>now()
                """, studentId, generation, token);
        if (count != 1) { throw new LeaseLost(); }
    }

    /** Niekada nekviečiama iš asistento užklausos. */
    public void refresh(Long studentId, long generation, UUID token) {
        renew(studentId, generation, token);
        RuntimeException firstFailure = null;
        for (var material : materials.findByStudentIdOrderByUploadedAtDesc(studentId)) {
            renew(studentId, generation, token);
            String filename = material.getOriginalFileName().toLowerCase(java.util.Locale.ROOT);
            String revision = filename.endsWith(".doc") || filename.endsWith(".zip") ? "|extract-v16" : "";
            String fp = hash(material.getStoredFileName() + "|" + material.getTitle() + "|" + material.getDescription() + "|" + material.getSubject() + revision);
            Source source = new Source("M" + material.getId(), material.getId(), null, material.getTitle(), fp, AiKnownNames.of(material.getStudent(), material.getTutor()));
            try {
                if (!current(studentId, source)) {
                    Extracted extracted = read(material);
                    replace(studentId, source, extracted, generation, token);
                }
            } catch (LeaseLost | AiBudget.Exhausted e) { throw e; }
            catch (RuntimeException e) {
                if (firstFailure == null) { firstFailure = e; }
                LOG.warn("Medžiagos {} indeksavimas nepavyko: {}", material.getId(), e.getClass().getSimpleName());
            }
        }
        for (var note : notes.findByStudentIdOrderByCreatedAtDesc(studentId)) {
            renew(studentId, generation, token);
            String text = note.getTopic() + "\n" + note.getNote() + "\nBalas: " + note.getScore()
                    + " | Data: " + note.getCreatedAt();
            Source source = new Source("N" + note.getId(), null, note.getId(), note.getTopic(), hash(text), AiKnownNames.of(note.getStudent(), note.getTutor()));
            try {
                if (!current(studentId, source)) { replace(studentId, source, new Extracted(text, "READY"), generation, token); }
            } catch (LeaseLost | AiBudget.Exhausted e) { throw e; }
            catch (RuntimeException e) {
                if (firstFailure == null) { firstFailure = e; }
                LOG.warn("Pastabos indeksavimas nepavyko.");
            }
        }
        if (firstFailure != null) {
            AiUnavailable error = new AiUnavailable();
            error.initCause(firstFailure);
            throw error;
        }
    }

    private Extracted read(LearningMaterial material) {
        try {
            String text = AiText.extract(storage.load(FileStorageService.MATERIALS, material.getStoredFileName()),
                    material.getOriginalFileName());
            return text.isBlank() ? new Extracted("", "NO_TEXT") : new Extracted(material.getTitle() + "\n" + text, "READY");
        } catch (java.nio.charset.CharacterCodingException e) {
            return new Extracted("", "NO_TEXT");
        } catch (AiText.LimitExceeded e) {
            return new Extracted("", "LIMITED");
        } catch (java.io.IOException | RuntimeException e) {
            throw new AiUnavailable("Nepavyko nuskaityti mokymosi medžiagos.");
        }
    }

    /** Jei nauji šaltiniai dar neparuošti, neskubame teigti, kad informacijos nėra. */
    public boolean pending(Long studentId) {
        Boolean pending = db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ai_index_jobs WHERE student_id=? AND (state<>'READY' OR model_key<>?))
                """, Boolean.class, studentId, modelKey);
        return Boolean.TRUE.equals(pending);
    }

    public String status(Long studentId) {
        if (!ai.enabled()) { return "DI išjungtas arba nesukonfigūruotas."; }
        var states = db.queryForList("SELECT state FROM ai_index_jobs WHERE student_id=? AND model_key=?", String.class,
                studentId, modelKey);
        if (pending(studentId)) {
            return states.contains("FAILED") ? "Dalies medžiagos apdorojimas nepavyko. Bus bandoma dar kartą."
                    : "Medžiaga ruošiama DI paieškai. Pabandykite vėliau.";
        }
        Integer unsupported = db.queryForObject("SELECT count(*) FROM ai_chunks WHERE student_id=? AND model_key=? AND source_state IN ('NO_TEXT','LIMITED')", Integer.class, studentId, modelKey);
        return unsupported != null && unsupported > 0 ? "Paruošta. Kai kurie failai neturi palaikomo teksto arba viršija DI apdorojimo ribą (pvz., skenuotas PDF, nepalaikomas ZIP turinys ar per didelis tekstas)." : "Mokymosi medžiaga paruošta paieškai.";
    }

    private boolean current(Long studentId, Source source) {
        Integer count = db.queryForObject("""
                SELECT count(*) FROM ai_chunks WHERE student_id=? AND source_key=? AND model_key=? AND fingerprint=?
                """, Integer.class, studentId, source.key(), modelKey, source.fingerprint());
        return count != null && count > 0;
    }

    private void replace(Long studentId, Source source, Extracted extracted, long generation, UUID token) {
        List<String> parts = AiText.chunks(AiPrivacy.redactNames(extracted.text(), source.names()));
        List<String> vectors = new ArrayList<>();
        for (int start = 0; start < parts.size(); start += 32) {
            renew(studentId, generation, token);
            List<String> batch = parts.subList(start, Math.min(start + 32, parts.size()));
            List<float[]> embeddings = ai.embedBatch(batch);
            if (embeddings == null || embeddings.size() != batch.size()) { throw new AiUnavailable(); }
            for (float[] embedding : embeddings) { validateDimensions(embedding); vectors.add(vector(embedding)); }
        }
        if (!vectors.isEmpty()) {
            long dimensions = vectors.getFirst().chars().filter(c -> c == ',').count();
            if (vectors.stream().anyMatch(v -> v.chars().filter(c -> c == ',').count() != dimensions)) {
                throw new AiUnavailable("DI tiekėjas grąžino nesuderinamus vektorius.");
            }
        }
        tx.executeWithoutResult(status -> {
            // Ta pati užraktų tvarka kaip šaltinio redagavime: šaltinis, tada eilė.
            var sourceRows = source.materialId() != null
                    ? db.queryForList("SELECT id FROM learning_materials WHERE id=? AND student_id=? FOR SHARE", Long.class, source.materialId(), studentId)
                    : db.queryForList("SELECT id FROM progress_notes WHERE id=? AND student_id=? FOR SHARE", Long.class, source.noteId(), studentId);
            if (sourceRows.isEmpty()) { throw new AiUnavailable("Šaltinis pašalintas."); }
            var owned = db.queryForList("SELECT student_id FROM ai_index_jobs WHERE student_id=? AND generation=? AND lease_token=? AND state='PROCESSING' AND lease_until>now() FOR UPDATE", Long.class, studentId, generation, token);
            if (owned.isEmpty()) { throw new LeaseLost(); }
            db.update("DELETE FROM ai_chunks WHERE student_id=? AND source_key=?", studentId, source.key());
            if (parts.isEmpty()) { insert(studentId, source, 0, "", null, "READY".equals(extracted.state()) ? "NO_TEXT" : extracted.state()); }
            for (int i = 0; i < parts.size(); i++) { insert(studentId, source, i, parts.get(i), vectors.get(i), "READY"); }
            updateMetadata(studentId, source);
        });
    }

    private void insert(Long studentId, Source source, int number, String text, String embedding, String state) {
        db.update("""
                INSERT INTO ai_chunks(student_id,material_id,note_id,source_key,fingerprint,model_key,chunk_no,title,content,embedding,source_state)
                VALUES (?,?,?,?,?,?,?,?,?,CAST(? AS vector),?)
                """, studentId, source.materialId(), source.noteId(), source.key(), source.fingerprint(), modelKey,
                number, AiPrivacy.limit(AiPrivacy.redactNames(source.title(), source.names()), 250), text, embedding, state);
    }

    private void updateMetadata(Long studentId, Source source) {
        // Metadata derives only from existing source relations.
        db.update("""
                UPDATE ai_chunks c SET tutor_id=m.tutor_id,source_type='MATERIAL',subject=m.subject
                FROM learning_materials m WHERE c.material_id=m.id AND c.student_id=m.student_id
                    AND c.student_id=? AND c.source_key=? AND c.model_key=?
                """, studentId, source.key(), modelKey);
        db.update("""
                UPDATE ai_chunks c SET tutor_id=n.tutor_id,source_type='NOTE',lesson_id=l.id,
                    subject=l.subject,lesson_date=l.start_time
                FROM progress_notes n LEFT JOIN lessons l ON l.id=n.lesson_id AND l.student_id=n.student_id AND l.tutor_id=n.tutor_id
                WHERE c.note_id=n.id AND c.student_id=n.student_id
                    AND c.student_id=? AND c.source_key=? AND c.model_key=?
                """, studentId, source.key(), modelKey);
    }

    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60000)
    public void expireQueryCache() { queryCache.clearExpired(); }

    public List<Hit> search(Long studentId, String question) { return search(studentId, question, question); }

    public List<Hit> search(Long studentId, String question, String lexicalQuestion) {
        return search(studentId, question, lexicalQuestion, "");
    }

    public List<String> subjects(Long studentId) {
        if (!ai.enabled()) { return List.of(); }
        return db.queryForList("SELECT DISTINCT subject FROM ai_chunks WHERE student_id=? AND model_key=? AND subject IS NOT NULL ORDER BY subject", String.class, studentId, modelKey);
    }

    public List<Hit> search(Long studentId, String question, String lexicalQuestion, String subject) {
        Boolean available = db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ai_chunks WHERE student_id=? AND model_key=? AND embedding IS NOT NULL AND source_state='READY'
                    AND (CAST(? AS text)='' OR subject=?))
                """, Boolean.class, studentId, modelKey, subject, subject);
        if (!Boolean.TRUE.equals(available)) { return List.of(); }
        String safe = AiPrivacy.redact(question);
        boolean cacheable = question.equals(lexicalQuestion);
        long embeddingStarted = System.nanoTime();
        float[] query = cacheable ? queryCache.get(studentId, modelKey, safe) : new float[0];
        boolean cached = query.length > 0;
        try { if (!cached) { query = ai.embed(safe); } }
        catch (AiGateway.ProviderFailure e) {
            if (!ai.cloudChatConfigured()) { throw e; }
            // Same student, model generation and subject. Never mix embeddings or send unindexed documents.
            return searchLexicalOnly(studentId, lexicalQuestion, subject);
        }
        finally { AiRagTelemetry.embedding(embeddingStarted, cached); }
        validateDimensions(query);
        String v = vector(query);
        Boolean compatible = db.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM ai_chunks WHERE student_id=? AND model_key=? AND embedding IS NOT NULL AND vector_dims(embedding)<>?)
                """, Boolean.class, studentId, modelKey, query.length);
        if (Boolean.TRUE.equals(compatible)) {
            queryCache.remove(studentId, modelKey, safe);
            throw new AiUnavailable("DI vektoriai nesuderinami. Reikia perindeksuoti medžiagą.");
        }
        if (!cached && cacheable) { queryCache.put(studentId, modelKey, safe, query); }
        String lexical = AiSearchTerms.prefixQuery(lexicalQuestion);
        if (query.length == 1536 || query.length == 1024) {
            List<Hit> fast = searchHnsw(studentId, v, lexical, subject, query.length);
            if (fast.size() == 8) { return fast; }
        }
        // Atskira ribota raktažodžių šaka leidžia PostgreSQL naudoti esamą GIN indeksą.
        // Abi šakos pirmiausia apribotos mokiniu, modeliu ir dimensija; galutinė atranka taip pat iš scoped.
        return db.query("""
                WITH scoped AS MATERIALIZED (
                  SELECT id,title,content,material_id,note_id,embedding FROM ai_chunks
                  WHERE student_id=? AND model_key=? AND embedding IS NOT NULL AND source_state='READY'
                    AND vector_dims(embedding)=? AND (CAST(? AS text)='' OR subject=?)
                ), semantic AS (
                  SELECT id, embedding <=> CAST(? AS vector) AS distance FROM scoped
                ), lex AS (
                  SELECT id,ts_rank_cd(ai_lexical_vector(content),to_tsquery('simple',?)) AS score
                  FROM ai_chunks WHERE student_id=? AND model_key=? AND embedding IS NOT NULL AND source_state='READY'
                    AND vector_dims(embedding)=? AND (CAST(? AS text)='' OR subject=?) AND ai_lexical_vector(content) @@ to_tsquery('simple',?)
                  ORDER BY score DESC,id LIMIT 24
                )
                SELECT s.title,s.content,s.material_id,s.note_id FROM scoped s
                JOIN semantic v ON v.id=s.id LEFT JOIN lex l ON l.id=s.id
                WHERE v.distance <= ? OR l.id IS NOT NULL
                ORDER BY (1-v.distance)+LEAST(COALESCE(l.score,0),1)*0.2 DESC,s.id LIMIT 8
                """, (rs, row) -> new Hit(rs.getString("title"), rs.getString("content"),
                rs.getObject("material_id", Long.class), rs.getObject("note_id", Long.class)),
                studentId, modelKey, query.length, subject, subject, v, lexical,
                studentId, modelKey, query.length, subject, subject, lexical, 1 - threshold);
    }

    private List<Hit> searchLexicalOnly(Long studentId, String question, String subject) {
        String lexical = AiSearchTerms.prefixQuery(question);
        if (lexical.isBlank()) { throw new AiUnavailable("Vektorinė paieška laikinai nepasiekiama."); }
        List<Hit> hits = db.query("""
                SELECT title,content,material_id,note_id FROM ai_chunks
                WHERE student_id=? AND model_key=? AND source_state='READY' AND embedding IS NOT NULL
                    AND (CAST(? AS text)='' OR subject=?)
                    AND ai_lexical_vector(content) @@ to_tsquery('simple',?)
                ORDER BY ts_rank_cd(ai_lexical_vector(content),to_tsquery('simple',?)) DESC,id LIMIT 8
                """, (rs, row) -> new Hit(rs.getString("title"), rs.getString("content"),
                rs.getObject("material_id", Long.class), rs.getObject("note_id", Long.class), true),
                studentId, modelKey, subject, subject, lexical, lexical);
        AiRagTelemetry.lexicalFallback();
        if (hits.isEmpty()) { throw new AiUnavailable("Vektorinė paieška laikinai nepasiekiama. Raktažodžiais šaltinio nerasta."); }
        return hits;
    }

    /** Exact fallback in search() protects recall for selective student filters. */
    private List<Hit> searchHnsw(Long studentId, String vector, String lexical, String subject, int dimensions) {
        if (dimensions != 1536 && dimensions != 1024) { throw new IllegalArgumentException("Unsupported HNSW dimension"); }
        String sql = """
                WITH nearest AS MATERIALIZED (
                    SELECT id FROM ai_chunks
                    WHERE student_id=? AND model_key=? AND source_state='READY' AND vector_dims(embedding)=1536
                        AND (CAST(? AS text)='' OR subject=?)
                    ORDER BY embedding::vector(1536) <=> CAST(? AS vector(1536)) LIMIT 24
                ), lex AS MATERIALIZED (
                    SELECT id,ts_rank_cd(ai_lexical_vector(content),to_tsquery('simple',?)) AS score
                    FROM ai_chunks WHERE student_id=? AND model_key=? AND source_state='READY'
                        AND vector_dims(embedding)=1536 AND (CAST(? AS text)='' OR subject=?)
                        AND ai_lexical_vector(content) @@ to_tsquery('simple',?)
                    ORDER BY score DESC,id LIMIT 24
                ), candidates AS (
                    SELECT id FROM nearest UNION SELECT id FROM lex
                ), scored AS (
                    SELECT c.id,c.title,c.content,c.material_id,c.note_id,l.score,
                        c.embedding::vector(1536) <=> CAST(? AS vector(1536)) AS distance
                    FROM ai_chunks c JOIN candidates a ON a.id=c.id LEFT JOIN lex l ON l.id=c.id
                    WHERE c.student_id=? AND c.model_key=? AND c.source_state='READY' AND vector_dims(c.embedding)=1536
                        AND (CAST(? AS text)='' OR c.subject=?)
                )
                SELECT title,content,material_id,note_id FROM scored
                WHERE distance<=? OR score IS NOT NULL
                ORDER BY (1-distance)+LEAST(COALESCE(score,0),1)*0.2 DESC,id LIMIT 8
                """.replace("1536", Integer.toString(dimensions));
        return db.query(sql, (rs, row) -> new Hit(rs.getString("title"), rs.getString("content"),
                rs.getObject("material_id", Long.class), rs.getObject("note_id", Long.class)),
                studentId, modelKey, subject, subject, vector, lexical,
                studentId, modelKey, subject, subject, lexical, vector,
                studentId, modelKey, subject, subject, 1 - threshold);
    }

    /** Tikrinama, ar atsakymo generavimo metu šaltinis nebuvo pašalintas/redaguotas. */
    public boolean stillCurrent(Long studentId, List<Hit> hits) {
        for (Hit hit : hits) {
            Boolean present = db.queryForObject("""
                    SELECT EXISTS(SELECT 1 FROM ai_chunks WHERE student_id=? AND model_key=?
                        AND material_id IS NOT DISTINCT FROM CAST(? AS bigint)
                        AND note_id IS NOT DISTINCT FROM CAST(? AS bigint) AND content=? AND title=?)
                    """, Boolean.class, studentId, modelKey, hit.materialId(), hit.noteId(), hit.content(), hit.title());
            if (!Boolean.TRUE.equals(present)) { return false; }
        }
        return true;
    }

    private void validateDimensions(float[] values) {
        if (expectedDimensions > 0 && (values == null || values.length != expectedDimensions)) {
            throw new AiUnavailable("DI vektoriaus dimensija neatitinka konfigūracijos.");
        }
    }

    static String vector(float[] values) {
        if (values == null || values.length == 0 || values.length > 16000) { throw new AiUnavailable(); }
        StringBuilder text = new StringBuilder("[");
        double norm = 0;
        for (float value : values) {
            if (!Float.isFinite(value)) { throw new AiUnavailable(); }
            if (text.length() > 1) { text.append(','); }
            text.append(value);
            norm += (double) value * value;
        }
        if (norm == 0) { throw new AiUnavailable(); }
        return text.append(']').toString();
    }

    private static String hash(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
