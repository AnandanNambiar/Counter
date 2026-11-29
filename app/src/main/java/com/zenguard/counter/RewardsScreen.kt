package com.zenguard.counter

import android.content.Context
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.random.Random

// ---------- Wheel data ----------

/** tier: 0 small, 1 medium, 2 jackpot, -1 = "try again" (no win) */
data class WheelSlice(val label: String, val tier: Int, val rewardId: Int?)

/**
 * Builds the slices for the wheel: up to 12 rewards (mixed across tiers) plus a few grey
 * "Try again" slices. If a winner is given and is not already on the wheel, it replaces a
 * slice of the same tier, so the wheel can always land on the real result.
 * Slice sizes are for looks only; they are not the odds.
 */
fun buildWheel(rewards: List<Reward>, winner: Reward?): List<WheelSlice> {
    val cap = 12
    val lists = (0..2).map { t -> rewards.filter { it.tier == t }.toMutableList() }
    val picked = mutableListOf<Reward>()
    while (picked.size < cap && lists.any { it.isNotEmpty() }) {
        for (l in lists) {
            if (l.isNotEmpty() && picked.size < cap) picked += l.removeAt(0)
        }
    }
    if (picked.isEmpty()) return List(4) { WheelSlice("?", -1, null) }

    if (winner != null && picked.none { it.id == winner.id }) {
        val idx = picked.indexOfLast { it.tier == winner.tier }
        if (idx >= 0) picked[idx] = winner else picked[picked.lastIndex] = winner
    }

    val missCount = maxOf(1, picked.size / 3)
    val gap = maxOf(1, picked.size / missCount)
    var missesLeft = missCount
    val out = mutableListOf<WheelSlice>()
    picked.forEachIndexed { i, r ->
        out += WheelSlice(r.name, r.tier, r.id)
        if (missesLeft > 0 && (i + 1) % gap == 0) {
            out += WheelSlice("Try again", -1, null)
            missesLeft--
        }
    }
    while (missesLeft > 0) {
        out += WheelSlice("Try again", -1, null)
        missesLeft--
    }
    return out
}

fun sliceColor(tier: Int): Color = when (tier) {
    0 -> Color(0xFF43A047)   // small: green
    1 -> Color(0xFF1E88E5)   // medium: blue
    2 -> Color(0xFFFFC107)   // jackpot: gold
    else -> Color(0xFF757575) // try again: grey
}

fun sliceTextColor(tier: Int): Color = if (tier == 2) Color(0xFF3E2723) else Color.White

// ---------- The wheel ----------

@Composable
fun SpinWheel(
    slices: List<WheelSlice>,
    rotation: () -> Float,
    lightsOn: Boolean,
    canSpin: Boolean,
    spinning: Boolean,
    onSpin: () -> Unit
) {
    val textMeasurer = rememberTextMeasurer(cacheSize = 32)
    val density = LocalDensity.current
    val wheelSize = 300.dp
    val outerPx = with(density) { (wheelSize / 2 - 6.dp).toPx() }
    val bodyPx = outerPx - with(density) { 14.dp.toPx() }
    val fontSize = if (slices.size > 12) 10.sp else 12.sp
    val maxTextWidth = (bodyPx * 0.60f).toInt()
    val layouts = remember(slices, maxTextWidth, fontSize) {
        slices.map {
            textMeasurer.measure(
                text = AnnotatedString(it.label),
                style = TextStyle(fontSize = fontSize, fontWeight = FontWeight.Bold),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                constraints = Constraints(maxWidth = maxTextWidth)
            )
        }
    }

    Box(modifier = Modifier.size(wheelSize), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = center
            val n = slices.size
            val sweep = 360f / n
            val rot = rotation()

            // Rim
            drawCircle(Color(0xFF4E342E), radius = outerPx, center = c)
            drawCircle(
                Color(0xFFFFB300), radius = outerPx, center = c,
                style = Stroke(width = 3.dp.toPx())
            )

            // Rim lights
            val lightCount = 24
            val lightRadius = outerPx - 7.dp.toPx()
            for (j in 0 until lightCount) {
                val a = Math.toRadians(j * 360.0 / lightCount - 90.0)
                val lit = (j % 2 == 0) == lightsOn
                drawCircle(
                    if (lit) Color(0xFFFFEB3B) else Color(0xFF8D6E63),
                    radius = 3.5.dp.toPx(),
                    center = Offset(
                        c.x + (lightRadius * cos(a)).toFloat(),
                        c.y + (lightRadius * sin(a)).toFloat()
                    )
                )
            }

            // Slices
            val topLeft = Offset(c.x - bodyPx, c.y - bodyPx)
            val arcSize = Size(bodyPx * 2, bodyPx * 2)
            for (i in 0 until n) {
                val start = -90f + i * sweep + rot - sweep / 2f
                drawArc(
                    color = sliceColor(slices[i].tier),
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = true,
                    topLeft = topLeft,
                    size = arcSize
                )
                drawArc(
                    color = Color.White.copy(alpha = 0.85f),
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = true,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = 1.5.dp.toPx())
                )
            }

            // Labels (written along each slice, from the hub outwards)
            for (i in 0 until n) {
                val mid = i * sweep + rot
                val layout = layouts[i]
                rotate(degrees = mid - 90f, pivot = c) {
                    drawText(
                        textLayoutResult = layout,
                        color = sliceTextColor(slices[i].tier),
                        topLeft = Offset(c.x + bodyPx * 0.36f, c.y - layout.size.height / 2f)
                    )
                }
            }

            // Hub
            drawCircle(Color(0xFF4E342E), radius = 44.dp.toPx(), center = c)
            drawCircle(
                Color(0xFFFFB300), radius = 44.dp.toPx(), center = c,
                style = Stroke(width = 3.dp.toPx())
            )

            // Pointer at the top
            val pointer = Path().apply {
                moveTo(c.x - 14.dp.toPx(), 0f)
                lineTo(c.x + 14.dp.toPx(), 0f)
                lineTo(c.x, 32.dp.toPx())
                close()
            }
            drawPath(pointer, Color(0xFFE53935))
            drawPath(pointer, Color.White, style = Stroke(width = 2.dp.toPx()))
        }

        Button(
            onClick = onSpin,
            enabled = canSpin,
            shape = CircleShape,
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier.size(70.dp)
        ) {
            Text(if (spinning) "..." else "SPIN", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
    }
}

