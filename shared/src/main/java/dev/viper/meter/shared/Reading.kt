package dev.viper.meter.shared

const val PATH = "/usage/v1"
const val PAYLOAD = "windows"

data class Reading(val provider: String, val label: String, val left: Int, val reset: Long, val fetched: Long) {
    fun expired(now: Long) = reset > 0 && now >= reset
    fun stale(now: Long) = now - fetched >= 1800000
    fun encode() = listOf(provider, label, left, reset, fetched).joinToString("|")

    companion object {
        fun decode(line: String): Reading? {
            val fields = line.split('|')
            if (fields.size != 5) return null
            val left = fields[2].toIntOrNull()?.takeIf { it in 0..100 } ?: return null
            return Reading(fields[0], fields[1], left, fields[3].toLongOrNull() ?: return null,
                fields[4].toLongOrNull() ?: return null)
        }
    }
}
