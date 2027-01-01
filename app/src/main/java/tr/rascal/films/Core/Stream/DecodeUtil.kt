package tr.rascal.films.Core.Stream

import android.util.Base64

object DecodeUtil {

    private const val Key = "K9L"
    private val KeyOffsets = IntArray(Key.length) { index -> (Key[index].code % 5) + 1 } // [1, 3, 2]
    private const val Base62Alphabet = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

    private val PackedArgsRegex = Regex(
        """\}\('(.*)',\s*(\d+),\s*(\d+),\s*'(.*)'\.split\('\|'\)""",
        setOf(RegexOption.DOT_MATCHES_ALL)
    )
    private val WordTokenRegex = Regex("""\b[0-9a-zA-Z]+\b""")

    fun DecodeP8(encoded: String): String? {
        return DecodeObfuscated(encoded)
    }

    fun DecodeLegacy(encoded: String): String? {
        return DecodeObfuscated(encoded)
    }

    fun UnpackDeanEdwards(packed: String): String? {
        if (packed.isBlank()) return null
        return try {
            val match = PackedArgsRegex.find(packed) ?: return null
            val payload = match.groupValues[1]
            val radix = match.groupValues[2].toIntOrNull() ?: return null
            val count = match.groupValues[3].toIntOrNull() ?: return null
            if (radix < 2 || radix > Base62Alphabet.length || count <= 0) return null

            val words = match.groupValues[4].split('|')
            val dictionary = HashMap<String, String>(count)
            for (index in 0 until count) {
                val word = words.getOrNull(index)
                if (!word.isNullOrEmpty()) {
                    dictionary[EncodeRadix(index, radix)] = word
                }
            }

            val unpacked = WordTokenRegex.replace(payload) { tokenMatch ->
                dictionary[tokenMatch.value] ?: tokenMatch.value
            }
            unpacked.replace("\\'", "'")
        } catch (_: Exception) {
            null
        }
    }

    private fun DecodeObfuscated(encoded: String): String? {
        if (encoded.isBlank()) return null
        return try {
            val reversed = encoded.trim().reversed()
            val rawBytes = Base64.decode(reversed, Base64.DEFAULT)
            val shiftedBytes = ByteArray(rawBytes.size)
            for (i in rawBytes.indices) {
                val value = rawBytes[i].toInt() and 0xFF
                val offset = KeyOffsets[i % KeyOffsets.size]
                shiftedBytes[i] = ((value - offset + 256) and 0xFF).toByte()
            }
            val decodedBytes = Base64.decode(shiftedBytes, Base64.DEFAULT)
            String(decodedBytes, Charsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    private fun EncodeRadix(value: Int, radix: Int): String {
        if (radix in 2..36) return value.toString(radix)
        if (value == 0) return "0"
        var n = value
        val sb = StringBuilder()
        while (n > 0) {
            sb.append(Base62Alphabet[n % radix])
            n /= radix
        }
        return sb.reverse().toString()
    }
}
