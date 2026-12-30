package dev.cairn.agent.domains.chat

/** Le vocabulaire du moteur. Pour ajouter une tournure, complète la liste puis ajoute une phrase à phrases.txt. */
internal object Vocabulary {
    private val I = RegexOption.IGNORE_CASE
    // Pas de \b : son sens diffère entre la JVM et Android devant une lettre accentuée.
    private const val END = "(?!\\p{L})"
    private const val START = "(?<![\\p{L}'-])"

    // Verbes

    private const val NOT_INFINITIVES =
        "hier|premier|dernier|d[îi]ner|déjeuner|dejeuner|petit-déjeuner|souper|goûter|cher|fer|mer|ver|hiver|courrier|papier|cahier|fichier|" +
            "janvier|février|fevrier|soir|noir|espoir|loisir|plaisir|souvenir|avenir|désir|cuir|tir|atelier|quartier|chantier|panier|dossier|" +
            "escalier|calendrier|métier|collier|clavier|évier|palier|gravier|sanglier|poirier|pommier|cerisier|olivier|rosier|damier|" +
            "affaires?|cuivre|poivre|livre|sucre|beurre|xavier|didier|roger|gauthier|walter|esther|jennifer|casimir|vladimir|boucher|boulanger|charcutier|pâtissier|plombier|infirmier|pompier|banquier|menuisier|cuisinier|fermier|jardinier|conseiller|" +
            "étranger|saladier|oreiller|sentier|danger|loyer|foyer|scanner|poster|manager|burger|hamburger|cancer|super|hyper|enfer"
    private const val INFINITIVE_ENDS =
        "\\p{L}{2,}(?:er|ir)|\\p{L}*(?:[eo]ndre|erdre|mettre|battre|crire|lire|dire|faire|uire|suivre|vivre|boire|croire|clure|oudre|" +
            "[eoa]indre|raire|rompre|vaincre|connaître|paraître|plaire)"
    private const val PRONOUN = "(?:(?:me|te|se|nous|vous|le|la|les|lui|leur|en|y) |[mtsl]')*"
    const val INFINITIVE = "$PRONOUN(?!(?:$NOT_INFINITIVES)$END)(?:$INFINITIVE_ENDS)$END(?! (?:a|est|va|ont|sont|était|s'appelle)$END)"

    /** « il faut que j'aille » se lit mieux « aller » dans une liste. */
    private val SUBJUNCTIVES = mapOf(
        "aille" to "aller", "fasse" to "faire", "refasse" to "refaire", "sois" to "être", "soit" to "être", "aie" to "avoir", "ait" to "avoir",
        "prenne" to "prendre", "reprenne" to "reprendre", "apprenne" to "apprendre", "mette" to "mettre", "remette" to "remettre", "écrive" to "écrire",
        "inscrive" to "inscrire", "réponde" to "répondre", "rende" to "rendre", "vende" to "vendre", "descende" to "descendre", "attende" to "attendre",
        "dise" to "dire", "lise" to "lire", "relise" to "relire", "conduise" to "conduire", "construise" to "construire", "traduise" to "traduire",
        "vienne" to "venir", "revienne" to "revenir", "prévienne" to "prévenir", "tienne" to "tenir", "voie" to "voir", "reçoive" to "recevoir",
        "boive" to "boire", "sorte" to "sortir", "parte" to "partir", "dorme" to "dormir", "serve" to "servir", "ouvre" to "ouvrir", "offre" to "offrir",
        "coure" to "courir", "suive" to "suivre", "peigne" to "peindre", "repeigne" to "repeindre", "atteigne" to "atteindre", "obtienne" to "obtenir", "retienne" to "retenir", "devienne" to "devenir", "comprenne" to "comprendre", "surprenne" to "surprendre", "promette" to "promettre", "permette" to "permettre", "transmette" to "transmettre", "batte" to "battre", "perde" to "perdre", "morde" to "mordre", "tonde" to "tondre", "couvre" to "couvrir", "découvre" to "découvrir", "cueille" to "cueillir", "accueille" to "accueillir", "souscrive" to "souscrire", "décrive" to "décrire", "vive" to "vivre", "aperçoive" to "apercevoir", "sache" to "savoir", "cuise" to "cuire", "réduise" to "réduire", "produise" to "produire", "introduise" to "introduire", "parcoure" to "parcourir", "ressorte" to "ressortir", "reparte" to "repartir", "poursuive" to "poursuivre", "rejoigne" to "rejoindre", "joigne" to "joindre", "plaigne" to "plaindre", "élise" to "élire", "exclue" to "exclure", "conclue" to "conclure", "revoie" to "revoir", "prévoie" to "prévoir", "refende" to "refendre", "défende" to "défendre", "tende" to "tendre", "étende" to "étendre", "entende" to "entendre", "suspende" to "suspendre", "détende" to "détendre", "revende" to "revendre", "redescende" to "redescendre", "corresponde" to "correspondre", "confonde" to "confondre", "fonde" to "fondre", "éteigne" to "éteindre", "résolve" to "résoudre", "couse" to "coudre",
        "appelle" to "appeler", "rappelle" to "rappeler", "jette" to "jeter", "glisse" to "glisser", "visse" to "visser", "laisse" to "laisser", "baisse" to "baisser",
        "essaie" to "essayer", "renouvelle" to "renouveler",
    )
    private val GRAVE = Regex(".*(?:achète|mène|lève|pèse|sème|gèle|pèle|crève|achève|cisèle|modèle|martèle|harcèle)")
    val SUBJUNCTIVE_CUE = Regex("(?:que (?:je|tu)|que j'|qu'on)\\s*$", I)
    private val PRONOUNS = Regex("^$PRONOUN", I)

