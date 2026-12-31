package me.ayebee.sop.storage

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.ayebee.sop.model.ScanMode
import me.ayebee.sop.model.ThemeMode
import java.io.File

/**
 * Per-mode capture & processing defaults so Album page and Single modes are completely decoupled.
 * Changing auto-restore, glare burst, keep-originals, or split notices for one mode never affects the other.
 */
data class ModeSettings(
    val glareBurst: Boolean = false,
    val autoRestore: Boolean = true,
    val keepOriginals: Boolean = true,
    val showSplitNotices: Boolean = true,
)

/**
 * User-configurable settings persisted locally in app-private storage (filesDir/settings.json).
 */
data class AppSettings(
    val jpegQuality: Int = DEFAULT_JPEG_QUALITY,
    val storageFolderName: String = DEFAULT_STORAGE_FOLDER,
    val defaultScanMode: ScanMode = ScanMode.ALBUM_PAGE,
    val albumSettings: ModeSettings = ModeSettings(
        glareBurst = false,
        autoRestore = true,
        keepOriginals = true,
        showSplitNotices = true,
    ),
    val singleSettings: ModeSettings = ModeSettings(
        glareBurst = false,
        autoRestore = true,
        keepOriginals = true,
        showSplitNotices = false,
    ),
    val showSplashOnLaunch: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val warnOnBlur: Boolean = true,
    val autoRotateSideways: Boolean = true,
) {
    fun settingsFor(mode: ScanMode): ModeSettings = when (mode) {
        ScanMode.ALBUM_PAGE -> albumSettings
        ScanMode.SINGLE -> singleSettings
    }

    fun updateMode(mode: ScanMode, transform: (ModeSettings) -> ModeSettings): AppSettings = when (mode) {
        ScanMode.ALBUM_PAGE -> copy(albumSettings = transform(albumSettings))
        ScanMode.SINGLE -> copy(singleSettings = transform(singleSettings))
    }

    fun storageRelativeRoot(): String = "Pictures/${MediaStorePhotoStore.sanitizeFolderName(storageFolderName)}"

    companion object {
        const val DEFAULT_JPEG_QUALITY = 95
        const val DEFAULT_STORAGE_FOLDER = "myCLIPS"
        val QUALITY_PRESETS = listOf(85, 92, 95, 100)
        val FOLDER_PRESETS = listOf("myCLIPS", "AyeBeeCLIPS", "ScanOldPhotos")
    }
}

class SettingsStore(private val filesDir: File) {

    private val file = File(filesDir, "settings.json")
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private val lock = Any()

    fun update(transform: (AppSettings) -> AppSettings) {
        synchronized(lock) {
            val updated = transform(_settings.value).let { s ->
                s.copy(
                    jpegQuality = s.jpegQuality.coerceIn(70, 100),
                    storageFolderName = MediaStorePhotoStore.sanitizeFolderName(s.storageFolderName),
                )
            }
            _settings.value = updated
            save(updated)
        }
    }

    fun resetToDefaults() {
        synchronized(lock) {
            val defaults = AppSettings()
            _settings.value = defaults
            save(defaults)
        }
    }

