package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.ExportUtils
import com.example.core.FinanceMath
import com.example.data.model.FamilyRole
import com.example.ui.components.DropdownPickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.CoralNegative
import com.example.ui.theme.EmeraldPositive
import com.example.ui.theme.TealSecondary
import com.example.ui.viewmodel.FamilyWorkspaceData

@Composable
fun FamilyScreen(
    workspace: FamilyWorkspaceData,
    currentUserId: String,
    onSwitchFamily: (String) -> Unit,
    onCreateFamily: (name: String, currency: String, limitStr: String) -> Unit,
    onJoinFamily: (code: String) -> Unit,
    onCreateInvite: (FamilyRole) -> Unit,
    onUpdateRole: (targetUid: String, FamilyRole) -> Unit,
    onRemoveMember: (targetUid: String) -> Unit
) {
    val isAdmin = workspace.myRole.isAdminOrOwner()
    val clipboard = LocalClipboardManager.current
    var showCreateDialog by remember { mutableStateOf(false) }
    var showJoinDialog by remember { mutableStateOf(false) }
    var inviteRole by remember { mutableStateOf(FamilyRole.MEMBER) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Active Household Workspace")
                    if (workspace.families.size > 1) {
                        DropdownPickerField(
                            label = "Switch Family",
                            selected = workspace.activeFamily?.name ?: "",
                            options = workspace.families.map { it.name },
                            onSelected = { name ->
                                workspace.families.firstOrNull { it.name == name }?.let { onSwitchFamily(it.id) }
                            }
                        )
                    } else {
                        Text(
                            text = workspace.activeFamily?.name ?: "Household",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = "Your role: ${workspace.myRole.label} · Base Currency: ${workspace.activeFamily?.baseCurrency ?: "INR"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Add, null)
                            Text(" New Family")
                        }
                        OutlinedButton(
                            onClick = { showJoinDialog = true },
                            modifier = Modifier.weight(1f).minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Default.Group, null)
                            Text(" Join Code")
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SectionHeader(title = "Invite Family Members")
                        DropdownPickerField(
                            label = "Role for New Invite",
                            selected = inviteRole.label,
                            options = listOf(FamilyRole.ADMIN.label, FamilyRole.MEMBER.label, FamilyRole.READ_ONLY.label),
                            onSelected = { label ->
                                inviteRole = FamilyRole.entries.firstOrNull { it.label == label } ?: FamilyRole.MEMBER
                            }
                        )
                        Button(
                            onClick = { onCreateInvite(inviteRole) },
                            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("generate_invite_button")
                        ) {
                            Icon(Icons.Default.PersonAdd, null)
                            Text(" Generate Invitation Code")
                        }

                        if (workspace.invitations.isNotEmpty()) {
                            Text("Active Invitation Codes:", style = MaterialTheme.typography.labelLarge)
                            workspace.invitations.take(5).forEach { inv ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(inv.id, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = TealSecondary)
                                        Text("Role: ${FamilyRole.fromRaw(inv.assignedRole).label}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(
                                        onClick = { clipboard.setText(AnnotatedString(inv.id)) },
                                        modifier = Modifier.minimumInteractiveComponentSize()
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copy invite code")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item { SectionHeader(title = "Family Members (${workspace.members.size})") }

        items(workspace.members, key = { it.id }) { member ->
            val role = member.roleEnum()
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                member.displayName + if (member.userId == currentUserId) " (You)" else "",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(member.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                role.label,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    if (isAdmin && member.userId != currentUserId && role != FamilyRole.OWNER) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DropdownPickerField(
                                label = "Change Role",
                                selected = role.label,
                                options = listOf(FamilyRole.ADMIN.label, FamilyRole.MEMBER.label, FamilyRole.READ_ONLY.label),
                                onSelected = { label ->
                                    val newRole = FamilyRole.entries.firstOrNull { it.label == label } ?: FamilyRole.MEMBER
                                    onUpdateRole(member.userId, newRole)
                                },
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onRemoveMember(member.userId) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Remove member", tint = CoralNegative)
                            }
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(48.dp)) }
    }

    if (showCreateDialog) {
        var name by remember { mutableStateOf("") }
        var currency by remember { mutableStateOf("INR") }
        var limit by remember { mutableStateOf("100000") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text("Create New Family") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Family Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    DropdownPickerField("Base Currency", currency, FinanceMath.SUPPORTED_CURRENCIES, { currency = it })
                    OutlinedTextField(value = limit, onValueChange = { limit = it }, label = { Text("Monthly Budget Limit") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCreateFamily(name, currency, limit)
                        showCreateDialog = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }

    if (showJoinDialog) {
        var code by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showJoinDialog = false },
            title = { Text("Join Family Workspace") },
            text = {
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it.uppercase() },
                    label = { Text("Invitation Code") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onJoinFamily(code)
                        showJoinDialog = false
                    },
                    enabled = code.trim().length >= 4
                ) { Text("Join") }
            },
            dismissButton = { TextButton(onClick = { showJoinDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun NotificationsScreen(
    workspace: FamilyWorkspaceData,
    onMarkRead: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (workspace.notifications.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Default.Notifications,
                    title = "All caught up",
                    description = "Bill due alerts, EMI reminders, 80%/100% budget thresholds, and savings goal milestones appear here."
                )
            }
        } else {
            items(workspace.notifications, key = { it.id }) { notif ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (notif.readFlag) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.surface
                    )
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(notif.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(notif.message, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "${notif.type} · ${notif.createdAt?.toDate()?.time?.let(FinanceMath::formatTimestamp) ?: "Recent"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!notif.readFlag) {
                            IconButton(
                                onClick = { onMarkRead(notif.id) },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(Icons.Default.MarkEmailRead, contentDescription = "Mark read", tint = EmeraldPositive)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(
    workspace: FamilyWorkspaceData,
    buildCsv: () -> String,
    onSaveSettings: (
        displayName: String,
        preferredCurrency: String,
        themeMode: String,
        notificationsEnabled: Boolean,
        billRemindersEnabled: Boolean,
        budgetAlertsEnabled: Boolean,
        familyName: String?,
        familyLimitStr: String?
    ) -> Unit,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val prof = workspace.profile
    val fam = workspace.activeFamily
    var displayName by remember(prof.displayName) { mutableStateOf(prof.displayName) }
    var currency by remember(prof.preferredCurrency) { mutableStateOf(fam?.baseCurrency ?: prof.preferredCurrency) }
    var themeMode by remember(prof.themeMode) { mutableStateOf(prof.themeMode) }
    var notifEnabled by remember(prof.notificationsEnabled) { mutableStateOf(prof.notificationsEnabled) }
    var billReminders by remember(prof.billRemindersEnabled) { mutableStateOf(prof.billRemindersEnabled) }
    var budgetAlerts by remember(prof.budgetAlertsEnabled) { mutableStateOf(prof.budgetAlertsEnabled) }
    var famName by remember(fam?.name) { mutableStateOf(fam?.name ?: "") }
    var famLimit by remember(fam?.monthlyBudgetLimitMinor) {
        mutableStateOf(
            if ((fam?.monthlyBudgetLimitMinor ?: 0L) > 0L) {
                ((fam?.monthlyBudgetLimitMinor ?: 0L) / FinanceMath.minorDivisor(currency)).toString()
            } else "0"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeader(title = "Profile & Preferences")
                OutlinedTextField(
                    value = displayName,
                    onValueChange = { displayName = it },
                    label = { Text("Display Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Account Email: ${prof.email}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DropdownPickerField("Preferred Currency", currency, FinanceMath.SUPPORTED_CURRENCIES, { currency = it })
                DropdownPickerField("App Theme", themeMode, listOf("SYSTEM", "LIGHT", "DARK"), { themeMode = it }, testTag = "theme_mode_picker")
            }
        }

        if (fam != null && workspace.myRole.isAdminOrOwner()) {
            Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SectionHeader(title = "Household Settings")
                    OutlinedTextField(value = famName, onValueChange = { famName = it }, label = { Text("Family Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = famLimit,
                        onValueChange = { famLimit = it },
                        label = { Text("Monthly Household Budget ($currency)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionHeader(title = "Alerts & Reminders")
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("All In-App Notifications", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = notifEnabled, onCheckedChange = { notifEnabled = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Bill Due Reminders", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = billReminders, onCheckedChange = { billReminders = it })
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Budget 80% / 100% Threshold Alerts", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = budgetAlerts, onCheckedChange = { budgetAlerts = it })
                }
            }
        }

        Button(
            onClick = {
                onSaveSettings(
                    displayName, currency, themeMode, notifEnabled, billReminders, budgetAlerts,
                    famName.ifBlank { null }, famLimit
                )
            },
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("save_settings_button")
        ) {
            Text("Save Preferences")
        }

        OutlinedButton(
            onClick = {
                val csv = buildCsv()
                if (csv.isNotBlank()) {
                    ExportUtils.shareCsvReport(context, "SmartHome_Finance_Backup", csv)
                }
            },
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize()
        ) {
            Icon(Icons.Default.Download, null)
            Text(" Export Full Financial CSV")
        }

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Security, contentDescription = null, tint = TealSecondary)
                Text(
                    "Secured via Firebase Google Sign-In, App Check, and Zero-Trust Firestore family RBAC rules. Credit cards store last 4 digits only.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        OutlinedButton(
            onClick = onSignOut,
            colors = ButtonDefaults.outlinedButtonColors(contentColor = CoralNegative),
            modifier = Modifier.fillMaxWidth().minimumInteractiveComponentSize().testTag("sign_out_button")
        ) {
            Icon(Icons.AutoMirrored.Filled.Logout, null)
            Text(" Sign Out")
        }

        Spacer(Modifier.height(36.dp))
    }
}
