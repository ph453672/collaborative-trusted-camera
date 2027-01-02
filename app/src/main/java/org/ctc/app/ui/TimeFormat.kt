package org.ctc.app.ui

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object TimeFormat {
    private val minutes = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.ENGLISH)
    private val seconds = DateTimeFormatter.ofPattern("HH:mm:ss", Locale.ENGLISH)
    private val milliseconds = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm:ss.SSS", Locale.ENGLISH)

    fun short(time: Instant): String = minutes.format(time.atZone(ZoneId.systemDefault()))

    fun time(time: Instant): String = seconds.format(time.atZone(ZoneId.systemDefault()))

    fun exact(time: Instant): String = milliseconds.format(time.atZone(ZoneId.systemDefault()))
}
