package com.private.leansms

import android.content.Context

class Prefs(context: Context) {
    private val prefs = context.getSharedPreferences("lean_sms_prefs", Context.MODE_PRIVATE)

    fun isSenderUnmuted(address: String): Boolean {
        val normalized = address.trim().lowercase()
        val unmutedSet = prefs.getStringSet("unmuted_senders", emptySet()) ?: emptySet()
        return unmutedSet.contains(normalized)
    }

    fun toggleSenderMute(address: String): Boolean {
        val normalized = address.trim().lowercase()
        val current = prefs.getStringSet("unmuted_senders", emptySet())?.toMutableSet() ?: mutableSetOf()
        val nowUnmuted = if (current.contains(normalized)) {
            current.remove(normalized)
            false
        } else {
            current.add(normalized)
            true
        }
        prefs.edit().putStringSet("unmuted_senders", current).apply()
        return nowUnmuted
    }
}