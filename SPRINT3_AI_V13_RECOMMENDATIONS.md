# V13 — individualios DI korepetitorių rekomendacijos

V12 modelis grąžindavo tik `ID|Tinka`; faktinį paaiškinimą kurdavo Java. V13 Java palieka griežtus dalyko, biudžeto, lygio, prieigos ir laisvų laikų filtrus, bet DI rikiuoja tinkamus kandidatus pagal poreikius, mokymo metodą, kainą, patirtį ir atsiliepimus. Modeliui pateikiami realūs kandidatų duomenys, įskaitant atsiliepimų skaičių ir įvertinimą 1–10. Asmens vardai bei kontaktai maskuojami heuristiškai; tai nėra pilna anonimizacija.

Modelio protokolas: `ID|Individualus argumentas|Tiksli citata iš kandidato duomenų`. Priimami tik sąraše esantys unikalūs ID, patikrinama citatos priklausomybė konkretaus kandidato duomenims (normalizuojant tarpus ir raidžių dydį), tikrinamas argumentų formatas ir ilgis. Tai neįrodo, kad kiekviena modelio išvada logiškai išplaukia iš citatos. Sąsaja aiškiai skiria DI argumentą, citatą ir sistemos faktus. Jei modelis neatsako arba pateikia tik dalį tinkamų kandidatų, likusios rekomendacijos pažymimos kaip sisteminė atranka. Reitingo formulėje pataisyta 1–10 skalė; naujiems profiliams taikomas neutralus 7/10 prioras, svertas pagal 5 virtualius atsiliepimus.

`AI_RECOMMENDATION_PREFER_GROQ=true` (numatytasis): TEST naudoja Groq pirmiausia, o tiekėjo gedimo atveju jau egzistuojantį lokalų fallback; PROD naudoja Groq. Nustatymas `false` grąžina pirminę lokalaus modelio tvarką TEST režime. RAG bei pažangos analizės nekeisti. Migracijų nėra. Galima pakeisti failus veikiančiame V12 kataloge nekeičiant `.env` ir DB.

Patikrinta: 166 Java failų sintaksė su JDK 21 parseriu, 13/13 nepriklausomų naujo parserio ir reitingo formulės patikrų. Pridėti keturi JUnit testai ir atnaujintas ankstesnis kandidatų izoliacijos testas. Pilnas Maven, PMD, Checkstyle ir realus Groq užklausos bandymas šioje aplinkoje nevykdytas. Pavyzdinis poreikis: `Sunkiai suprantu vektorius, noriu aiškinimo nuo pagrindų, vaizdinių pavyzdžių ir praktikos užduočių.`

Privatus pilnas archyvas išlaiko V12 vietinę konfigūraciją. Tikro rakto ir `.env` neįtraukti į viešą Git. Pataisų archyvas neperrašo `.env`.
