package org.cluestudy.sync

const val DEFAULT_PORT = 7070

/**
 * Turns what the user typed ("192.168.1.20", "my-mac.local:7070") into a base URL,
 * or null if it isn't an address on a private network. Results go over plain HTTP,
 * so they must never be sent to a public address.
 */
fun parseServerAddress(input: String): String? {
    val text = input.trim().removePrefix("http://").removeSuffix("/").lowercase()
    val match = Regex("""([a-z0-9.-]+)(?::(\d{1,5}))?""").matchEntire(text) ?: return null
    val host = match.groupValues[1]
    val port = match.groupValues[2].ifEmpty { DEFAULT_PORT.toString() }.toInt()
    if (port !in 1..65535 || !isPrivateHost(host)) return null
    return "http://$host:$port"
}

private fun isPrivateHost(host: String): Boolean {
    if (Regex("""([a-z0-9]([a-z0-9-]*[a-z0-9])?)\.local""").matches(host)) return true
    val parts = host.split(".")
    if (parts.size != 4 || parts.any { !Regex("""\d{1,3}""").matches(it) }) return false
    val (a, b) = parts.map { it.toInt() }.also { n -> if (n.any { it > 255 }) return false }
    return a == 10 ||
        (a == 172 && b in 16..31) ||
        (a == 192 && b == 168) ||
        (a == 100 && b in 64..127) // Tailscale
}
