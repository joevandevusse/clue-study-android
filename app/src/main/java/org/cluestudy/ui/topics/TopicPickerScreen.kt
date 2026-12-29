package org.cluestudy.ui.topics

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.cluestudy.model.PackInfo
import org.cluestudy.model.SEASON_OPTIONS
import org.cluestudy.model.SeasonOption
import org.cluestudy.model.TopicOption
import org.cluestudy.ui.sync.SyncBar
import org.cluestudy.ui.sync.SyncViewModel
import org.cluestudy.ui.theme.Gold
import org.cluestudy.ui.theme.JeopardyBlue
import org.cluestudy.ui.theme.TextDim
import java.text.NumberFormat

@Composable
fun TopicPickerScreen(
    vm: TopicPickerViewModel,
    sync: SyncViewModel,
    onSettings: () -> Unit,
    onStart: (TopicOption, SeasonOption) -> Unit,
) {
    val s by vm.state.collectAsStateWithLifecycle()
    val fmt = NumberFormat.getIntegerInstance()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!s.loading && s.error == null) {
                StartBar(s.matching, s.pack?.temporary == true, fmt) { onStart(s.topic, s.season) }
            }
        },
    ) { padding ->
        when {
            s.loading -> Box(Modifier.fillMaxSize().padding(padding), Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Opening clue pack…", color = TextDim)
                }
            }

            s.error != null -> Column(Modifier.fillMaxSize().padding(padding).padding(24.dp)) {
                Text("Couldn't open the clue pack", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(8.dp))
                Text(s.error!!, color = TextDim)
            }

            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    top = padding.calculateTopPadding() + 24.dp,
                    bottom = padding.calculateBottomPadding() + 16.dp,
                ),
            ) {
                item {
                    Column(Modifier.padding(horizontal = 20.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Clue Study",
                                color = Gold,
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Black,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onSettings) { Text("Settings") }
                        }
                        Text("Pick a topic and how far back to go.", color = TextDim)
                        s.pack?.let { PackBanner(it, fmt) }
                        if (s.pack?.temporary == false) {
                            SyncBar(sync, onSettings, Modifier.padding(top = 20.dp))
                        }
                    }
                }

                item { SectionLabel("Seasons") }
                item {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(SEASON_OPTIONS) { season ->
                            FilterChip(
                                selected = season == s.season,
                                onClick = { vm.selectSeason(season) },
                                label = { Text(season.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Gold,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                            )
                        }
                    }
                }

                item { SectionLabel("Topic") }
                items(s.topics, key = { it.label }) { option ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .selectable(
                                selected = option == s.topic,
                                role = Role.RadioButton,
                                onClick = { vm.selectTopic(option) },
                            )
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = option == s.topic, onClick = null)
                        Spacer(Modifier.padding(start = 8.dp))
                        Text(option.label, fontSize = 17.sp)
                    }
                }
                if (s.topics.size == 1) {
                    item {
                        Text(
                            "Topics appear once the real clue pack is in.",
                            color = TextDim,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PackBanner(pack: PackInfo, fmt: NumberFormat) {
    if (!pack.temporary) return
    Surface(
        color = JeopardyBlue,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, Gold.copy(alpha = 0.5f)),
        modifier = Modifier.padding(top = 16.dp).fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp)) {
            Text("Temporary clue pack", color = Gold, fontWeight = FontWeight.Bold)
            Text(
                "${fmt.format(pack.rowCount)} clues, no topics. Practice only: " +
                    "results aren't recorded until the real pack is in.",
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        color = TextDim,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 8.dp),
    )
}

@Composable
private fun StartBar(matching: Int?, temporary: Boolean, fmt: NumberFormat, onStart: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.navigationBarsPadding()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (matching == null) "Counting…" else "${fmt.format(matching)} clues",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                    )
                    Text(
                        if (temporary) "Practice only" else "Turn on Tracking to save results",
                        color = TextDim,
                        fontSize = 13.sp,
                    )
                }
                Button(onClick = onStart, enabled = (matching ?: 0) > 0) { Text("Start studying") }
            }
        }
    }
}
