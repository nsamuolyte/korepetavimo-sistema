> Istorinė versija. Dabartinė DI konfigūracija ir paleidimas: [SPRINT3_AI_V7.md](SPRINT3_AI_V7.md).

# DI V4 – papildomas patikimumas

V4 yra kumuliacinė: V1–V3 pakeitimai lieka. Atnaujinant naudojamą DB nekeisti ankstesnių migracijų ir nešalinti Docker tomo. V8 sukuria bendrų kvotų lentelę. V4 indeksavimo rakto versija automatiškai inicijuoja vienkartinį perindeksavimą (pasikeitė TXT nuskaitymas).

## Bendras API naudojimo biudžetas

| .env kintamasis | Numatytoji reikšmė | Paskirtis |
|---|---:|---|
| AI_INTERACTIVE_CALLS | 2000 | Chat ir klausimo embedding bandymai per UTC dieną |
| AI_INTERACTIVE_CHARS | 12000000 | Jų įvesties UTF-16 simbolių skaičius per UTC dieną |
| AI_INDEX_CALLS | 1000 | Foninio embedding bandymai per UTC dieną |
| AI_INDEX_CHARS | 12000000 | Visų foninio embedding paketo tekstų simbolių suma |
| AI_INDEX_WORKERS | 2 | Lygiagrečios mokinių indeksavimo užduotys (1–2) |

Kvota rezervuojama atomiškai prieš išorinio modelio kvietimą, skirtinguose kanaluose. Nesėkmingi modelio kvietimai taip pat skaičiuojami; jų apmokestinimas gali būti nežinomas. Vietinė kvotos klaida neįskaitoma kaip modelio gedimas. 0 išjungia atitinkamą kanalą. Dienos riba UTC, ne vietos laiku. Tai **nėra tiksli piniginė ar tokenų kvota**; atskirą mokėjimų limitą / perspėjimus nustatykite DI tiekėjo paskyroje. Modelio atsakymų ribos taip pat nustatytos konfigūracijoje. Vienos užduoties indeksavimas rezervuoja kvotą paketo lygiu: jei kvota baigiasi viduryje dokumento, jo nebaigti embedding rezultatai neišsaugomi ir gali būti perskaičiuoti. Nustatykite pakankamą dienos biudžetą didžiausiam palaikomam dokumentui. Dienos limitą pasiekus, foninė užduotis atidedama iki kitos UTC dienos; skirtingi mokiniai turi atskirus eilės įrašus. Lentelėje nėra klausimų tekstų ar mokinių identifikatorių.

## Indeksavimo apsauga

- Du darbuotojai naudoja `FOR UPDATE SKIP LOCKED` ir unikalius užduoties žetonus.
- 5 min. nuomos terminas atnaujinamas prieš šaltinį ir prieš kiekvieną embedding paketą. Pasikeitus mokinio medžiagai, žetonas nebegalioja ir sena užduotis nutraukiama. Prieš įrašant vektorius pakartotinai tikrinama nuomos teisė.
- Skirtingose to paties diegimo instancijose naudokite identišką embedding modelį ir indeksavimo raktą. Vienu metu veikiančių skirtingų modelių instancijos nėra palaikomos: jos gali viena kitai inicijuoti perindeksavimą. Keičiant tiekėją sustabdykite seną instanciją.
- Sugadintas UTF-8 TXT neindeksuojamas kaip tekstas su pakaitiniais simboliais; BOM pašalinamas. Skenuoti PDF vis dar neturi OCR.
- Failas šalinamas po DB commit; atšaukus įkėlimą ištrinamas naujas failas. Staigus proceso žuvimas tarp failo ir DB operacijos vis dar gali palikti nebesusietą failą.

## Naudotojo sąsaja ir testavimas

- Asistento atsakymams, puslapiui ir būsenai taikomas no-store. Prieš grąžinant atsakymą pakartotinai tikrinama mokinio rolė ir aktyvumas.
- k6 sesijos slapukai išsaugomi tarp iteracijų, o pasibaigus sesijai prisijungimas kartojamas. Pridėta bendra sėkmingų ir per 6 s atsakytų užklausų metrika `assistant_timely_success` (>=95 %). Tai dar ne matavimo rezultatas.
- `AiPgVectorTest` papildytas tikros DB bendro biudžeto ribų ir atskirų kanalų testais. Jį leisti tik atskiroje testų DB, ne produkcijoje.
- `AiUnitTest` tikrina, kad vietinė kvotos klaida nepasiekia modelio ir neatidaro Circuit Breaker.
- `AiExtractionTest` tikrina BOM bei sugadintą UTF-8. `LearningMaterialIntegrationTest` tikrina rollback atvejus.
- `scripts/ai-smoke/AiCoreSmoke.java` galima vykdyti vien su JDK; jis tikrina atskiras grynas Java klases be Spring priklausomybių.

Pilnas Maven build ir DB/API/k6 testai nepatvirtinti šiame vykdymo konteineryje. Prieš PR paleisti `mvnw.cmd clean verify`, patikrinti Flyway ir tikro API atsakymus. V4 nepakeičia Java 27 ir Spring Boot 4.1.2 projekto pasirinkimų. V8 numerį suderinkite su komanda, jei po ZIP sukūrimo atsirado kita V8 migracija. V4 neįdiegia OCR, pilnos anonimizacijos, nepilnamečių turinio moderacijos ar garantuoto atsakymo semantinio teisingumo. Išoriniam API naudoti sintetinius duomenis, kol nėra patvirtintos privatumo tvarkos.
