# Sprintas 3 – DI pagal II sprinto specifikaciją (V7)

Pagrindas: `404_Team_Name_Not_Found_II_sprintas.docx`, 9, 10, 11, 12, 13 lentelės, FR-39–45, NFR-VI5/T2/A6/R3/N2/AP1 ir T-09–T-12. Išlaikyti ankstesni A–D moduliai, V1–V8 migracijos, V6 PMD pataisa bei `setup.cmd` 60 s laukimas. V9 pridedama atskirai; suderinti numerį su komandos naujausiu main, jeigu jis jau užimtas.

## Windows: paleidimo seka

1. Išarchyvuoti projektą. Jeigu jau naudojote ankstesnį projektą, išsaugoti originalų `.env`, `uploads/`, DB tomą ir atsarginę kopiją. Netrinti Docker volume. Nukopijuoti tik projekto failus arba pritaikyti kaupiamąjį patch tik originaliai bazei. Naujas ZIP neturi gyvos DB ar slaptažodžių.
2. CMD kataloge, kuriame yra `pom.xml`, vykdyti `setup.cmd`. Java, Docker, Maven bibliotekos, testai, PMD ir Checkstyle; po jų PostgreSQL migracijos ir pgvector testai atskiroje laikinoje DB. Šiam etapui API rakto nereikia.
3. `setup.cmd ai` – atskiras pasirinktinai vykdomas Ollama diegimas per WinGet ir `qwen3:8b` atsisiuntimas (~5 GB). Nenaudojamos mokamos užklausos. Jei WinGet ar modelio diegimas prašo leidimo, patvirtinti Windows lange. Vietinis serveris turi klausyti `localhost:11434`.
4. Gauti OpenAI API raktą https://platform.openai.com/api-keys ir pasirūpinti API atsiskaitymu. `notepad .env` – įrašyti `OPENAI_API_KEY=...` (niekada į Git ar žurnalą). `setup.cmd aicheck` atlieka vieną sintetinį embedding API kvietimą, tikrina atsakymą ir 1536 dimensijas; tai gali kainuoti nedidelę sumą.
5. `setup.cmd startdev` – Ollama `qwen3:8b` atsakymams, OpenAI `text-embedding-3-small` vektorizavimui. `setup.cmd startprod` – OpenAI abiem operacijoms, testavimui lokaliai; tai savaime nėra produkcinis diegimas ar saugi aplinka realiems mokinių duomenims. `setup.cmd start` – pagal jūsų `.env` konfigūraciją. Atidaryti http://localhost:8080.

### Nustatymai per .env (naudojant setup.cmd start)

```properties
# DEV / TEST realiems DI bandymams
AI_CHAT_PROVIDER=ollama
AI_EMBEDDING_PROVIDER=openai
AI_OLLAMA_CHAT_MODEL=qwen3:8b
AI_OPENAI_CHAT_MODEL=gpt-4.1-mini
AI_OPENAI_EMBEDDING_MODEL=text-embedding-3-small
AI_EMBEDDING_DIMENSIONS=1536
AI_SIMILARITY_THRESHOLD=0.55
OPENAI_API_KEY=replace-me
```

PROD konfigūracija: pakeisti `AI_CHAT_PROVIDER=openai`. Tas pats embedding modelis ir indeksavimo raktas išlieka, todėl pakeitus vien pokalbių modelį medžiagos nereikia vektorizuoti iš naujo. `gpt-4.1-mini` yra konfigūruojamas mūsų pasirinkimas, ne dokumente patvirtintas konkretus modelio variantas. Norint išjungti DI, nustatyti abu `AI_CHAT_PROVIDER=none` ir `AI_EMBEDDING_PROVIDER=none`; senasis `AI_PROVIDER` naudojamas kaip atsarginis nustatymas tik jei atskirų nėra. JUnit mock/H2 testai išjungia tikrus modelius. `AI_PROVIDER=ollama` su `nomic-embed-text` būtų nedokumentuota alternatyva, jai reikia atskirai nustatyti realią vektoriaus dimensiją ir perindeksuoti.

Ollama numatytasis kontekstas nustatytas 8192, thinking išjungtas, siekiant mažesnės delsos. 6 s tikslą reikia išmatuoti, ne garantuoti. OpenAI API naudojamas net DEV, todėl prieš realių asmens duomenų perdavimą būtinas teisėtas pagrindas, tiekėjo sąlygų ir organizacijos privatumo patikra. Demonstracijai naudoti tik sintetinius duomenis.

