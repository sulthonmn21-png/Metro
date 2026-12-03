package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CloudRunRecord
import com.example.data.LeaderboardEntry
import com.example.data.MissionEntity
import com.example.data.PlayerProfileEntity
import com.example.data.RunnerCharacter
import com.example.ui.UiState
import com.example.ui.theme.CoinGold
import com.example.ui.theme.DangerRed
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldBoost
import com.example.ui.theme.IndigoElevated
import com.example.ui.theme.IndigoNight
import com.example.ui.theme.IndigoSurface
import com.example.ui.theme.NeonAmber

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissionsScreen(
    profile: PlayerProfileEntity,
    currentUserId: String,
    missionsState: UiState<List<MissionEntity>>,
    personalRunsState: UiState<List<CloudRunRecord>>,
    leaderboardState: UiState<List<LeaderboardEntry>>,
    onClaimMission: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.global_leaderboard_tab),
        stringResource(R.string.missions_tab_label),
        stringResource(R.string.personal_runs_tab)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(IndigoNight)
            .padding(horizontal = 16.dp)
            .widthIn(max = 600.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.missions_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            StatBadge(
                icon = Icons.Rounded.Bolt,
                value = "x${profile.multiplierLevel}",
                tint = ElectricCyan,
                testTag = "missions_multiplier_badge"
            )
        }
        Spacer(modifier = Modifier.height(12.dp))

        PrimaryTabRow(
            selectedTabIndex = selectedTab,
            containerColor = IndigoSurface,
            contentColor = ElectricCyan,
            modifier = Modifier.clip(RoundedCornerShape(16.dp))
        ) {
            tabs.forEachIndexed { index, title ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    text = { Text(title, style = MaterialTheme.typography.labelLarge) },
                    modifier = Modifier.testTag("missions_tab_$index")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (selectedTab) {
            0 -> GlobalLeaderboardTab(leaderboardState = leaderboardState, currentUserId = currentUserId)
            1 -> MissionsListTab(missionsState = missionsState, onClaimMission = onClaimMission)
            else -> PersonalRunsTab(runsState = personalRunsState)
        }
    }
}

