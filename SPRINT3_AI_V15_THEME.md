# Korepkes V15 – šviesi ir tamsi tema

- Bendroje navigacijoje yra saulės / mėnulio jungiklis visoms rolėms ir neprisijungusiems naudotojams. Atskirai įtrauktas į klaidos ir imitacinio mokėjimo puslapius.
- `js/theme-switch.js` įkeliamas prieš CSS, nustato Bootstrap `data-bs-theme` ir sinchronizuoja `aria-checked`. Pradinė tema šviesi; `localStorage` saugo pasirinkimą naršyklėje, ne DB. Pasirinkimas sinchronizuojamas tarp to paties origin skirtukų. Jei saugykla išjungta, jungiklis veikia be išsaugojimo.
- `css/theme.css` tamsiame režime pritaiko paviršius, formas, lenteles, pokalbius, mygtukus, būsenas, navigaciją ir logotipus. Šviesi tema ir V14 spalvos išlaikytos. Judesiai išjungiami, kai įjungtas `prefers-reduced-motion`.
- DI, DB, Java, migracijų ir API konfigūracijos pakeitimų nėra.
- V15 pataisų ZIP neturi `.env` ir vietinio API rakto failo. Įdiegti į esamą V14 projektą, tuomet paleisti `setup.cmd starttest`.
