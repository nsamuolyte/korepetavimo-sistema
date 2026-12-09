> Istorinė versija. Dabartinė DI konfigūracija ir paleidimas: [SPRINT3_AI_V7.md](SPRINT3_AI_V7.md).

# 3 sprintas – konsoliduotas DI modulis V2

Bazė: originalus pateiktas `main` (`ad84aa8`). Įtraukta visa ankstesnė DI V1 integracija ir V2 pataisymai. Nauji DI komponentai yra `lt.ispk.korepetavimosistema.ai`. Esami A–D moduliai ir V6 mokėjimai išsaugoti. Projektas išlaiko originalias Java 27 ir Spring Boot 4.1.2 versijas, Spring AI 2.0.0.

## Windows (CMD): paleidimas

Reikia JDK 27, Docker Desktop ir interneto Maven priklausomybėms. Išsaugokite esamą `.env` su DB parametrais. Jei jo nėra: `copy .env.example .env`, pakeiskite DB slaptažodį. DI numatytai išjungtas. Įrašykite į `.env`:

```properties
AI_PROVIDER=openai
OPENAI_API_KEY=YOUR_API_KEY
AI_CHAT_MODEL=gpt-4.1-mini
AI_EMBEDDING_MODEL=text-embedding-3-small
AI_TIMEOUT_SECONDS=5
AI_SIMILARITY_THRESHOLD=0.35
AI_MINUTE_LIMIT=30
AI_DAY_LIMIT=200
```

Raktas: https://platform.openai.com/api-keys. API atsiskaitymas atskiras nuo ChatGPT prenumeratos. Niekada neįkelkite rakto į Git. Jeigu neturite rakto, naudokite `AI_PROVIDER=none`. Išoriniam API naudokite tik sintetinius demonstracinius duomenis; prieš realių nepilnamečių duomenų tvarkymą būtina atskira privatumo ir teisėto pagrindo patikra. Kontaktų maskavimas nėra pilna anonimizacija.

```bat
docker compose up -d
mvnw.cmd clean verify
mvnw.cmd spring-boot:run
```

http://localhost:8080. Flyway pritaikys V4, V7 ir V8. V1–V3, V5–V6 nepakeistos; V4 iš V1 DI versijos nepakeista, tad nereikia ištrinti esamos DB. Nenaikinkite DB tomo. Jei jau turite DB, prieš migraciją sukurkite atsarginę kopiją.

## Alternatyva: Ollama

`ollama pull qwen2.5:7b` ir `ollama pull nomic-embed-text`. Paleiskite Ollama, pakeiskite `.env` ir perkraukite programą:

```properties
AI_PROVIDER=ollama
AI_CHAT_MODEL=qwen2.5:7b
AI_EMBEDDING_MODEL=nomic-embed-text
OLLAMA_BASE_URL=http://localhost:11434
```

Java kodas nesikeičia. Embedding modelio pakeitimas inicijuoja foninį perindeksavimą. Negalima vienoje DB lygiagrečiai paleisti aplikacijų su skirtingomis embedding konfigūracijomis. Spring AI 2.0 konfigūracijos nuoroda: https://docs.spring.io/spring-ai/reference/2.0/upgrade-notes.html

## Funkcijų demonstravimas

