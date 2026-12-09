package lt.ispk.korepetavimosistema.ai;

import java.util.UUID;
import lt.ispk.korepetavimosistema.repository.LearningMaterialRepository;
import lt.ispk.korepetavimosistema.repository.ProgressNoteRepository;
import lt.ispk.korepetavimosistema.service.FileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Tikra PostgreSQL/pgvector patikra; įjungti su AI_PG_TEST_URL po migracijų. */
@EnabledIfEnvironmentVariable(named = "AI_PG_TEST_URL", matches = ".+")
class AiPgVectorTest {
    @Test
    void t10RealSearchIsolatesStudentsAndDeletesVectors() {
        var ds = new DriverManagerDataSource(System.getenv("AI_PG_TEST_URL"),
                System.getenv("AI_PG_TEST_USER"), System.getenv("AI_PG_TEST_PASSWORD"));
        var db = new JdbcTemplate(ds);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        var gateway = mock(AiGateway.class);
        when(gateway.enabled()).thenReturn(true);
        when(gateway.embed("klausimas")).thenReturn(new float[]{1, 0});
        when(gateway.embed("kaip veikia fotosintezė?")).thenReturn(new float[]{1, 0});
        var index = new AiIndex(db, tx, mock(LearningMaterialRepository.class), mock(ProgressNoteRepository.class),
                mock(FileStorageService.class), gateway, "test", 0.35);
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            long tutor = user(db, "TUTOR");
            long a = user(db, "STUDENT");
            long b = user(db, "STUDENT");
            long noteA = note(db, tutor, a);
            long noteB = note(db, tutor, b);
            assertEquals("PENDING", db.queryForObject("SELECT state FROM ai_index_jobs WHERE student_id=?", String.class, a));
            var usage = new AiUsage(db, 2, 3, true);
            usage.take(a);
            usage.take(a);
            assertThrows(org.springframework.web.server.ResponseStatusException.class, () -> usage.take(a));
            usage.take(b);
            // Atskiri kanalai; pirmas įrašas negali apeiti kvotos.
            db.update("DELETE FROM ai_daily_budget WHERE day_bucket=(now() AT TIME ZONE 'UTC')::date");
            var budget = new AiBudget(db, 2, 10, 1, 4);
            assertThrows(AiBudget.Exhausted.class, () -> budget.reserve(AiBudget.Lane.INTERACTIVE, 11));
            budget.reserve(AiBudget.Lane.INTERACTIVE, 6);
            assertThrows(AiBudget.Exhausted.class, () -> budget.reserve(AiBudget.Lane.INTERACTIVE, 5));
            budget.reserve(AiBudget.Lane.INTERACTIVE, 4);
            assertThrows(AiBudget.Exhausted.class, () -> budget.reserve(AiBudget.Lane.INTERACTIVE, 0));
            budget.reserve(AiBudget.Lane.INDEX, 4);
            assertThrows(AiBudget.Exhausted.class, () -> budget.reserve(AiBudget.Lane.INDEX, 1));
            chunk(db, a, noteA, "A", "test", "[0.8,0.2]");
            chunk(db, b, noteB, "B secret", "test", "[1,0]");
            chunk(db, a, noteA, "old provider", "old", "[1,0,0]");
            var hits = index.search(a, "klausimas");
            assertEquals(1, hits.size());
            assertEquals("A", hits.getFirst().content());
            index.search(a, "klausimas");
            verify(gateway, times(1)).embed("klausimas");
            // Vektorius nepanašus, bet reikšmingas raktažodis leidžia rasti šaltinį.
            long lexicalNote = note(db, tutor, a);
            chunk(db, a, lexicalNote, "Fotosintezė gamina organines medžiagas", "test", "[-1,0]");
            long foreignLexical = note(db, tutor, b);
            chunk(db, b, foreignLexical, "Fotosintezė svetimas šaltinis", "test", "[-1,0]");
            var lexicalHits = index.search(a, "kaip veikia fotosintezė?");
            assertTrue(lexicalHits.stream().anyMatch(h -> h.content().startsWith("Fotosintezė gamina")));
            assertFalse(lexicalHits.stream().anyMatch(h -> h.content().contains("svetimas")));
            db.update("DELETE FROM progress_notes WHERE id IN (?,?)", lexicalNote, foreignLexical);
            db.update("UPDATE progress_notes SET note='Pakeista' WHERE id=?", noteA);
            assertTrue(index.search(a, "klausimas").isEmpty());
            assertEquals(4L, index.revision(a));
            assertTrue(index.incomplete(a));
            chunk(db, a, noteA, "A", "test", "[0.8,0.2]");
            db.update("DELETE FROM progress_notes WHERE id=?", noteA);
            assertTrue(index.search(a, "klausimas").isEmpty());
            assertEquals("B secret", index.search(b, "klausimas").getFirst().content());
            db.update("UPDATE ai_chunks SET embedding=CAST('[1,0,0]' AS vector) WHERE student_id=?", b);
            assertThrows(AiUnavailable.class, () -> index.search(b, "klausimas"));
        });
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {1536, 1024})
    void t10HnswAndSubjectSearchAreIsolated(int dimensions) {
        var ds = new DriverManagerDataSource(System.getenv("AI_PG_TEST_URL"),
                System.getenv("AI_PG_TEST_USER"), System.getenv("AI_PG_TEST_PASSWORD"));
        var db = new JdbcTemplate(ds);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        var gateway = mock(AiGateway.class);
        when(gateway.enabled()).thenReturn(true);
        float[] query = new float[dimensions]; query[0]=1;
        when(gateway.embed("tema")).thenReturn(query);
        var index = new AiIndex(db, tx, mock(LearningMaterialRepository.class), mock(ProgressNoteRepository.class),
                mock(FileStorageService.class), gateway, "v7-test", 0.55);
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            long tutor=user(db,"TUTOR"), a=user(db,"STUDENT"), b=user(db,"STUDENT");
            String vector=AiIndex.vector(query);
            for(int i=0;i<10;i++) {
                long own=note(db,tutor,a), other=note(db,tutor,b);
                chunk(db,a,own,"Matematika tema "+i,"v7-test",vector);
                chunk(db,b,other,"Svetima tema "+i,"v7-test",vector);
                db.update("UPDATE ai_chunks SET subject='Matematika' WHERE note_id IN (?,?)",own,other);
            }
            long physics=note(db,tutor,a);
            chunk(db,a,physics,"Fizika tema","v7-test",vector);
            db.update("UPDATE ai_chunks SET subject='Fizika' WHERE note_id=?",physics);
            var hits=index.search(a,"tema","tema","Matematika");
            assertEquals(8,hits.size());
            assertTrue(hits.stream().allMatch(h->h.content().startsWith("Matematika")));
            var single=index.search(a,"tema","tema","Fizika");
            assertEquals(1,single.size());
            assertEquals("Fizika tema",single.getFirst().content());
            assertTrue(index.search(a,"tema","tema","Chemija").isEmpty());
            assertEquals(java.util.List.of("Fizika","Matematika"),index.subjects(a));
            // Simulate unavailable local embeddings: only already-indexed own matching subject is returned.
            when(gateway.cloudChatConfigured()).thenReturn(true);
            when(gateway.embed("Matematika")).thenThrow(new AiGateway.ProviderFailure());
            var degraded = index.search(a, "Matematika", "Matematika", "Matematika");
            assertEquals(8, degraded.size());
            assertTrue(degraded.stream().allMatch(h -> h.lexicalOnly() && h.content().startsWith("Matematika")));
            when(gateway.embed("nesuprantu vektoriu temos")).thenThrow(new AiGateway.ProviderFailure());
            long ownVector = note(db,tutor,a), foreignVector = note(db,tutor,b);
            chunk(db,a,ownVector,"Vektorius turi ilgį ir kryptį", "v7-test",vector);
            chunk(db,b,foreignVector,"Vektorius svetimas šaltinis", "v7-test",vector);
            db.update("UPDATE ai_chunks SET subject='Matematika' WHERE note_id IN (?,?)",ownVector,foreignVector);
            var vectorHits = index.search(a,"nesuprantu vektoriu temos","nesuprantu vektoriu temos","Matematika");
            assertEquals(1, vectorHits.size());
            assertTrue(vectorHits.getFirst().lexicalOnly());
            assertEquals("Vektorius turi ilgį ir kryptį",vectorHits.getFirst().content());
            when(gateway.embed("neegzistuojantis")).thenThrow(new AiGateway.ProviderFailure());
            assertThrows(AiUnavailable.class, () -> index.search(a, "neegzistuojantis"));
        });
    }

    @Test
    void moderatedMaterialDeletionInvalidatesOnlyItsOwnVectorsAndKeepsAssignments() {
        var ds = new DriverManagerDataSource(System.getenv("AI_PG_TEST_URL"),
                System.getenv("AI_PG_TEST_USER"), System.getenv("AI_PG_TEST_PASSWORD"));
        var db = new JdbcTemplate(ds);
        var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        tx.executeWithoutResult(status -> {
            status.setRollbackOnly();
            long tutor = user(db, "TUTOR"), a = user(db, "STUDENT"), b = user(db, "STUDENT");
            long removed = material(db, tutor, a), kept = material(db, tutor, b);
            for (long[] pair : new long[][]{{a, removed}, {b, kept}}) {
                db.update("""
                        INSERT INTO ai_chunks(student_id,material_id,source_key,fingerprint,model_key,chunk_no,title,content,embedding)
                        VALUES (?,?,?,'test','test',0,'Tema','Vektoriai',CAST('[1,0]' AS vector))
                        """, pair[0], pair[1], "M" + pair[1]);
            }
            long assignment = db.queryForObject("""
                    INSERT INTO assignments(tutor_id,student_id,material_id,title,created_at)
                    VALUES (?,?,?,'Užduotis',now()) RETURNING id
                    """, Long.class, tutor, a, removed);
            db.update("DELETE FROM learning_materials WHERE id=?", removed);
            assertEquals(0, db.queryForObject("SELECT count(*) FROM ai_chunks WHERE material_id=?", Integer.class, removed));
            assertEquals(1, db.queryForObject("SELECT count(*) FROM ai_chunks WHERE material_id=?", Integer.class, kept));
            assertNull(db.queryForObject("SELECT material_id FROM assignments WHERE id=?", Long.class, assignment));
            assertEquals(2L, db.queryForObject("SELECT generation FROM ai_index_jobs WHERE student_id=?", Long.class, a));
            assertEquals(1L, db.queryForObject("SELECT generation FROM ai_index_jobs WHERE student_id=?", Long.class, b));
        });
    }

    private long material(JdbcTemplate db, long tutor, long student) {
        return db.queryForObject("""
                INSERT INTO learning_materials(tutor_id,student_id,title,original_file_name,stored_file_name,content_type,size_bytes,uploaded_at)
                VALUES (?,?,'Tema','tema.txt',?,'text/plain',8,now()) RETURNING id
                """, Long.class, tutor, student, UUID.randomUUID() + ".txt");
    }

    private long user(JdbcTemplate db, String role) {
        return db.queryForObject("INSERT INTO users(first_name,last_name,email,password_hash,role) VALUES ('Test','Test',?,'test',?) RETURNING id",
                Long.class, UUID.randomUUID() + "@test.invalid", role);
    }

    private long note(JdbcTemplate db, long tutor, long student) {
        return db.queryForObject("INSERT INTO progress_notes(tutor_id,student_id,topic,note,created_at) VALUES (?,?,'Tema','Pastaba',now()) RETURNING id",
                Long.class, tutor, student);
    }

    private void chunk(JdbcTemplate db, long student, long note, String content, String model, String vector) {
        db.update("""
                INSERT INTO ai_chunks(student_id,note_id,source_key,fingerprint,model_key,chunk_no,title,content,embedding)
                VALUES (?,?,?,'test',?,0,'Tema',?,CAST(? AS vector))
                """, student, note, "N" + note, model, content, vector);
    }
}
