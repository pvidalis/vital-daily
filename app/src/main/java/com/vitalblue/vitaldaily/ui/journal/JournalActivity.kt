package com.vitalblue.vitaldaily.ui.journal

import android.app.Dialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Build
import android.os.Bundle
import android.view.WindowManager.LayoutParams.FLAG_SECURE
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.vitalblue.vitaldaily.R
import com.vitalblue.vitaldaily.ui.theme.VitalDailyTheme
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.text.Collator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class JournalActivity : ComponentActivity() {
    private lateinit var accessGate: JournalAccessGate

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            setRecentsScreenshotEnabled(false)
        } else {
            window.addFlags(FLAG_SECURE)
        }
        accessGate = JournalAccessGate(this).also { it.register() }
        val db = journalDb ?: openJournalDatabase(applicationContext).also { journalDb = it }
        val appearance = getSharedPreferences("appearance", MODE_PRIVATE)
        setContent {
            var dark by remember {
                mutableStateOf(appearance.getString("theme", null)?.toBooleanStrictOrNull())
            }
            VitalDailyTheme(darkTheme = dark ?: isSystemInDarkTheme(), dynamicColor = false) {
                if (accessGate.canShowJournal) JournalScreen(db.journal(), dark) { selected ->
                    appearance.edit().putString("theme", selected.toString()).apply()
                    dark = selected
                }
                else LockedJournal(accessGate.message, accessGate::requestAuthentication)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        accessGate.onStart()
    }

    override fun onResume() {
        super.onResume()
        accessGate.onResume()
    }

    override fun onStop() {
        accessGate.onStop()
        super.onStop()
    }

    override fun onDestroy() {
        accessGate.close()
        super.onDestroy()
    }

    private companion object {
        var journalDb: JournalDatabase? = null
    }
}

@Composable
private fun LockedJournal(message: String?, unlock: () -> Unit) {
    Surface(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("VitalDaily", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(8.dp))
            Text(message ?: "Το ημερολόγιο είναι κλειδωμένο.")
            Spacer(Modifier.height(16.dp))
            Button(onClick = unlock) { Text("Ξεκλείδωμα") }
        }
    }
}

private fun quantity(amount: String, unit: String) = listOf(amount, unit).filter(String::isNotBlank).joinToString(" ")