    fun infinitive(text: String): String {
        val pronouns = PRONOUNS.find(text)?.value.orEmpty()
        val verb = text.drop(pronouns.length).takeWhile { it.isLetter() }
        val plain = verb.lowercase()
        val base = SUBJUNCTIVES[plain] ?: when {
            plain.length < 4 || !plain.endsWith("e") -> return text
            plain.endsWith("isse") -> plain.dropLast(4) + "ir"
            plain.endsWith("oie") || plain.endsWith("uie") -> plain.dropLast(2) + "yer"
            plain == "paie" -> "payer"
            // achète, enlève : l'accent disparaît. Récupère, sèche, règle : il change.
            plain.lastIndexOf('è') >= plain.length - 5 && 'è' in plain ->
                plain.replaceRange(plain.lastIndexOf('è'), plain.lastIndexOf('è') + 1, if (GRAVE.matches(plain)) "e" else "é") + "r"
            else -> plain + "r"
        }
        return pronouns + base + text.drop(pronouns.length + verb.length)
    }

    private const val IMPERATIVE_VERBS =
        "appelle|rappelle(?![- ]moi)|téléphone|prends|reprends|réserve|achète|rachète|envoie|renvoie|paie|paye|règle|écris|réponds|" +
            "demande(?! de )|vérifie|contrôle(?= l)|passe|repasse|fais|refais|sors|rentre|range|lave|récupère|cherche|commande(?! de )|finis|" +
            "termine|prépare|contacte|relance|imprime|inscris|répare|nettoie|change|arrose|regarde|va|vas-y|dis|donne|apporte|amène|" +
            "ramène|emmène|rapporte|rends|mets|remets|pose|dépose|jette|vide|remplis|recharge|télécharge|installe|sauvegarde|signe|" +
            "scanne|plie|étends|débranche|branche|éteins|allume|ouvre|tonds|taille(?= l)|peins|monte|démonte|réchauffe|annule|confirme|valide|" +
            "organise|choisis|compare|trouve|loue|vends|publie|partage|transfère|traduis|lis|relis|corrige|révise|apprends|" +
            "remplace|renouvelle|résilie|déclare|calcule|trie|archive|supprime|efface|essaie|teste|goûte|visite|invite|remercie|" +
            "préviens|informe|explique|montre|propose|décide|attends|surveille|garde|aide|accompagne|dépêche-toi de|occupe-toi de"
    const val IMPERATIVE = "(?:$IMPERATIVE_VERBS)$END(?! (?:a|est|va|ont|sont|était)$END)"