## Atitiktis dokumentui

| Specifikacija | V7 įgyvendinimas | Pastaba |
|---|---|---|
| A1 | Patvari asinchroninė PostgreSQL eilė ir trigeriai | Patikimesnė už vien @Async; šaltinio redagavimas/šalinimas panaikina senus fragmentus. |
| A2 | PDFBox, POI, UTF-8 TXT | Sąmoningai išlaikyti ankstesni testuoti skaitytuvai ir PDF puslapių žymėjimas vietoj Apache Tika; dokumentą suderinti su komanda. DOC/ZIP gali būti įkelti, bet DI jų neindeksuoja. |
| A3 | Spring AI TokenTextSplitter, 500 žetonų | CL100K_BASE; konteksto dydis įvertinamas ta pačia koduote. |
| A4 | student_id, tutor_id, lesson_id, lesson_date, source_type, subject | Sistemos domenas neturi subject_id esybės; dalykas yra Lesson.subject tekstas. Nepriskiriame nežinomų pamokų/dalykų dokumentams; filtras taikomas susietoms pastaboms. |
| A5/B2 | OpenAI text-embedding-3-small, 1536 dimensijos | Vektorių validacija indeksuojant ir ieškant. |
| A6/B3 | JDBC + pgvector, HNSW išraiškos indeksas 1536 dimensijoms | Išlaikytos ai_chunks lentelė, tiesioginė SQL prieigos kontrolė, FK, GIN. PgVectorStore/JSONB vector_store nėra įdiegti; reikia dokumentacijos pagrindimo arba komandos sprendimo. HNSW kandidatų paieška, kai rezultatų nepakanka – tiksli paieška. |
| B1 | Spring Security + LearningAccessService | Asistentas tik mokiniui; filtras pagal student_id abiejose paieškos šakose. |
| B3 | Top-8, kosinusinis panašumas 0,55 | Hibridinė paieška palikta; tekstiniai atitikmenys gali būti atrenkami atskirai. Realiai patikrinti Hit@8 ir SQL planą. |
| B4 | AiContext, iki 3000 konteksto žetonų | Jei nėra fragmentų – LLM nekviečiamas. Citatos susietos su faktiškai perduotu kontekstu. |
| FR-39–45 | Ankstesnis rekomendavimas, pažangos metrikos, RAG su citatomis | Semantinis atsakymų pagrįstumas ir atsisakymo kokybė vertinami realiais modeliais. |
| NFR-T2 | Atskirai konfigūruojami ChatModel ir EmbeddingModel | Realūs DEV ir PROD paleidimai dar turi būti patikrinti. |
| NFR-N2 | 5,5 s vidinis operacijų biudžetas, k6, serverio žurnalas | Neįrodo sėkmingų atsakymų P95 < 6 s. |

Žinomų mokinio, globėjo ir korepetitoriaus vardų bei kontaktų maskavimas išplėstas, tačiau tai nėra pilna anonimizacija: linksniuoti/kitų asmenų vardai ir laisvos formos mokėjimo duomenys gali likti. Nesiųsti realių nepilnamečių duomenų į išorinį API demonstracijos metu. Programiškai patikrinama citata, o semantinis pagrįstumas vertinamas rankiniu būdu.

## RAG žurnalas

V9 `rag_query_log` saugo užklausos UUID, laiką, tiekėją/modelį, embedding, paieškos ir generavimo trukmę, bendrą delsą, fragmentų ir šaltinių skaičių, podėlio panaudojimą, rezultato būseną ir žetonų įverčius (ne faktinius tiekėjo sąskaitos žetonus). Pagal nutylėjimą nekaupia klausimo, atsakymo, mokinio ID ar teksto. `AI_EVAL_TRACE=true` tik sintetinėje aplinkoje papildomai įjungia šaltinių ID atsekamumą ir atsakymo HTTP antraštes, reikalingas Hit@8 matuoti. Išjungti po vertinimo. `AI_RAG_LOG_ENABLED=false` išjungia DB įrašymą. Serverio trukmė fiksuojama prieš žurnalo įrašymą; k6/HTTP skriptas matuoja ir HTTP bei žurnalo pridėtinę trukmę.

