package com.zenguard.counter

import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun RewardsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).rewardDao() }
    val slotDao = remember { AppDatabase.get(context).slotStateDao() }
    val vibrator = context.getSystemService(Vibrator::class.java)
    val scope = rememberCoroutineScope()
    val rewards by dao.observeAll().collectAsState(initial = emptyList())
    val slot by slotDao.observe().collectAsState(initial = null)
    val spinReady = (slot?.tokens ?: 0) > 0
    var spinning by remember { mutableStateOf(false) }
    var shown by rememberSaveable { mutableStateOf("") }
    var newName by remember { mutableStateOf("") }
    var tier by remember { mutableStateOf(0) }
    val tierNames = listOf("Small", "Medium", "Jackpot")

    Column(modifier = modifier.fillMaxSize().padding(16.dp)) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Text("Rewards", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(8.dp))

        // Spin area (tokens are never shown as a number)
        Text(
            if (spinReady) "A spin is ready!" else "No spin yet. Complete a mala to earn one.",
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(modifier = Modifier.height(8.dp))
        Button(
            enabled = spinReady && !spinning,
            onClick = {
                scope.launch {
                    if (rewards.isEmpty()) {
                        shown = "Add a few rewards below first."
                        return@launch
                    }
                    spinning = true

                    // Reel animation: names flick past for about 1.5 seconds
                    val names = rewards.map { it.name }
                    val end = System.currentTimeMillis() + 1500
                    while (System.currentTimeMillis() < end) {
                        shown = names.random()
                        delay(90)
                    }

                    // Decide the result, then spend the token and save the dry count together
                    val dry = slotDao.get()?.dryCount ?: 0
                    val wonTier = RewardOdds.pick(dry)
                    val reward = if (wonTier >= 0) rewardForTier(rewards, wonTier) else null
                    val spent = slotDao.applySpin(if (reward != null) 0 else dry + 1)

                    if (spent == 0) {
                        shown = "No spin available."
                    } else if (reward == null) {
                        shown = "Nothing this time. Every mala counts toward the next spin."
                    } else {
                        shown = "You got: ${reward.name}"
                        val effect = if (reward.tier == 2)
                            VibrationEffect.createWaveform(longArrayOf(0, 300, 100, 300, 100, 600), -1)
                        else
                            VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE)
                        vibrator?.vibrate(effect)
                    }
                    spinning = false
                }
            }
        ) { Text(if (spinning) "Spinning..." else "Spin") }

        if (shown.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(shown, style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(modifier = Modifier.height(16.dp))

        OutlinedTextField(
            value = newName,
            onValueChange = { newName = it },
            label = { Text("New reward") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            tierNames.forEachIndexed { i, label ->
                FilterChip(
                    selected = tier == i,
                    onClick = { tier = i },
                    label = { Text(label) }
                )
            }
        }
        Button(onClick = {
            if (newName.isNotBlank()) {
                val name = newName.trim()
                val t = tier
                scope.launch { dao.add(Reward(name = name, tier = t)) }
                newName = ""
            }
        }) { Text("Add reward") }

        LazyColumn {
            tierNames.forEachIndexed { i, label ->
                val inTier = rewards.filter { it.tier == i }
                item {
                    Text(
                        label,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
                    )
                }
                if (inTier.isEmpty()) item { Text("None yet") }
                items(inTier, key = { it.id }) { r ->
                    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(start = 16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(r.name, modifier = Modifier.weight(1f))
                            IconButton(onClick = { scope.launch { dao.delete(r.id) } }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            }
        }
    }
}