    /** « tous les lundis sortir la poubelle ». */
    val STARTS_WITH_VERB = Regex("^(?:(?:tous|toutes) les (?:\\p{L}+ ){1,2}|chaque \\p{L}+ )?(?:$INFINITIVE|$IMPERATIVE)", I)

    // Demandes

    private const val WHO = "(?: que (?:je|tu|nous)$END| que j'| qu'on$END)?"
    private const val CUES =
        // ne pas oublier
        "(?:il )?(?:ne )?(?:faut|faudra|faudrait)(?: surtout)? pas (?:que (?:je|tu|nous) |que j'|qu'on )?(?:n')?oubli(?:er|e|es|ions)(?: de$END| d')?|" +
            "(?:(?:n')?oublie(?= (?:surtout )?pas)|n'oublions|(?:n')?oubliez(?= (?:surtout )?pas)|(?:ne )?(?:surtout )?pas oublier)(?: surtout)?(?: pas)?(?: de$END| d')?|" +
            // il faut
            "(?:il )?(?:(?:me|te|nous|vous) )?(?:faut|faudra|faudrait|va falloir)$END(?: (?:bien|aussi|vraiment|absolument)(?= qu))?(?! (?:pas|plus|jamais)$END)$WHO|" +
            "(?:je|tu) (?:dois|devrais|devrai|devais|vais devoir)$END(?! (?:pas|plus|dire|avouer)$END)|" +
            "on (?:doit|devrait|devra|va devoir)$END(?! (?:pas|plus|dire)$END)|nous (?:devons|devrions|devrons)$END(?! (?:pas|plus)$END)|" +
            "(?:j'ai|j'aurais|on a|on aurait|nous avons)(?: vraiment)? besoin (?:de$END|d')(?= ?$INFINITIVE)|(?:j'ai|on a|nous avons)(?: encore)? à (?=$INFINITIVE)|" +
            "il (?:me |nous )?reste(?: encore)? à (?=$INFINITIVE)|il (?:est|serait)(?: grand)? temps (?:de$END|d')|c'est le moment (?:de$END|d')|" +
            // envies et engagements
            "(?:j'aimerais(?: bien)?|je voudrais|je veux|on aimerait|on voudrait|on veut|je compte|je pense|j'espère) (?=$INFINITIVE)|" +
            "(?:j'ai (?:promis|prévu|décidé|envie|oublié|accepté)|on a (?:prévu|promis|décidé)|je me charge|je m'occupe) (?:de$END|d')(?= ?$INFINITIVE)|" +
            "je me suis engagée? à|" +
            // rappels
            "(?:penser|pense|pensez|pensons)(?: bien)? (?:à|aux?)$END|fais[- ]moi penser (?:à|aux?)$END|" +
            "rappelle[rz]?[- ]moi(?: de$END| d'| qu'il faut$END| que(?=\\s)| qu')?|rappeler (?:de$END|d')|tu me rappelles (?:de$END|d')|tu me fais penser (?:à|aux?)$END|préviens[- ]moi (?:de$END|d')|" +
            "(?:à faire|to ?do)$END ?:?"
    val CUE = Regex("$START(?:$CUES)", I)
    val STARTS_WITH_CUE = Regex("^(?:$CUES)", I)
    /** « rappelle-moi que je dois… », « il faut aussi… » : rien de tout cela n'entre dans le titre. */
    val AFTER_CUE = Regex("^(?:(?:aussi|absolument|impérativement|vraiment|surtout|vite|rapidement|également|encore|bien|juste|urgemment)$END ?|(?:de |d'|à )(?=$INFINITIVE))+(?=\\S)", I)

    val IMPORTANT = Regex("$START(?:urgent|urgente|urgence|important|importante|absolument|impérativement|en priorité|prioritaire|crucial|au plus vite|dès que possible|asap)$END", I)

    // Ordres donnés à Cairn

