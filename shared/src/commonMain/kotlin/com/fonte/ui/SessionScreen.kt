package com.fonte.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.ChargeGroup
import com.fonte.data.ExerciseSets
import com.fonte.data.LoadKind
import com.fonte.data.ONE_RM_SESSION_THRESHOLD
import com.fonte.data.Phase
import com.fonte.data.ProgramDay
import com.fonte.data.ProgramItem
import com.fonte.data.Repo
import com.fonte.data.HistoryDay
import com.fonte.data.Individualization
import com.fonte.data.OverloadCheck
import com.fonte.data.Plates
import com.fonte.data.Tempo
import com.fonte.data.Rir
import com.fonte.data.Taper
import com.fonte.data.SessionReasons
import com.fonte.data.SessionReason
import com.fonte.data.SetEntry
import com.fonte.data.fmtElapsed
import com.fonte.data.Math
import com.fonte.data.fmtLoad
import com.fonte.data.fmtVolume
import com.fonte.data.fmtWeight
import com.fonte.data.formatFr
import com.fonte.data.nowMillis
import com.fonte.data.today
import com.fonte.data.minusDays
import com.fonte.data.Warmup
import com.fonte.i18n.S
import com.fonte.platform.KeepScreenOn
import com.fonte.platform.RestTimer
import com.fonte.data.Supersets
import com.fonte.data.Exercise
import androidx.compose.runtime.collectAsState
import com.fonte.platform.MediaPause
import com.fonte.platform.rememberNotificationPermissionRequest
import kotlinx.coroutines.delay

/**
 * Séance du jour. Quand un programme est actif, une carte par exercice du jour :
 * la charge à mettre en gros, les séries en pastilles, une seule commande pour
 * valider la série suivante, et la récupération qui défile dans la carte même.
 * Le détail de la prescription et les séries déjà faites s'ouvrent au toucher.
 *
 * Sans programme, la séance se compose série par série avec l'assistant, et
 * chaque exercice fait garde son « +1 » pour refaire la dernière série.
 */
