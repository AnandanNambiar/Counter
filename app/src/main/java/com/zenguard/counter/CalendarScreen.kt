package com.zenguard.counter

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CalendarScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val db = remember { AppDatabase.get(context) }
    val counters by db.counterDao().observeAll().collectAsState(initial = emptyList())
    val rows by db.dailyCountDao().observeAllRows().collectAsState(initial = emptyList())

    // Counters the user has switched off with the chips (ids joined by commas, survives rotation)
    var hiddenText by rememberSaveable { mutableStateOf("") }
    val hidden = hiddenText.split(",").mapNotNull { it.toIntOrNull() }.toSet()
    val shown = counters.filter { it.id !in hidden }

    // For each counter: the set of dates (yyyy-MM-dd) where its daily target was reached
    val doneByCounter: Map<Int, Set<String>> = remember(counters, rows) {
        counters.associate { c ->
            c.id to rows
                .filter { it.counterId == c.id && it.count >= c.dailyTarget }
                .map { it.date }
                .toSet()
        }
    }

    var monthKey by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val month = YearMonth.parse(monthKey)
    val offset = month.atDay(1).dayOfWeek.value - 1   // Monday = 0
    val daysInMonth = month.lengthOfMonth()
    val weekRows = (offset + daysInMonth + 6) / 7
    val today = LocalDate.now()
    val weekdays = listOf("M", "T", "W", "T", "F", "S", "S")
    val cellHeight = (26 + maxOf(shown.size, 1) * 8).dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
        }
        Text("Calendar", style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(8.dp))

        // Filter chips: tap a counter to show or hide it on the calendar
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            counters.forEach { counter ->
                FilterChip(
                    selected = counter.id !in hidden,
                    onClick = {
                        val next = if (counter.id in hidden) hidden - counter.id else hidden + counter.id
                        hiddenText = next.joinToString(",")
                    },
                    label = { Text(counter.name) },
                    leadingIcon = {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(counterColor(counter.colorIndex))
                        )
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = { monthKey = month.minusMonths(1).toString() }) { Text("<") }
            Text(
                month.month.getDisplayName(TextStyle.FULL, Locale.getDefault()) + " " + month.year,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            TextButton(onClick = { monthKey = month.plusMonths(1).toString() }) { Text(">") }
        }
        Spacer(modifier = Modifier.height(8.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            weekdays.forEach {
                Text(
                    it,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        for (r in 0 until weekRows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val day = r * 7 + c - offset + 1
                    Box(
                        modifier = Modifier.weight(1f).height(cellHeight),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        if (day in 1..daysInMonth) {
                            val date = month.atDay(day)
                            val isToday = date == today
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    "$day",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isToday) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    shown.forEach { counter ->
                                        val done = doneByCounter[counter.id] ?: emptySet()
                                        StreakLane(
                                            color = counterColor(counter.colorIndex),
                                            done = date.toString() in done,
                                            prevDone = date.minusDays(1).toString() in done,
                                            nextDone = date.plusDays(1).toString() in done
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One counter's lane inside a day cell. A done day shows a dot in the middle; if the day before
 * or after is also done, the matching half of the lane is filled too, so a streak becomes one
 * continuous bar.
 */
@Composable
fun StreakLane(color: Color, done: Boolean, prevDone: Boolean, nextDone: Boolean) {
    Box(
        modifier = Modifier.fillMaxWidth().height(6.dp),
        contentAlignment = Alignment.Center
    ) {
        if (done) {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (prevDone) color else Color.Transparent)
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .background(if (nextDone) color else Color.Transparent)
                )
            }
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}