@Composable
internal fun JournalScreen(dao: JournalDao, darkTheme: Boolean?, selectTheme: (Boolean) -> Unit) {
    val rows by remember(dao) { dao.observePreparations() }.collectAsState(emptyList())
    val preparations = remember(rows) {
        val collator = Collator.getInstance(greek).apply { strength = Collator.PRIMARY }
        rows.sortedWith(compareBy<Preparation> { it.archived }.thenBy(collator) { it.name }.thenBy { it.id })
    }
    val active = remember(preparations) { preparations.filterNot(Preparation::archived) }
    val latest by remember(dao) { dao.observeLatest() }.collectAsState(emptyList())
    val latestById = remember(latest) { latest.associateBy { it.preparationId } }
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val tabs = listOf("Σήμερα", "Σκευάσματα", "Λήψεις")
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val todayState = rememberLazyListState()
    val preparationsState = rememberLazyListState()
    val intakesState = rememberLazyListState()
    var selectedId by rememberSaveable { mutableStateOf<Long?>(null) }
    var showAppearance by rememberSaveable { mutableStateOf(false) }
    var showAbout by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Preparation?>(null) }
    var recording by remember { mutableStateOf<Preparation?>(null) }
    var correcting by remember { mutableStateOf<HistoryEntry?>(null) }
    var pending by remember { mutableStateOf(false) }
    var zone by remember { mutableStateOf(ZoneId.systemDefault()) }
    var today by remember { mutableStateOf(LocalDate.now(zone)) }

    LaunchedEffect(Unit) {
        while (true) {
            zone = ZoneId.systemDefault()
            today = LocalDate.now(zone)
            delay(10_000)
        }
    }

    fun save(action: suspend () -> Unit) {
        if (pending) return
        pending = true
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                snackbar.showSnackbar("Η αποθήκευση δεν ολοκληρώθηκε.")
            } finally {
                pending = false
            }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (selectedId == null) Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Row(
                    Modifier.fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    tabs.forEachIndexed { index, label ->
                        if (tab == index) FilledTonalButton(onClick = {}) { Text(label) }
                        else TextButton(onClick = { tab = index }) { Text(label) }
                    }
                }
            }
        },
    ) { padding ->
        val contentPadding = PaddingValues(
            start = padding.calculateStartPadding(androidx.compose.ui.platform.LocalLayoutDirection.current) + 20.dp,
            end = padding.calculateEndPadding(androidx.compose.ui.platform.LocalLayoutDirection.current) + 20.dp,
            top = padding.calculateTopPadding() + 20.dp,
            bottom = padding.calculateBottomPadding() + 20.dp,
        )
        val listModifier = Modifier.fillMaxSize().consumeWindowInsets(padding)
        val id = selectedId
        if (id != null) {
            IntakeDetails(
                dao, id, preparations.find { it.id == id }?.name.orEmpty(), zone,
                listModifier, contentPadding, onBack = { selectedId = null }, onEdit = { correcting = it },
            )
            return@Scaffold
        }

        val start = today.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val todayEntries = if (tab == 0) {
            remember(dao, start, end) { dao.observeDay(start, end) }.collectAsState(emptyList()).value
        } else emptyList()
        LazyColumn(
            modifier = listModifier,
            state = when (tab) {
                0 -> todayState
                1 -> preparationsState
                else -> intakesState
            },
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (tab == 0) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Image(
                                painter = painterResource(R.drawable.vitaldaily_header_robot),
                                contentDescription = null,
                                modifier = Modifier.size(36.dp),
                            )
                            Text("VitalDaily", style = MaterialTheme.typography.headlineSmall)
                        }
                    } else {
                        Text(tabs[tab], Modifier.weight(1f), style = MaterialTheme.typography.headlineLarge)
                    }
                    TextButton(onClick = { showAppearance = true }) { Text("Ρυθμίσεις") }
                }
            }
            when (tab) {
                0 -> {
                    item {
                        Text(today.heading(), style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary)
                    }
                    item { Text("Σημερινές καταγραφές", style = MaterialTheme.typography.titleMedium) }
                    if (todayEntries.isEmpty()) item { Text("Δεν έχεις καταγράψει λήψεις σήμερα.") }
                    items(todayEntries) { HistoryCard(it, zone) }
                    item { Text("Τελευταίες λήψεις", style = MaterialTheme.typography.titleMedium) }
                    if (active.isEmpty()) item {
                        TextButton(onClick = { tab = 1 }) { Text("Πήγαινε στα σκευάσματα") }
                    }
                    items(active, key = { it.id }) { prep ->
                        Card(Modifier.fillMaxWidth()) {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(prep.name)
                                    Text(latestById[prep.id]?.takenAt?.displayDate(zone) ?: "Δεν έχει καταγραφεί",
                                        style = MaterialTheme.typography.titleSmall)
                                }
                                FilledTonalButton(onClick = { recording = prep }, enabled = !pending) { Text("Το πήρα") }
                            }
                        }
                    }
                }
                1 -> {
                    item {
                        Button(onClick = { editing = Preparation(name = "", form = "", composition = "", usualAmount = "", usualUnit = "") }) {
                            Text("Νέο σκεύασμα")
                        }
                    }
                    items(preparations, key = { it.id }) { prep ->
                        Card(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(12.dp)) {
                                Text(prep.name, style = MaterialTheme.typography.titleMedium)
                                listOf(prep.form, prep.composition, quantity(prep.usualAmount, prep.usualUnit))
                                    .filter(String::isNotBlank).forEach { Text(it) }
                                if (prep.archived) {
                                    Text("Αρχειοθετημένο", style = MaterialTheme.typography.labelLarge)
                                    TextButton(onClick = { selectedId = prep.id }) { Text("Λήψεις") }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    TextButton(onClick = { editing = prep }, enabled = !pending) { Text("Επεξεργασία") }
                                    TextButton(
                                        onClick = { save { dao.setArchived(prep.id, !prep.archived) } },
                                        enabled = !pending,
                                    ) { Text(if (prep.archived) "Επαναφορά" else "Αρχειοθέτηση") }
                                }
                            }
                        }
                    }
                }
                else -> {
                    if (active.isEmpty()) item { Text("Δεν υπάρχουν ενεργά σκευάσματα.") }
                    items(active, key = { it.id }) { prep ->
                        IntakeSummary(dao, prep, latestById[prep.id]?.total ?: 0, zone) { selectedId = prep.id }
                    }
                }
            }
        }
    }

    if (showAppearance) {
        AlertDialog(
            onDismissRequest = { showAppearance = false },
            title = { Text("Ρυθμίσεις") },
            text = {
                Column {
                    Text("Εμφάνιση", style = MaterialTheme.typography.titleMedium)
                    if (darkTheme == null) Text("Ακολουθεί το θέμα του κινητού.")
                    listOf(false to "Φωτεινό", true to "Σκούρο").forEach { (dark, label) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            RadioButton(selected = darkTheme == dark, onClick = { selectTheme(dark) })
                            TextButton(onClick = { selectTheme(dark) }) { Text(label) }
                        }
                    }
                    HorizontalDivider()
                    TextButton(onClick = { showAppearance = false; showAbout = true }) {
                        Text("Σχετικά με το VitalDaily")
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showAppearance = false }) { Text("Κλείσιμο") } },
        )
    }

    if (showAbout) {
        AboutVitalDaily(onClose = { showAbout = false })
    }

    editing?.let { prep ->
        PreparationDialog(prep, pending, { editing = null }) { updated ->
            save {
                if (updated.id == 0L) dao.insertPreparation(updated) else dao.updatePreparation(updated)
                editing = null
            }
        }
    }
    recording?.let { prep ->
        IntakeEditor(
            name = prep.name, initialTime = null, initialAmount = prep.usualAmount, initialUnit = prep.usualUnit,
            zone = zone, pending = pending, dismiss = { recording = null },
        ) { time, amount, unit ->
            save {
                dao.recordIntake(prep.id, time, amount, unit)
                recording = null
            }
        }
    }
    correcting?.let { entry ->
        IntakeEditor(
            name = entry.preparationName, initialTime = entry.takenAt, initialAmount = entry.amount,
            initialUnit = entry.unit, zone = zone, pending = pending, dismiss = { correcting = null },
            delete = { save { dao.deleteIntake(entry.id); correcting = null } },
        ) { time, amount, unit ->
            save {
                dao.updateIntake(entry.id, time, amount, unit)
                correcting = null
            }
        }
    }
}