@Composable
fun SessionScreen(
    sessionId: Long,
    onBack: (() -> Unit)?,
    onAddSet: () -> Unit,
    onTestOneRm: (Long) -> Unit,
    onGuide: (Long) -> Unit = {},
    onPrograms: () -> Unit = {},
    onBeatRecord: () -> Unit = {},
    /** Ouvre la fiche d'un principe d'entraînement. */
    onPrinciple: (String) -> Unit = {}
) {
    var sets by remember { mutableStateOf(Repo.sessionSets(sessionId)) }
    var dismissedOneRm by remember { mutableStateOf(setOf<Long>()) }
    var dayId by remember { mutableStateOf(Repo.sessionProgramDayId(sessionId)) }
    var pickingDay by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(setOf<Long>()) }

    val program = remember { Repo.activeProgram() }
    // Cycle et phase en cours : ils modulent les lignes du jour (volume, force, décharge).
    val cycle = remember(program) { program?.let { Repo.cycleIndex(it) } ?: 0 }
    val phase = remember(program) { program?.let { Repo.phaseFor(it) } ?: Phase.FORCE }
    // Après une pause d'au moins deux semaines : la reprise, et la part des charges du jour.
    val comeback = remember { Repo.comeback() }
    // Après 3 à 13 jours sans séance : reposé, le jour lourd est proposé.
    val rested = remember(program) { program?.let { Repo.restedPick(it) } }
    // Les remplacements du jour : changer un exercice recompose le jour.
    var swapsVersion by remember { mutableStateOf(0) }
    // Le jour retenu pour la séance, sinon celui que l'app propose, tel que Repo le compose :
    // phase, variantes du cycle, série de plus sur ce qui stagne, remplacements, supersets.
    val day = remember(dayId, program, swapsVersion) { program?.let { Repo.plannedDay(it, dayId) } }
    // Après une décharge, les mouvements en % dont la référence date d'avant : à retester.
    val retest = remember(program) { program?.let { Repo.retestCandidates(it) }.orEmpty() }
    val expiredRemedies = remember(program) { program?.let { Repo.expiredRemedies(it) }.orEmpty() }
    // Une tentative de record prévue dans la semaine : la séance s'affûte.
    val taper = remember { Repo.taperAttempt() }
    var whyExpanded by remember { mutableStateOf(false) }
    val bodyweightIds = remember { Repo.bodyweightExerciseIds() }
    val barbellIds = remember { Repo.barbellExerciseIds() }
    // L'échauffement du jour : replié une fois fait, ou dès que la séance a commencé.
    val warmup = remember(day) { day?.let { d -> Warmup.forDay(d, Repo.exercisesByUsage().associateBy { it.id }) }.orEmpty() }
    var warmupDone by remember(sessionId) { mutableStateOf(setOf<String>()) }
    // « Pourquoi cette séance ? » : les principes que le jour met en œuvre, chiffres à l'appui.
    val reasons = remember(day) {
        if (day == null || program == null) emptyList()
        else SessionReasons.build(
            day = day, program = program, cycle = cycle, phase = phase,
            taper = taper, taperDaysLeft = taper?.let { Taper.daysLeft(today(), it.day) },
            comeback = comeback,
            skippedDeload = Repo.skippedDeload(program),
            rested = rested?.takeIf { it.day.id == day.id },
            weekSets = Repo.hardSetsByMuscle(today().minusDays(7).toString(), today().minusDays(1).toString())
                .associate { it.muscle to it.sets },
            muscleOf = Repo.exerciseMuscles()::get,
            goalIds = Repo.goals().filter { !it.reached }.map { it.exerciseId }.toSet(),
            hasWarmup = warmup.isNotEmpty(),
            nameOf = Repo::exerciseName
        )
    }
    // Replié à l'ouverture : les exercices du jour restent visibles ; un appui le déplie.
    var warmupExpanded by remember(sessionId) { mutableStateOf(false) }
    val exercises = remember(sets) { Repo.groupByExercise(sets) }
    // Les dernières séances de chaque exercice du jour, hors celle-ci.
    val histories = remember(day) {
        day?.items?.associate { it.exerciseId to Repo.exerciseHistory(it.exerciseId, sessionId) }.orEmpty()
    }
    // La surcharge progressive, mouvement par mouvement : la référence a-t-elle monté ?
    val overload = remember(sets) { Repo.overloadChecks(sessionId) }
    // Force de référence par exercice de la séance, pour lire chaque charge en % du 1RM.
    val refs = remember(exercises) { exercises.associate { it.exerciseId to Repo.strengthRef(it.exerciseId) } }
    val byExercise = remember(exercises) { exercises.associateBy { it.exerciseId } }
    // Les exercices faits hors programme du jour : ils gardent leur carte classique.
    val dayIds = remember(day) { day?.items?.map { it.exerciseId }?.toSet().orEmpty() }
    val others = remember(exercises, dayIds) { exercises.filter { it.exerciseId !in dayIds } }

    fun reload() {
        sets = Repo.sessionSets(sessionId)
    }
    // Une série validée depuis la notification : l'écran la montre au retour.
    val setsChanged by Repo.setsChanged.collectAsState()
    LaunchedEffect(setsChanged) {
        reload()
        if (dayId == null) dayId = Repo.sessionProgramDayId(sessionId)
    }

    // L'exercice qu'on est en train de remplacer, ouvert depuis sa carte.
    var swapping by remember { mutableStateOf<ProgramItem?>(null) }
    swapping?.let { item ->
        val current = day
        SwapDialog(
            item = item,
            options = remember(item, current) { current?.let { Repo.swapOptions(item, it) }.orEmpty() },
            onPick = { exercise ->
                // Un remplacement fixe le jour : il ne doit pas changer sous l'usager.
                if (dayId == null) {
                    Repo.setSessionProgramDay(sessionId, item.dayId)
                    dayId = item.dayId
                }
                Repo.swapExercise(item.id, exercise?.id)
                swapsVersion++
                swapping = null
            },
            onDismiss = { swapping = null }
        )
    }

    // La série en cours de saisie, ouverte par « + ».
    var logging by remember { mutableStateOf<LogDraft?>(null) }
    logging?.let { draft ->
        LogSetDialog(
            exerciseName = draft.item.exerciseName,
            weight = draft.weight,
            reps = draft.item.effectiveReps,
            atMax = draft.atMax,
            bodyweight = draft.bodyweight,
            barbell = draft.item.exerciseId in barbellIds,
            timed = draft.item.timed,
            onDismiss = { logging = null },
            onConfirm = { weight, reps ->
                // La séance n'est rattachée au jour qu'à la première série validée :
                // ouvrir puis annuler ne doit pas la compter comme faite.
                if (dayId == null) {
                    Repo.setSessionProgramDay(sessionId, draft.item.dayId)
                    dayId = draft.item.dayId
                }
                // Dans un superset, on passe à l'autre ligne sans attendre ; la récup vient après le tour.
                val id = Repo.addSet(sessionId, draft.item.exerciseId, reps, weight, 0)
                val after = Repo.sessionSets(sessionId)
                val planned = Repo.plannedRest(draft.item)
                Repo.setRest(id, day?.let { Supersets.restAfter(draft.item, it, after, planned) } ?: planned)
                logging = null
                reload()
            }
        )
    }

    /** Rattache la séance au jour de programme dès qu'on s'en sert. */
    fun attach(target: Long) {
        if (dayId == null) {
            Repo.setSessionProgramDay(sessionId, target)
            dayId = target
        }
    }

    /**
     * « + » : ouvre la série à enregistrer, charge et reps déjà remplies. La charge est
     * celle du programme ; à charge libre, celle de la série précédente de la séance,
     * sinon la suggestion, sinon la dernière connue, et le corps seul au poids du corps.
     * Sans rien de tout ça, le champ reste vide : jamais 0 kg par défaut.
     */
    fun logPrescribed(item: ProgramItem, done: Int) {
        val bodyweight = item.exerciseId in bodyweightIds
        logging = LogDraft(
            item = item,
            weight = Repo.proposedWeight(item, sets, bodyweightIds),
            atMax = item.effectiveAmrap && done >= item.effectiveSets - 1,
            bodyweight = bodyweight
        )
    }

    fun repeat(charge: ChargeGroup) {
        val last = charge.sets.last()
        Repo.addSet(sessionId, charge.exerciseId, last.reps, charge.weight, last.restSeconds)
        reload()
    }

    fun remove(charge: ChargeGroup) {
        Repo.deleteSet(charge.setIds.last())
        reload()
    }

    val setCount = sets.size
    val volume = sets.sumOf { it.reps * it.weight }

    // Chronomètre de récupération : il repart de la dernière série enregistrée, quel
    // que soit l'exercice, et se rafraîchit tant que l'écran est affiché.
    val lastSet = sets.maxWithOrNull(compareBy({ it.performedAt }, { it.id }))
    val lastAt = lastSet?.performedAt
    var skippedRestFor by remember { mutableStateOf<Long?>(null) }
    // Fin de la récup prescrite sur la dernière série ; null si passée à la main.
    val restEnd = lastSet
        ?.takeIf { it.restSeconds > 0 && it.id != skippedRestFor }
        ?.let { it.performedAt + it.restSeconds * 1000L }
    var now by remember { mutableStateOf(nowMillis()) }
    // Pause des podcasts à la fin de la récup, sauf une fois toutes les séries du jour faites.
    val pauseSetting = remember { Repo.profile().pauseMedia }
    val allDone = day != null && day.setCount > 0 &&
        day.items.sumOf { minOf(it.doneIn(sets), it.effectiveSets) } >= day.setCount
    val pauseMedia = pauseSetting && !allDone
    // L'écran reste allumé pendant la séance, le temps de la finir.
    val keepOn = remember { Repo.profile().keepScreenOn }
    KeepScreenOn(keepOn && day != null && !allDone)
    LaunchedEffect(lastAt, restEnd) {
        var rang = false
        while (lastAt != null) {
            now = nowMillis()
            // Au premier plan, on sonne à l'heure juste sans attendre l'alarme système,
            // qui peut glisser quand l'app n'a pas le droit aux alarmes exactes.
            if (restEnd != null && !rang && now >= restEnd) {
                rang = true
                // On ne sonne (et ne coupe le podcast) qu'à la fin réelle de la récup :
                // rouvrir la séance une heure plus tard ne doit ni sonner ni couper le son.
                if (now - restEnd < 30_000) RestTimer.finish(lastSet?.exerciseName ?: "", pauseMedia)
                else RestTimer.cancel()
            }
            delay(1000)
        }
    }

    // La notification a besoin d'une permission sur Android 13+ : demandée à la
    // première récup, là où l'usager comprend à quoi elle sert.
    val askNotifications = rememberNotificationPermissionRequest { granted ->
        // La permission vient d'arriver : le compte à rebours posté avant a été ignoré,
        // on le republie pour que cette première récup soit visible dans le volet.
        val end = restEnd
        if (granted && end != null && end > nowMillis()) {
            RestTimer.schedule(end, lastSet?.exerciseName ?: "", pauseMedia)
        }
    }
    // Une seule demande par séance : refusée, on n'insiste pas à chaque série.
    var askedNotifications by remember { mutableStateOf(false) }
    LaunchedEffect(lastSet?.id, restEnd) {
        val end = restEnd ?: return@LaunchedEffect
        if (end <= nowMillis()) return@LaunchedEffect
        if (!RestTimer.canNotify() && !askedNotifications) {
            askedNotifications = true
            askNotifications()
        }
        RestTimer.schedule(end, lastSet?.exerciseName ?: "", pauseMedia)
    }

    // Exercice de la séance ayant atteint le seuil de séances sans point de 1RM.
    val oneRmCandidate = remember(exercises, dismissedOneRm, retest) {
        retest.firstOrNull { it !in dismissedOneRm }
            ?: exercises.map { it.exerciseId }.firstOrNull { it !in dismissedOneRm && Repo.shouldProposeOneRm(it) }
    }

    val remaining = restEnd?.let { it - now }?.takeIf { it > 0 }
    val resting = if (remaining != null && lastSet != null) Resting(
        exerciseId = lastSet.exerciseId,
        remainingMillis = remaining,
        totalMillis = lastSet.restSeconds * 1000L,
        onSkip = {
            skippedRestFor = lastSet.id
            RestTimer.cancel()
            // Récup passée : la série commence, le podcast s'arrête.
            if (pauseMedia) MediaPause.hold()
        },
        onAdjust = { delta ->
            // Jamais en deçà du temps déjà écoulé : −30 s en fin de récup la termine, sans plus.
            val elapsed = ((nowMillis() - lastSet.performedAt) / 1000).toInt()
            Repo.setRest(lastSet.id, maxOf(elapsed, lastSet.restSeconds + delta))
            reload()
        }
    ) else null
    // La récup s'affiche dans la carte de l'exercice quand il en a une, sinon en bas.
    val restingInCard = resting != null && resting.exerciseId in dayIds

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = S.t("seance_du_jour"),
            subtitle = today()
                .formatFr("EEEE d MMMM")
                .replaceFirstChar { it.uppercase() },
            onBack = onBack,
            actions = {
                if (program != null) TextButton(onClick = { pickingDay = true }) { Text(S.t("changer")) }
            }
        )

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (comeback != null) {
                item(key = "comeback") { ComebackBanner(comeback) }
            }
            if (rested != null && day?.id == rested.day.id) {
                item(key = "rested") { RestedBanner(rested) }
            }
            if (taper != null) {
                item(key = "taper") { TaperBanner(taper, onBeat = onBeatRecord, inComeback = comeback != null) }
            }
            val dayComplete = day != null && day.setCount > 0 &&
                day.items.sumOf { minOf(it.doneIn(sets), it.effectiveSets) } >= day.setCount
            if (overload.isNotEmpty() && dayComplete) {
                item(key = "overload") { OverloadCard(overload, lightened = phase.takeIf { it in LIGHTENED }, onPrinciple = { onPrinciple("surcharge") }) }
            }
            if (program != null && day != null) {
                item(key = "day") {
                    DayHeader(
                        programName = program.name,
                        day = day,
                        sets = sets,
                        cycleLabel = if (program.periodized) S.f("cycle", cycle + 1, phase.label) else null
                    )
                    if (expiredRemedies.isNotEmpty()) {
                        Text(
                            S.t("remedes_a_terme"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.tertiary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
                if (reasons.isNotEmpty()) {
                    item(key = "why") {
                        WhyCard(
                            reasons = reasons,
                            expanded = whyExpanded,
                            onToggle = { whyExpanded = !whyExpanded },
                            onPrinciple = onPrinciple
                        )
                    }
                }
                if (warmup.isNotEmpty()) {
                    item(key = "warmup") {
                        SessionWarmup(
                            phases = warmup,
                            done = warmupDone,
                            expanded = warmupExpanded,
                            onToggleExpanded = { warmupExpanded = !warmupExpanded },
                            onToggle = { key ->
                                warmupDone = if (key in warmupDone) warmupDone - key else warmupDone + key
                                val total = warmup.sumOf { it.steps.size }
                                if (warmupDone.size >= total) warmupExpanded = false
                            }
                        )
                    }
                }
                items(day.items, key = { "item-${it.id}" }) { item ->
                    val done = item.doneIn(sets)
                    PrescriptionCard(
                        item = item,
                        done = done,
                        logged = byExercise[item.exerciseId],
                        ref = refs[item.exerciseId],
                        expanded = item.id in expanded,
                        resting = resting?.takeIf { it.exerciseId == item.exerciseId },
                        bodyweight = item.exerciseId in bodyweightIds,
                        barbell = item.exerciseId in barbellIds,
                        lastSet = lastSet?.takeIf { it.exerciseId == item.exerciseId },
                        onRir = { rir -> lastSet?.let { Repo.setRir(it.id, rir); reload() } },
                        history = histories[item.exerciseId].orEmpty(),
                        onPrinciple = onPrinciple,
                        onLog = { logPrescribed(item, done) },
                        onToggle = { expanded = if (item.id in expanded) expanded - item.id else expanded + item.id },
                        onGuide = { onGuide(item.exerciseId) },
                        onSwap = { swapping = item },
                        supersetWith = Supersets.partnerOf(item, day),
                        onRepeat = ::repeat,
                        onRemove = ::remove
                    )
                }
                if (day.items.isEmpty()) {
                    item(key = "no-items") {
                        Text(
                            S.t("aucun_exercice_prevu_ce_jour_la"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else if (program == null && exercises.isEmpty()) {
                item(key = "empty") {
                    Spacer(Modifier.height(24.dp))
                    Text(
                        S.t("aucune_serie_pour_l_instant_nappuie"),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = onPrograms, modifier = Modifier.fillMaxWidth()) { Text(S.t("choisir_un_programme")) }
                }
            }

            if (overload.isNotEmpty() && !dayComplete) {
                item(key = "overload") { OverloadCard(overload, lightened = phase.takeIf { it in LIGHTENED }, onPrinciple = { onPrinciple("surcharge") }) }
            }

            if (others.isNotEmpty()) {
                item(key = "others-label") {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (day != null) S.t("autres_series") else S.t("series_enregistrees_2"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(others, key = { it.exerciseId }) { exercise ->
                    ExerciseCard(
                        exercise = exercise,
                        ref = refs[exercise.exerciseId],
                        lastSet = lastSet?.takeIf { it.exerciseId == exercise.exerciseId },
                        onRir = { rir -> lastSet?.let { Repo.setRir(it.id, rir); reload() } },
                        onTitle = { onGuide(exercise.exerciseId) },
                        onRepeat = ::repeat,
                        onRemove = ::remove
                    )
                }
            }
        }

        if (resting != null && !restingInCard) {
            RestCountdown(
                remainingMillis = resting.remainingMillis,
                totalMillis = resting.totalMillis,
                label = lastSet?.exerciseName ?: "",
                onSkip = resting.onSkip,
                onAdjust = resting.onAdjust
            )
        } else if (exercises.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "$setCount ${S.p("series", setCount)}" +
                        if (volume > 0) S.f("kg_5", fmtVolume(volume)) else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (lastAt != null && resting == null) {
                    Text(
                        S.f("repos", fmtElapsed(now - lastAt)),
                        style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            // Avec un programme, la commande principale est dans chaque carte : l'assistant
            // ne sert qu'à un exercice hors programme, et reste discret.
            if (day != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onAddSet,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text(S.t("autre_exercice")) }
                    OutlinedButton(
                        onClick = onBeatRecord,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) { Text(S.t("battre_un_record")) }
                }
            } else {
                PrimaryButton(text = S.t("ajouter_une_serie"), onClick = onAddSet)
                TextButton(onClick = onBeatRecord, modifier = Modifier.fillMaxWidth()) { Text(S.t("battre_un_record")) }
            }
            Spacer(Modifier.height(12.dp))
        }
    }

    if (pickingDay && program != null) {
        AlertDialog(
            onDismissRequest = { pickingDay = false },
            title = { Text(S.t("jour_du_programme")) },
            text = {
                Column {
                    program.days.forEach { candidate ->
                        MenuAction(
                            candidate.title + if (candidate.id == day?.id) S.t("en_cours") else "",
                            {
                                Repo.setSessionProgramDay(sessionId, candidate.id)
                                dayId = candidate.id
                                pickingDay = false
                            }
                        )
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { pickingDay = false }) { Text(S.t("annuler")) } }
        )
    }

    if (oneRmCandidate != null) {
        OneRmDialog(
            exerciseId = oneRmCandidate,
            reason = if (oneRmCandidate in retest) S.t("la_decharge_est_finie_c_est")
            else S.f("seances_sur_cet_exercice_depuis_le", ONE_RM_SESSION_THRESHOLD),
            onDismiss = { dismissedOneRm = dismissedOneRm + oneRmCandidate },
            onEstimate = { estimate ->
                Repo.addOneRm(oneRmCandidate, estimate, estimated = true)
                dismissedOneRm = dismissedOneRm + oneRmCandidate
            },
            onTest = {
                dismissedOneRm = dismissedOneRm + oneRmCandidate
                onTestOneRm(oneRmCandidate)
            }
        )
    }
}

/** La récup en cours : sur quel exercice, combien il reste, et comment la passer. */
private class Resting(
    val exerciseId: Long,
    val remainingMillis: Long,
    val totalMillis: Long,
    val onSkip: () -> Unit,
    /** −30 s / +30 s : la récup de la série se raccourcit ou s'allonge, et sa fin suit. */
    val onAdjust: (Int) -> Unit
)

/** Le jour de programme en tête de séance : titre, cycle, durée, avancement. */
@Composable
private fun DayHeader(programName: String, day: ProgramDay, sets: List<SetEntry>, cycleLabel: String?) {
    val done = day.items.sumOf { minOf(it.doneIn(sets), it.effectiveSets) }
    val complete = day.setCount > 0 && done >= day.setCount
    Column(Modifier.padding(top = 4.dp, bottom = 2.dp)) {
        Text(
            S.f("programme_2", programName),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(day.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Text(
            listOfNotNull(cycleLabel, day.durationLabel.takeIf { day.items.isNotEmpty() }).joinToString(" · "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (day.setCount > 0) {
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { (done.toFloat() / day.setCount).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(4.dp)),
                color = if (complete) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
            Spacer(Modifier.height(4.dp))
            val label = S.f("sur", done, S.p("series", done), day.setCount)
            Text(
                if (complete) S.f("jour_termine", label) else label,
                style = MaterialTheme.typography.bodySmall,
                color = if (complete) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * Un exercice du jour : la charge en gros, les séries en pastilles, un bouton.
 * Le corps de la carte s'ouvre sur le détail de la prescription et les séries faites.
 */
@Composable
private fun PrescriptionCard(
    item: ProgramItem,
    done: Int,
    logged: ExerciseSets?,
    ref: com.fonte.data.StrengthRef?,
    expanded: Boolean,
    resting: Resting?,
    bodyweight: Boolean,
    /** Exercice à la barre : on affiche les disques à mettre de chaque côté. */
    barbell: Boolean,
    /** La dernière série de la séance, quand elle est sur cet exercice : sa marge se note ici. */
    lastSet: SetEntry?,
    onRir: (Int?) -> Unit,
    /** Les dernières séances sur cet exercice, pour savoir où l'on en était. */
    history: List<HistoryDay>,
    onPrinciple: (String) -> Unit,
    onLog: () -> Unit,
    onToggle: () -> Unit,
    onGuide: () -> Unit,
    /** Ouvre le choix d'un autre exercice pour cette ligne, aujourd'hui seulement. */
    onSwap: () -> Unit,
    /** L'autre ligne du superset, quand celle-ci en fait partie. */
    supersetWith: ProgramItem?,
    onRepeat: (ChargeGroup) -> Unit,
    onRemove: (ChargeGroup) -> Unit
) {
    val complete = done >= item.effectiveSets
    val lastFree = if (item.loadKind == LoadKind.LIBRE) logged?.charges?.lastOrNull()?.weight else null
    val (load, loadHint) = when {
        item.resolvedWeight != null -> fmtLoad(item.resolvedWeight!!) to null
        item.loadKind == LoadKind.POURCENT -> S.t("charge_a_choisir") to S.f("pas_de_reference_pour", fmtWeight(item.effectivePercent!!))
        lastFree != null -> fmtLoad(lastFree) to S.t("derniere_charge")
        item.suggestedFreeLoad != null -> "≈ " + fmtLoad(item.suggestedFreeLoad!!) to S.t("charge_suggeree_hint")
        bodyweight -> S.t("poids_du_corps") to null
        else -> S.t("charge_a_trouver") to S.t("charge_a_trouver_hint")
    }
    val nextIsMax = item.effectiveAmrap && done >= item.effectiveSets - 1 && !complete
    // La charge affichée : celle de la série précédente, la prescrite, ou la suggérée.
    val proposed = lastFree ?: item.resolvedWeight ?: item.suggestedFreeLoad

    Surface(
        color = if (complete) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggle)
    ) {
        Column(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp)) {
            // Le nom ouvre la fiche : exécution, muscles et vidéo, sans quitter la séance.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (complete) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onGuide)
                        .padding(vertical = 2.dp)
                )
                // L'étiquette mène au principe qui l'explique.
                val tagPrinciple = when {
                    item.rotatedFrom != null && item.phase == Phase.FORCE -> "variation"
                    item.phase == Phase.REPRISE -> "reversibilite"
                    item.isRemedy && item.phase != Phase.AFFUTAGE -> "points_faibles"
                    item.phase == Phase.AFFUTAGE -> "affutage"
                    item.phase == Phase.DECHARGE -> "decharge"
                    else -> "periodisation"
                }
                val tagModifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onPrinciple(tagPrinciple) }
                    .padding(horizontal = 4.dp, vertical = 2.dp)
                if (item.rotatedFrom != null && item.phase == Phase.FORCE) Text(
                    S.t("variante"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = tagModifier
                ) else if (item.isRemedy && item.phase != Phase.AFFUTAGE && item.phase != Phase.REPRISE) Text(
                    S.t("remede"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                    modifier = tagModifier
                ) else if (item.phase != Phase.FORCE) Text(
                    item.phase.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = tagModifier
                )
            }
            (item.swappedFrom ?: item.rotatedFrom)?.let {
                Text(
                    S.f("a_la_place_de", it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // Superset : on enchaîne avec l'autre ligne, la récup vient après le tour.
            if (item.superset != null && supersetWith != null) {
                Text(
                    S.f("superset_avec", item.superset.toString(), supersetWith.exerciseName, Supersets.SWITCH_SECONDS),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            load,
                            style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.SemiBold,
                            color = if (complete) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (nextIsMax) S.t("au_max") else "× ${item.effectiveReps}" + (if (item.timed) " s" else ""),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    SetDots(done = done, total = item.effectiveSets)
                }
                Spacer(Modifier.width(12.dp))
                LogButton(onClick = onLog, complete = complete)
            }
            // Tempo et attention : une consigne d'action sur un mouvement visé, le muscle sur un complément.
            Tempo.cue(item)?.let {
                Spacer(Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // À la barre : les disques de chaque côté, pour ne pas calculer entre deux séries.
            val plates = if (barbell) proposed?.let { Plates.perSide(it) } else null
            if (plates != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    if (plates.isEmpty()) S.t("barre_seule") else S.f("par_cote", Plates.label(plates)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.height(8.dp))
            Text(
                listOfNotNull(
                    loadHint,
                    item.restLabel,
                    if (item.loadKind == LoadKind.POURCENT && item.resolvedWeight != null)
                        S.f("du", fmtWeight(item.effectivePercent!!), item.strength?.kindLabel ?: "1RM") else null,
                    if (item.effectiveAmrap) S.t("derniere_au_max_2") else null
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (resting != null) {
                Spacer(Modifier.height(10.dp))
                InlineRest(resting)
            }

            if (lastSet != null) {
                // La série qui vient de finir était-elle la série au max ?
                val wasMax = item.effectiveAmrap && done >= item.effectiveSets
                Spacer(Modifier.height(10.dp))
                RirRow(lastSet, expected = Rir.expected(item, amrapSet = wasMax), onRir = onRir)
            }

            if (expanded) {
                Spacer(Modifier.height(10.dp))
                Text(
                    item.prescriptionLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // Rack pris, matériel absent, douleur : un autre exercice pour aujourd'hui.
                TextButton(onClick = onSwap, contentPadding = PaddingValues(horizontal = 0.dp)) {
                    Text(if (item.swappedFrom != null) S.t("changer_encore") else S.t("remplacer_exercice"))
                }
            }
            // Les séries faites restent toujours visibles : on voit d'un coup d'œil où l'on en est.
            if (logged != null) {
                Spacer(Modifier.height(4.dp))
                logged.charges.forEach { charge ->
                    ChargeLine(
                        charge = charge,
                        intensity = charge.intensityLabel(ref),
                        onRepeat = { onRepeat(charge) },
                        onRemove = { onRemove(charge) }
                    )
                }
            }

            if (history.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(
                    S.t("dernieres_seances"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                history.forEach { h ->
                    Text(
                        "${shortDate(h.day)} · ${h.summary}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** Les séries de la ligne : faites en plein, la prochaine cerclée, les autres en creux. */
@Composable
private fun SetDots(done: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until total) {
            val filled = i < done
            val next = i == done
            Box(
                Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(
                        when {
                            filled -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                    )
                    .then(if (next) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
            )
        }
        if (done > total) Text(
            "+${done - total}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

/** La seule commande de la carte : « + » ajoute la série suivante, « ✓ » quand tout est fait. */
@Composable
private fun LogButton(onClick: () -> Unit, complete: Boolean) {
    Surface(
        color = if (complete) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary,
        contentColor = if (complete) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .size(width = 64.dp, height = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(if (complete) "✓" else "+", style = MaterialTheme.typography.headlineSmall)
        }
    }
}

/** La récup qui défile dans la carte de l'exercice qu'on vient de faire. */
@Composable
private fun InlineRest(resting: Resting) {
    val fraction = (resting.remainingMillis.toFloat() / resting.totalMillis.coerceAtLeast(1)).coerceIn(0f, 1f)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    S.t("recuperation"),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    fmtElapsed(resting.remainingMillis + 999),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Spacer(Modifier.height(4.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
        RestAdjust(resting.onAdjust)
        TextButton(onClick = resting.onSkip) { Text(S.t("passer")) }
    }
}

/** −30 s / +30 s pendant la récup. */
@Composable
private fun RestAdjust(onAdjust: (Int) -> Unit) {
    TextButton(onClick = { onAdjust(-30) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(S.t("moins_30_s")) }
    TextButton(onClick = { onAdjust(30) }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text(S.t("plus_30_s")) }
}

/**
 * Compte à rebours de la récup prescrite sur la dernière série. Le temps restant
 * s'affiche en gros : c'est la seule chose qu'on regarde entre deux séries.
 */
@Composable
private fun RestCountdown(
    remainingMillis: Long,
    totalMillis: Long,
    label: String,
    onSkip: () -> Unit,
    onAdjust: (Int) -> Unit
) {
    val fraction = (remainingMillis.toFloat() / totalMillis.coerceAtLeast(1)).coerceIn(0f, 1f)
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp)
    ) {
        Column(Modifier.padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        S.f("recuperation_2", label),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                    Text(
                        fmtElapsed(remainingMillis + 999),
                        style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum")
                    )
                }
                RestAdjust(onAdjust)
                TextButton(onClick = onSkip) { Text(S.t("passer")) }
            }
            Spacer(Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 12.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        }
    }
}

/** Un exercice de la séance : son total, puis une ligne par charge soulevée. */
@Composable
private fun ExerciseCard(
    exercise: ExerciseSets,
    ref: com.fonte.data.StrengthRef?,
    lastSet: SetEntry?,
    onRir: (Int?) -> Unit,
    onTitle: () -> Unit,
    onRepeat: (ChargeGroup) -> Unit,
    onRemove: (ChargeGroup) -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // Le nom ouvre la fiche : exécution et muscles, sans quitter la séance.
                Text(
                    exercise.exerciseName,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onTitle)
                        .padding(vertical = 2.dp)
                )
                Text(
                    "${exercise.setCount} ${S.p("series", exercise.setCount)}" +
                        if (exercise.volumeKg > 0) S.f("kg_5", fmtVolume(exercise.volumeKg)) else "",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
            exercise.charges.forEach { charge ->
                ChargeLine(
                    charge = charge,
                    intensity = charge.intensityLabel(ref),
                    onRepeat = { onRepeat(charge) },
                    onRemove = { onRemove(charge) }
                )
            }
            if (lastSet != null) {
                Spacer(Modifier.height(10.dp))
                // Hors programme, pas de marge attendue : la note sert à l'estimation de force.
                RirRow(lastSet, expected = null, onRir = onRir, modifier = Modifier.padding(end = 8.dp))
            }
        }
    }
}

/**
 * La marge de la série qui vient de finir, d'un appui : 0 à 4 et plus. Un second
 * appui sur la valeur choisie l'efface. Avec une marge attendue, le conseil suit.
 */
@Composable
private fun RirRow(set: SetEntry, expected: IntRange?, onRir: (Int?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                S.t("rir_question"),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            InfoTip(title = S.t("rir_titre"), text = S.t("rir_aide"))
        }
        Spacer(Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Rir.CHOICES.forEach { v ->
                val selected = set.rir?.coerceAtMost(Rir.MAX) == v
                FilterChip(
                    selected = selected,
                    onClick = { onRir(if (selected) null else v) },
                    label = { Text(Rir.label(v)) }
                )
            }
        }
        val rir = set.rir
        if (rir != null && expected != null) {
            val advice = Rir.advice(rir, expected)
            Text(
                S.f(
                    when (advice) {
                        Rir.Advice.MONTER -> "rir_monter"
                        Rir.Advice.GARDER -> "rir_garder"
                        Rir.Advice.BAISSER -> "rir_baisser"
                    },
                    Rir.label(rir), Rir.rangeLabel(expected)
                ),
                style = MaterialTheme.typography.bodySmall,
                color = if (advice == Rir.Advice.GARDER) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary
            )
        }
    }
}

/** Une charge de l'exercice, avec les répétitions tenues à cette charge. */
@Composable
private fun ChargeLine(charge: ChargeGroup, intensity: String?, onRepeat: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "${charge.loadLabel} · ${charge.repsLabel}" +
                (intensity?.let { " · $it" } ?: "") +
                (charge.restLabel?.let { " · $it" } ?: ""),
            style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        SmallAction("−", onRemove)
        Spacer(Modifier.size(6.dp))
        SmallAction("+1", onRepeat, primary = true)
    }
}

@Composable
private fun SmallAction(label: String, onClick: () -> Unit, primary: Boolean = false) {
    Surface(
        color = if (primary) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = if (primary) MaterialTheme.colorScheme.onPrimary
        else MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .size(width = 48.dp, height = 44.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * Proposé une fois le seuil de séances atteint sur un exercice : soit on retient
 * l'estimation calculée depuis la meilleure série, soit l'usager saisit un 1RM
 * réellement testé en salle.
 */
@Composable
private fun OneRmDialog(
    exerciseId: Long,
    reason: String,
    onDismiss: () -> Unit,
    onEstimate: (Double) -> Unit,
    onTest: () -> Unit
) {
    val name = remember(exerciseId) { Repo.exerciseName(exerciseId) }
    val best = remember(exerciseId) { Repo.bestSetForOneRm(exerciseId) }
    val previous = remember(exerciseId) { Repo.latestOneRm(exerciseId) }
    val estimate = best?.let { Repo.oneRmEstimate(it) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(S.f("1rm", name)) },
        text = {
            Column {
                Text(reason)
                if (best != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        S.f("estimation_kg", fmtWeight(estimate!!)),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        S.f("d_apres_ta_meilleure_serie", best.label),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (previous != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        S.f("precedent_kg", fmtWeight(previous.weight)) +
                            if (previous.estimated) S.t("estime_2") else S.t("teste_2"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        confirmButton = {
            if (estimate != null) {
                TextButton(onClick = { onEstimate(estimate) }) { Text(S.t("retenir_l_estimation")) }
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDismiss) { Text(S.t("plus_tard")) }
                TextButton(onClick = onTest) { Text(S.t("j_ai_teste")) }
            }
        }
    )
}

/**
 * « Pourquoi cette séance ? » : repliée, une ligne ; ouverte, un principe par raison,
 * avec ce que la séance en fait. Chaque principe ouvre sa fiche.
 */
@Composable
private fun WhyCard(reasons: List<SessionReason>, expanded: Boolean, onToggle: () -> Unit, onPrinciple: (String) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggle)
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(S.t("pourquoi_cette_seance"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        S.p("principes_a_l_oeuvre", reasons.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    if (expanded) "⌄" else "›",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (expanded) {
                reasons.forEach { reason ->
                    Spacer(Modifier.height(10.dp))
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPrinciple(reason.principleId) }
                            .padding(vertical = 4.dp)
                    ) {
                        Text(
                            (reason.principle?.title ?: reason.principleId) + " ›",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(reason.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** « 80 kg × 8 », suivi de la marge quand elle a été notée. */
private fun overloadSetLabel(set: SetEntry): String =
    set.label + (set.rir?.let { " " + S.f("ov_marge", Rir.label(it)) } ?: "")

/** « 106,5 kg », « corps compris » ajouté sur un exercice au poids du corps. */
private fun overloadKg(weight: Double, check: OverloadCheck): String =
    "${fmtWeight(Math.round(weight * 10) / 10.0)} kg" + if (check.bodyWeight != null) S.t("pq_corps_compris") else ""

/**
 * Le bilan de la surcharge progressive : pour chaque mouvement, la référence a-t-elle
 * monté, et sinon ce qu'il aurait fallu. Le titre mène à la fiche du principe.
 */
@Composable
private fun OverloadCard(
    checks: List<OverloadCheck>,
    /** La phase quand elle allège la séance (affûtage, décharge, reprise) ; null sinon. */
    lightened: Phase?,
    onPrinciple: () -> Unit
) {
    val raised = checks.count { it.status == OverloadCheck.Status.RELEVEE || it.status == OverloadCheck.Status.PREMIERE }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onPrinciple)
                ) {
                    Text(S.t("ov_titre") + " ›", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        S.f("ov_bilan", raised, checks.size),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                InfoTip(title = S.t("ov_titre"), text = S.t("ov_aide"))
            }
            // Une séance allégée n'est pas faite pour relever la référence : pas d'échec à voir.
            if (lightened != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    S.f("ov_seance_allegee", lightened.label),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            checks.forEach { c ->
                Spacer(Modifier.height(10.dp))
                val (mark, color) = when (c.status) {
                    OverloadCheck.Status.RELEVEE, OverloadCheck.Status.PREMIERE -> "✓" to MaterialTheme.colorScheme.secondary
                    OverloadCheck.Status.MANQUEE -> "✗" to MaterialTheme.colorScheme.tertiary
                    OverloadCheck.Status.LEGERE -> "–" to MaterialTheme.colorScheme.onSurfaceVariant
                }
                val text = when (c.status) {
                    OverloadCheck.Status.PREMIERE -> S.f("ov_premiere", overloadKg(c.after!!, c), c.best?.let(::overloadSetLabel) ?: "")
                    OverloadCheck.Status.RELEVEE -> S.f(
                        "ov_relevee", overloadKg(c.before!!, c), overloadKg(c.after!!, c), c.best?.let(::overloadSetLabel) ?: ""
                    )
                    OverloadCheck.Status.MANQUEE -> S.f(
                        "ov_manquee", overloadSetLabel(c.best!!), overloadKg(c.bestEstimate!!, c), overloadKg(c.threshold ?: 0.0, c)
                    ) + (c.repsNeeded?.let { " " + S.f("ov_il_fallait", it, fmtLoad(c.best!!.weight)) } ?: " " + S.t("ov_plus_lourd"))
                    OverloadCheck.Status.LEGERE -> S.t("ov_legere")
                }
                Row {
                    Text(mark, style = MaterialTheme.typography.titleMedium, color = color, modifier = Modifier.width(22.dp))
                    Column {
                        Text(c.exerciseName, style = MaterialTheme.typography.labelLarge, color = color)
                        Text(text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** Les phases qui allègent volontairement la séance. */
private val LIGHTENED = setOf(Phase.AFFUTAGE, Phase.DECHARGE, Phase.REPRISE)

/** La série que « + » s'apprête à enregistrer, avant confirmation. */
private data class LogDraft(
    val item: ProgramItem,
    /** La charge proposée ; null quand aucune n'est connue. */
    val weight: Double?,
    val atMax: Boolean,
    val bodyweight: Boolean
)

/**
 * Un autre exercice pour cette ligne, aujourd'hui seulement : la même famille, les
 * variantes du même mouvement, puis le même muscle. La prescription reste, la charge
 * suit la force connue du remplaçant. « Revenir à… » rend l'exercice prévu.
 */
@Composable
private fun SwapDialog(
    item: ProgramItem,
    options: List<Exercise>,
    onPick: (Exercise?) -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(S.f("remplacer_titre", item.exerciseName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    S.t("remplacer_aide"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                if (options.isEmpty()) Text(S.t("remplacer_aucun"), style = MaterialTheme.typography.bodyMedium)
                options.forEach { exercise ->
                    Text(
                        exercise.name,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onPick(exercise) }
                            .padding(vertical = 10.dp, horizontal = 4.dp)
                    )
                }
                item.swappedFrom?.let { original ->
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { onPick(null) }, contentPadding = PaddingValues(horizontal = 4.dp)) {
                        Text(S.f("revenir_a", original))
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(S.t("annuler")) } }
    )
}
