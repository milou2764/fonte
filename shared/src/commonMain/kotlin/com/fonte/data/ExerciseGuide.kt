package com.fonte.data

/**
 * Posture de départ dessinée sur la fiche : une silhouette simple, sans prétention
 * anatomique, qui dit d'un coup d'œil de quel mouvement on parle.
 */
enum class Figure {
    BENCH,        // allongé sur un banc, barre au-dessus de la poitrine
    INCLINE,      // idem, banc incliné
    OVERHEAD,     // debout, barre au-dessus de la tête
    DIPS,         // suspendu entre deux barres, bras tendus
    PUSHUP,       // planche face au sol
    PULLUP,       // suspendu à une barre haute
    ROW,          // buste penché, barre tirée vers le ventre
    LAT_PULL,     // assis, barre tirée d'en haut
    SEATED_ROW,   // assis, poignée tirée vers soi
    DEADLIFT,     // debout, barre au sol, dos plat
    SQUAT,        // debout, barre sur les épaules, genoux fléchis
    LEG_PRESS,    // assis, plateau poussé par les pieds
    LUNGE,        // fente avant
    LEG_MACHINE,  // assis sur machine, jambes en extension
    CALF,         // debout sur la pointe des pieds
    HIP_THRUST,   // dos sur un banc, barre sur les hanches
    CURL,         // debout, barre aux mains, coudes au corps
    CABLE_DOWN,   // debout, poulie haute poussée vers le bas
    SKULL,        // allongé, barre au-dessus du front
    LATERAL,      // debout, bras écartés
    PLANK,        // gainage
    CRUNCH,       // allongé, buste relevé
    LEG_RAISE,    // allongé, jambes levées
    GENERIC       // haltère seul
}

/**
 * Fiche d'un exercice : ce qu'il travaille, comment on le fait, ce qu'on rate
 * souvent. Les fiches ne sont écrites que pour le catalogue de départ ; un
 * exercice créé par l'usager n'en a pas, et l'app le dit sans faire semblant.
 */
data class ExerciseGuide(
    val figure: Figure,
    val primary: List<Muscle>,
    val secondary: List<Muscle>,
    val steps: List<String>,
    val mistakes: List<String>
) {
    val musclesLabel: String
        get() = primary.joinToString(", ") { it.label } +
            (if (secondary.isNotEmpty()) " · secondaires : " + secondary.joinToString(", ") { it.label.lowercase() } else "")
}

object ExerciseGuides {

    fun forName(name: String): ExerciseGuide? = GUIDES[name.trim().lowercase()]

    /**
     * Recherche YouTube ciblée sur le mouvement. Un lien vers une vidéo précise
     * finirait par casser ou vieillir ; une recherche « nom + technique » renvoie
     * toujours une démonstration à jour, dans l'app YouTube si elle est là.
     */
    fun videoSearchUrl(exerciseName: String): String {
        val clean = exerciseName.substringBefore(" (").trim()
        return "https://www.youtube.com/results?search_query=" + encode("$clean technique musculation")
    }

    private fun encode(text: String): String = buildString {
        for (byte in text.encodeToByteArray()) {
            val c = byte.toInt() and 0xFF
            val ch = c.toChar()
            if (ch.isLetterOrDigit() && c < 128 || ch == '-' || ch == '_' || ch == '.') append(ch)
            else if (ch == ' ') append('+')
            else append('%').append(c.toString(16).uppercase().padStart(2, '0'))
        }
    }

