package com.example.ui.onboarding

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.core.localization.AppLanguage
import com.example.core.localization.appString
import com.example.ui.components.NoolCard
import com.example.ui.theme.LocalNoolColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingScreen(
    currentLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onComplete: (AppLanguage, String, String) -> Unit
) {
    var step by rememberSaveable { mutableIntStateOf(0) }
    var tailorName by rememberSaveable { mutableStateOf("") }
    var selectedDays by rememberSaveable { mutableStateOf("1,2,3,4,5,6") }

    val dayLabels = if (currentLanguage == AppLanguage.MALAYALAM) {
        listOf(1 to "തിങ്കൾ", 2 to "ചൊവ്വ", 3 to "ബുധൻ", 4 to "വ്യാഴം", 5 to "വെള്ളി", 6 to "ശനി", 7 to "ഞായർ")
    } else {
        listOf(1 to "Mon", 2 to "Tue", 3 to "Wed", 4 to "Thu", 5 to "Fri", 6 to "Sat", 7 to "Sun")
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        LocalNoolColors.current.sageTint.copy(alpha = 0.6f),
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(16.dp))

            // Brand spool emblem
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Checkroom,
                    contentDescription = appString(R.string.app_name),
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(44.dp)
                )
            }

            Spacer(Modifier.height(18.dp))

            Text(
                text = if (step == 0) appString(R.string.onboarding_welcome_title)
                else appString(R.string.onboarding_setup_title),
                style = MaterialTheme.typography.headlineLarge,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = appString(R.string.app_tagline),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = if (step == 0) appString(R.string.onboarding_welcome_subtitle)
                else appString(R.string.onboarding_setup_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(Modifier.height(28.dp))

            if (step == 0) {
                NoolCard {
                    Text(
                        text = appString(R.string.onboarding_choose_language),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Spacer(Modifier.height(14.dp))

                    LanguageChoiceRow(
                        title = "മലയാളം",
                        subtitle = "Malayalam (Default)",
                        selected = currentLanguage == AppLanguage.MALAYALAM,
                        testTag = "lang_choice_ml",
                        onClick = { onLanguageSelected(AppLanguage.MALAYALAM) }
                    )
                    Spacer(Modifier.height(12.dp))
                    LanguageChoiceRow(
                        title = "English",
                        subtitle = "ഇംഗ്ലീഷ്",
                        selected = currentLanguage == AppLanguage.ENGLISH,
                        testTag = "lang_choice_en",
                        onClick = { onLanguageSelected(AppLanguage.ENGLISH) }
                    )
                }

                Spacer(Modifier.height(28.dp))

                Button(
                    onClick = { step = 1 },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 54.dp)
                        .testTag("onboarding_continue_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = appString(R.string.onboarding_continue),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(Modifier.height(8.dp))

                TextButton(
                    onClick = { onComplete(currentLanguage, "", "1,2,3,4,5,6") },
                    modifier = Modifier
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("onboarding_skip_all_button")
                ) {
                    Text(appString(R.string.onboarding_skip))
                }
            } else {
                NoolCard {
                    OutlinedTextField(
                        value = tailorName,
                        onValueChange = { tailorName = it },
                        label = { Text(appString(R.string.onboarding_tailor_name_label)) },
                        placeholder = { Text(appString(R.string.onboarding_tailor_name_hint)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("onboarding_tailor_name_input")
                    )

                    Spacer(Modifier.height(18.dp))

                    Text(
                        text = appString(R.string.onboarding_working_days_label),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(Modifier.height(8.dp))

                    val currentDaySet = selectedDays.split(",").mapNotNull { it.toIntOrNull() }.toSet()
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        dayLabels.forEach { (dayNum, label) ->
                            val isSelected = dayNum in currentDaySet
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    val updated = if (isSelected) currentDaySet - dayNum else currentDaySet + dayNum
                                    if (updated.isNotEmpty()) {
                                        selectedDays = updated.sorted().joinToString(",")
                                    }
                                },
                                label = { Text(label) }
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = appString(R.string.onboarding_currency_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(24.dp))

                Button(
                    onClick = { onComplete(currentLanguage, tailorName, selectedDays) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 54.dp)
                        .testTag("onboarding_finish_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(
                        text = appString(R.string.onboarding_finish),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                Spacer(Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { onComplete(currentLanguage, "", "1,2,3,4,5,6") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("onboarding_skip_setup_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Text(appString(R.string.onboarding_skip))
                }
            }
        }
    }
}

@Composable
private fun LanguageChoiceRow(
    title: String,
    subtitle: String,
    selected: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 64.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Check,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun AppLockGateScreen(
    onRequestUnlock: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        NoolCard(modifier = Modifier.widthIn(max = 420.dp)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = appString(R.string.app_lock_screen_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onRequestUnlock,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .testTag("unlock_nool_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                ) {
                    Text(appString(R.string.app_lock_unlock_button))
                }
            }
        }
    }
}
