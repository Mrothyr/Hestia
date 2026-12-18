package net.meekorah.hestia.util

private val CHAR_TO_DIGIT = buildMap<Char, Char> {
    "abc".forEach { put(it, '2') }
    "def".forEach { put(it, '3') }
    "ghi".forEach { put(it, '4') }
    "jkl".forEach { put(it, '5') }
    "mno".forEach { put(it, '6') }
    "pqrs".forEach { put(it, '7') }
    "tuv".forEach { put(it, '8') }
    "wxyz".forEach { put(it, '9') }
    put(' ', '0')
}

fun isT9Query(query: String): Boolean =
    query.length >= 2 && query.all { it.isDigit() }

fun nameToT9(name: String): String = buildString {
    for (ch in name.lowercase()) {
        val digit = CHAR_TO_DIGIT[ch]
        if (digit != null) append(digit)
        else if (ch.isDigit()) append(ch)
    }
}

fun matchesT9(name: String, t9Query: String): Boolean {
    val t9Name = nameToT9(name)
    if (t9Name.contains(t9Query)) return true
    val words = name.split(Regex("[\\s,._-]+"))
    if (words.size > 1) {
        val initials = buildString {
            for (w in words) {
                val ch = w.firstOrNull()?.lowercaseChar() ?: continue
                val digit = CHAR_TO_DIGIT[ch] ?: if (ch.isDigit()) ch else continue
                append(digit)
            }
        }
        if (initials.startsWith(t9Query)) return true
    }
    for (word in words) {
        if (nameToT9(word).startsWith(t9Query)) return true
    }
    return false
}