// ---------- The page ----------

@Composable
fun RewardsScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val dao = remember { AppDatabase.get(context).rewardDao() }
    val slotDao = remember { AppDatabase.get(context).slotStateDao() }
    val vibrator = context.getSystemService(Vibrator::class.java)
    val haptic = LocalHapticFeedback.current
    val settings = remember { context.getSharedPreferences("settings", Context.MODE_PRIVATE) }
    val scope = rememberCoroutineScope()

    val rewards by dao.observeAll().collectAsState(initial = emptyList())
    val slot by slotDao.observe().collectAsState(initial = null)
    val spinReady = (slot?.tokens ?: 0) >= SPIN_COST

    var spinning by remember { mutableStateOf(false) }
    var lightsOn by remember { mutableStateOf(false) }
    var winner by remember { mutableStateOf<Reward?>(null) }
    var shown by rememberSaveable { mutableStateOf("") }
    val rotation = remember { Animatable(0f) }
    val slices = remember(rewards, winner) { buildWheel(rewards, winner) }

    var newName by remember { mutableStateOf("") }
    var tier by remember { mutableStateOf(0) }
    val tierNames = listOf("Small", "Medium", "Jackpot")

    // If a spin was interrupted (rotation, leaving the page), show its result now
    LaunchedEffect(Unit) {
        settings.getString("pendingSpin", null)?.let {
            shown = it
            settings.edit().remove("pendingSpin").apply()
        }
    }

    // Blinking rim lights while spinning
    LaunchedEffect(spinning) {
        while (spinning) {
            delay(250)
            lightsOn = !lightsOn
        }
    }

    // A light haptic tick each time a peg passes the pointer
    LaunchedEffect(spinning) {
        if (spinning) {
            val sweep = 360f / slices.size
            var last = floor((rotation.value + sweep / 2f) / sweep).toInt()
            var lastMs = 0L
            snapshotFlow { rotation.value }.collect { r ->
                val idx = floor((r + sweep / 2f) / sweep).toInt()
                if (idx != last) {
                    last = idx
                    val now = System.currentTimeMillis()
                    if (now - lastMs >= 45) {
                        lastMs = now
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }
                }
            }
        }
    }

    val doSpin: () -> Unit = {
        scope.launch {
            if (rewards.isEmpty()) {
                shown = "Add a few rewards below first."
                return@launch
            }

            // Decide the result, then spend the token and save the dry count in one statement
            val dry = slotDao.get()?.dryCount ?: 0
            val wonTier = RewardOdds.pick(dry)
            val reward = if (wonTier >= 0) rewardForTier(rewards, wonTier) else null
            val spent = slotDao.applySpin(if (reward != null) 0 else dry + 1, SPIN_COST)
            if (spent == 0) {
                shown = "No spin available."
                return@launch
            }

            val text = if (reward == null) "Nothing this time. Every mala counts toward the next spin."
            else "You got: ${reward.name}"
            settings.edit().putString("pendingSpin", text).apply()   // safety net if interrupted
            shown = ""
            winner = reward
            spinning = true

            // Pick the slice the wheel will land on: the real result, honestly
            val wheel = buildWheel(rewards, reward)
            val k = if (reward != null) {
                wheel.indexOfFirst { it.rewardId == reward.id }.coerceAtLeast(0)
            } else {
                wheel.indices.filter { wheel[it].tier == -1 }.random()
            }
            val sweep = 360f / wheel.size
            val offset = (Random.nextFloat() - 0.5f) * sweep * 0.6f   // stays inside the slice
            val current = ((rotation.value % 360f) + 360f) % 360f
            val needed = ((((-k * sweep + offset) - current) % 360f) + 360f) % 360f
            try {
                rotation.animateTo(
                    targetValue = rotation.value + 360f * 5 + needed,
                    animationSpec = tween(4200, easing = CubicBezierEasing(0.15f, 0.75f, 0.2f, 1f))
                )
            } finally {
                spinning = false
            }

            shown = text
            settings.edit().remove("pendingSpin").apply()
            if (reward != null) {
                val effect = if (reward.tier == 2)
                    VibrationEffect.createWaveform(longArrayOf(0, 300, 100, 300, 100, 600), -1)
                else
                    VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE)
                vibrator?.vibrate(effect)
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Text("Rewards", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(8.dp))

        // Tokens are never shown as a number
        Text(
            if (spinReady) "A spin is ready!" else if (spinReady) "A spin is ready!" else "No spin yet. Keep completing malas.",
            style = MaterialTheme.typography.bodyLarge
        )
        Spacer(modifier = Modifier.height(8.dp))

        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            SpinWheel(
                slices = slices,
                rotation = { rotation.value },
                lightsOn = lightsOn,
                canSpin = spinReady && !spinning,
                spinning = spinning,
                onSpin = doSpin
            )
        }

        if (shown.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                shown,
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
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

        tierNames.forEachIndexed { i, label ->
            val inTier = rewards.filter { it.tier == i }
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 16.dp, bottom = 4.dp)
            )
            if (inTier.isEmpty()) Text("None yet")
            inTier.forEach { r ->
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