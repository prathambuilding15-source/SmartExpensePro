package com.smartexpense.pro.ui

/** Set once the first real screen (Setup or Login) is chosen; the system splash is held until then. */
object StartupState {
    @Volatile var ready: Boolean = false
}
