package lt.ispk.korepetavimosistema.config;

import java.util.List;
import java.util.Map;

/** Synthetic, original teaching content for reproducible RAG and progress demonstrations. */
public final class DemoCurriculum {
    private DemoCurriculum() { }

    public record Topic(String name, String theory, String exercise, String solution, String misconception) { }

    private static final Map<String, List<Topic>> TOPICS = Map.of(
        "Matematika", List.of(
            new Topic("Vektoriai ir koordinatės",
                "Vektorius turi kryptį ir ilgį. Jei A(1;2), B(4;6), tai AB=(3;4). Ilgis |a|=sqrt(x^2+y^2), todėl |AB|=5. Vektoriai sudedami koordinatėmis. Skaliarinė sandauga a·b=ax*bx+ay*by. Nenuliniai vektoriai statmeni, kai sandauga lygi nuliui.",
                "Rask AB, kai A(-2;1), B(2;4), ir apskaičiuok jo ilgį.", "AB=(4;3), ilgis 5.", "Atimant koordinates svarbu atimti pradžios tašką iš pabaigos taško."),
            new Topic("Kvadratinės lygtys",
                "Lygties ax^2+bx+c=0 (a nelygu 0) diskriminantas D=b^2-4ac. Jei D>0, yra du skirtingi realieji sprendiniai x=(-b±sqrt(D))/(2a). Jei D=0, vienas sprendinys; jei D<0, realiųjų sprendinių nėra. Pavyzdys: x^2-5x+6=0, D=1, šaknys 2 ir 3.",
                "Išspręsk x^2-7x+12=0 ir patikrink šaknis.", "D=1, x=3 arba x=4.", "Nepamiršti minuso prieš b ir dalybos iš viso 2a."),
            new Topic("Lygčių sistemos",
                "Keitimo būdu iš vienos lygties išreiškiamas kintamasis ir įstatomas į kitą. Sudėties būdu lygtys dauginamos taip, kad vieno kintamojo koeficientai būtų priešingi. Pavyzdžiui x+y=7, x-y=1: sudėjus gaunama 2x=8, x=4, y=3.",
                "Išspręsk 2x+y=11 ir x-y=1 abiem būdais.", "x=4, y=3.", "Pakeistą reikšmę patikrinti abiejose pradinėse lygtyse."),
            new Topic("Tikimybės",
                "Vienodai galimų baigčių atveju P(A)=palankių baigčių skaičius / visų baigčių skaičius. Priešingo įvykio tikimybė 1-P(A). Nepriklausomiems įvykiams P(A ir B)=P(A)*P(B). Metant sąžiningą kauliuką lyginio skaičiaus tikimybė 3/6=1/2.",
                "Dukart metama sąžininga moneta. Kokia tikimybė bent kartą gauti herbą?", "1-1/4=3/4.", "Sujungiant įvykius atskirti nepriklausomybę nuo nesuderinamumo.")),
        "Fizika", List.of(
            new Topic("Mechanika ir Niutono dėsniai",
                "Greitis v=s/t, pagreitis a=Δv/Δt. Antrasis Niutono dėsnis F=ma taikomas atstojamajai jėgai. Jėgos matavimo vienetas niutonas. Jei 2 kg kūną veikia 6 N atstojamoji jėga, pagreitis 3 m/s². Trečiasis dėsnis aprašo vienodo dydžio priešingų krypčių jėgas skirtingiems kūnams.",
                "4 kg kūną veikia 12 N jėga į dešinę ir 4 N į kairę. Rask pagreitį.", "F=8 N į dešinę, a=2 m/s².", "Naudoti atstojamąją, o ne vienos jėgos dydį."),
            new Topic("Elektros grandinės",
                "Omo dėsnis U=IR: įtampa voltais, srovė amperais, varža omais. Nuosekliai sujungtų rezistorių varžos sudedamos; lygiagrečiai 1/R=1/R1+1/R2. Galia P=UI. 6 V įtampa 3 omų rezistoriuje sukelia 2 A srovę.",
                "Prie 12 V šaltinio nuosekliai prijungti 2 ir 4 omų rezistoriai. Rask srovę ir galią.", "R=6 Ω, I=2 A, P=24 W.", "Nepainioti nuoseklaus ir lygiagretaus jungimo taisyklių.")),
        "Anglų kalba", List.of(
            new Topic("Present Simple ir Present Continuous",
                "Present Simple vartojamas įpročiams: I study every day. Trečiajam asmeniui pridedama -s: she studies. Present Continuous vartojamas dabar vykstančiam veiksmui: I am studying now; he is reading. Klausimai: Do you study? Are you studying?",
                "Įrašyk: She usually (walk) to school, but today she (take) the bus.", "She usually walks to school, but today she is taking the bus.", "Nepamiršti pagalbinio am/is/are tęstiniame laike."),
            new Topic("Past Simple ir Present Perfect",
                "Past Simple nusako baigtą veiksmą konkrečiu praeities laiku: I visited London last year. Present Perfect (have/has + past participle) sieja praeities veiksmą su dabartimi: I have visited London twice. Su yesterday ar last year dažniausiai vartojamas Past Simple.",
                "Parink laiką: I (finish) my homework yesterday. She (never see) snow.", "I finished my homework yesterday. She has never seen snow.", "Atskirti konkretų baigtą laiką nuo patirties iki dabar.")),
        "Lietuvių kalba", List.of(
            new Topic("Sakinio dalys",
                "Veiksnys atsako į klausimą kas?, tarinys nusako veiksmą arba būseną. Papildinys atsako į netiesioginių linksnių klausimus, pažyminys apibūdina daiktavardį, aplinkybė nusako vietą, laiką, būdą. Sakinyje Mokinys vakar skaitė įdomią knygą veiksnys yra mokinys, tarinys skaitė, laiko aplinkybė vakar.",
                "Nustatyk sakinio dalis: Mergaitė ryte piešė spalvotą paveikslą.", "Veiksnys mergaitė, tarinys piešė, aplinkybė ryte, pažyminys spalvotą, papildinys paveikslą.", "Sakinio dalis nustatyti pagal ryšį ir klausimą, ne vien žodžio vietą."),
            new Topic("Samprotavimo pastraipa",
                "Pastraipoje formuluojamas teiginys, jis pagrindžiamas argumentu ir konkrečiu pavyzdžiu, pabaigoje susiejamas su pagrindine mintimi. Citata turi būti tiksli ir nurodyti šaltinį. Argumentas paaiškina, kodėl teiginys pagrįstas, o ne tik pakartoja teiginį.",
                "Sukurk pastraipos planą tema Kodėl svarbu skaityti?", "Teiginys apie kritinį mąstymą, argumentas apie skirtingas perspektyvas, konkretus perskaityto kūrinio pavyzdys, apibendrinimas.", "Pavyzdį susieti su argumentu ir vengti nepagrįstų apibendrinimų.")),
        "Chemija", List.of(
            new Topic("Cheminių lygčių lyginimas",
                "Reakcijos lygtis turi išlaikyti kiekvieno elemento atomų skaičių. Keičiami koeficientai, ne medžiagų formulės indeksai. Vandenilio degimas: 2H2+O2→2H2O. Abiejose pusėse yra 4 H ir 2 O atomai.",
                "Išlygink Al+O2→Al2O3.", "4Al+3O2→2Al2O3.", "Nekeisti indeksų medžiagos formulėje."),
            new Topic("Medžiagos kiekis ir molinė masė",
                "Medžiagos kiekis n=m/M, kur m gramais, M gramais moliui, n moliais. Vienas molis turi maždaug 6,022*10^23 dalelių. Vandens molinė masė apie 18 g/mol, todėl 36 g vandens yra 2 mol.",
                "Kiek molių sudaro 44 g CO2, kai M=44 g/mol?", "n=44/44=1 mol.", "Suderinti masės ir molinės masės vienetus.")),
        "Informatika", List.of(
            new Topic("Algoritmai ir ciklai",
                "Algoritmas yra baigtinė aiškių veiksmų seka. Python for ciklas pereina per sekos elementus; while kartojamas, kol sąlyga teisinga. Sumavimo algoritmas: suma=0; for x in [2,3,5]: suma+=x. Rezultatas 10. Linijinės paieškos sudėtingumas O(n).",
                "Parašyk pseudokodą, kuris suskaičiuoja lyginius sąrašo elementus.", "Skaitiklis=0; kiekvienam x, jei x mod 2=0, skaitiklį padidinti vienetu.", "Inicializuoti skaitiklį prieš ciklą, ne ciklo viduje."),
            new Topic("Duomenų bazės ir SQL",
                "Pirminis raktas unikaliai identifikuoja eilutę, išorinis raktas sieja lenteles. SELECT pasirenka stulpelius, WHERE filtruoja eilutes, JOIN jungia pagal ryšį. Pavyzdys: SELECT name FROM students WHERE grade >= 8. GROUP BY grupuoja, COUNT skaičiuoja įrašus.",
                "Kaip gauti mokinių skaičių pagal klasę lentelėje students(class_name)?", "SELECT class_name, COUNT(*) FROM students GROUP BY class_name;", "Agreguojant parinkti tinkamą GROUP BY stulpelį.")),
        "Biologija", List.of(
            new Topic("Ląstelė ir organelės",
                "Branduolyje saugoma DNR; ribosomos sintetina baltymus, mitochondrijos dalyvauja ląsteliniame kvėpavime ir ATP gamyboje. Augalinės ląstelės turi sienelę ir chloroplastus. Plazminė membrana reguliuoja medžiagų judėjimą.",
                "Paaiškink, kuo skiriasi mitochondrijų ir chloroplastų paskirtis.", "Mitochondrijos dalyvauja ATP gamyboje kvėpuojant, chloroplastai fotosintezėje naudoja šviesos energiją.", "Nepainioti ląstelių organelių su visos ląstelės funkcijomis."),
            new Topic("Fotosintezė",
                "Fotosintezėje iš anglies dioksido ir vandens naudojant šviesos energiją gaminamos organinės medžiagos ir išsiskiria deguonis. Supaprastinta lygtis 6CO2+6H2O→C6H12O6+6O2. Greitį gali riboti šviesa, CO2 koncentracija ir temperatūra.",
                "Kodėl padidinus šviesą fotosintezė gali nebegreitėti?", "Kitas veiksnys, pavyzdžiui CO2 koncentracija, tampa ribojančiu.", "Atskirti ribojantį veiksnį nuo visų fotosintezei reikalingų sąlygų.")),
        "Istorija", List.of(
            new Topic("Lietuvos valstybės atkūrimas 1918 m.",
                "1918 m. vasario 16 d. Lietuvos Taryba paskelbė nepriklausomos, demokratiniais pamatais sutvarkytos Lietuvos valstybės atkūrimą su sostine Vilniumi. Aktas priimtas Pirmojo pasaulinio karo pabaigos kontekste. Valstybės institucijų kūrimas ir nepriklausomybės gynimas tęsėsi po paskelbimo.",
                "Atskirk Vasario 16-osios akto paskelbimą nuo valstybės institucijų kūrimo.", "Aktas deklaravo valstybės atkūrimą, o institucijoms ir valstybingumui įtvirtinti reikėjo vėlesnių veiksmų.", "Nepainioti 1918 m. ir 1990 m. nepriklausomybės aktų."),
            new Topic("Istorinių šaltinių analizė",
                "Pirminis šaltinis sukurtas tiriamu laikotarpiu arba jo dalyvio, antrinis šaltinis analizuoja ankstesnius įvykius. Vertinant šaltinį nustatomas autorius, laikas, paskirtis, auditorija ir galimas šališkumas. Teiginius verta palyginti su kitais nepriklausomais šaltiniais.",
                "Palygink 1918 m. laišką ir šiuolaikinį istorijos vadovėlį.", "Laiškas gali būti pirminis šaltinis, vadovėlis dažniausiai antrinis; abiem reikia konteksto ir kritinio vertinimo.", "Šaltinio artumas įvykiui savaime negarantuoja jo objektyvumo."))
    );

    public static List<Topic> topics(String subject) {
        List<Topic> topics = TOPICS.get(subject);
        if (topics == null) {
            throw new IllegalArgumentException("Nežinomas demonstracinis dalykas: " + subject);
        }
        return topics;
    }
}