    private fun load(): AppSettings {
        if (!file.exists()) return AppSettings()
        return runCatching {
            val obj = MiniJson.parseObject(file.readText())
            val mode = runCatching {
                ScanMode.valueOf(obj.optString("defaultScanMode", ScanMode.ALBUM_PAGE.name))
            }.getOrDefault(ScanMode.ALBUM_PAGE)
            val theme = runCatching {
                ThemeMode.valueOf(obj.optString("themeMode", ThemeMode.SYSTEM.name))
            }.getOrDefault(ThemeMode.SYSTEM)

            // Backwards-compatible migration from pre-0.4 flat keys
            val legacyGlare = obj.optBoolean("defaultGlareBurst", false)
            val legacyRestore = obj.optBoolean("autoRestoreDefault", true)
            val legacyKeepOrig = obj.optBoolean("keepOriginalsDefault", true)
            val legacyNotices = obj.optBoolean("showSplitNotices", true)

            val albumObj = obj.optObject("albumSettings")
            val singleObj = obj.optObject("singleSettings")

            val albumSettings = if (albumObj != null) {
                parseModeSettings(albumObj, ModeSettings(legacyGlare, legacyRestore, legacyKeepOrig, legacyNotices))
            } else {
                ModeSettings(legacyGlare, legacyRestore, legacyKeepOrig, legacyNotices)
            }
            val singleSettings = if (singleObj != null) {
                parseModeSettings(singleObj, ModeSettings(legacyGlare, legacyRestore, legacyKeepOrig, false))
            } else {
                ModeSettings(legacyGlare, legacyRestore, legacyKeepOrig, false)
            }

            AppSettings(
                jpegQuality = obj.optInt("jpegQuality", AppSettings.DEFAULT_JPEG_QUALITY).coerceIn(70, 100),
                storageFolderName = MediaStorePhotoStore.sanitizeFolderName(
                    obj.optString("storageFolderName", AppSettings.DEFAULT_STORAGE_FOLDER)
                ),
                defaultScanMode = mode,
                albumSettings = albumSettings,
                singleSettings = singleSettings,
                showSplashOnLaunch = obj.optBoolean("showSplashOnLaunch", true),
                themeMode = theme,
                warnOnBlur = obj.optBoolean("warnOnBlur", true),
                autoRotateSideways = obj.optBoolean("autoRotateSideways", true),
            )
        }.getOrDefault(AppSettings())
    }

    private fun parseModeSettings(obj: Map<String, Any?>, fallback: ModeSettings): ModeSettings = ModeSettings(
        glareBurst = obj.optBoolean("glareBurst", fallback.glareBurst),
        autoRestore = obj.optBoolean("autoRestore", fallback.autoRestore),
        keepOriginals = obj.optBoolean("keepOriginals", fallback.keepOriginals),
        showSplitNotices = obj.optBoolean("showSplitNotices", fallback.showSplitNotices),
    )

    private fun modeSettingsToMap(ms: ModeSettings): Map<String, Any> = linkedMapOf(
        "glareBurst" to ms.glareBurst,
        "autoRestore" to ms.autoRestore,
        "keepOriginals" to ms.keepOriginals,
        "showSplitNotices" to ms.showSplitNotices,
    )

    private fun save(s: AppSettings) {
        val json = MiniJson.encodeObject(
            linkedMapOf(
                "jpegQuality" to s.jpegQuality,
                "storageFolderName" to s.storageFolderName,
                "defaultScanMode" to s.defaultScanMode.name,
                "albumSettings" to modeSettingsToMap(s.albumSettings),
                "singleSettings" to modeSettingsToMap(s.singleSettings),
                "showSplashOnLaunch" to s.showSplashOnLaunch,
                "themeMode" to s.themeMode.name,
                "warnOnBlur" to s.warnOnBlur,
                "autoRotateSideways" to s.autoRotateSideways,
            )
        )
        val tmp = File(filesDir, "settings.json.${System.nanoTime()}.tmp")
        try {
            tmp.writeText(json)
            if (!tmp.renameTo(file)) {
                file.writeText(json)
            }
        } finally {
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }

    private fun Map<String, Any?>.optString(key: String, default: String): String =
        (this[key] as? String) ?: default

    private fun Map<String, Any?>.optBoolean(key: String, default: Boolean): Boolean =
        (this[key] as? Boolean) ?: default

    private fun Map<String, Any?>.optInt(key: String, default: Int): Int =
        (this[key] as? Number)?.toInt() ?: default

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any?>.optObject(key: String): Map<String, Any?>? =
        this[key] as? Map<String, Any?>
}

/**
 * Minimal RFC 8259 JSON object codec with zero Android framework dependencies,
 * so [SettingsStore] persists identically on Android and in JVM unit tests.
 */
internal object MiniJson {

    fun encodeObject(map: Map<String, Any?>): String = buildString {
        append('{')
        var first = true
        for ((k, v) in map) {
            if (!first) append(',')
            first = false
            appendString(k)
            append(':')
            appendValue(v)
        }
        append('}')
    }

