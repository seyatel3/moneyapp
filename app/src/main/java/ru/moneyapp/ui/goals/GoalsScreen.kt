package ru.moneyapp.ui.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ru.moneyapp.domain.model.*
import ru.moneyapp.ui.l10n.L10n
import ru.moneyapp.ui.l10n.label
import ru.moneyapp.ui.theme.MoneyTypography
import ru.moneyapp.ui.theme.expenseTextColor
import ru.moneyapp.ui.theme.incomeTextColor
import ru.moneyapp.ui.theme.LocalCurrency
import ru.moneyapp.ui.theme.savingsColor
import ru.moneyapp.ui.theme.savingsTextColor
import ru.moneyapp.ui.theme.FieldShape
import java.text.DecimalFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

@Composable
fun GoalsScreen(
    viewModel: GoalsViewModel = hiltViewModel()
) {
    val goals by viewModel.goals.collectAsStateWithLifecycle(emptyList())

    var showCreateDialog by remember { mutableStateOf(false) }
    var showContributionDialog by remember { mutableStateOf<SavingsGoalState?>(null) }
    var showEditDialog by remember { mutableStateOf<SavingsGoalState?>(null) }
    // v1.12.0: deleting a goal destroys all its contributions — confirm first
    var confirmDeleteGoal by remember { mutableStateOf<SavingsGoalState?>(null) }

    val formatter = remember { DecimalFormat("#,###") }
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd.MM.yyyy") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (goals.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Savings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(L10n.s.goalEmptyTitle, style = MoneyTypography.titleMedium)
                        Text(
                            L10n.s.goalEmptyHint,
                            style = MoneyTypography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(goals) { goalState ->
                GoalCard(
                    goalState = goalState,
                    formatter = formatter,
                    dateFormatter = dateFormatter,
                    onAddContribution = { showContributionDialog = goalState },
                    onEdit = { showEditDialog = goalState },
                    onDelete = { confirmDeleteGoal = goalState }
                )
            }
        }

        item {
            Button(
                onClick = { showCreateDialog = true },
                modifier = Modifier.fillMaxWidth(),
                shape = FieldShape
            ) {
                Text(L10n.s.goalCreateBtn, style = MoneyTypography.labelLarge)
            }
        }

        item { Spacer(modifier = Modifier.height(32.dp)) }
    }

    // Create goal dialog
    if (showCreateDialog) {
        CreateGoalDialog(
            onDismiss = { showCreateDialog = false },
            onCreate = { goal ->
                viewModel.createGoal(goal)
                showCreateDialog = false
            }
        )
    }

    // Edit goal dialog — same form, pre-filled, saves via updateGoal
    showEditDialog?.let { goalState ->
        CreateGoalDialog(
            initial = goalState.goal,
            onDismiss = { showEditDialog = null },
            onCreate = { goal ->
                viewModel.updateGoal(goal)
                showEditDialog = null
            }
        )
    }

    // Contribution dialog
    showContributionDialog?.let { goalState ->
        ContributionDialog(
            goalState = goalState,
            formatter = formatter,
            onDismiss = { showContributionDialog = null },
            onContribute = { amountKopecks ->
                viewModel.addContribution(goalState.goal.id, amountKopecks, goalState.goal.name)
                showContributionDialog = null
            }
        )
    }

    // v1.12.0: delete confirmation (contributes are destroyed too)
    confirmDeleteGoal?.let { goalState ->
        AlertDialog(
            onDismissRequest = { confirmDeleteGoal = null },
            title = { Text(L10n.s.goalDeleteTitle) },
            text = { Text(L10n.s.goalDeleteBody(goalState.goal.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteGoal(goalState.goal)
                        confirmDeleteGoal = null
                    }
                ) {
                    Text(L10n.s.delete, color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteGoal = null }) {
                    Text(L10n.s.cancel)
                }
            }
        )
    }
}

@Composable
private fun GoalCard(
    goalState: SavingsGoalState,
    formatter: DecimalFormat,
    dateFormatter: DateTimeFormatter,
    onAddContribution: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val goal = goalState.goal
    val currency = LocalCurrency.current
    val statusColor = when (goalState.status) {
        GoalStatus.COMPLETED -> incomeTextColor()
        GoalStatus.IN_PROGRESS -> savingsColor()
        GoalStatus.OVERDUE -> expenseTextColor()
    }
    val statusIcon: ImageVector = when (goalState.status) {
        GoalStatus.COMPLETED -> Icons.Rounded.Check
        GoalStatus.IN_PROGRESS -> Icons.Rounded.HourglassTop
        GoalStatus.OVERDUE -> Icons.Rounded.Error
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp)
                ) {
                    Text(
                        text = goal.name,
                        style = MoneyTypography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = goal.description,
                        style = MoneyTypography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = statusIcon,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        // v1.9.0: localized status label (follows the in-app language)
                        text = goalState.status.label(),
                        style = MoneyTypography.labelSmall,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Progress bar
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${formatter.format(goalState.currentAmountRubles)} $currency",
                        style = MoneyTypography.amountMedium,
                        color = statusColor,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = "${formatter.format(goalState.goal.targetAmountRubles)} $currency",
                        style = MoneyTypography.amountSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                }
                LinearProgressIndicator(
                    progress = { goalState.progressPercent },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(12.dp),
                    color = statusColor,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    gapSize = 0.dp
                )
                Text(
                    text = L10n.s.goalDone(String.format("%.1f", goalState.progressPercent * 100)),
                    style = MoneyTypography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Start)
                )
            }

            // Details row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = L10n.s.goalRemaining(formatter.format(goalState.remainingAmountRubles), currency),
                    style = MoneyTypography.labelSmall,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(end = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = L10n.s.goalDeadline(LocalDate.ofEpochDay(goal.deadline).format(dateFormatter)),
                    style = MoneyTypography.labelSmall,
                    maxLines = 1,
                    softWrap = false
                )
            }

            // Recommended monthly
            Text(
                text = L10n.s.goalRecommended(formatter.format(goalState.recommendedMonthlyRubles), currency),
                style = MoneyTypography.labelSmall,
                color = savingsTextColor(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            // Action buttons
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = onAddContribution,
                    modifier = Modifier.weight(1f),
                    shape = FieldShape
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Savings,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(L10n.s.goalContribute, style = MoneyTypography.labelMedium)
                }
                FilledTonalButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f),
                    shape = FieldShape
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(L10n.s.edit, style = MoneyTypography.labelMedium)
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = L10n.s.goalDeleteCd,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