    private val GUIDES: Map<String, ExerciseGuide> = listOf(
        "Développé couché" to ExerciseGuide(
            Figure.BENCH, listOf(Muscle.PECTORAUX), listOf(Muscle.TRICEPS, Muscle.EPAULES),
            listOf(
                "Allongé, pieds au sol, omoplates serrées et légèrement cambré : les épaules restent plaquées au banc.",
                "Prise un peu plus large que les épaules, poignets dans l'axe des avant-bras.",
                "Descends la barre sous contrôle jusqu'au bas des pectoraux, coudes à 45° du buste.",
                "Pousse en expirant, la barre remonte légèrement vers le visage, sans décoller les fesses."
            ),
            listOf("Coudes écartés à 90° (épaules exposées)", "Rebond sur la poitrine", "Fesses qui décollent du banc")
        ),
        "Développé couché avec pause" to ExerciseGuide(
            Figure.BENCH, listOf(Muscle.PECTORAUX), listOf(Muscle.TRICEPS, Muscle.EPAULES),
            listOf(
                "Même installation qu'au développé couché : omoplates serrées, pieds au sol, prise un peu plus large que les épaules.",
                "Descends la barre sous contrôle jusqu'à la poitrine et marque un arrêt net d'une seconde, sans relâcher la tension.",
                "Pousse depuis l'arrêt complet, sans rebond : c'est ce départ à froid qui fait la force au point bas.",
                "Garde les fesses au banc et les coudes à 45° du buste, comme sur le couché classique."
            ),
            listOf("Barre qui s'enfonce dans la poitrine pendant la pause", "Pause raccourcie sur les dernières reps", "Rebond après la pause")
        ),
        "Développé couché prise serrée (close-grip bench)" to ExerciseGuide(
            Figure.BENCH, listOf(Muscle.TRICEPS), listOf(Muscle.PECTORAUX, Muscle.EPAULES),
            listOf(
                "Installation du développé couché : omoplates serrées, pieds au sol, léger cambré.",
                "Prise à la largeur des épaules, pas plus serrée : les poignets restent dans l'axe des avant-bras.",
                "Descends la barre vers le bas des pectoraux en gardant les coudes près du buste.",
                "Pousse en verrouillant franchement les coudes en haut : c'est la fin du mouvement que cette variante renforce."
            ),
            listOf("Prise trop serrée (poignets et coudes en souffrent)", "Coudes qui s'écartent en poussant", "Charge trop lourde copiée du couché classique")
        ),
        "Développé incliné" to ExerciseGuide(
            Figure.INCLINE, listOf(Muscle.PECTORAUX), listOf(Muscle.EPAULES, Muscle.TRICEPS),
            listOf(
                "Banc incliné à 30°, pas plus : au-delà ce sont les épaules qui travaillent.",
                "Omoplates serrées, prise largeur épaules et demie.",
                "Descends la barre vers le haut des pectoraux, sous les clavicules.",
                "Pousse en gardant les coudes sous la barre."
            ),
            listOf("Banc trop redressé", "Barre descendue sur le cou")
        ),
        "Développé militaire" to ExerciseGuide(
            Figure.OVERHEAD, listOf(Muscle.EPAULES), listOf(Muscle.TRICEPS, Muscle.ABDOS),
            listOf(
                "Debout, pieds largeur de hanches, fessiers et abdos serrés pour ne pas cambrer.",
                "Barre au niveau des clavicules, coudes légèrement devant la barre.",
                "Pousse vers le haut en reculant un peu la tête, puis repasse la tête sous la barre.",
                "Verrouille les coudes en haut, la barre à l'aplomb du milieu du pied."
            ),
            listOf("Cambrure lombaire pour finir le mouvement", "Barre poussée vers l'avant plutôt qu'à la verticale")
        ),
        "Développé haltères" to ExerciseGuide(
            Figure.BENCH, listOf(Muscle.PECTORAUX), listOf(Muscle.TRICEPS, Muscle.EPAULES),
            listOf(
                "Allongé, haltères au-dessus de la poitrine, paumes vers l'avant.",
                "Descends jusqu'à ce que les coudes passent sous le niveau du banc.",
                "Remonte en rapprochant légèrement les haltères, sans les entrechoquer."
            ),
            listOf("Amplitude coupée par peur de l'étirement", "Haltères qui partent vers l'extérieur")
        ),
        "Écarté poulie" to ExerciseGuide(
            Figure.GENERIC, listOf(Muscle.PECTORAUX), emptyList(),
            listOf(
                "Un pied devant, buste légèrement penché, poignées en main, bras presque tendus.",
                "Ramène les mains devant toi en arc de cercle, comme pour serrer un tronc.",
                "Contracte une seconde, puis reviens sans laisser les épaules partir en avant."
            ),
            listOf("Coudes qui se plient (ça devient un développé)", "Charge trop lourde, buste qui bascule")
        ),
        "Dips" to ExerciseGuide(
            Figure.DIPS, listOf(Muscle.PECTORAUX, Muscle.TRICEPS), listOf(Muscle.EPAULES),
            listOf(
                "Suspendu bras tendus, épaules basses, buste légèrement penché en avant.",
                "Descends jusqu'à ce que le bras soit à l'horizontale, pas plus bas.",
                "Remonte en poussant, sans balancer les jambes."
            ),
            listOf("Descente trop profonde (épaules)", "Épaules qui remontent vers les oreilles")
        ),
        "Pompes" to ExerciseGuide(
            Figure.PUSHUP, listOf(Muscle.PECTORAUX), listOf(Muscle.TRICEPS, Muscle.EPAULES, Muscle.ABDOS),
            listOf(
                "Mains un peu plus larges que les épaules, corps aligné de la tête aux talons.",
                "Descends jusqu'à frôler le sol avec la poitrine, coudes à 45°.",
                "Pousse en gardant le gainage : le bassin ne doit ni tomber ni monter."
            ),
            listOf("Bassin qui s'affaisse", "Tête qui pique vers le sol")
        ),
        "Tractions" to ExerciseGuide(
            Figure.PULLUP, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                "Suspendu, prise pronation un peu plus large que les épaules, épaules engagées vers le bas.",
                "Tire les coudes vers les hanches jusqu'à passer le menton au-dessus de la barre.",
                "Redescends sous contrôle jusqu'à bras tendus, sans te laisser tomber."
            ),
            listOf("Balancement des jambes", "Amplitude coupée en bas", "Cou tendu pour passer le menton")
        ),
        "Rowing barre" to ExerciseGuide(
            Figure.ROW, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                "Buste penché à 45°, dos plat, genoux légèrement fléchis, barre suspendue bras tendus.",
                "Tire la barre vers le bas du ventre en serrant les omoplates.",
                "Redescends en contrôlant, le buste ne bouge pas."
            ),
            listOf("Buste qui se redresse à chaque rep (triche)", "Dos rond")
        ),
        "Rowing haltère" to ExerciseGuide(
            Figure.ROW, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                "Un genou et une main sur le banc, dos plat, haltère dans l'autre main.",
                "Tire le coude vers la hanche, pas vers l'extérieur.",
                "Descends jusqu'à l'étirement complet du dos."
            ),
            listOf("Rotation du buste pour aider", "Coude qui part sur le côté")
        ),
        "Tirage vertical" to ExerciseGuide(
            Figure.LAT_PULL, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                "Assis, cuisses calées, prise large, buste légèrement en arrière.",
                "Tire la barre vers le haut de la poitrine en abaissant les coudes.",
                "Remonte lentement jusqu'à l'étirement, épaules qui remontent un peu."
            ),
            listOf("Barre tirée derrière la nuque", "Buste qui s'allonge en arrière")
        ),
        "Tirage horizontal" to ExerciseGuide(
            Figure.SEATED_ROW, listOf(Muscle.DOS), listOf(Muscle.BICEPS),
            listOf(
                "Assis, genoux légèrement fléchis, dos droit, poignée bras tendus.",
                "Tire vers le nombril en serrant les omoplates, coudes le long du corps.",
                "Reviens en laissant les omoplates s'écarter, sans arrondir le dos."
            ),
            listOf("Buste qui bascule d'avant en arrière", "Épaules qui montent")
        ),
        "Soulevé de terre" to ExerciseGuide(
            Figure.DEADLIFT, listOf(Muscle.DOS, Muscle.ISCHIOS, Muscle.FESSIERS), listOf(Muscle.QUADRICEPS, Muscle.ABDOS),
            listOf(
                "Barre au-dessus du milieu des pieds, pieds largeur de hanches.",
                "Saisis la barre, tibias au contact, dos plat, poitrine haute, hanches plus hautes que les genoux.",
                "Pousse le sol avec les jambes ; la barre monte le long des tibias puis des cuisses.",
                "Termine debout, hanches verrouillées, sans pencher en arrière. Redescends en repoussant les hanches."
            ),
            listOf("Dos rond au décollage", "Barre qui s'éloigne des jambes", "Hanches qui montent avant les épaules")
        ),
        "Soulevé de terre roumain" to ExerciseGuide(
            Figure.DEADLIFT, listOf(Muscle.ISCHIOS, Muscle.FESSIERS), listOf(Muscle.DOS),
            listOf(
                "Debout, barre en main contre les cuisses, genoux à peine fléchis.",
                "Recule les hanches en gardant le dos plat ; la barre glisse le long des cuisses.",
                "Descends jusqu'à sentir l'étirement des ischios, à peu près sous les genoux.",
                "Remonte en poussant les hanches vers l'avant."
            ),
            listOf("Genoux qui plient (ça devient un soulevé classique)", "Dos qui s'arrondit en bas")
        ),
        "Squat" to ExerciseGuide(
            Figure.SQUAT, listOf(Muscle.QUADRICEPS, Muscle.FESSIERS), listOf(Muscle.ISCHIOS, Muscle.DOS, Muscle.ABDOS),
            listOf(
                "Barre sur les trapèzes, pieds largeur d'épaules, pointes légèrement ouvertes.",
                "Inspire, gaine, descends en poussant les genoux vers l'extérieur, dans l'axe des pieds.",
                "Descends au moins jusqu'à ce que les hanches passent sous les genoux, dos plat.",
                "Remonte en poussant le sol, poitrine haute, sans que les hanches montent avant les épaules."
            ),
            listOf("Genoux qui rentrent", "Talons qui décollent", "Buste qui bascule en avant")
        ),
        "Presse à cuisses" to ExerciseGuide(
            Figure.LEG_PRESS, listOf(Muscle.QUADRICEPS, Muscle.FESSIERS), listOf(Muscle.ISCHIOS),
            listOf(
                "Dos et bassin plaqués au dossier, pieds largeur d'épaules au milieu du plateau.",
                "Descends jusqu'à 90° de genoux, sans que le bas du dos décolle.",
                "Pousse sans verrouiller brutalement les genoux en haut."
            ),
            listOf("Bassin qui se décolle en bas", "Genoux verrouillés à l'arrache")
        ),
        "Fentes" to ExerciseGuide(
            Figure.LUNGE, listOf(Muscle.QUADRICEPS, Muscle.FESSIERS), listOf(Muscle.ISCHIOS),
            listOf(
                "Debout, un grand pas en avant, buste droit.",
                "Descends jusqu'à ce que le genou arrière frôle le sol, le genou avant au-dessus du pied.",
                "Repousse le sol avec le pied avant pour revenir."
            ),
            listOf("Genou avant qui dépasse largement la pointe du pied", "Buste penché en avant")
        ),
        "Leg extension" to ExerciseGuide(
            Figure.LEG_MACHINE, listOf(Muscle.QUADRICEPS), emptyList(),
            listOf(
                "Assis, genoux dans l'axe de la machine, coussin sur le bas des tibias.",
                "Tends les jambes en contractant les cuisses une seconde en haut.",
                "Redescends lentement, sans laisser tomber la charge."
            ),
            listOf("Charge lâchée en descente", "Fesses qui décollent du siège")
        ),
        "Leg curl" to ExerciseGuide(
            Figure.LEG_MACHINE, listOf(Muscle.ISCHIOS), listOf(Muscle.MOLLETS),
            listOf(
                "Allongé ou assis selon la machine, coussin au-dessus des chevilles.",
                "Ramène les talons vers les fesses en contrôlant.",
                "Reviens lentement sans laisser les hanches se soulever."
            ),
            listOf("Hanches qui décollent", "Mouvement trop rapide")
        ),
        "Mollets debout" to ExerciseGuide(
            Figure.CALF, listOf(Muscle.MOLLETS), emptyList(),
            listOf(
                "Pointes des pieds sur une marche, talons dans le vide, jambes tendues.",
                "Monte sur la pointe des pieds le plus haut possible, tiens une seconde.",
                "Descends jusqu'à l'étirement complet du mollet."
            ),
            listOf("Amplitude courte et rebondie", "Genoux qui plient")
        ),
        "Hip thrust" to ExerciseGuide(
            Figure.HIP_THRUST, listOf(Muscle.FESSIERS), listOf(Muscle.ISCHIOS),
            listOf(
                "Haut du dos contre un banc, barre sur le pli des hanches, pieds à plat largeur de hanches.",
                "Pousse les hanches vers le haut jusqu'à ce que le buste soit horizontal, menton rentré.",
                "Serre les fessiers en haut, redescends sous contrôle."
            ),
            listOf("Cambrure lombaire en haut", "Pieds trop loin (ischios) ou trop près (quadriceps)")
        ),
        "Curl barre" to ExerciseGuide(
            Figure.CURL, listOf(Muscle.BICEPS), emptyList(),
            listOf(
                "Debout, barre en supination, coudes collés au buste.",
                "Fléchis les coudes sans les avancer, jusqu'en haut.",
                "Redescends lentement jusqu'à bras tendus."
            ),
            listOf("Balancement du buste", "Coudes qui partent en avant")
        ),
        "Curl haltères" to ExerciseGuide(
            Figure.CURL, listOf(Muscle.BICEPS), emptyList(),
            listOf(
                "Debout ou assis, haltères le long du corps, paumes vers l'avant.",
                "Fléchis un bras ou les deux, coudes fixes.",
                "Contrôle la descente, bras tendu en bas."
            ),
            listOf("Coudes qui bougent", "Élan des épaules")
        ),
        "Curl marteau (hammer curl)" to ExerciseGuide(
            Figure.CURL, listOf(Muscle.BICEPS), emptyList(),
            listOf(
                "Haltères tenus paumes face à face, comme un marteau.",
                "Fléchis les coudes en gardant cette prise neutre.",
                "Descends lentement."
            ),
            listOf("Rotation du poignet en haut", "Élan du buste")
        ),
        "Curl biceps à la poulie" to ExerciseGuide(
            Figure.CURL, listOf(Muscle.BICEPS), emptyList(),
            listOf(
                "Face à la poulie basse, barre en supination, coudes au corps.",
                "Fléchis sans avancer les coudes, la tension reste constante.",
                "Reviens lentement, bras presque tendus."
            ),
            listOf("Pas de repos en bas : pas de tension = pas de travail", "Buste qui recule")
        ),
        "Extension triceps poulie" to ExerciseGuide(
            Figure.CABLE_DOWN, listOf(Muscle.TRICEPS), emptyList(),
            listOf(
                "Face à la poulie haute, coudes collés au buste, avant-bras à l'horizontale.",
                "Pousse vers le bas jusqu'à l'extension complète, sans bouger les coudes.",
                "Remonte lentement jusqu'à ce que les avant-bras dépassent l'horizontale."
            ),
            listOf("Coudes qui s'écartent", "Buste qui se penche pour pousser")
        ),
        "Barre au front" to ExerciseGuide(
            Figure.SKULL, listOf(Muscle.TRICEPS), emptyList(),
            listOf(
                "Allongé, barre tenue au-dessus des yeux, bras tendus légèrement inclinés vers l'arrière.",
                "Fléchis les coudes pour amener la barre vers le front, coudes fixes.",
                "Tends les bras sans remonter les coudes."
            ),
            listOf("Coudes qui s'écartent", "Épaules qui participent")
        ),
        "Élévations latérales" to ExerciseGuide(
            Figure.LATERAL, listOf(Muscle.EPAULES), emptyList(),
            listOf(
                "Debout, haltères le long du corps, coudes à peine fléchis.",
                "Monte les bras sur les côtés jusqu'à l'horizontale, petits doigts un peu plus hauts.",
                "Redescends lentement sans laisser tomber."
            ),
            listOf("Élan des jambes ou du buste", "Épaules qui montent vers les oreilles")
        ),
        "Oiseau" to ExerciseGuide(
            Figure.ROW, listOf(Muscle.EPAULES), listOf(Muscle.DOS),
            listOf(
                "Buste penché à l'horizontale, dos plat, haltères sous les épaules.",
                "Écarte les bras sur les côtés en serrant les omoplates.",
                "Contrôle la descente."
            ),
            listOf("Buste qui se redresse", "Charge trop lourde, mouvement en élan")
        ),
        "Shrug" to ExerciseGuide(
            Figure.CURL, listOf(Muscle.DOS), emptyList(),
            listOf(
                "Debout, barre ou haltères bras tendus le long du corps.",
                "Hausse les épaules vers les oreilles, tiens une seconde.",
                "Redescends lentement."
            ),
            listOf("Rotation des épaules (inutile et risquée)", "Coudes qui se plient")
        ),
        "Gainage" to ExerciseGuide(
            Figure.PLANK, listOf(Muscle.ABDOS), listOf(Muscle.FESSIERS, Muscle.EPAULES),
            listOf(
                "Sur les avant-bras et les pointes de pieds, coudes sous les épaules.",
                "Corps aligné de la tête aux talons, fessiers et abdos serrés.",
                "Tiens la position en respirant normalement."
            ),
            listOf("Bassin qui tombe ou qui monte", "Tête qui pend")
        ),
        "Crunch" to ExerciseGuide(
            Figure.CRUNCH, listOf(Muscle.ABDOS), emptyList(),
            listOf(
                "Allongé, genoux fléchis, mains aux tempes.",
                "Enroule le buste pour décoller les omoplates, le bas du dos reste au sol.",
                "Redescends lentement."
            ),
            listOf("Tirer sur la nuque", "Mouvement trop ample (c'est le psoas qui travaille)")
        ),
        "Relevé de jambes" to ExerciseGuide(
            Figure.LEG_RAISE, listOf(Muscle.ABDOS), emptyList(),
            listOf(
                "Allongé, mains sous les fesses ou suspendu à une barre.",
                "Monte les jambes tendues ou fléchies jusqu'à la verticale en enroulant le bassin.",
                "Redescends sans reposer les pieds."
            ),
            listOf("Cambrure lombaire en descente", "Élan pour monter")
        )
    ).associate { it.first.lowercase() to it.second }
}
