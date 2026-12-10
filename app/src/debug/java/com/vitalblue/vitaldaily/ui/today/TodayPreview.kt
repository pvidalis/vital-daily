package com.vitalblue.vitaldaily.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.vitalblue.vitaldaily.ui.theme.VitalDailyTheme

private data class SamplePreparation(val name: String, val lastTaken: String)

@Composable
private fun TodayPreviewContent(dark: Boolean, hasIntakes: Boolean) {
    val preparations = listOf(
        SamplePreparation("Σκεύασμα Α", if (hasIntakes) "Σήμερα, 08:15" else "Χθες, 08:15"),
        SamplePreparation("Σκεύασμα Β", "Δευτέρα, 19:30"),
        SamplePreparation("Σκεύασμα Γ", "Δεν έχει καταγραφεί"),
    )
    VitalDailyTheme(darkTheme = dark, dynamicColor = false) {
        Scaffold(
            bottomBar = {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                    Column {
                        HorizontalDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                        ) {
                            Text("Σήμερα", color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.SemiBold)
                            Text("Σκευάσματα")
                            Text("Ιστορικό")
                        }
                    }
                }
            },
        ) { padding ->
            Column(
                modifier = Modifier.fillMaxSize().padding(padding)
                    .verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Σήμερα", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        "Πέμπτη, 10 Δεκεμβρίου",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Σημερινές καταγραφές", style = MaterialTheme.typography.titleMedium)
                    Card(colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    )) {
                        if (hasIntakes) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column {
                                    Text("Σκεύασμα Α", style = MaterialTheme.typography.titleSmall)
                                    Text("1 ταμπλέτα", style = MaterialTheme.typography.bodyMedium)
                                }
                                Text("08:15", style = MaterialTheme.typography.titleMedium)
                            }
                        } else {
                            Text(
                                "Δεν έχεις καταγράψει λήψεις σήμερα.",
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Τελευταίες λήψεις", style = MaterialTheme.typography.titleMedium)
                    preparations.forEach { preparation ->
                        Card(colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        )) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        preparation.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(preparation.lastTaken, style = MaterialTheme.typography.titleSmall)
                                }
                                FilledTonalButton(onClick = {}) { Text("Το πήρα") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview(name = "Φωτεινό", group = "Με καταγραφή", widthDp = 390, heightDp = 680, locale = "el")
@Composable
private fun TodayLightPreview() = TodayPreviewContent(dark = false, hasIntakes = true)

@Preview(name = "Σκούρο", group = "Με καταγραφή", widthDp = 390, heightDp = 680, locale = "el")
@Composable
private fun TodayDarkPreview() = TodayPreviewContent(dark = true, hasIntakes = true)

@Preview(name = "Φωτεινό", group = "Χωρίς καταγραφή", widthDp = 390, heightDp = 680, locale = "el")
@Composable
private fun TodayEmptyLightPreview() = TodayPreviewContent(dark = false, hasIntakes = false)

@Preview(name = "Σκούρο", group = "Χωρίς καταγραφή", widthDp = 390, heightDp = 680, locale = "el")
@Composable
private fun TodayEmptyDarkPreview() = TodayPreviewContent(dark = true, hasIntakes = false)