/** "1234.56" / "1234,56" → 123456 kopecks (null when unparseable). */
private fun rublesTextToKopecks(text: String): Long? {
    val normalized = text.replace(',', '.').trim()
    if (normalized.isEmpty()) return null
    return (normalized.toDoubleOrNull()?.let { (it * 100).roundToLong() })
        ?.takeIf { it > 0 }
}

// v1.12.0: M3 DatePicker is still experimental in material3 1.3
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateGoalDialog(
    initial: SavingsGoal? = null,
    onDismiss: () -> Unit,
    onCreate: (SavingsGoal) -> Unit
) {
    val currency = LocalCurrency.current
    val s = L10n.s
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var description by remember { mutableStateOf(initial?.description ?: "") }
    var targetAmount by remember {
        mutableStateOf(initial?.targetAmountKopecks?.let { kopecks ->
            val rubles = kopecks / 100.0
            if (rubles == rubles.toLong().toDouble()) rubles.toLong().toString() else rubles.toString()
        } ?: "")
    }
    // v1.12.0: deadline picked with M3 DatePicker instead of free "yyyy-MM-dd" text
    var deadlineDate by remember {
        mutableStateOf(
            initial?.let { LocalDate.ofEpochDay(it.deadline) } ?: LocalDate.now().plusMonths(1)
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }

    // v1.12.0: the save button used to swallow errors silently (catch{}) —
    // now invalid amounts show a visible error instead of a dead button.
    val targetKopecks = rublesTextToKopecks(targetAmount)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial != null) s.goalEditTitle else s.goalNewTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(s.goalName) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = FieldShape
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(s.goalDescription) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = FieldShape
                )
                OutlinedTextField(
                    value = targetAmount,
                    onValueChange = { newValue ->
                        // digits plus a single decimal separator
                        targetAmount = if (newValue.count { c -> c == '.' || c == ',' } > 1) targetAmount
                        else newValue.filter { c -> c.isDigit() || c == '.' || c == ',' }
                    },
                    label = { Text(s.goalTarget(currency)) },
                    supportingText = if (targetAmount.isNotEmpty() && targetKopecks == null) {
                        { Text(s.invalidAmount, color = MaterialTheme.colorScheme.error) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = FieldShape,
                    isError = targetAmount.isNotEmpty() && targetKopecks == null,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                    )
                )
                OutlinedTextField(
                    value = deadlineDate.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(s.goalDeadlineField) },
                    trailingIcon = {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(
                                imageVector = Icons.Rounded.Event,
                                contentDescription = s.goalDeadlineField,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = FieldShape
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val kopecks = targetKopecks ?: return@Button
                    val edit = initial
                    val goal = if (edit != null) {
                        edit.copy(
                            name = name,
                            description = description,
                            targetAmountKopecks = kopecks,
                            deadline = deadlineDate.toEpochDay()
                        )
                    } else {
                        SavingsGoal(
                            name = name,
                            description = description,
                            targetAmountKopecks = kopecks,
                            deadline = deadlineDate.toEpochDay()
                        )
                    }
                    onCreate(goal)
                },
                enabled = name.isNotBlank() && targetKopecks != null
            ) {
                Text(if (initial != null) s.save else s.create)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(s.cancel)
            }
        }
    )

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = deadlineDate.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            deadlineDate = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC).toLocalDate()
                        }
                        showDatePicker = false
                    }
                ) { Text(s.ok) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(s.cancel)
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun ContributionDialog(
    goalState: SavingsGoalState,
    formatter: DecimalFormat,
    onDismiss: () -> Unit,
    onContribute: (Long) -> Unit
) {
    val currency = LocalCurrency.current
    var amount by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(L10n.s.goalContributionTitle(goalState.goal.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(L10n.s.goalSaved(formatter.format(goalState.currentAmountRubles), currency), style = MoneyTypography.bodyMedium)
                Text(L10n.s.goalRemaining(formatter.format(goalState.remainingAmountRubles), currency), style = MoneyTypography.bodyMedium)
                OutlinedTextField(
                    value = amount,
                    onValueChange = { newValue ->
                        amount = if (newValue.count { c -> c == '.' || c == ',' } > 1) amount
                        else newValue.filter { c -> c.isDigit() || c == '.' || c == ',' }
                    },
                    label = { Text(L10n.s.goalContributionAmount(currency)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = FieldShape,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Number
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val amountKopecks = rublesTextToKopecks(amount) ?: return@Button
                    onContribute(amountKopecks)
                },
                enabled = rublesTextToKopecks(amount) != null
            ) {
                Text(L10n.s.goalContribute)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(L10n.s.cancel)
            }
        }
    )
}
