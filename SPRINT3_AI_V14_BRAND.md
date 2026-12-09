# V14 – Korepkes identitetas

- V13 funkcijos, DI maršrutai, migracijos ir DB konfigūracija nekeičiami.
- Visi pilni Thymeleaf puslapiai turi Korepkes pavadinimą, favicon ir bendrą footer fragmentą. Navbar ir klaidų puslapyje naudojamas kontrastingas app icon su baltu HTML žodiniu ženklu. Šviesiuose prisijungimo, registracijos ir pradžios puslapiuose naudojamas tamsus sugeneruotas horizontalus logotipas.
- Originali komandos UI paletė išlaikoma; pradžios puslapis papildytas DI funkcijų kortelėmis, su rolėmis suderintomis nuorodomis. Nenaudojami išgalvoti lankomumo ar įvertinimų skaičiai.
- Visi brand asset failai saugomi lokaliai `/images/brand/`; jiems jau galioja esama vieša statinių resursų prieiga.
- V13 atnaujinimui išarchyvuoti V14-BRAND-FIX.zip į projekto katalogą ir paleisti `setup.cmd starttest`. `.env` ir DB nekeisti.
- Pilnas ZIP, kaip ir ankstesnis privatus V13, turi vietinę konfigūraciją. Viešam Git naudojimui rinktis kaupiamąjį patch, kuriame nėra vietinių raktų.