    const val CREATE = "(?:r?ajoute|créer|crée|mets|mett|fais|prévois|prévoi|planifie|programme|note|enregistre|inscris|bloque|cale|place)(?:r|re|z)?(?:[- ]moi)?"
    private const val COLON = "(?: ?:| pour$END| que$END| de$END| d'(?=\\p{L}))? ?"
    val ORDER_NOTE = Regex(
        "^(?:$CREATE (?:une |la |cette )?(?:nouvelle )?note$END(?: ?:| que$END| qui dit que$END| pour dire que$END)?|" +
            "(?:prends |prendre )?(?:en )?note[rz]?(?: bien)?(?: que$END| ?:)|(?:prends|prendre) (?:en )?note(?: de)?$END|" +
            "note[rz]? (?=(?:le |la |les |mon |ma |mes |l')(?!rdv|rendez|réunion|courses|événement|départ))|" +
            "(?:souviens-toi|rappelle-toi|retiens|mémorise|garde en tête|sache|pour info ?:?|pense-bête ?:)(?: que$END)?|(?:j'ai une |une |nouvelle )?idée ?:|mémo ?:?) ?", I,
    )
    val ORDER_ACTION = Regex("^$CREATE (?:une |un )?(?:nouvelle |nouveau )?(?:action|tâche|rappel|alerte|alarme|chose à faire)$END$COLON", I)
    val ORDER_AGENDA = Regex("^$CREATE (?:dans |à |sur )?(?:mon |l'|le )(?:agenda|calendrier)$END(?: ?:)? ?", I)
    val ORDER_AGENDA_END = Regex("^$CREATE (?:un |une |le |la )?(.+?) (?:dans|à|sur) (?:mon |l'|le )(?:agenda|calendrier)$", I)
    val ORDER_EVENT = Regex("^$CREATE (?:un |une |le |la )?(?=(?:rendez[- ]vous|rdv|réunion|visio|événement)$END)", I)
    val ORDER_DEPARTURE = Regex("^$CREATE (?:un |le )?(?=départ$END)", I)
    val ORDER_SHOPPING = Regex("^(?:$CREATE (?:des |les |aux |sur les |dans les |à mes )?courses)$END ?[:,]? ?", I)
    val ORDER_SHOPPING_END = Regex(" (?:aux|dans les|sur les|à mes|à la liste des|à la liste de|sur la liste de|sur la liste des) courses$", I)
    val ORDER_MEAL = Regex("^$CREATE (.+) (?:au|dans le|sur le) menu(?: de| du)?$", I)
    val MEAL_HEAD = Regex("^(?:(?:au menu|menu|repas|(?:pour )?le (?:dîner|déjeuner|repas))(?: de| du)? ?:|prévoir |prévois |(?:au menu|menu|repas)(?: de| du)? )(?=\\S)", I)
    /** Une demande sans contenu : « ajoute une note ». */
    val EMPTY_ORDER = Regex(
        "^$CREATE (?:une |un |des |les |le |la )?(?:nouvelle |nouveau )?(?:note|action|tâche|rappel|courses|rendez[- ]vous|rdv|événement|repas|départ|article)$", I,
    )

    /** « bloque mardi matin pour la compta », une fois la date retirée. */
    val ORDER_BLOCK = Regex("^(?:bloque|cale|réserve)[rz]?(?:[- ]moi)?(?: (?:du temps|un créneau|la matinée|la journée|la soirée|l'après-midi))? pour ", I)

    // Rendez-vous et départs