- Mokinys `lukas@demo.lt` arba globėjas `asta@demo.lt`: Korepetitoriai -> DI rekomendacijos. Nurodykite dalyką (pvz. Matematika), klasę, valandinį biudžetą, poreikius, pamokos trukmę ir, pasirinktinai, dieną bei laiką. Globėjas pasirenka patvirtintą vaiką. Kandidatams taikomi dalyko, biudžeto, patvirtinimo, mokymo klasės (kai ji suprantama iš profilio) ir tvarkaraščių filtrai. DI perrikiuoja realius kandidatus, paaiškinimai generuojami iš faktinių laukų; sutrikus DI pateikiama aiškiai pažymėta algoritminė alternatyva.
- Mokinys / globėjas: Pažanga -> DI įžvalgos. Korepetitorius `jonas@demo.lt`: Pažanga -> pasirinkti mokinį -> DI įžvalgos. Faktiniai pažymiai, pateiktos ir vėluojančios užduotys, 30 dienų pokytis, savaitiniai vidurkiai, temų balai ir DI interpretacija. Tušti duomenys nerodomi kaip nulis. Atšauktos pamokos vienos pačios nesuteikia korepetitoriui DI prieigos, baigtų pamokų istorija išlaikoma.
- Mokinys: DI asistentas. Demo medžiaga trumpa; korepetitorius gali įkelti TXT/PDF/DOCX su konkrečia teorija. Palaukite, kol indeksavimo būsena taps paruošta. Klauskite apie temą, paskui patikslinkite klausimą ir paklauskite apie temą, kurios failuose nėra. Pirmu atveju laukiamas paaiškinimas su nuoroda ir patikrinta šaltinio ištrauka, antru – aiškus pranešimas, kad nerasta. Pokalbis saugomas tik sesijoje, ne DB. Pasibaigus sesijai arba uždarius/paleidus naują pokalbį istorija nebeatkuriama.
- Testuoti klaidą: `AI_PROVIDER=none` ir perkrauti. Prisijungimas ir esamos funkcijos veikia, asistentas grąžina valdomą klaidą, rekomendacijos ir pažanga gali rodyti deterministinius rezultatus.

Demo slaptažodis pagal esamą README. Mokymosi failai į DB kaip failai nekeliami – saugomi diske, fragmentai PostgreSQL. V7 trigeriai transakciškai įtraukia medžiagos įkėlimą, redagavimą, šalinimą ir pastabų pakeitimus į patvarią eilę; darbuotojas naudoja generaciją, užduoties rezervaciją ir pakartojimo intervalą. Atsakymo gija neindeksuoja. Pasenę fragmentai pašalinami redaguojant, ištrinti – FK kaskada. DB duomenų izoliacija pagal mokinio ID ir embedding modelį. TXT, PDF, DOCX palaikomi; skenuotas PDF be tekstinio sluoksnio, ZIP ir senas DOC nepalaikomi RAG. Indeksavimo ribos: 20 MB failas, 240 000 teksto simbolių, 300 PDF puslapių. Didesni šaltiniai žymimi `LIMITED`, nepalaikomi/tušti – `NO_TEXT`, laikinos klaidos kartojamos.

## Reikalavimų atsekamumas

| Reikalavimas | Įgyvendinimo vieta |
|---|---|
| US-M10, US-T09, FR-39–40 | AiTutorService, ai-recommendations.html, TutorProfileRepository |
| US-M11, US-T10, US-K11, FR-41–42 | AiLearningService.insights, AiProgressMetrics, ai-insights.html |
| US-M12, FR-43–45, NFR-A6 | AiLearningService.ask, AiIndex, AiText, AiConversation, ai-assistant.html, prieigos kontrolė |
| NFR-VI5 | V4 ir V7 migracijos, pgvector, CI |
| NFR-T2, NFR-AP1 | Spring AI ChatModel/EmbeddingModel, konfigūracija, ai paketas |
| NFR-R3 | AiGateway, AiUnavailable, AiIndexEvents, AiController, AiUsage, deterministinis fallback |
| NFR-N2 | Bendra DI operacijų laiko riba, atskiras indeksavimas, perf/ai-assistant.js; realus p95 dar matuojamas |

## Testai

```bat
mvnw.cmd -Dtest=AiUnitTest,AiV2Test,AiExtractionTest,AiSecurityIntegrationTest test
```

T-09: šaltiniai, pažodinės ištraukos validavimas, nerasta, failų išgavimas. T-10: paslaugos autorizacija, pokalbių izoliacija, tikras pgvector testas. T-11: abu mock tiekėjai per tą pačią abstrakciją; tikras perjungimas patikrinamas rankiniu būdu. T-12: DI gedimo ir bazinių funkcijų patikros. `AiPgVectorTest` paleidžiamas CI po migracijų; rankiniu būdu nustatykite AI_PG_TEST_URL, AI_PG_TEST_USER, AI_PG_TEST_PASSWORD į testinę PostgreSQL bazę su V4 ir V7 (testas atšaukia savo transakciją).

