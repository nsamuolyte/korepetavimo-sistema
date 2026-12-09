# V11 – išplėstas demonstracinių duomenų rinkinys

`setup.cmd starttest` ir `setup.cmd startdev` automatiškai įjungia papildomą sintetinį rinkinį. `startprod` naujo rinkinio nekuria; ši komanda skirta ir vietinei demonstracijai, todėl jau įrašytų duomenų netrina. Tikroje produkcinėje aplinkoje demonstracinių paskyrų ir bendro slaptažodžio naudoti negalima. Rankiniam vietiniam paleidimui galima nustatyti `DEMO_EXPANDED=true`.

## Duomenų apimtis

Standartinėje DB su visomis 12 pradinėmis demonstracinėmis paskyromis papildomai sukuriama:

| Esybė | Nauji įrašai |
|---|---:|
| Korepetitoriai ir profiliai | 40 (36 patvirtinti, 2 laukiantys, 2 atmesti) |
| Mokiniai | 48 |
| Globėjai | 32 |
| Globėjų ir mokinių ryšiai | 48 (patvirtinti, laukiantys ir atmesti) |
| Darbo laiko intervalai | 180 |
| Pamokų paketai | 80 |
| Korepetitoriaus ir mokinio poros | 81 |
| Pamokos | 486 (324 baigtos, likusios suplanuotos arba atšauktos) |
| Mokymosi medžiagos failai | 162 (TXT, UTF-8) |
| Užduotys | 486 |
| Pateikti darbai | 405 (324 įvertinti, 81 dar neįvertintas) |
| Pažangos pastabos | 324 |
| Atsiliepimai | 162 |
| Žinutės | 162 |
| Pranešimai | 162 |
| Skundai | 30 |
| Išmokos | 36 |

Taip pat kuriami sintetiniai atskirų pamokų mokėjimai ir paketų pirkimai. Mokėjimų operacijos nevykdomos. Pradinių duomenų įrašai išsaugomi; šis rinkinys juos papildo. Tikslūs porų ir susijusių įrašų skaičiai priklauso nuo to, ar likusios visos pradinės demo paskyros. Jei pradinės demo paskyros pašalintos, nauji 120 naudotojų ir 72 pagrindinės mokymosi poros kuriami tik esant pradinei demo administratoriaus paskyrai.

## Prisijungimai

Visų naujų demonstracinių paskyrų slaptažodis `Demo12345`.

- `demo-tutor-01@demo.lt` ... `demo-tutor-40@demo.lt`
- `demo-student-01@demo.lt` ... `demo-student-48@demo.lt`
- `demo-guardian-01@demo.lt` ... `demo-guardian-32@demo.lt`
- Ankstesnės `lukas@demo.lt`, `ieva@demo.lt`, `jonas@demo.lt`, `asta@demo.lt`, `admin@demo.lt` ir kitos išlieka.

Mokinys 01 turi matematikos ir fizikos pamokas, globėjas 02 turi patvirtintą ryšį su mokiniu 02. Jonas gauna keturis naujus mokinius ir papildomą Luko istoriją. Matematikoje yra 12 naujų korepetitorių, iš jų 11 patvirtintų; fizikoje 8. Kiti dalykai: anglų ir lietuvių kalbos, chemija, informatika, biologija, istorija.

## Pakartotinis paleidimas ir indeksavimas

V12 migracija įveda `demo_dataset_markers` lentelę. `ExpandedDemoSeeder` viską įrašo vienoje transakcijoje kartu su unikaliu rinkinio žymekliu. Pakartotinai paleidus rinkinys nedubliuojamas. Jei transakcija atšaukiama, jos metu sukurti failai pašalinami. Pašalinus atskirus demo įrašus rankomis, seederis jų automatiškai neatkurs. Senos DB, failai ir slaptažodžiai neliečiami. Nauji dokumentai ir pastabos automatiškai patenka į esamą RAG indeksavimo eilę; pirmas indeksavimas gali užtrukti, priklausomai nuo Ollama ir aparatinės įrangos. Ne visi studentai turi visų dalykų medžiagą – išlaikoma duomenų izoliacija.

## Patikros

- 162 Java šaltinių sintaksė patikrinta JDK21 parseriu (ne pilnas Maven kompiliavimas).
- Savarankiškai sukompiliuotas ir paleistas `DemoCurriculum` patikrinimas: 8 dalykai, 18 prasmingų temų.
- `ExpandedDemoSeederTest` turi H2 integracinį scenarijų (įrašų skaičiai, nesidubliavimas, prieigos ryšiai, tvarkaraščių persidengimas, failų skaičius) ir mokomosios medžiagos testą.
- Pilnas Maven/JUnit, PMD, V12 Flyway migracijos ir naujo rinkinio realus PostgreSQL/Ollama indeksavimas turi būti patikrinti Windows aplinkoje. Šiame konteineryje nėra projekto JDK27, Maven priklausomybių ar Docker.
