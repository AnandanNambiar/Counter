package com.zenguard.counter

import android.content.Context

/**
 * Awards a slot token when a counter completes a mala, but only once per mala per day.
 * Undo + re-tap, or reset + recount, cannot farm extra tokens.
 */
suspend fun awardTokenIfNew(context: Context, counterId: Int, date: String, newCount: Int) {
    if (newCount <= 0 || newCount % 108 != 0) return
    val prefs = context.getSharedPreferences("awards", Context.MODE_PRIVATE)
    val key = "$counterId:$date"
    val malas = newCount / 108
    if (malas <= prefs.getInt(key, 0)) return
    prefs.edit().putInt(key, malas).apply()
    val slotDao = AppDatabase.get(context).slotStateDao()
    slotDao.ensureRow()
    slotDao.addToken()
}