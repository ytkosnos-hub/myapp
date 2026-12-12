package com.example.myapp

import android.content.Context

object Notes {
    private const val SEP = "\u0001"
    fun load(c: Context): List<String> {
        val s = c.getSharedPreferences("n", 0).getString("t", "") ?: ""
        return if (s.isEmpty()) emptyList() else s.split(SEP)
    }
    fun save(c: Context, l: List<String>) {
        c.getSharedPreferences("n", 0).edit().putString("t", l.joinToString(SEP)).apply()
    }
}
