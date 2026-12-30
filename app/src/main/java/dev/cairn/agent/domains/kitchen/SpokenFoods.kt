package dev.cairn.agent.domains.kitchen

/**
 * Aliments et produits reconnus dans une phrase, en plus du livre de recettes. Même format que [FOODS].
 * La lecture des tickets ne s'en sert pas : ces mots finnois y feraient de faux positifs (« tilli » dans « pastilli »).
 */
internal val SPOKEN_FOODS: Map<Aisle, String> = mapOf(
    Aisle.PRODUCE to """
        Aubergines=munakoiso!; Échalotes=salottisipuli; Radis=retiisi!; Céleri=selleri!; Navets=nauris; Panais=palsternakka
        Fenouil=fenkoli!; Haricots verts=vihreä papu!; Asperges=parsa!; Chou-fleur=kukkakaali!; Choux de Bruxelles=ruusukaali!; Chou rouge=punakaali!
        Roquette=rucola!; Mâche=vuonankaali!; Endives=endiivi!; Artichauts=artisokka!; Potiron=kurpitsa!; Tomates cerises=kirsikkatomaatti!
        Basilic=basilika!; Coriandre=korianteri!; Menthe=minttu!; Ciboulette=ruohosipuli!; Aneth=tilli!; Thym=timjami!
        Romarin=rosmariini!; Citrons verts=lime!; Clémentines=klementiini; Pamplemousse=greippi; Kiwis=kiivi!; Ananas=ananas!
        Mangue=mango!; Pêches=persikka!; Abricots=aprikoosi!; Prunes=luumu!; Cerises=kirsikka!; Framboises=vadelma!
        Melon=meloni!; Pastèque=vesimeloni!; Figues=viikuna!; Grenade=granaattiomena!; Fruits=hedelmä!; Légumes=vihannes!; Rutabaga=lanttu; Céleri-rave=juuriselleri""",
    Aisle.MEAT to """
        Steak haché=jauhelihapihvi!/MEAT; Steak=pihvi!/MEAT; Viande hachée=jauheliha!/MEAT; Viande=liha!/MEAT; Bœuf=naudanliha!/MEAT; Porc=porsaanliha!/MEAT
        Veau=vasikanliha!/MEAT; Agneau=karitsa!/MEAT; Lardons=pekonikuutio!/MEAT; Côtelettes=kyljys!/MEAT; Merguez=merguez!/MEAT; Saucisson=meetvursti/MEAT
        Chorizo=chorizo!/MEAT; Canard=ankka!/POULTRY; Blancs de poulet=broilerin rintafilee!/POULTRY; Cuisses de poulet=broilerin koipi!/POULTRY; Nuggets=kananugetti!/POULTRY; Poisson=kala!/FISH
        Cabillaud=turska!/FISH; Truite=kirjolohi!/FISH; Saumon fumé=savulohi!/FISH; Crevettes=katkarapu!/FISH; Moules=simpukka!/FISH; Surimi=surimi!/FISH
        Poisson pané=kalapuikko/FISH; Poulet haché=broilerin jauheliha!/POULTRY; Bœuf à mijoter=karjalanpaisti!/MEAT; Blanc de dinde=kalkkunaleike!/POULTRY
        Pepperoni=pepperoni!/MEAT""",
    Aisle.FRESH to """
        Yaourts=jogurtti!; Lait d'avoine=kaurajuoma; Lait de soja=soijajuoma; Lait d'amande=mantelijuoma; Crème fraîche=ranskankerma!; Petits-suisses=rahka!
        Skyr=skyr!; Mascarpone=mascarpone!; Ricotta=ricotta!; Gruyère=gruyère; Emmental=emmental; Comté=comté
        Chèvre=vuohenjuusto!; Halloumi=halloumi!; Raclette=raclettejuusto; Pâte feuilletée=lehtitaikina!; Pâte à pizza=pizzataikina!; Houmous=hummus!
        Margarine=margariini; Yaourt au soja=soijajogurtti!; Gnocchis=gnocchi!""",
    Aisle.GROCERY to """
        Baguette=patonki!; Pain de mie=paahtoleipä!; Croissants=croissant!; Brioche=pulla!; Biscottes=korppu; Céréales=muro
        Chocolat noir=tumma suklaa; Cacao=kaakao; Pâte à tartiner=pähkinälevite; Compote=hedelmäsose; Gâteaux=kakku!; Crackers=suolakeksi
        Olives=oliivi; Cornichons=maustekurkku; Câpres=kapris; Sauce tomate=tomaattikastike; Concentré de tomate=tomaattipyree; Pesto=pesto
        Sauce piquante=chilikastike; Huile=öljy; Huile de tournesol=auringonkukkaöljy; Vinaigre=viinietikka; Vinaigre balsamique=balsamiviinietikka; Lentilles=linssi/LEGUME
        Haricots=papu/LEGUME; Semoule=mannasuurimo; Boulgour=bulgur; Polenta=polenta; Maïzena=maissitärkkelys; Chapelure=korppujauho
        Sucre glace=tomusokeri; Sucre vanillé=vaniljasokeri; Bicarbonate=ruokasooda; Noix=saksanpähkinä; Noisettes=hasselpähkinä; Cacahuètes=maapähkinä
        Noix de cajou=cashewpähkinä; Pistaches=pistaasi; Graines de chia=chia-siemen; Sardines=sardiini/FISH; Curcuma=kurkuma; Herbes de Provence=yrttiseos
        Épices=mauste; Sirop d'érable=vaahterasiirappi; Sirop=mehutiiviste; Eau=vesi; Lait en poudre=maitojauhe; Tisane=yrttitee
        Infusion=yrttitee; Capsules de café=kahvikapseli; Dosettes de café=kahvikapseli; Filtres à café=suodatinpussi; Bière=olut; Bières=olut
        Vin=viini; Vin rouge=punaviini; Vin blanc=valkoviini; Champagne=samppanja; Cidre=siideri; Limonade=limonadi
        Coca=kola; Soda=virvoitusjuoma; Jus de pomme=omenamehu; Petits pots=vauvanruoka; Lait infantile=äidinmaidonkorvike; Macaronis=makaroni
        Feuilles de lasagne=lasagnelevy; Riz à risotto=risottoriisi; Orge perlée=ohrasuurimo; Sauce à pizza=pizzakastike; Pesto rosso=pesto rosso; Nouilles de riz=riisinuudeli""",
    Aisle.FROZEN to """
        Glaçons=jääpala; Pizza surgelée=pakastepizza; Épinards surgelés=pakastepinaatti; Légumes surgelés=pakastevihannes""",
    Aisle.OTHER to """
        PQ=wc-paperi; Mouchoirs=nenäliina; Serviettes en papier=lautasliina; Lingettes=puhdistuspyyhe; Gel douche=suihkugeeli; Déodorant=deodorantti
        Après-shampoing=hoitoaine; Brosse à dents=hammasharja; Brosses à dents=hammasharja; Fil dentaire=hammaslanka; Rasoirs=partaterä; Mousse à raser=partavaahto
        Crème solaire=aurinkorasva; Coton=vanulappu; Cotons-tiges=vanupuikko; Tampons=tamponi; Serviettes hygiéniques=terveysside; Pansements=laastari
        Doliprane=parasetamoli; Paracétamol=parasetamoli; Assouplissant=huuhteluaine; Produit vaisselle=astianpesuaine; Pastilles lave-vaisselle=konetiskitabletti; Tablettes lave-vaisselle=konetiskitabletti
        Sel régénérant=konetiskisuola; Éponges=pesusieni; Javel=kloriitti; Vinaigre blanc=väkiviinaetikka; Nettoyant=puhdistusaine; Papier cuisson=leivinpaperi
        Papier aluminium=alumiinifolio; Film alimentaire=tuorekelmu; Sacs congélation=pakastuspussi; Allumettes=tulitikku; Bougies=kynttilä; Piles=paristo
        Ampoules=lamppu; Scotch=teippi; Colle=liima; Enveloppes=kirjekuori; Timbres=postimerkki; Croquettes=kuivaruoka
        Pâtée=märkäruoka; Litière=kissanhiekka""",
)
