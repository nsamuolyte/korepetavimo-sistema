> Istorinė versija. Dabartinė DI konfigūracija ir paleidimas: [SPRINT3_AI_V7.md](SPRINT3_AI_V7.md).

# V6 – Windows automatinis paruošimas ir tikrinimas

V6 apima V1–V5 ir prideda Windows paleidimo automatizavimą. Verslo logikos ir migracijų nekeičia.

## Pirmas paleidimas (CMD, projekto kataloge)

```cmd
setup.cmd
```

Skriptas iš `pom.xml` nustato reikalingą JDK versiją (27), ieško jau įdiegto JDK ir Docker Desktop. Jei neranda, bando įdiegti per WinGet iš konkrečių paketų ID. JDK parenkamas šiam procesui, neperrašant sistemos JAVA_HOME. Docker Desktop gali prašyti administratoriaus leidimo, WSL 2, licencijos patvirtinimo ar perkrovimo; jei reikia, užbaikite diegimą ir pakartokite komandą. Maven Wrapper atsiunčia projekte fiksuotą Maven versiją, Maven automatiškai atsiunčia bibliotekas. Nereikia diegti Maven, PostgreSQL, pgvector, PDFBox ar POI rankiniu būdu.

`setup.cmd`:
1. Patikrina/įdiegia JDK, Docker, sukuria `.env` tik jei jo nėra (atsitiktinis vietinis DB slaptažodis, DI išjungtas), laukia Docker Compose būsenos.
2. Vykdo `mvnw.cmd -B -ntp clean verify` (kompiliacija, JUnit, Checkstyle ir PMD). Jei klaida, sustoja su nenuliniu kodu.
3. Atskiroje laikinoje PostgreSQL bazėje vykdo projekto SQL migracijas ir `AiPgVectorTest`. Tikrina Surefire ataskaitą, kad testas nebūtų praleistas. Laikiną bazę pašalina po bandymo; esamos programos DB neliečia. Tai SQL migracijų testas, o ne Flyway metaduomenų patikrinimas; Flyway paleidžiamas startuojant aplikaciją.

Skriptas skirtas vietinei Docker Desktop Linux konteinerių aplinkai, ne nuotolinei Docker tarnybai ar gamybinei DB. Jei jau turite DB tomą, prieš naudojant naują katalogą atkurkite originalų `.env` su tais pačiais DB parametrais. Prieš pirmą aplikacijos paleidimą su naujomis migracijomis padarykite DB atsarginę kopiją. Netrinkite DB tomo, jei prisijungimas nepavyksta. Docker ir Maven reikia interneto bent pirmą kartą. Skriptas automatiškai neperkrauna Windows.

## DI įjungimas ir startas

```cmd
notepad .env
```

Pakeiskite (nepridėkite pasikartojančių raktų):

```properties
AI_PROVIDER=openai
OPENAI_API_KEY=YOUR_API_KEY
AI_CHAT_MODEL=gpt-4.1-mini
AI_EMBEDDING_MODEL=text-embedding-3-small
```

Raktas iš https://platform.openai.com/api-keys, atskiras API atsiskaitymas. Jei rakto nėra, palikite `AI_PROVIDER=none`, kad galėtumėte testuoti bazinę sistemą. Tik sintetiniai mokinių duomenys siunčiami išoriniam API per demonstraciją.

```cmd
setup.cmd start
```

http://localhost:8080. Norint sustabdyti aplikaciją – Ctrl+C; DB konteineriai lieka. `setup.cmd start` pakartoja aplinkos patikrą ir paleidžia Spring Boot; tai nėra `clean verify` pakaitalas.

## Papildomos komandos

- `setup.cmd dbtest` – atskirai pakartoja SQL ir pgvector testą laikinoje bazėje.
- `setup.cmd perf` – patikrina arba bando įdiegti k6. Pats mokamų API užklausų nevykdo. K6 testą vykdykite po aplikacijos starto ir demonstracinės medžiagos indeksavimo, pvz. `k6 run -e VUS=1 -e DURATION=1m -e QUESTION="Klausimas iš įkeltos medžiagos" perf/ai-assistant.js` (CMD). Parinkite realų klausimą iš savo testinės medžiagos. Jei naujai įdiegtas k6 nematomas ankstesniame CMD, atidarykite naują CMD.
- `logs\setup-*.log`, `logs\start-*.log`, `logs\dbtest-*.log` – vykdymo žurnalai. `target\surefire-reports` – testų rezultatai. Prieš dalindamiesi patikrinkite, ar nėra raktų, slaptažodžių, asmens duomenų. `.env` nesiųskite.

## Patikros ribos

V6 Windows skriptas sukurtas ir statiškai peržiūrėtas Linux aplinkoje, bet čia nėra Windows PowerShell, WinGet, Docker Desktop ir JDK 27. Automatinio diegimo ir visos komandos vykdymas realiame Windows dar nepatvirtintas. Ankstesnės V5 savarankiškos Java patikros pakartojamos atskirai. Pilnas Maven, PostgreSQL, realus DI ir k6 našumas patvirtinami tik gavus realius vykdymo rezultatus. Diegimo logika neprideda papildomų DI užklausų ar mokamų testų be naudotojo veiksmo.
