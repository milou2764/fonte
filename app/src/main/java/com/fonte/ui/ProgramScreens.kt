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
import androidx.compose.material3.AlertDialog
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
import com.fonte.data.Program
import com.fonte.data.ProgramDay
import com.fonte.data.ProgramItem
import com.fonte.data.Repo

/**
 * Les programmes enregistrés. Un seul est actif à la fois : c'est celui que la
 * séance du jour propose de suivre.
 */
@Composable
fun ProgramsScreen(onBack: () -> Unit, onOpen: (Long) -> Unit) {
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
            Spacer(Modifier.height(12.dp))
        }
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
            onBack = onBack
        )

        LazyColumn(
            Modifier.weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)
        ) {
            current.days.forEach { day ->
                item(key = "day-${day.id}") {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(day.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (day.items.isEmpty()) "Aucun exercice"
                                else "${day.setCount} ${if (day.setCount > 1) "séries" else "série"}",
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
                        "${item.volumeLabel} · ${item.loadLabel}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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
                    "${item.volumeLabel} · ${item.loadLabel}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            RowMenuButton(onClick = onMenu)
        }
    }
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
