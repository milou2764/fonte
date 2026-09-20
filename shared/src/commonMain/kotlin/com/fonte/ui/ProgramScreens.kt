package com.fonte.ui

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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fonte.data.Exercise
import com.fonte.data.Phase
import com.fonte.data.Prilepin
import com.fonte.data.PrilepinVerdict
import com.fonte.data.Program
import com.fonte.data.ProgramDay
import com.fonte.data.ProgramItem
import com.fonte.data.Repo
import com.fonte.data.fmtWeight
import com.fonte.platform.copyToClipboard
import com.fonte.platform.toast

/**
 * Les programmes enregistrés. Un seul est actif à la fois : c'est celui que la
 * séance du jour propose de suivre.
 */
@Composable
fun ProgramsScreen(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    var programs by remember { mutableStateOf(Repo.programs()) }
    var creating by remember { mutableStateOf(false) }
    var proposing by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Program?>(null) }
    var renaming by remember { mutableStateOf<Program?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = "Programmes",
            subtitle = "Le programme actif guide la séance",
            onBack = onBack
        )

        if (programs.isEmpty()) {
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Aucun programme pour l'instant.\n\nUn programme se compose de jours, " +
                        "chacun listant ses exercices en séries × répétitions, avec une charge " +
                        "fixe ou un pourcentage de ton 1RM.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(programs, key = { it.id }) { program ->
                    ProgramRow(
                        program = program,
                        onClick = { onOpen(program.id) },
                        onMenu = { menuFor = program }
                    )
                }
            }
        }

        Column(Modifier.padding(horizontal = 20.dp)) {
            PrimaryButton(text = "Nouveau programme", onClick = { creating = true })
            TextButton(onClick = { proposing = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Proposer un programme force · tableau de Prilepin")
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    if (proposing) {
        PrilepinProgramDialog(
            onDismiss = { proposing = false },
            onCreate = { exerciseIds, layout ->
                proposing = false
                onOpen(Repo.createPrilepinProgram(exerciseIds, layout))
            }
        )
    }

    if (creating) {
        NameDialog(
            title = "Nouveau programme",
            label = "Nom du programme",
            initial = "",
            onDismiss = { creating = false },
            onConfirm = { name ->
                creating = false
                onOpen(Repo.createProgram(name))
            }
        )
    }

    menuFor?.let { program ->
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text(program.name) },
            text = {
                Column {
                    Text(
                        if (program.active) "Programme actif" else "Programme inactif",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    if (!program.active) {
                        MenuAction("Rendre actif", {
                            Repo.setActiveProgram(program.id)
                            programs = Repo.programs()
                            menuFor = null
                        })
                    }
                    MenuAction("Renommer", {
                        menuFor = null
                        renaming = program
                    })
                    MenuAction("Copier dans le presse-papier", {
                        copyToClipboard(program.name, Repo.programText(program))
                        toast("Programme copié")
                        menuFor = null
                    })
                    MenuAction(
                        "Supprimer le programme",
                        {
                            Repo.deleteProgram(program.id)
                            programs = Repo.programs()
                            menuFor = null
                        },
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        "Supprimer un programme n'efface aucune séance déjà enregistrée.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { menuFor = null }) { Text("Annuler") } }
        )
    }

    renaming?.let { program ->
        NameDialog(
            title = "Renommer",
            label = "Nom du programme",
            initial = program.name,
            onDismiss = { renaming = null },
            onConfirm = { name ->
                Repo.renameProgram(program.id, name)
                programs = Repo.programs()
                renaming = null
            }
        )
    }
}

@Composable
private fun ProgramRow(program: Program, onClick: () -> Unit, onMenu: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(program.name, style = MaterialTheme.typography.titleMedium)
                    if (program.active) {
                        Text(
                            "  · actif",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                val days = program.days.size
                val items = program.days.sumOf { it.items.size }
                Text(
                    "$days ${if (days > 1) "jours" else "jour"} · " +
                        "$items ${if (items > 1) "exercices" else "exercice"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RowMenuButton(onClick = onMenu)
        }
    }
}

/**
 * Le détail d'un programme : ses jours, et sous chacun les exercices prescrits.
 * C'est ici que le programme se construit, jour par jour.
 */
@Composable
fun ProgramDetailScreen(
    programId: Long,
    onBack: () -> Unit,
    onAddExercise: (Long) -> Unit,
    onEditItem: (ProgramItem) -> Unit
) {
    var program by remember { mutableStateOf(Repo.program(programId)) }
    var dayMenu by remember { mutableStateOf<ProgramDay?>(null) }
    var renamingDay by remember { mutableStateOf<ProgramDay?>(null) }
    var itemMenu by remember { mutableStateOf<ProgramItem?>(null) }

    fun reload() {
        program = Repo.program(programId)
    }

    val current = program
    if (current == null) {
        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            TopBar(title = "Programme", onBack = onBack)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    "Ce programme n'existe plus.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = current.name,
            subtitle = if (current.active) "Programme actif" else "Programme inactif",
            onBack = onBack,
            actions = {
                TextButton(onClick = {
                    copyToClipboard(current.name, Repo.programText(current))
                    toast("Programme copié")
                }) { Text("Copier") }
            }
        )

        val cycle = remember(current) { Repo.cycleIndex(current) }
        val phase = remember(current) { Repo.phaseFor(current) }

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
        ) {
            item(key = "periodization") {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (current.periodized) "Cycle ${cycle + 1} · phase ${phase.label}" else "Cycle ${cycle + 1}",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                if (current.periodized) phase.detail
                                else "Blocs volume / force et décharges désactivés : les lignes se lisent telles quelles.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = current.periodized,
                            onCheckedChange = {
                                Repo.setPeriodized(programId, it)
                                reload()
                            }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
            }

            current.days.map { it.inPhase(phase) }.forEach { day ->
                item(key = "day-${day.id}") {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(day.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (day.items.isEmpty()) "Aucun exercice"
                                else "${day.setCount} ${if (day.setCount > 1) "séries" else "série"} · ${day.durationLabel}" +
                                    prilepinSummary(day),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        RowMenuButton(onClick = { dayMenu = day })
                    }
                    Spacer(Modifier.height(8.dp))
                }

                items(day.items, key = { "item-${it.id}" }) { item ->
                    ItemRow(
                        item = item,
                        onClick = { onEditItem(item) },
                        onMenu = { itemMenu = item }
                    )
                    Spacer(Modifier.height(8.dp))
                }

                item(key = "add-${day.id}") {
                    TextButton(
                        onClick = { onAddExercise(day.id) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("+ Ajouter un exercice au jour ${day.position}")
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }

            item(key = "add-day") {
                Spacer(Modifier.height(6.dp))
                TextButton(
                    onClick = {
                        Repo.addProgramDay(programId)
                        reload()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("+ Ajouter un jour")
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        if (!current.active) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                PrimaryButton(
                    text = "Suivre ce programme",
                    onClick = {
                        Repo.setActiveProgram(programId)
                        reload()
                    }
                )
                Spacer(Modifier.height(12.dp))
            }
        } else {
            Spacer(Modifier.height(12.dp))
        }
    }

    dayMenu?.let { day ->
        AlertDialog(
            onDismissRequest = { dayMenu = null },
            title = { Text(day.title) },
            text = {
                Column {
                    MenuAction("Nommer le jour", {
                        dayMenu = null
                        renamingDay = day
                    })
                    MenuAction(
                        "Supprimer le jour",
                        {
                            Repo.deleteProgramDay(day.id)
                            reload()
                            dayMenu = null
                        },
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        "Les jours suivants sont renumérotés.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { dayMenu = null }) { Text("Annuler") } }
        )
    }

    renamingDay?.let { day ->
        NameDialog(
            title = "Nommer le jour",
            label = "Nom (Push, Tirage, Jambes…)",
            initial = day.name ?: "",
            allowEmpty = true,
            onDismiss = { renamingDay = null },
            onConfirm = { name ->
                Repo.renameProgramDay(day.id, name)
                reload()
                renamingDay = null
            }
        )
    }

    itemMenu?.let { item ->
        AlertDialog(
            onDismissRequest = { itemMenu = null },
            title = { Text(item.exerciseName) },
            text = {
                Column {
                    Text(
                        item.prescriptionLabel,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Prilepin.assess(item)?.let { verdict ->
                        Spacer(Modifier.height(8.dp))
                        Text(
                            verdict.label,
                            style = MaterialTheme.typography.bodyMedium,
                            color = verdictColor(verdict)
                        )
                        verdict.advice?.let { advice ->
                            Spacer(Modifier.height(4.dp))
                            Text(
                                advice,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    moveLabel(current, item, up = true)?.let { label ->
                        MenuAction(label, {
                            Repo.moveProgramItem(item.id, up = true)
                            reload()
                            itemMenu = null
                        })
                    }
                    moveLabel(current, item, up = false)?.let { label ->
                        MenuAction(label, {
                            Repo.moveProgramItem(item.id, up = false)
                            reload()
                            itemMenu = null
                        })
                    }
                    MenuAction(
                        "Retirer du programme",
                        {
                            Repo.deleteProgramItem(item.id)
                            reload()
                            itemMenu = null
                        },
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { itemMenu = null }) { Text("Annuler") } }
        )
    }
}

/**
 * Ce que fera le déplacement, ou null quand il n'y a nulle part où aller. Le libellé
 * annonce le changement de jour : « Descendre » sans précision laisserait croire que
 * l'exercice reste dans sa séance.
 */
private fun moveLabel(program: Program, item: ProgramItem, up: Boolean): String? {
    val day = program.days.firstOrNull { it.id == item.dayId } ?: return null
    val index = day.items.indexOfFirst { it.id == item.id }
    if (index < 0) return null

    val verb = if (up) "Monter" else "Descendre"
    val insideDay = if (up) index > 0 else index < day.items.lastIndex
    if (insideDay) return verb

    val dayIndex = program.days.indexOfFirst { it.id == day.id }
    val target = program.days.getOrNull(if (up) dayIndex - 1 else dayIndex + 1) ?: return null
    return "$verb — vers le jour ${target.position}"
}

@Composable
private fun ItemRow(item: ProgramItem, onClick: () -> Unit, onMenu: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(item.exerciseName, style = MaterialTheme.typography.titleMedium)
                Text(
                    item.prescriptionLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Prilepin.assess(item)?.let { verdict ->
                    Text(
                        verdict.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = verdictColor(verdict)
                    )
                }
            }
            RowMenuButton(onClick = onMenu)
        }
    }
}

/** Vert quand la ligne est dans la zone, orange quand Prilepin la ferait revoir. */
@Composable
fun verdictColor(verdict: PrilepinVerdict) =
    if (verdict.good) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary

/** « · Prilepin : 3 lignes dans la zone, 1 à revoir », ou rien si aucune ligne n'est jugeable. */
private fun prilepinSummary(day: ProgramDay): String {
    val verdicts = day.items.mapNotNull { Prilepin.assess(it) }
    if (verdicts.isEmpty()) return ""
    val good = verdicts.count { it.good }
    val bad = verdicts.size - good
    val parts = buildList {
        if (good > 0) add("$good ${if (good > 1) "lignes" else "ligne"} dans la zone")
        if (bad > 0) add("$bad à revoir")
    }
    return " · Prilepin : " + parts.joinToString(", ")
}

/**
 * Choix des exercices du programme type. Les quatre mouvements de force sont cochés
 * d'office s'ils existent ; la recherche donne accès à tout le catalogue, et ce qui
 * est coché reste visible quelle que soit la recherche.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PrilepinProgramDialog(onDismiss: () -> Unit, onCreate: (List<Long>, List<Prilepin.Split>) -> Unit) {
    val exercises = remember { Repo.exercisesByUsage() }
    val bigLifts = remember { Repo.exerciseIdsByName(Prilepin.BIG_LIFTS).toSet() }
    // Un objectif en cours est coché d'office : décoché, il finirait en complément 2 × 8
    // sous un autre mouvement, ce qui n'est pas la place d'un objectif.
    val goalIds = remember { Repo.pendingGoalExerciseIds() }
    var selected by remember { mutableStateOf(bigLifts + goalIds) }
    var query by remember { mutableStateOf("") }
    // L'ordre des jours, dans les mots de l'usager : ce qui lui fait mal ne doit pas se suivre.
    var layoutText by remember { mutableStateOf("") }
    val layout = remember(layoutText) { Prilepin.parseLayout(layoutText) }

    // Le programme tel qu'il sera créé, recalculé à chaque changement de sélection.
    val plan = remember(exercises, selected, layout) {
        Repo.prilepinPreview(exercises.map { it.id }.filter { it in selected }, layout)
    }

    // Sans recherche : les mouvements de force puis les plus pratiqués, une douzaine.
    // Avec : tout le catalogue filtré. Les cochés sont toujours là, en tête.
    val choices = remember(exercises, query, selected) {
        val chosen = exercises.filter { it.id in selected }
        val rest = if (query.isBlank()) {
            (exercises.filter { it.id in bigLifts } + exercises.filter { it.id !in bigLifts })
                .filter { it.id !in selected }.take(12 - chosen.size.coerceAtMost(12))
        } else {
            exercises.filter { it.id !in selected && it.name.contains(query.trim(), ignoreCase = true) }
        }
        chosen + rest
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Programme force · Prilepin") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    "Une vague lourd, léger puis moyen à la dose optimale du tableau de Prilepin, " +
                        "par famille push / pull / legs dans l'ordre que tu choisis, avec les " +
                        "compléments de chaque mouvement, la dernière série au max le jour lourd, " +
                        "et des blocs volume / force :",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "ORDRE DES JOURS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = layoutText,
                    onValueChange = { layoutText = it },
                    placeholder = { Text("Vide : legs, push, pull en alternance") },
                    supportingText = {
                        Text(
                            if (layout.isEmpty()) "Par exemple « pull, push, legs, push » : chaque famille passe en lourd, léger puis moyen."
                            else "Jours : " + layout.joinToString(" → ") { it.short }
                        )
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                if (plan.days.isEmpty()) {
                    Text(
                        "Choisis au moins un exercice.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                plan.days.forEachIndexed { index, day ->
                    Text("Jour ${index + 1} · ${day.name} · ${day.durationLabel}", style = MaterialTheme.typography.titleMedium)
                    day.items.forEach { item ->
                        Text("· ${item.label}", style = MaterialTheme.typography.bodyMedium)
                    }
                    Spacer(Modifier.height(4.dp))
                }
                plan.warning?.let { warning ->
                    Spacer(Modifier.height(6.dp))
                    Text(
                        warning,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "EXERCICES · ${selected.size} ${if (selected.size > 1) "choisis" else "choisi"}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (goalIds.isNotEmpty()) {
                    Text(
                        "Tes objectifs en cours sont cochés : un objectif se travaille en principal, pas en complément.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Chercher dans tout le catalogue") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(6.dp))
                if (choices.isEmpty()) {
                    Text(
                        "Aucun exercice ne correspond.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    choices.forEach { exercise: Exercise ->
                        FilterChip(
                            selected = exercise.id in selected,
                            onClick = {
                                selected = if (exercise.id in selected) selected - exercise.id
                                else selected + exercise.id
                            },
                            label = { Text(exercise.name) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    "Les charges se calculent depuis ta force de référence et la suivront. " +
                        "Tu pourras ajuster chaque ligne ensuite.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(
                // Dans l'ordre du catalogue (force d'abord, puis usage), pas dans l'ordre des clics.
                onClick = { onCreate(exercises.map { it.id }.filter { it in selected }, layout) },
                enabled = selected.isNotEmpty()
            ) { Text("Créer le programme") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

/** Petite boîte de saisie d'un nom, partagée par les programmes et leurs jours. */
@Composable
fun NameDialog(
    title: String,
    label: String,
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
    allowEmpty: Boolean = false
) {
    var text by remember { mutableStateOf(initial) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(label) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text) },
                enabled = allowEmpty || text.isNotBlank()
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}
