package com.smartexpense.pro.ui

import androidx.compose.runtime.staticCompositionLocalOf

/** Opens Android's picker to choose where on Google Drive the backup file is kept. */
val LocalDrivePicker = staticCompositionLocalOf<() -> Unit> { {} }