```sql
SELECT chat_provider, chat_model, status, count(*),
       percentile_cont(0.95) WITHIN GROUP (ORDER BY latency_ms) AS p95_ms
FROM rag_query_log
GROUP BY chat_provider, chat_model, status;
```

## Vertinimas: 13 lentelė

`perf/rag-eval/` – 12 sintetinių trumpų pamokų TXT, 60 žinomų klausimų (30 matematikos ir 30 fizikos), 10 klausimų be atsakymo, 1 svetimo mokinio duomenų scenarijus. Trumpa pamoka = vienas tikslinis fragmentas; faktai parengti demonstracijai, korepetitoriai dar turi patvirtinti testinį rinkinį. Jokio išgalvoto matavimo.

Python 3 standartinė biblioteka, be pip priklausomybių. Iš projekto šaknies (tik sintetinė DB, demo paskyros; pasiruošimas įkelia testinę medžiagą per realų korepetitoriaus endpointą):

```cmd
py -3 perf\rag-eval\evaluate.py prepare --synthetic-only --out perf\rag-eval\results\prepared
```

Įvesti demonstracinės paskyros slaptažodį (`Demo12345` naujoje demo DB). Patikrinti, kad abiejų mokinių indeksavimo būsena paruošta. `.env` nustatyti `AI_EVAL_TRACE=true`, iš naujo paleisti `setup.cmd startdev`, tuomet naujame CMD:

```cmd
py -3 perf\rag-eval\evaluate.py run --synthetic-only --mapping perf\rag-eval\results\prepared\sources.json --out perf\rag-eval\results\dev
```

Tada sustabdyti aplikaciją, paleisti `setup.cmd startprod` ir vykdyti tą pačią imtį su `--out perf\rag-eval\results\prod`. Tas pats DB ir embedding modelis. Įrašai `results.csv`, `summary.json`, `review.csv`; daliniai rezultatai išsaugomi vykdymo metu. `review.csv` 30 fiksuotų atsakymų ranka įrašyti `total_claims`, `supported_claims` (skaičiuojami atskiri patikrinami teiginiai, kurie turi citatą ir atitinka tikrą šaltinį). Tada `py -3 perf\rag-eval\evaluate.py review --out perf\rag-eval\results\dev` ir analogiškai PROD. Jei atsakymų nepakanka, vertinimas blokuojamas, o ne išgalvojamas.

Tikslai: Hit@8 >= 0.80; pagrįstų teiginių >= 0.90; atsisakymai 10/10; 0 svetimų fragmentų; P95 < 6000 ms; tiekėjo perjungimo regresijos be verslo logikos pakeitimų. HTTP klaidos, neteisingas atsakymo tipas ir laiko ribos pažeidimai taip pat registruojami. Palyginant GPU išteklius naudoti `nvidia-smi` ir `ollama ps` DEV režime; šio rinkinio skriptas automatiškai GPU/RAM nematuoja.

T-09: `evaluate.py run` abiem konfigūracijoms; T-10: `setup.cmd dbtest` ir svetimo šaltinio scenarijus; T-11: `setup.cmd startdev` / `startprod`, tie patys testai ir įvestys; T-12: atjungti Ollama ryšį kontroliuojamoje testinėje aplinkoje, patikrinti DI klaidą ir `/login`, `/lessons`, rezervacijas, tuomet atkurti. Mock testas jau yra; realaus sutrikimo scenarijų reikia paleisti. `setup.cmd perf` paruošia k6; `k6 run perf/ai-assistant.js` su sintetinių paskyrų ir medžiagą atitinkančių klausimų nustatymais. Vykdant realius API testus įvertinti dienos kvotas ir kainą.

## Žinomi nepatvirtinti dalykai

Visos naujos V7 Java priklausomybės / API naudojimas turi praeiti pilną Maven kompiliavimą, JUnit, PMD ir Checkstyle Windows aplinkoje. PostgreSQL V9/HNSW ir tiekėjų paleidimai nėra patvirtinti iki realių bandymų. Tika/PgVectorStore nukrypimai dokumentuoti, o asmens duomenų maskavimas dalinis. Kitas žingsnis – setup žurnalas, ne dar viena akla architektūros pertvarka.