    private fun StringBuilder.appendValue(v: Any?) {
        when (v) {
            null -> append("null")
            is Boolean -> append(v)
            is Double -> append(if (v.isFinite()) v else "null")
            is Float -> append(if (v.isFinite()) v else "null")
            is Number -> append(v)
            is String -> appendString(v)
            is Map<*, *> -> {
                @Suppress("UNCHECKED_CAST")
                append(encodeObject(v as Map<String, Any?>))
            }
            else -> appendString(v.toString())
        }
    }

    private fun StringBuilder.appendString(s: String) {
        append('"')
        for (ch in s) {
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u%04x".format(ch.code))
                } else {
                    append(ch)
                }
            }
        }
        append('"')
    }

    fun parseObject(input: String): Map<String, Any?> {
        val parser = Parser(input)
        val value = parser.readObject()
        parser.skipWhitespace()
        require(parser.isAtEnd) { "Unexpected trailing characters in JSON" }
        return value
    }

    private class Parser(private val s: String) {
        private var pos = 0
        val isAtEnd: Boolean get() = pos >= s.length

        fun skipWhitespace() {
            while (pos < s.length && s[pos].isWhitespace()) pos++
        }

        fun readObject(): Map<String, Any?> {
            skipWhitespace()
            expect('{')
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                pos++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                expect(':')
                skipWhitespace()
                map[key] = readValue()
                skipWhitespace()
                when (val ch = next()) {
                    ',' -> continue
                    '}' -> return map
                    else -> error("Expected ',' or '}' in JSON object, got '$ch' at $pos")
                }
            }
        }

        private fun readValue(): Any? {
            skipWhitespace()
            return when (val ch = peek()) {
                '{' -> readObject()
                '[' -> { skipArray(); null }
                '"' -> readString()
                't' -> { expectLiteral("true"); true }
                'f' -> { expectLiteral("false"); false }
                'n' -> { expectLiteral("null"); null }
                '-', in '0'..'9' -> readNumber()
                else -> error("Unexpected JSON value char '$ch' at $pos")
            }
        }

        private fun skipArray() {
            expect('[')
            var depth = 1
            while (pos < s.length && depth > 0) {
                when (s[pos]) {
                    '"' -> readString()
                    '[' -> { depth++; pos++ }
                    ']' -> { depth--; pos++ }
                    else -> pos++
                }
            }
        }

        private fun readString(): String {
            expect('"')
            val sb = StringBuilder()
            while (pos < s.length) {
                val ch = s[pos++]
                if (ch == '"') return sb.toString()
                if (ch == '\\') {
                    require(pos < s.length) { "Unterminated JSON escape" }
                    val esc = s[pos++]
                    when (esc) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            require(pos + 4 <= s.length) { "Incomplete unicode escape" }
                            sb.append(s.substring(pos, pos + 4).toInt(16).toChar())
                            pos += 4
                        }
                        else -> error("Invalid JSON escape '\\$esc'")
                    }
                } else {
                    sb.append(ch)
                }
            }
            error("Unterminated JSON string")
        }

        private fun readNumber(): Number {
            val start = pos
            if (peek() == '-') pos++
            while (pos < s.length && s[pos].isDigit()) pos++
            var isFloat = false
            if (pos < s.length && s[pos] == '.') {
                isFloat = true
                pos++
                while (pos < s.length && s[pos].isDigit()) pos++
            }
            if (pos < s.length && (s[pos] == 'e' || s[pos] == 'E')) {
                isFloat = true
                pos++
                if (pos < s.length && (s[pos] == '+' || s[pos] == '-')) pos++
                while (pos < s.length && s[pos].isDigit()) pos++
            }
            val token = s.substring(start, pos)
            return if (isFloat) token.toDouble() else token.toLong()
        }

        private fun expect(c: Char) {
            val ch = next()
            require(ch == c) { "Expected '$c' but got '$ch' at $pos" }
        }

        private fun expectLiteral(lit: String) {
            require(s.startsWith(lit, pos)) { "Expected '$lit' at $pos" }
            pos += lit.length
        }

        private fun peek(): Char = if (pos < s.length) s[pos] else error("Unexpected end of JSON")
        private fun next(): Char = if (pos < s.length) s[pos++] else error("Unexpected end of JSON")
    }
}