```bat
k6 run -e STUDENT_EMAIL=lukas@demo.lt -e STUDENT_PASSWORD=Demo12345 -e VUS=1 -e THINK_SECONDS=3 -e QUESTION="Klausimas iš įkeltos medžiagos" perf/ai-assistant.js
```

Galima pateikti `STUDENTS_JSON` masyvą su `email`, `password`, `questions` ir `unknownQuestions` laukais. Kiekvienas VU gauna atskirą paskyrą pagal indeksą, jei paskyrų pakanka. Nustatykite testavimo kvotas pagal numatomą apkrovą, kitaip 429 teisingai bus fiksuojama kaip nesėkmė. Pirma užbaikite indeksavimą. `UNKNOWN_QUESTION` skirtas aiškiai nežinomai temai. Sėkmė reikalauja teisingo atsakymo tipo ir tikros ištraukos žinomam klausimui; 503/429 negali apsimesti greitu sėkmingu atsakymu. p95 <= 6000 ms ir sėkmė >= 95 %. Nėra išgalvotų našumo rezultatų.

## Patikros ir likę apribojimai

V2 atlikta Java AST sintaksės patikra, JS sintaksė, XML/YAML ir ZIP struktūra. Šioje aplinkoje nėra Java 27, Docker/pgvector serverio, Maven priklausomybės neatsisiunčia, nėra API rakto. Maven kompiliavimas, JUnit, realus tiekėjo perjungimas, Flyway ir k6 nėra patvirtinti. Prieš merge paleisti `mvnw.cmd clean verify` ir realias DI užklausas. Šaltinių pažodinis validavimas neįrodo semantinio teiginio teisingumo, o prompt taisyklės nėra garantija, kad modelis niekada neišspręs namų darbų. OCR, HNSW skirtingoms dimensijoms, išplėstinė moderacija, pilna anonimizacija ir atskiras administravimo UI neįdiegti. Mokymo lygio filtras ribotas, nes profilio laukas yra laisvas tekstas. Dėl mokinių duomenų naudokite tik patvirtintą tiekėją ir teisėtą tvarkymą. 6 s reikalavimą galima patvirtinti tik matavimais.

## Integravimas į Git

ZIP yra visas projektas. Šalia projekto katalogo įdėta `sprint3-ai-complete.patch` – kumuliacinė pataisa nuo originalaus pateikto `main`, o ne nuo ankstesnio asistento ZIP. Naudokite vieną kelią: arba visą projekto katalogą paleidimui, arba pataisą savo Git repozitorijoje. Prieš pritaikant pataisą naujausiame main: `git apply --check "C:\\kelias\\sprint3-ai-complete.patch"`. Tik jei patikra sėkminga: `git apply "C:\\kelias\\sprint3-ai-complete.patch"`. Jei main pasikeitė ir yra konfliktų, rankiniu būdu suderinkite – neperrašykite komandos darbo. Į GitHub niekas automatiškai nenusiųsta.


## V3 pataisos

Žr. [SPRINT3_AI_V3.md](SPRINT3_AI_V3.md) – naujausi regresijos pataisymai, patikros ir likę apribojimai.

## V4 pataisos

Žr. [SPRINT3_AI_V4.md](SPRINT3_AI_V4.md) – DI kvotos, indeksavimo darbuotojai, failų transakcijos ir k6.

## V6 Windows automatinis paruošimas

Žr. [SPRINT3_AI_V6.md](SPRINT3_AI_V6.md). Vietoj rankinio JDK, Maven ir Docker diegimo naudokite `setup.cmd`; po patikrų ir `.env` konfigūracijos – `setup.cmd start`.