private const val PAGE_SIZE = 20

@Composable
private fun IntakeSummary(
    dao: JournalDao,
    preparation: Preparation,
    total: Int,
    zone: ZoneId,
    open: () -> Unit,
) {
    val recent by remember(dao, preparation.id) {
        dao.observeHistory(preparation.id, limit = 4)
    }.collectAsState(null)
    Card(onClick = open, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(preparation.name, style = MaterialTheme.typography.titleMedium)
            if (recent?.isEmpty() == true) Text("Δεν υπάρχουν καταγραφές.")
            recent?.forEach { entry ->
                Text(entry.label(zone))
            }
            if (total > 0) {
                Text("Όλες οι λήψεις ($total)", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
private fun IntakeDetails(
    dao: JournalDao,
    preparationId: Long,
    name: String,
    zone: ZoneId,
    modifier: Modifier,
    padding: PaddingValues,
    onBack: () -> Unit,
    onEdit: (HistoryEntry) -> Unit,
) {
    BackHandler(onBack = onBack)
    var limit by rememberSaveable(preparationId) { mutableIntStateOf(PAGE_SIZE) }
    // Keep the visible rows while Room fetches the next batch. One extra row signals more data.
    val entries by remember(dao, preparationId, limit) {
        dao.observeHistory(preparationId, limit + 1)
    }.collectAsState(null)
    Column(modifier.padding(padding)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Πίσω") }
            Text(name, style = MaterialTheme.typography.titleLarge)
        }
        val rows = entries ?: return@Column
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (rows.isEmpty()) item { Text("Δεν υπάρχουν καταγραφές.") }
            items(rows.take(limit), key = { it.id }) { entry ->
                HistoryCard(entry, zone, onEdit = { onEdit(entry) })
            }
            if (rows.size > limit) item {
                LaunchedEffect(rows.size) { limit += PAGE_SIZE }
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        }
    }
}

private fun HistoryEntry.label(zone: ZoneId, withTime: Boolean = false) =
    listOf(takenAt.displayDate(zone, withTime), quantity(amount, unit))
        .filter(String::isNotBlank).joinToString(" · ")

@Composable
private fun HistoryCard(entry: HistoryEntry, zone: ZoneId, onEdit: (() -> Unit)? = null) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(14.dp)) {
            if (onEdit == null) Text(entry.preparationName, style = MaterialTheme.typography.titleSmall)
            Text(entry.label(zone, withTime = onEdit != null))
            if (onEdit != null) TextButton(onClick = onEdit) { Text("Διόρθωση") }
        }
    }
}

@Composable
private fun PreparationDialog(
    prep: Preparation,
    pending: Boolean,
    dismiss: () -> Unit,
    save: (Preparation) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(prep.name) }
    var form by rememberSaveable { mutableStateOf(prep.form) }
    var composition by rememberSaveable { mutableStateOf(prep.composition) }
    var amount by rememberSaveable { mutableStateOf(prep.usualAmount) }
    var unit by rememberSaveable { mutableStateOf(prep.usualUnit) }
    AlertDialog(
        onDismissRequest = { if (!pending) dismiss() },
        title = { Text(if (prep.id == 0L) "Νέο σκεύασμα" else "Επεξεργασία") },
        text = {
            Column(Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                JournalField("Όνομα", name) { name = it }
                JournalField("Μορφή, π.χ. σκόνη", form) { form = it }
                JournalField("Σύσταση ή περιεκτικότητα", composition) { composition = it }
                JournalField("Συνήθης ποσότητα", amount) { amount = it }
                JournalField("Μονάδα, π.χ. g ή ταμπλέτα", unit) { unit = it }
            }
        },
        confirmButton = {
            Button(
                onClick = { save(prep.copy(name = name.trim(), form = form.trim(), composition = composition.trim(),
                    usualAmount = amount.trim(), usualUnit = unit.trim())) },
                enabled = !pending && name.isNotBlank() && (amount.isBlank() == unit.isBlank()),
            ) { Text("Αποθήκευση") }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !pending) { Text("Ακύρωση") } },
    )
}

