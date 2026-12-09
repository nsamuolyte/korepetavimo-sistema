> Istorinė versija. Dabartinė DI konfigūracija ir paleidimas: [SPRINT3_AI_V7.md](SPRINT3_AI_V7.md).

# 3 sprintas – DI V3 regresijos pataisos

V3 yra kumuliacinė V2 versija nuo originalaus `ad84aa8` projekto. Nereikia taikyti V1 ar V2 PATCH failų prieš V3. V4 ir V7 SQL migracijos išlaikytos nekeistos, kad nebūtų sugadintos jau įvykdytų Flyway migracijų kontrolinės sumos.

## Pataisytos problemos

- **Pokalbio kontekstas:** PostgreSQL indeksavimo eilės `generation` naudojama kaip šaltinių revizija. Pasikeitus mokinio dokumentams arba pastaboms, ankstesnis sesijos kontekstas išvalomas prieš naują užklausą. Tikrinama revizija ir po atsakymo generavimo; pasikeitus šaltiniams, prašoma klausimą pakartoti. Tai nepašalina jau naršyklėje parodytų žinučių.
- **Lygiagretumas:** viename pokalbyje leidžiama viena aktyvi užklausa; kita gauna HTTP 409. Aktyvus pokalbis neišmetamas iš riboto sesijos pokalbių sąrašo.
- **RAG:** tuščias korpusas nebesiunčia nereikalingos embedding užklausos; nepalaikomų / neapdorotų šaltinių atveju negalima teigti, kad informacijos tikrai nėra. Tikrinama vektoriaus dimensija, o nesutapimas rodomas kaip klaida, ne kaip tuščias rezultatas. Indeksavimo paketas su skirtingomis dimensijomis atmetamas.
- **Paieška:** pokalbio kontekstas padeda embedding užklausai, o leksinei paieškai nebeperduodami visi ankstesni atsakymai kartu.
- **Šaltiniai:** ribojamas realus atsakymo eilučių skaičius, ne unikalių citatų skaičius; papildomi skyrikliai atmetami. Šaltinių pavadinimams ir DI išvestims taikomas kontaktų maskavimas. Citatos buvimas nėra atsakymo semantinio teisingumo garantija.
- **Tiekėjas:** atskiri chat, interaktyvios embedding paieškos ir foninio indeksavimo gedimų skaitikliai. Atšauktos dar nepradėtos užduotys pašalinamos iš riboto executor laukimo sąrašo. Po 3 gedimų apsauga atsidaro 20 s; nesėkmingas atsistatymas vėl atidaro. Tai bazinis breaker, ne vienos half-open užklausos mechanizmas.
- **Konfigūracija:** neatpažįstamas / šabloninis OpenAI raktas neinicijuoja API operacijų per gateway; efektyvių embedding modelių pavadinimai įtraukiami į indekso identifikatorių. `AI_INDEX_REVISION` galima padidinti, kai pasikeičia embedding modelio versija ar endpointas naudojant tą patį pavadinimą. V3 automatiškai perindeksuoja ankstesnius V2 vektorius (jeigu DI įjungtas). `spring.ai.openai.chat.store=false` nėra viso tiekėjo duomenų saugojimo politikos garantija.
- **Rekomendacijos:** net jei LLM grąžina NERASTA arba netinkamą formatą, išsaugoma deterministinė atranka. Atpažįstama tik `ID|Tinka` protokolo eilutė. Neapibrėžtas mokymo lygis aiškiai pažymimas. Prieiga dar kartą tikrinama prieš grąžinant rezultatus.
- **Pažanga:** pateikimai atrenkami pagal mokinio ID, o ne didžiulį užduočių ID IN sąrašą; tikrinamas pateikimo mokinio ID. Pašalinta DI paslaugos iškvietimą apimanti ilga DB transakcija; naudojamų ryšių esybės yra EAGER pagal esamą modelį. Prieiga tikrinama dar kartą prieš pateikiant pažangos rezultatą. Duomenų rinkimas nėra vienos atominės nuotraukos garantija.
- **Naršyklė:** ribotas HTTP užklausos laukimas, išsaugomas neatsakytas klausimas, atpažįstamas ne JSON / prisijungimo nukreipimas, būsenos užklausos nesidubliuoja. Sėkmingi asistento atsakymai turi `Cache-Control: no-store`.

## Nustatymai

OpenAI: `AI_PROVIDER=openai`, `OPENAI_API_KEY=...`, `AI_CHAT_MODEL=gpt-4.1-mini`, `AI_EMBEDDING_MODEL=text-embedding-3-small`. Ollama: `AI_PROVIDER=ollama`, `AI_CHAT_MODEL=qwen2.5:7b`, `AI_EMBEDDING_MODEL=nomic-embed-text` (modelius reikia įdiegti atskirai). `AI_PROVIDER=none` išjungia DI. Raktas tik `.env`, ne Git. Naudojant API demonstracijoms naudoti sintetinius duomenis.

## Patikros

```cmd
mvnw.cmd clean verify
```

Papildomi testai `AiV3Test`, `AiUnitTest` ir `AiPgVectorTest` apima pokalbio reviziją, lygiagretumą, breaker atskyrimą, šaltinių apribojimus, neteisingą dimensiją. JUnit ir PostgreSQL testai šiame environment'e nepaleisti. Faktiškai sukompiliuotas ir paleistas nepriklausomas `AiCoreSmoke.java` su `AiCircuit` ir `AiPrivacy` (Java 21; 9 PASS).

Linux/Mac nepriklausomai patikrai iš projekto šaknies:

```bash
mkdir -p /tmp/ai-smoke
A=src/main/java/lt/ispk/korepetavimosistema/ai
javac -d /tmp/ai-smoke "$A/AiCircuit.java" "$A/AiPrivacy.java" scripts/ai-smoke/AiCoreSmoke.java
java -cp /tmp/ai-smoke lt.ispk.korepetavimosistema.ai.AiCoreSmoke
```

## Dar nepatvirtinta / neįdiegta

- Pilna Java 27 / Maven kompiliacija, Spring kontekstas, Flyway su PostgreSQL, realus OpenAI/Ollama, k6 p95 ir sėkmės rodiklis.
- Tikras HTTP atšaukimas priklauso nuo tiekėjo kliento; gijos atšaukimas jo negarantuoja. Indeksavimas išlieka vieno darbuotojo; didelio kiekio dokumentų našumas nematuotas.
- OCR, pilna anonimizacija, duomenų saugojimo bei nepilnamečių privatumo politika, specializuota turinio moderacija, semantinis atsakymų pagrįstumo verifikatorius, globalus API biudžetas ir vektorių HNSW indeksas nėra šios V3 pataisos dalis.
- Korepetitoriaus lygis vis dar laisvo teksto laukas, ne normalizuotas klasifikatorius. Laikai yra momentinė informacija; rezervacija turi tikrinti juos dar kartą.