    /** Sans jour ni heure, Cairn les demande. */
    val APPOINTMENT = Regex("^(?:(?:mon|ma|un|une|le|la) )?(?:rdv|rendez[- ]vous|réunion|réu|visio|entretien|consultation)$END", I)
    /** Un moment de la journée ou un jour suffit à en faire un rendez-vous. */
    val OCCASION = Regex(
        "^(?:(?:mon|ma|un|une|le|la|petit|grand) |l')?(?:dentiste|médecin|docteur|pédiatre|ophtalmo|orthodontiste|orthophoniste|kiné|ostéo|ostéopathe|dermato|" +
            "dermatologue|gynéco|gynécologue|cardiologue|sage-femme|infirmière|véto|vétérinaire|psy|coiffeur|coiffeuse|garagiste|garage|notaire|avocat|banquier|" +
            "banque|prise de sang|analyses|radio|irm|échographie|vaccin|contrôle technique|cours (?:de|d')|cours$|match|entraînement|concert|spectacle|" +
            "théâtre|ciné|cinéma|expo|exposition|musée|festival|anniversaire|anniv|mariage|baptême|enterrement|fête|soirée|apéro|barbecue|bbq|brunch|" +
            "petit[- ]déjeuner|petit[- ]déj|déjeuner|déj|dîner|diner|souper|goûter|café|verre|resto|restaurant|conférence|webinaire|formation|examen|oral|" +
            "partiel|atelier|visite|vol|train|avion|bateau|ferry|livraison|permanence|point|call|appel|séance|yoga|piscine|foot|tennis|danse|judo|" +
            "sortie|marché|brocante|balade|rando|randonnée|vide-grenier|portes ouvertes|vacances|week-end)(?=$|[ ,])", I,
    )
    /** Voir ou recevoir quelqu'un un jour donné. */
    val MEETS = Regex(
        "^(?:je|on|nous) (?:(?:me|se|nous) (?:vois|voit|voyons|fais|fait|faisons|retrouve|retrouvons)|vois|voit|voyons|vais (?:au|aux|à|chez|en|voir)|va (?:au|aux|à|chez|en|voir)|allons|reçois|reçoit|recevons|rencontre|retrouve|" +
            "dîne|déjeune|mange|joue|accueille|fête|fêtons)$END|.* (?:passe|passent|vient|viennent|arrive|arrivent|débarque|nous rend visite)$END", I,
    )
    val HAVE = Regex("^(?:j'ai|on a|nous avons|il y a|y a) (?:(?:un|une|le|la|mon|ma|des) |l')?", I)
    val DEPARTURE = Regex("^(?:départ|depart)$END|^(?:je pars|je m'en vais|je décolle|partir)$END", I)
    /** « on part » raconte souvent autre chose : il faut un jour ou une heure. */
    val WE_LEAVE = Regex("^(?:on part|on s'en va|on décolle|on y va|nous partons|on prend la route)$END", I)

    // Ce qui ne demande rien

    val PAST = Regex(
        "(?<![\\p{L}-])(?:hier|avant-hier)$END|$START(?:j'ai|on a|nous avons|(?:il|elle) a|(?:ils|elles) ont) (?:pas |bien |déjà |enfin )?" +
            "(?!(?:kiné|ciné|café|thé|marché|congé|musée|réservé|prévu|calé|bloqué|pris (?:rdv|rendez)))(?:\\p{L}+é|vu|eu|fait|pris|mis|dit|lu|reçu|perdu|fini|couru|bu|appris|entendu|répondu|rendu|vendu)$END|" +
            "$START(?:(?:la semaine|le mois|l'année|l'an) derni(?:er|ère)|(?:$DAYS) dernier|était|étaient|c'était|j'avais|avait|j'ai déjà|on a déjà|il y a (?:\\d+|un|une|deux|trois) (?:jours?|semaines?|mois|ans?|heures?|minutes?))$END", I,
    )
    private const val DAYS = "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche"
    val REFUSAL = Regex("(?:ne |n'|^)(?:\\p{L}+ )?(?:faut|faudra|faudrait|dois|doit|devons|ai|a)(?: plus| pas| jamais)$END(?! (?:que |qu'|de(?:s| la)? |d'|du )?(?:(?:je|tu|on|nous) |j')?(?:n')?oubli)", I)
    val IDEA = Regex("^(?:et si |pourquoi (?:ne )?pas |(?:on|je|tu|nous) (?:pourrait|pourrais|pourrions) |(?:ce|ça) serait |idées? |j'ai une idée)", I)
    /** Un fait qui donne une heure sans que personne n'ait rendez-vous. */
    val FACT = Regex("$START(?:ferme|ferment|ouvre|ouvrent|est servie?|est ouverte?|(?:est|sont) (?:annulée?s?|reportée?s?|décalée?s?)|est fermée?|finit toujours|s'appelle|(?:a|ont) dit|coûte|mesure|pèse|consomme)$END", I)

    // Politesse et hésitations