@Composable
private fun JournalField(label: String, value: String, change: (String) -> Unit) {
    OutlinedTextField(
        value = value, onValueChange = change, modifier = Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = true,
    )
}

@Composable
private fun IntakeEditor(
    name: String,
    initialTime: Long?,
    initialAmount: String,
    initialUnit: String,
    zone: ZoneId,
    pending: Boolean,
    dismiss: () -> Unit,
    delete: (() -> Unit)? = null,
    save: (Long, String, String) -> Unit,
) {
    val context = LocalContext.current
    val picker = remember { mutableStateOf<Dialog?>(null) }
    DisposableEffect(Unit) { onDispose { picker.value?.dismiss() } }
    fun showPicker(dialog: Dialog) {
        picker.value?.dismiss()
        picker.value = dialog
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            dialog.window?.addFlags(FLAG_SECURE)
        }
        dialog.show()
    }

    var time by rememberSaveable { mutableLongStateOf(initialTime ?: System.currentTimeMillis()) }
    var amount by rememberSaveable { mutableStateOf(initialAmount) }
    var unit by rememberSaveable { mutableStateOf(initialUnit) }
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    val local = Instant.ofEpochMilli(time).atZone(zone)
    val isFuture = time > System.currentTimeMillis()

    if (confirmingDelete && delete != null) {
        AlertDialog(
            onDismissRequest = { if (!pending) confirmingDelete = false },
            title = { Text("Διαγραφή λήψης;") },
            text = { Text("Θα διαγραφεί μόνο αυτή η καταχώριση.") },
            confirmButton = { TextButton(onClick = delete, enabled = !pending) { Text("Διαγραφή λήψης") } },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }, enabled = !pending) { Text("Επιστροφή") }
            },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!pending) dismiss() },
        title = { Text(if (initialTime == null) "Λήψη · $name" else "Διόρθωση · $name") },
        text = {
            Column(Modifier.imePadding().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(time.displayDate(zone, withTime = true))
                Row {
                    TextButton(enabled = !pending, onClick = {
                        showPicker(DatePickerDialog(context, { _, year, month, day ->
                            val chosen = LocalDate.of(year, month + 1, day).atTime(local.toLocalTime())
                            time = chosen.atZone(zone).toInstant().toEpochMilli()
                        }, local.year, local.monthValue - 1, local.dayOfMonth).apply {
                            datePicker.maxDate = System.currentTimeMillis()
                        })
                    }) { Text("Ημερομηνία") }
                    TextButton(enabled = !pending, onClick = {
                        showPicker(TimePickerDialog(context, { _, hours, minutes ->
                            val chosen = local.toLocalDate().atTime(hours, minutes)
                            time = chosen.atZone(zone).toInstant().toEpochMilli()
                        }, local.hour, local.minute, true))
                    }) { Text("Ώρα") }
                }
                if (isFuture) Text("Η λήψη δεν μπορεί να είναι στο μέλλον.", color = MaterialTheme.colorScheme.error)
                JournalField("Ποσότητα", amount) { amount = it }
                JournalField("Μονάδα", unit) { unit = it }
                if (delete != null) {
                    TextButton(onClick = { confirmingDelete = true }, enabled = !pending) {
                        Text("Διαγραφή", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { save(time, amount.trim(), unit.trim()) },
                enabled = !pending && !isFuture && (amount.isBlank() == unit.isBlank()),
            ) { Text(if (initialTime == null) "Καταγραφή" else "Αποθήκευση") }
        },
        dismissButton = { TextButton(onClick = dismiss, enabled = !pending) { Text("Ακύρωση") } },
    )
}

@Composable
private fun AboutVitalDaily(onClose: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Σχετικά με το VitalDaily") },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Προσωπικό ημερολόγιο καταγραφών")
                Text("Μέλος της οικογένειας VitalLabs.")
                Image(
                    painter = painterResource(R.drawable.vitallabs_about),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth().aspectRatio(3f),
                )
                Text("Άδεια λογισμικού: GPL v3 μόνο (GPL-3.0-only)")
                TextButton(onClick = { uriHandler.openUri("https://github.com/pvidalis/vital-daily") }) {
                    Text("Πηγαίος κώδικας στο GitHub")
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Κλείσιμο") } },
    )
}
