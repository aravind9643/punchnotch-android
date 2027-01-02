package io.aravind9643.punchnotch.data.model

import io.aravind9643.punchnotch.util.today
import java.time.format.DateTimeFormatter

/** What a log line amounts to, which matters more than its level. */
enum class Kind { PUNCH, SKIPPED, FAILURE, ROUTINE }

data class Entry(val date: String, val time: String, val kind: Kind, val message: String, val raw: String) {
    val isToday get() = date == today().format(DateTimeFormatter.ofPattern("MM-dd"))
}

private val LINE = Regex("""^\[(\d\d-\d\d) (\d\d:\d\d):\d\d]\s+(\w+)\s+([\s\S]*)$""")

fun parseEntry(line: String): Entry {
    val m = LINE.find(line)?.groupValues ?: return Entry("", "", Kind.ROUTINE, line, line)
    val message = m[4]
    val kind = when {
        m[3] == "ERROR" -> Kind.FAILURE
        message.startsWith("check-") && (" OK" in message || " seen —" in message) -> Kind.PUNCH
        message.startsWith("check-") && "skipped" in message -> Kind.SKIPPED
        else -> Kind.ROUTINE
    }
    return Entry(m[1], m[2], kind, message, line)
}