    val FILLER = Regex(
        "^(?:(?:euh|heu|hum|bah|ben|bon|alors|donc|voilà|du coup|en fait|et puis|puis|et|ok|okay|ouais|oui|ah|ah oui|eh|hé|hey|salut|bonjour|aussi|" +
            "ensuite|après ça|sinon|au fait|tiens|dis|dis donc|allez|là|cairn)(?=[\\s,!.]|$)[\\s,!.]*)+(?! ?(?:à|que) )", I,
    )
    /** « je pense qu'il faut… » : seule la suite compte. */
    val OPINION = Regex("^(?:je (?:pense|crois|me dis|sais|sens)|j'ai l'impression)(?: aussi| bien)? (?:qu'(?=il (?:faut|faudrait|faudra)|on (?:doit|devrait))|que (?=je (?:dois|devrais)))", I)
    /** « quand je rentre il faut… » : la condition passe dans les détails. */
    val CONDITION = Regex("^(?:quand|si|s'il|dès que|une fois que|avant de|avant que|après|comme|vu que|puisque)$END", I)
    val HESITATION = Regex("$START(?:euh|heu|hum)$END,? ?", I)
    val PLEASE = Regex(",? ?$START(?:s'il te pla[îi]t|s'il vous pla[îi]t|stp|svp|merci(?: d'avance)?)$END ?,?(?=.|$)", I)
    val POLITE = Regex(
        "^(?:est-ce que )?(?:tu peux|tu pourrais|tu veux bien|peux[- ]tu|pourrais[- ]tu|veux[- ]tu bien|vous pouvez|pouvez-vous|j'aimerais que tu|je veux que tu|je voudrais que tu)" +
            "(?: me| m'| nous)? ?(?=(?:$INFINITIVE|$IMPERATIVE))", I,
    )
    val SMALL_TALK = Regex(
        "(?:(?:bonjour|bonsoir|bonne (?:nuit|journée|soirée)|salut|coucou|hello|hey|merci(?: beaucoup| bien)?|ok|okay|d'accord|oui|non|super|parfait|génial|" +
            "top|cool|nickel|euh|ça va|cairn|au revoir|bonne année|bonnes fêtes|joyeux noël|joyeuses fêtes|c'est bon|c'est tout|à plus|à demain|bien|très bien)[ .!?,…]*)+", I,
    )
    val CANCEL = Regex("^(?:non(?: merci)?|annule[rz]?(?: ça)?|laisse(?: tomber)?|oublie(?: ça)?|rien|tant pis|peu importe)[.! ]*$", I)

    // Questions : comparées à un texte en minuscules et sans accents.

    val ASKS = Regex(
        "^(?:qu'est-ce|est-ce|qu'ai-je|ai-je|quoi|quels?|quelles?|qui|quand|ou est|ou sont|combien|comment|c'est quoi|c'est quand|mon (?:programme|planning|agenda)|" +
            "le programme|dis[- ]moi (?:ce|quel|si|quand))(?!\\p{L})|(?:j'ai|on a|je fais|on fait|on mange|y a|il (?:nous |me )?manque|je dois faire|prevu) quoi(?!\\p{L})|" +
            "^(?:montre|affiche|lis|donne|rappelle)(?:[- ]moi)? (?!moi |de |d'|que |qu')(?=.*(?:liste|courses|agenda|programme|planning|menu|repas|rendez-vous|rdv))",
    )
    val ABOUT_MEALS = Regex("(?<!\\p{L})(?:mange|manger|repas|menu|cuisine|dine)(?!\\p{L})")
    val ABOUT_SHOPPING = Regex("(?<!\\p{L})(?:courses|acheter|achete|manque|la liste)(?!\\p{L})")
    val ABOUT_AGENDA = Regex(
        "(?<!\\p{L})(?:libre|dispo|disponible|occupee?|prevue?s?|programme|agenda|planning|rendez-vous|rdv|reunions?|(?:a|dois|doit) faire|fasse|(?:j'ai|on a|fais|fait) quoi|ai-je|j'ai quelque chose|on a quelque chose|" +
            "qu'est-ce (?:que j'ai|qu'on a|qu'il y a|que je fais|qu'on fait)|m'attend|un truc|quelque chose|du temps|quoi (?:de beau|demain|aujourd'hui))(?!\\p{L})",
    )
    val UNANSWERABLE = Regex("^(?:tu (?:fais|es|vas|peux|sais)|qui|quand|ou|combien|comment|pourquoi|c'est quand)(?!\\p{L})")
}
