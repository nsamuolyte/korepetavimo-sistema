> Istorinė versija. Dabartinė DI konfigūracija ir paleidimas: [SPRINT3_AI_V7.md](SPRINT3_AI_V7.md).

# DI V5 – kaupiamasis atnaujinimas

V5 apima visus V1–V4 pakeitimus. Naujos DB migracijos nėra. V4 indeksai ir duomenys išlieka; naujos privatumo taisyklės taikomos užklausoms bei naujam indeksavimui. Jei reikia iš naujo maskuoti jau indeksuotą turinį, padidinkite AI_INDEX_REVISION .env faile ir palaukite perindeksavimo. V5 automatiškai nekeičia ankstesnių migracijų.

## Paieška ir našumas
- Hibridinė paieška turi atskirą raktažodžių šaką su `@@`, kuriai DB planuoklis gali naudoti V7 GIN indeksą. Ar naudoja, priklauso nuo duomenų ir EXPLAIN. Semantinė šaka vis dar tiksli, be HNSW.
- Abi šakos ribojamos student_id, model_key, READY ir vektorių dimensija. Raktažodžiai ribojami iki 12; dažni bendriniai LT/EN žodžiai atmetami. Tai nėra kalbos lematizacija.
- Kartojamų atskirų klausimų embedding podėlis: iki 128 įrašų, 60 s TTL, atskiras raktas pagal studentą ir modelį; tik SHA-256 ir vektorius (bei techniniai metaduomenys), be neapdoroto klausimo. Pokalbio istoriją turinčių užklausų nepodėliuoja. Nevalidūs vektoriai nesaugomi. Kopijos apsaugo nuo keitimo. Pasibaigęs TTL neleidžia panaudoti vektoriaus; periodinis valymas pašalina senus įrašus. Tai RAM podėlis, ne anonimizacija. Nepodėliuojami atsakymai ar citatos. NFR-N2 dar reikia išmatuoti.

## Atsakymų sauga ir privatumas
- Vietinė ribota aiškių krizinių frazių taisyklė bei modelio SAUGA signalas; grąžinamas sistemos saugos pranešimas, o ne išgalvotas šaltinis. Tai ne pilna moderacija ir gali turėti klaidingų teigiamų bei neigiamų rezultatų. Jei nėra šaltinių, įprastai grąžinama nerasta / indeksavimo klaida; vietinė krizės taisyklė suveikia ir be DI.
- Paaiškinimuose atmetamos nuorodos, valdymo simboliai, per ilgas turinys. Citatos turi sutapti su šaltiniu kaip ir V4. Tikrinamas ištraukos buvimas, ne semantinis pagrįstumas; negalima garantuoti, kad modelio interpretacija teisinga.
- Papildomas Unicode el. pašto, vietinių telefono numerių ir LT IBAN maskavimas. Heuristika nėra pilna anonimizacija; negalima siųsti realių nepilnamečių duomenų be tinkamai įvertintų privatumo ir teisinių sąlygų. Demonstracijai naudokite sintetinius duomenis.

## Patikros
- `scripts/ai-smoke/AiCoreSmoke.java`: realiai vykdomi nuo Spring nepriklausantys testai.
- `AiV5Test`: podėlio izoliacija, išvestis, paieškos žodžiai, privatumas.
- `AiPgVectorTest`: papildomas raktažodžių radimo ir svetimo šaltinio atmetimo scenarijus, podėlio API kvietimų skaičius.
- JUnit/PostgreSQL testus reikia paleisti naudojant projekto JDK ir Maven. Žr. VALIDATION.txt.
