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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Skateboarding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.ExperimentalMaterial3Api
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
import com.example.data.HoverboardStyle
import com.example.data.PlayerProfileEntity
import com.example.data.PowerUpKind
import com.example.data.RunnerCharacter
import com.example.ui.theme.CoinGold
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldBoost
import com.example.ui.theme.IndigoElevated
import com.example.ui.theme.IndigoNight
import com.example.ui.theme.IndigoSurface
import com.example.ui.theme.SunsetOrange

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShopScreen(
    profile: PlayerProfileEntity,
    onSelectOrBuyCharacter: (RunnerCharacter) -> Unit,
    onSelectOrBuyBoard: (HoverboardStyle) -> Unit,
    onBuyHoverboardCharge: () -> Unit,
    onUpgradePowerUp: (PowerUpKind) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        stringResource(R.string.tab_characters),
        stringResource(R.string.tab_boards),
        stringResource(R.string.tab_upgrades)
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
                text = stringResource(R.string.shop_title),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White
            )
            StatBadge(
                icon = Icons.Rounded.MonetizationOn,
                value = formatNumber(profile.coins),
                tint = CoinGold,
                testTag = "shop_coins_badge"
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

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
                    text = {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    modifier = Modifier.testTag("shop_tab_$index")
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        when (selectedTab) {
            0 -> {
                val owned = profile.ownedCharacters
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(RunnerCharacter.entries) { character ->
                        val isOwned = character.id in owned
                        val isEquipped = profile.selectedCharacterId == character.id
                        CharacterShopCard(
                            character = character,
                            isOwned = isOwned,
                            isEquipped = isEquipped,
                            canAfford = profile.coins >= character.price,
                            onAction = { onSelectOrBuyCharacter(character) }
                        )
                    }
                }
            }
            1 -> {
                val owned = profile.ownedBoards
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = IndigoElevated),
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Stok Hoverboard: ${profile.hoverboardCount}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Ketuk 2x saat berlari untuk menahan 1 tabrakan",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Button(
                                    onClick = onBuyHoverboardCharge,
                                    enabled = profile.coins >= 75,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = ElectricCyan,
                                        contentColor = IndigoNight
                                    ),
                                    modifier = Modifier.testTag("buy_hoverboard_charge_button")
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("75")
                                }
                            }
                        }
                    }
                    items(HoverboardStyle.entries) { board ->
                        val isOwned = board.id in owned
                        val isEquipped = profile.selectedBoardId == board.id
                        BoardShopCard(
                            board = board,
                            isOwned = isOwned,
                            isEquipped = isEquipped,
                            canAfford = profile.coins >= board.price,
                            onAction = { onSelectOrBuyBoard(board) }
                        )
                    }
                }
            }
            else -> {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(PowerUpKind.entries) { kind ->
                        val level = when (kind) {
                            PowerUpKind.MAGNET -> profile.magnetLevel
                            PowerUpKind.JETPACK -> profile.jetpackLevel
                            PowerUpKind.SNEAKERS -> profile.sneakersLevel
                            PowerUpKind.DOUBLE_SCORE -> profile.doubleScoreLevel
                        }
                        PowerUpUpgradeCard(
                            kind = kind,
                            level = level,
                            coins = profile.coins,
                            onUpgrade = { onUpgradePowerUp(kind) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CharacterShopCard(
    character: RunnerCharacter,
    isOwned: Boolean,
    isEquipped: Boolean,
    canAfford: Boolean,
    onAction: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = IndigoSurface),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isEquipped) {
                    Modifier.border(1.5.dp, ElectricCyan, MaterialTheme.shapes.medium)
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(CircleShape)
                    .background(character.jacketColor)
                    .border(3.dp, character.accentColor, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.DirectionsRun,
                    contentDescription = character.displayName,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(character.displayName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    character.tagline,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onAction,
                enabled = isOwned && !isEquipped || (!isOwned && canAfford),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        isEquipped -> EmeraldBoost.copy(alpha = 0.25f)
                        isOwned -> ElectricCyan
                        else -> SunsetOrange
                    },
                    contentColor = if (isEquipped) EmeraldBoost else IndigoNight
                ),
                modifier = Modifier.testTag("character_action_${character.id}")
            ) {
                if (isEquipped) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.equipped_label))
                } else if (isOwned) {
                    Text(stringResource(R.string.use_label))
                } else {
                    Text("${character.price} Koin", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun BoardShopCard(
    board: HoverboardStyle,
    isOwned: Boolean,
    isEquipped: Boolean,
    canAfford: Boolean,
    onAction: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = IndigoSurface),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (isEquipped) {
                    Modifier.border(1.5.dp, ElectricCyan, MaterialTheme.shapes.medium)
                } else {
                    Modifier
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(board.deckColor)
                    .border(2.5.dp, board.trimColor, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Skateboarding,
                    contentDescription = board.displayName,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(board.displayName, style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text(
                    board.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = onAction,
                enabled = isOwned && !isEquipped || (!isOwned && canAfford),
                colors = ButtonDefaults.buttonColors(
                    containerColor = when {
                        isEquipped -> EmeraldBoost.copy(alpha = 0.25f)
                        isOwned -> ElectricCyan
                        else -> SunsetOrange
                    },
                    contentColor = if (isEquipped) EmeraldBoost else IndigoNight
                ),
                modifier = Modifier.testTag("board_action_${board.id}")
            ) {
                if (isEquipped) {
                    Text(stringResource(R.string.equipped_label))
                } else if (isOwned) {
                    Text(stringResource(R.string.use_label))
                } else {
                    Text("${board.price} Koin", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun PowerUpUpgradeCard(
    kind: PowerUpKind,
    level: Int,
    coins: Int,
    onUpgrade: () -> Unit
) {
    val cost = kind.upgradeCost(level)
    val isMax = level >= 5 || cost <= 0
    val icon = when (kind) {
        PowerUpKind.MAGNET -> Icons.Rounded.MonetizationOn
        PowerUpKind.JETPACK -> Icons.Rounded.RocketLaunch
        PowerUpKind.SNEAKERS -> Icons.Rounded.DirectionsRun
        PowerUpKind.DOUBLE_SCORE -> Icons.Rounded.Bolt
    }

    Card(
        colors = CardDefaults.cardColors(containerColor = IndigoSurface),
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(kind.accentColor.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(imageVector = icon, contentDescription = kind.title, tint = kind.accentColor)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${kind.title} • Lv.$level/5",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                    Text(
                        text = "${kind.description} (${String.format("%.1f", kind.durationSeconds(level))}d)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Button(
                    onClick = onUpgrade,
                    enabled = !isMax && coins >= cost,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = kind.accentColor,
                        contentColor = IndigoNight
                    ),
                    modifier = Modifier.testTag("upgrade_${kind.name.lowercase()}")
                ) {
                    Text(if (isMax) "MAX" else "$cost Koin")
                }
            }
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(5) { idx ->
                    Surface(
                        color = if (idx < level) kind.accentColor else IndigoElevated,
                        shape = RoundedCornerShape(4.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(6.dp)
                    ) {}
                }
            }
        }
    }
}
