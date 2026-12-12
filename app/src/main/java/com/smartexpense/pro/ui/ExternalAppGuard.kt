package com.smartexpense.pro.ui

/**
 * Keeps the user signed in while they are in a system screen this app opened on purpose
 * (Google Drive / file picker, adding a Gmail account). Without this, auto-lock would sign the user
 * out while they pick a Drive folder and the picked location would be lost.
 * Allowed for at most [MAX_MS]; it applies to one return only.
 */
object ExternalAppGuard {
    const val MAX_MS = 15 * 60_000L
    @Volatile private var startedAt = 0L

    fun begin(now: Long = System.currentTimeMillis()) { startedAt = now }

    /** True (once) when the app returns from an external screen that was opened within [MAX_MS]. */
    fun consume(now: Long = System.currentTimeMillis()): Boolean {
        val s = startedAt
        startedAt = 0L
        return s != 0L && now - s in 0..MAX_MS
    }
}
