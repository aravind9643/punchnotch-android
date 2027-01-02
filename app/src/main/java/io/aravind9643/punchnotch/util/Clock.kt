package io.aravind9643.punchnotch.util

import java.util.Calendar
import java.util.Date

/** The app's only source of "now", so tests and screenshots can pin it. */
object Clock {
    var source: () -> Long = System::currentTimeMillis

    fun now(): Long = source()
    fun date(): Date = Date(now())
    fun calendar(): Calendar = Calendar.getInstance().apply { timeInMillis = now() }
}
