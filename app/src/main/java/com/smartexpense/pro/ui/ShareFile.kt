package com.smartexpense.pro.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri

/** Opens the Android share sheet with a file (report or receipt) attached and readable by the chosen app. */
object ShareFile {
    fun send(context: Context, uri: Uri, mime: String, title: String): Boolean {
        val send = Intent(Intent.ACTION_SEND)
            .setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, title)
            .putExtra(Intent.EXTRA_TITLE, title)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // ClipData carries the read permission through the chooser to WhatsApp, Gmail, Drive, etc.
        send.clipData = ClipData.newUri(context.contentResolver, title, uri)
        val chooser = Intent.createChooser(send, title).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ExternalAppGuard.begin() // stay signed in while the user is in WhatsApp/Gmail
        return runCatching { context.startActivity(chooser) }.isSuccess
    }
}
