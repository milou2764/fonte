package com.fonte.ui

import com.fonte.i18n.S

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.border
import com.fonte.data.Exercise
import com.fonte.data.Phase
import com.fonte.data.Prilepin
import com.fonte.data.PrilepinVerdict
import com.fonte.data.Program
import com.fonte.data.ProgramDay
import com.fonte.data.ProgramItem
import com.fonte.data.Repo
import com.fonte.data.formatFr
import com.fonte.data.localDateOf
import com.fonte.data.fmtWeight
import com.fonte.platform.copyToClipboard
import com.fonte.platform.toast

/**
 * Les programmes enregistrés. Un seul est actif à la fois : c'est celui que la
 * séance du jour propose de suivre.
 */
@Composable
fun ProgramsScreen(onBack: () -> Unit, onOpen: (Long) -> Unit, onBuild: () -> Unit) {
    var programs by remember { mutableStateOf(Repo.programs()) }
    var creating by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<Program?>(null) }
    var renaming by remember { mutableStateOf<Program?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
    ) {
        TopBar(
            title = S.t("programmes"),
            subtitle = S.t("le_programme_actif_guide_la_seance"),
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
                    S.t("aucun_programme_pour_l_instant_n") +
                        S.t("chacun_listant_ses_exercices_en_series") +
                        S.t("fixe_ou_un_pourcentage_de_ton"),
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
            PrimaryButton(text = S.t("nouveau_programme"), onClick = { creating = true })
            TextButton(onClick = onBuild, modifier = Modifier.fillMaxWidth()) {
                Text(S.t("composer_un_programme_force_tableau_de"))
            }
            Spacer(Modifier.height(6.dp))
        }
    }

    if (creating) {
        NameDialog(
            title = S.t("nouveau_programme"),
            label = S.t("nom_du_programme"),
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
                        if (program.active) S.t("programme_actif") else S.t("programme_inactif"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(12.dp))
                    if (!program.active) {
                        MenuAction(S.t("rendre_actif"), {
                            Repo.setActiveProgram(program.id)
                            programs = Repo.programs()
                            menuFor = null
                        })
                    }
                    MenuAction(S.t("renommer"), {
                        menuFor = null
                        renaming = program
                    })
                    MenuAction(S.t("copier_dans_le_presse_papier"), {
                        copyToClipboard(program.name, Repo.programText(program))
                        toast(S.t("programme_copie"))
                        menuFor = null
                    })
                    MenuAction(
                        S.t("supprimer_le_programme"),
                        {
                            Repo.deleteProgram(program.id)
                            programs = Repo.programs()
                            menuFor = null
                        },
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        S.t("supprimer_un_programme_n_efface_aucune"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { menuFor = null }) { Text(S.t("annuler")) } }
        )
    }

    renaming?.let { program ->
        NameDialog(
            title = S.t("renommer"),
            label = S.t("nom_du_programme"),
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

/** Le programme actif se distingue : cadre coloré et mention, en tête de liste. */
@Composable
private fun ProgramRow(program: Program, onClick: () -> Unit, onMenu: () -> Unit) {
    Surface(
        color = if (program.active) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (program.active) Modifier.border(1.5.dp, MaterialTheme.colorScheme.secondary, RoundedCornerShape(16.dp)) else Modifier)
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                if (program.active) {
                    Text(
                        S.t("programme_actif").uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
                Text(program.name, style = MaterialTheme.typography.titleMedium)
                val days = program.days.size
                val items = program.days.sumOf { it.items.size }
                Text(
                    "$days ${S.p("jours", days)} · $items ${S.p("exercices", items)} · " +
                        S.f("cree_le", localDateOf(program.createdAt).formatFr("d MMM")),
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
    var programMenu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    // Les jours repliés : par défaut tout sauf le jour à faire (ou le premier).
    var collapsed by remember {
        mutableStateOf(
            Repo.program(programId)?.let { p ->
                val open = (if (p.active) Repo.suggestedProgramDay(p)?.id else null) ?: p.days.firstOrNull()?.id
                p.days.map { it.id }.filter { it != open }.toSet()
            }.orEmpty()
        )
    }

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
            TopBar(title = S.t("programme"), onBack = onBack)
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    S.t("ce_programme_n_existe_plus"),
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
            subtitle = if (current.active) S.t("programme_actif") else S.t("programme_inactif"),
            onBack = onBack,
            actions = { RowMenuButton(onClick = { programMenu = true }) }
        )

        val cycle = remember(current) { Repo.cycleIndex(current) }
        val phase = remember(current) { Repo.phaseFor(current) }
        val returnFactor = remember(current) { Repo.returnFactor() }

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
                                if (current.periodized) S.f("cycle_phase", cycle + 1, phase.label) else S.f("cycle_2", cycle + 1),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                if (current.periodized) S.t("blocs_actifs") else S.t("blocs_desactives"),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        InfoTip(
                            title = S.t("blocs_volume_force"),
                            text = (if (current.periodized) phase.detail + "\n\n" else "") +
                                S.t("blocs_3_cycles_de_volume_memes") + "\n\n" + S.t("blocs_volume_force_et_decharges_desactives")
                        )
                        Spacer(Modifier.width(8.dp))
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

            current.days.map { it.inPhase(phase, returnFactor) }.forEach { day ->
                val open = day.id !in collapsed
                item(key = "day-${day.id}") {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { collapsed = if (open) collapsed + day.id else collapsed - day.id }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                            Text(
                                if (open) "⌄" else "›",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            Text(day.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (day.items.isEmpty()) S.t("aucun_exercice")
                                else (if (open) "" else day.items.joinToString(", ") { it.exerciseName } + " · ") +
                                    "${day.setCount} ${S.p("series", day.setCount)} · ${day.durationLabel}" +
                                    prilepinSummary(day),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        RowMenuButton(onClick = { dayMenu = day })
                    }
                    Spacer(Modifier.height(8.dp))
                }

                if (open) {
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
                            Text(S.f("ajouter_un_exercice_au_jour", day.position))
                        }
                        Spacer(Modifier.height(10.dp))
                    }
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
                    Text(S.t("ajouter_un_jour"))
                }
                Spacer(Modifier.height(12.dp))
            }
        }

        if (!current.active) {
            Column(Modifier.padding(horizontal = 20.dp)) {
                PrimaryButton(
                    text = S.t("suivre_ce_programme"),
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

    if (programMenu) {
        AlertDialog(
            onDismissRequest = { programMenu = false },
            title = { Text(current.name) },
            text = {
                Column {
                    if (!current.active) {
                        MenuAction(S.t("rendre_actif"), {
                            Repo.setActiveProgram(programId)
                            reload()
                            programMenu = false
                        })
                    }
                    MenuAction(S.t("renommer"), {
                        programMenu = false
                        renaming = true
                    })
                    MenuAction(S.t("copier_dans_le_presse_papier"), {
                        copyToClipboard(current.name, Repo.programText(current))
                        toast(S.t("programme_copie"))
                        programMenu = false
                    })
                    MenuAction(
                        S.t("supprimer_le_programme"),
                        {
                            Repo.deleteProgram(programId)
                            programMenu = false
                            onBack()
                        },
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { programMenu = false }) { Text(S.t("annuler")) } }
        )
    }

    if (renaming) {
        NameDialog(
            title = S.t("renommer"),
            label = S.t("nom_du_programme"),
            initial = current.name,
            onDismiss = { renaming = false },
            onConfirm = { name ->
                Repo.renameProgram(programId, name)
                reload()
                renaming = false
            }
        )
    }

    dayMenu?.let { day ->
        AlertDialog(
            onDismissRequest = { dayMenu = null },
            title = { Text(day.title) },
            text = {
                Column {
                    MenuAction(S.t("nommer_le_jour"), {
                        dayMenu = null
                        renamingDay = day
                    })
                    MenuAction(
                        S.t("supprimer_le_jour"),
                        {
                            Repo.deleteProgramDay(day.id)
                            reload()
                            dayMenu = null
                        },
                        color = MaterialTheme.colorScheme.error
                    )
                    Text(
                        S.t("les_jours_suivants_sont_renumerotes"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    )
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { dayMenu = null }) { Text(S.t("annuler")) } }
        )
    }

    renamingDay?.let { day ->
        NameDialog(
            title = S.t("nommer_le_jour"),
            label = S.t("nom_push_tirage_jambes"),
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
                        S.t("retirer_du_programme"),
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
            dismissButton = { TextButton(onClick = { itemMenu = null }) { Text(S.t("annuler")) } }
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

    val verb = if (up) S.t("monter") else S.t("descendre")
    val insideDay = if (up) index > 0 else index < day.items.lastIndex
    if (insideDay) return verb

    val dayIndex = program.days.indexOfFirst { it.id == day.id }
    val target = program.days.getOrNull(if (up) dayIndex - 1 else dayIndex + 1) ?: return null
    return S.f("vers_le_jour", verb, target.position)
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
                if (item.isRemedy) {
                    Text(
                        (item.remedyUntil?.let { S.f("remede_jusqu_au_cycle", it + 1) } ?: S.t("remede")).uppercase() +
                            (item.remedyFailure?.let { " · " + it.label } ?: ""),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Text(item.exerciseName, style = MaterialTheme.typography.titleMedium)
                Text(
                    item.prescriptionLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                // Le verdict Prilepin ne s'affiche que quand il y a quelque chose à revoir ;
                // le jour dit déjà que le reste est dans la zone.
                Prilepin.assess(item)?.takeIf { !it.good }?.let { verdict ->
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
    val bad = verdicts.count { !it.good }
    return if (bad == 0) S.t("prilepin_ok") else S.t("prilepin") + S.f("a_revoir", bad)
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
                Text(S.t("enregistrer"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(S.t("annuler")) } }
    )
}