@Composable
private fun GlobalLeaderboardTab(
    leaderboardState: UiState<List<LeaderboardEntry>>,
    currentUserId: String
) {
    when (leaderboardState) {
        is UiState.Loading -> CenterStatusBox(isLoading = true, message = "Memuat peringkat online...")
        is UiState.Error -> CenterStatusBox(isLoading = false, message = leaderboardState.message, isError = true)
        is UiState.Success -> {
            val entries = leaderboardState.data
            if (entries.isEmpty()) {
                CenterStatusBox(isLoading = false, message = "Belum ada skor tercatat di papan peringkat global.")
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = null, tint = ElectricCyan)
                            Text(
                                text = "Top 25 Pelari Metro Online",
                                style = MaterialTheme.typography.titleMedium,
                                color = ElectricCyan
                            )
                        }
                    }
                    itemsIndexed(entries, key = { _, item -> item.userId }) { index, entry ->
                        val isMe = entry.userId == currentUserId
                        val char = RunnerCharacter.fromId(entry.characterId)
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isMe) IndigoElevated else IndigoSurface
                            ),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(
                                    if (isMe) Modifier.border(1.5.dp, ElectricCyan, MaterialTheme.shapes.medium)
                                    else Modifier
                                )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(
                                                when (index) {
                                                    0 -> CoinGold
                                                    1 -> Color(0xFFE0E0E0)
                                                    2 -> Color(0xFFFF8A65)
                                                    else -> IndigoNight
                                                }
                                            ),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "#${index + 1}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (index < 3) IndigoNight else Color.White
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = if (isMe) "${entry.playerName} (Kamu)" else entry.playerName,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = if (isMe) ElectricCyan else Color.White
                                        )
                                        Text(
                                            text = "${char.displayName} • Jarak terbaik ${entry.bestDistanceMeters} m",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Text(
                                    text = formatNumber(entry.bestScore.toInt()),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = NeonAmber
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionsListTab(
    missionsState: UiState<List<MissionEntity>>,
    onClaimMission: (String) -> Unit
) {
    when (missionsState) {
        is UiState.Loading -> CenterStatusBox(isLoading = true, message = "Memuat misi...")
        is UiState.Error -> CenterStatusBox(isLoading = false, message = missionsState.message, isError = true)
        is UiState.Success -> {
            val missions = missionsState.data
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                item {
                    Text(
                        text = "Selesaikan misi untuk meraih bonus koin dan menaikkan pengganda skor permanen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                items(missions, key = { it.id }) { mission ->
                    val fraction = (mission.currentProgress.toFloat() / mission.targetValue.coerceAtLeast(1)).coerceIn(0f, 1f)
                    val canClaim = !mission.isClaimed && mission.currentProgress >= mission.targetValue

                    Card(
                        colors = CardDefaults.cardColors(containerColor = IndigoSurface),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(mission.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                    Text(
                                        mission.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                if (mission.isClaimed) {
                                    Surface(color = EmeraldBoost.copy(alpha = 0.2f), shape = RoundedCornerShape(50)) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = EmeraldBoost, modifier = Modifier.size(16.dp))
                                            Text(stringResource(R.string.claimed_label), style = MaterialTheme.typography.labelSmall, color = EmeraldBoost)
                                        }
                                    }
                                } else {
                                    Button(
                                        onClick = { onClaimMission(mission.id) },
                                        enabled = canClaim,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = EmeraldBoost,
                                            contentColor = IndigoNight
                                        ),
                                        modifier = Modifier.testTag("claim_mission_${mission.id}")
                                    ) {
                                        Icon(Icons.Rounded.MonetizationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            if (canClaim) "${stringResource(R.string.claim_reward)} +${mission.rewardCoins}"
                                            else "+${mission.rewardCoins}"
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                LinearProgressIndicator(
                                    progress = { fraction },
                                    color = if (mission.isClaimed || canClaim) EmeraldBoost else ElectricCyan,
                                    trackColor = IndigoElevated,
                                    modifier = Modifier.weight(1f).height(8.dp).clip(CircleShape)
                                )
                                Text(
                                    text = "${mission.currentProgress}/${mission.targetValue}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalRunsTab(runsState: UiState<List<CloudRunRecord>>) {
    when (runsState) {
        is UiState.Loading -> CenterStatusBox(isLoading = true, message = "Memuat riwayat lari...")
        is UiState.Error -> CenterStatusBox(isLoading = false, message = runsState.message, isError = true)
        is UiState.Success -> {
            val topRuns = runsState.data
            if (topRuns.isEmpty()) {
                CenterStatusBox(isLoading = false, message = stringResource(R.string.empty_runs_tip))
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    itemsIndexed(topRuns, key = { _, item -> item.id }) { index, run ->
                        val char = RunnerCharacter.fromId(run.characterId)
                        Card(
                            colors = CardDefaults.cardColors(containerColor = IndigoSurface),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .background(if (index == 0) CoinGold else IndigoElevated),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "#${index + 1}",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (index == 0) IndigoNight else Color.White
                                        )
                                    }
                                    Column {
                                        Text(formatNumber(run.score.toInt()), style = MaterialTheme.typography.titleMedium, color = Color.White)
                                        Text(
                                            "${char.displayName} • ${run.distanceMeters} m",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                StatBadge(
                                    icon = Icons.Rounded.MonetizationOn,
                                    value = "+${run.coinsEarned}",
                                    tint = CoinGold,
                                    testTag = "run_coins_${run.id}"
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CenterStatusBox(
    isLoading: Boolean,
    message: String,
    isError: Boolean = false
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = IndigoSurface),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isLoading) {
                CircularProgressIndicator(color = ElectricCyan)
            } else {
                Icon(
                    imageVector = Icons.Rounded.EmojiEvents,
                    contentDescription = null,
                    tint = if (isError) DangerRed else NeonAmber,
                    modifier = Modifier.size(36.dp)
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) DangerRed else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
