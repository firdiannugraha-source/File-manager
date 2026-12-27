package com.firdian.winfilemanager

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets

// ================= Konfigurasi Bahasa & Warna Syntax Highlighting =================

enum class CodeLanguageKind(val badge: String) {
    KOTLIN("KOTLIN"),
    JAVA("JAVA"),
    PYTHON("PYTHON"),
    JS_TS("JS / TS"),
    WEB_STYLE("CSS"),
    XML_HTML("XML / HTML"),
    JSON("JSON"),
    YAML("YAML"),
    TOML_INI("CONFIG"),
    MARKDOWN("MARKDOWN"),
    SHELL("SHELL"),
    SQL("SQL"),
    C_CPP("C / C++"),
    CSHARP("C#"),
    GO("GO"),
    RUST("RUST"),
    DART("DART"),
    SWIFT("SWIFT"),
    PHP("PHP"),
    RUBY("RUBY"),
    LUA("LUA"),
    LOG("LOG"),
    PLAIN("TEXT")
}

data class SyntaxPalette(
    val isDark: Boolean,
    val codeBg: Color,
    val gutterBg: Color,
    val gutterText: Color,
    val codeText: Color,
    val keyword: Color,
    val typeName: Color,
    val funcOrKey: Color,
    val string: Color,
    val number: Color,
    val comment: Color,
    val annotation: Color,
    val tag: Color,
    val logError: Color,
    val logWarn: Color,
    val logInfo: Color,
    val searchHitBg: Color,
    val searchActiveBg: Color
)

@Composable
fun rememberSyntaxPalette(): SyntaxPalette {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return remember(isDark) {
        if (isDark) {
            SyntaxPalette(
                isDark = true,
                codeBg = Color(0xFF14171D),
                gutterBg = Color(0xFF1B1F27),
                gutterText = Color(0xFF6E7681),
                codeText = Color(0xFFE6EDF3),
                keyword = Color(0xFFC586C0),
                typeName = Color(0xFF4EC9B0),
                funcOrKey = Color(0xFF79C0FF),
                string = Color(0xFFCE9178),
                number = Color(0xFFB5CEA8),
                comment = Color(0xFF6A9955),
                annotation = Color(0xFFDCDCAA),
                tag = Color(0xFF569CD6),
                logError = Color(0xFFFF6B6B),
                logWarn = Color(0xFFFFCA28),
                logInfo = Color(0xFF4FC3F7),
                searchHitBg = Color(0x66FFC107),
                searchActiveBg = Color(0xCCFF9800)
            )
        } else {
            SyntaxPalette(
                isDark = false,
                codeBg = Color(0xFFF8FAFC),
                gutterBg = Color(0xFFEEF2F6),
                gutterText = Color(0xFF8C959F),
                codeText = Color(0xFF1F2328),
                keyword = Color(0xFF8250DF),
                typeName = Color(0xFF0550AE),
                funcOrKey = Color(0xFF0969DA),
                string = Color(0xFF116329),
                number = Color(0xFF953800),
                comment = Color(0xFF6E7781),
                annotation = Color(0xFF9A6700),
                tag = Color(0xFF116329),
                logError = Color(0xFFCF222E),
                logWarn = Color(0xFFBC4C00),
                logInfo = Color(0xFF0969DA),
                searchHitBg = Color(0x66FFEB3B),
                searchActiveBg = Color(0xB3FF9800)
            )
        }
    }
}

private val SPECIAL_TEXT_FILENAMES = setOf(
    "dockerfile", "makefile", "cmakelists.txt", "license", "licence", "readme", "changelog",
    "authors", "notice", "procfile", "gemfile", "rakefile", "podfile", "vagrantfile",
    ".gitignore", ".gitattributes", ".gitmodules", ".editorconfig", ".npmrc", ".nvmrc",
    ".prettierrc", ".eslintrc", ".babelrc", ".bashrc", ".zshrc", ".profile", ".env",
    ".env.local", ".env.example", ".env.production", ".env.development"
)

private val EXTENDED_TEXT_EXTENSIONS = setOf(
    "txt", "md", "markdown", "mdx", "json", "jsonl", "arb", "har", "xml", "html", "htm", "xhtml",
    "plist", "kt", "kts", "java", "css", "scss", "less", "js", "mjs", "cjs", "ts", "tsx", "jsx",
    "vue", "svelte", "log", "ini", "conf", "cfg", "properties", "gradle", "yaml", "yml", "toml",
    "env", "sh", "bash", "zsh", "bat", "cmd", "ps1", "py", "rb", "c", "cpp", "cc", "h", "hpp",
    "cs", "go", "rs", "php", "sql", "swift", "dart", "lua", "r", "pl", "tex", "gitignore",
    "dockerfile", "makefile", "pro"
)

fun isCodeOrPlainTextFile(file: File): Boolean {
    if (!file.isFile) return false
    val nameLower = file.name.lowercase()
    if (nameLower in SPECIAL_TEXT_FILENAMES || nameLower.startsWith(".env.")) return true
    val ext = file.extension.lowercase()
    return ext in EXTENDED_TEXT_EXTENSIONS
}

fun isCodeOrPlainTextName(fileName: String): Boolean {
    val nameLower = fileName.lowercase()
    if (nameLower in SPECIAL_TEXT_FILENAMES || nameLower.startsWith(".env.")) return true
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return ext in EXTENDED_TEXT_EXTENSIONS
}

fun detectCodeLanguage(fileName: String): CodeLanguageKind {
    val lower = fileName.lowercase()
    val ext = fileName.substringAfterLast('.', "").lowercase()
    return when {
        lower == "dockerfile" || ext == "dockerfile" -> CodeLanguageKind.SHELL
        lower == "makefile" || ext == "makefile" -> CodeLanguageKind.SHELL
        lower.startsWith(".env") || ext in setOf("env", "ini", "conf", "cfg", "properties", "toml", "gitignore", "editorconfig", "pro") -> CodeLanguageKind.TOML_INI
        lower.contains("logcat") || ext == "log" -> CodeLanguageKind.LOG
        ext in setOf("kt", "kts", "gradle") -> CodeLanguageKind.KOTLIN
        ext == "java" -> CodeLanguageKind.JAVA
        ext == "py" -> CodeLanguageKind.PYTHON
        ext in setOf("js", "mjs", "cjs", "ts", "tsx", "jsx", "vue", "svelte") -> CodeLanguageKind.JS_TS
        ext in setOf("css", "scss", "less") -> CodeLanguageKind.WEB_STYLE
        ext in setOf("xml", "html", "htm", "xhtml", "plist") -> CodeLanguageKind.XML_HTML
        ext in setOf("json", "jsonl", "arb", "har") -> CodeLanguageKind.JSON
        ext in setOf("yaml", "yml") -> CodeLanguageKind.YAML
        ext in setOf("md", "markdown", "mdx") -> CodeLanguageKind.MARKDOWN
        ext in setOf("sh", "bash", "zsh", "bat", "cmd", "ps1") -> CodeLanguageKind.SHELL
        ext == "sql" -> CodeLanguageKind.SQL
        ext in setOf("c", "cpp", "cc", "h", "hpp") -> CodeLanguageKind.C_CPP
        ext == "cs" -> CodeLanguageKind.CSHARP
        ext == "go" -> CodeLanguageKind.GO
        ext == "rs" -> CodeLanguageKind.RUST
        ext == "dart" -> CodeLanguageKind.DART
        ext == "swift" -> CodeLanguageKind.SWIFT
        ext == "php" -> CodeLanguageKind.PHP
        ext == "rb" -> CodeLanguageKind.RUBY
        ext == "lua" -> CodeLanguageKind.LUA
        else -> CodeLanguageKind.PLAIN
    }
}

data class LoadedCodeSnapshot(
    val rawText: String,
    val formattedJson: String?,
    val jsonFact: String?,
    val totalLines: Int,
    val lineEnding: String,
    val isTruncated: Boolean,
    val byteSize: Long,
    val isBinarySuspect: Boolean
)

suspend fun loadCodePreviewSnapshot(file: File, maxChars: Int = 24_000): LoadedCodeSnapshot =
    withContext(Dispatchers.IO) {
        val len = file.length()
        if (len == 0L) {
            return@withContext LoadedCodeSnapshot(
                rawText = "",
                formattedJson = null,
                jsonFact = null,
                totalLines = 1,
                lineEnding = "LF",
                isTruncated = false,
                byteSize = 0L,
                isBinarySuspect = false
            )
        }

        // Cek cepat 512 byte pertama untuk mendeteksi file biner yang salah ekstensi
        val probe = ByteArray(minOf(512, len.toInt()))
        val probeRead = try {
            file.inputStream().use { it.read(probe) }
        } catch (_: Exception) { -1 }
        if (probeRead > 0) {
            var nullBytes = 0
            for (i in 0 until probeRead) {
                if (probe[i] == 0.toByte()) nullBytes++
            }
            if (nullBytes > 2) {
                return@withContext LoadedCodeSnapshot(
                    rawText = "",
                    formattedJson = null,
                    jsonFact = null,
                    totalLines = 0,
                    lineEnding = "-",
                    isTruncated = false,
                    byteSize = len,
                    isBinarySuspect = true
                )
            }
        }

        val sb = StringBuilder()
        var truncated = false
        try {
            file.inputStream().bufferedReader(StandardCharsets.UTF_8).use { reader ->
                val buf = CharArray(4096)
                while (sb.length < maxChars) {
                    val toRead = minOf(buf.size, maxChars - sb.length)
                    val n = reader.read(buf, 0, toRead)
                    if (n < 0) break
                    sb.append(buf, 0, n)
                }
                if (reader.read() != -1) truncated = true
            }
        } catch (_: Exception) {
            return@withContext LoadedCodeSnapshot(
                rawText = "(Gagal membaca isi file)",
                formattedJson = null,
                jsonFact = null,
                totalLines = 1,
                lineEnding = "-",
                isTruncated = false,
                byteSize = len,
                isBinarySuspect = false
            )
        }

        val raw = sb.toString()
        val eol = if (raw.contains("\r\n")) "CRLF" else "LF"
        val clean = raw.replace("\r\n", "\n").replace('\r', '\n')
        val lineCount = clean.count { it == '\n' } + 1

        var prettyJson: String? = null
        var jsonFact: String? = null
        if (detectCodeLanguage(file.name) == CodeLanguageKind.JSON && !truncated && clean.length <= 150_000) {
            val trimmed = clean.trim()
            try {
                if (trimmed.startsWith("{")) {
                    val obj = JSONObject(trimmed)
                    prettyJson = obj.toString(2).replace("\\/", "/")
                    jsonFact = "Object (${obj.length()} keys)"
                } else if (trimmed.startsWith("[")) {
                    val arr = JSONArray(trimmed)
                    prettyJson = arr.toString(2).replace("\\/", "/")
                    jsonFact = "Array (${arr.length()} items)"
                }
            } catch (_: Exception) {
                jsonFact = "Invalid / Partial JSON"
            }
        }

        LoadedCodeSnapshot(
            rawText = clean,
            formattedJson = prettyJson,
            jsonFact = jsonFact,
            totalLines = lineCount,
            lineEnding = eol,
            isTruncated = truncated,
            byteSize = len,
            isBinarySuspect = false
        )
    }

// ================= Mesin Tokenizer & Highlighting Ringan =================

private val COMMON_KEYWORDS = setOf(
    "abstract", "as", "async", "await", "break", "case", "catch", "class", "companion", "const",
    "constructor", "continue", "data", "def", "default", "defer", "do", "elif", "else", "enum",
    "export", "extends", "extern", "false", "final", "finally", "fn", "for", "from", "fun",
    "func", "function", "go", "if", "impl", "implements", "import", "in", "init", "inline",
    "interface", "internal", "is", "lambda", "lateinit", "let", "loop", "match", "mod", "mut",
    "namespace", "new", "nil", "null", "object", "open", "operator", "override", "package",
    "pass", "private", "protected", "pub", "public", "raise", "reified", "return", "sealed",
    "select", "self", "static", "struct", "super", "suspend", "switch", "this", "throw", "throws",
    "trait", "true", "try", "type", "typealias", "typeof", "unsafe", "use", "val", "var", "void",
    "when", "where", "while", "with", "yield", "None", "True", "False"
)

private val SQL_KEYWORDS = setOf(
    "select", "from", "where", "insert", "into", "values", "update", "set", "delete", "create",
    "table", "alter", "drop", "index", "view", "join", "inner", "left", "right", "outer", "full",
    "on", "as", "and", "or", "not", "null", "is", "in", "exists", "between", "like", "order",
    "by", "group", "having", "limit", "offset", "union", "all", "distinct", "case", "when",
    "then", "else", "end", "primary", "key", "foreign", "references", "default", "constraint",
    "begin", "commit", "rollback", "transaction", "count", "sum", "avg", "min", "max", "desc", "asc"
)

private val SHELL_KEYWORDS = setOf(
    "if", "then", "else", "elif", "fi", "for", "in", "do", "done", "while", "until", "case",
    "esac", "function", "return", "exit", "export", "local", "readonly", "set", "unset", "echo",
    "FROM", "RUN", "CMD", "ENTRYPOINT", "COPY", "ADD", "WORKDIR", "ENV", "ARG", "EXPOSE", "VOLUME", "USER"
)

private val JSON_LINE_REGEX = Regex("\"(?:\\\\.|[^\"\\\\])*\"|-?\\b\\d+(?:\\.\\d+)?(?:[eE][+-]?\\d+)?\\b|\\b(?:true|false|null)\\b")
private val XML_TOKEN_REGEX = Regex("<!--.*?-->|</?[A-Za-z_][\\w:.-]*|/?>|[A-Za-z_:][\\w:.-]*(?=\\s*=)|\"[^\"]*\"|'[^']*'")
private val CODE_LINE_REGEX = Regex(
    "(//.*$|#.*$|--.*$)|\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*'|`[^`]*`|@[A-Za-z_]\\w*|\\$[A-Za-z_][\\w{}]*|\\b0x[0-9A-Fa-f]+\\b|\\b\\d+(?:\\.\\d+)?\\b|\\b[A-Za-z_]\\w*\\b"
)
private val LOG_TIMESTAMP_REGEX = Regex("^\\s*(?:\\d{4}-\\d{2}-\\d{2}[T\\s])?\\d{2}:\\d{2}:\\d{2}(?:[.,]\\d+)?|\\b\\d{2}-\\d{2}\\s+\\d{2}:\\d{2}:\\d{2}\\.\\d+")
private val LOG_LEVEL_REGEX = Regex("\\b(FATAL|ERROR|SEVERE|EXCEPTION|FAIL|FAILED|WARN|WARNING|INFO|NOTICE|DEBUG|TRACE)\\b|\\b([FEWIDV])/(?=[A-Za-z])")

private fun nextNonWhitespaceChar(text: String, startIdx: Int): Char? {
    var i = startIdx
    while (i < text.length) {
        val c = text[i]
        if (!c.isWhitespace()) return c
        i++
    }
    return null
}

fun highlightSingleLine(
    line: String,
    lang: CodeLanguageKind,
    palette: SyntaxPalette,
    searchQuery: String = "",
    isActiveMatchLine: Boolean = false
): AnnotatedString = buildAnnotatedString {
    append(line)
    if (line.isNotEmpty()) {
        when (lang) {
            CodeLanguageKind.PLAIN -> {
                // Plain text: tidak diberi warna token, hanya highlight pencarian bila ada
            }
            CodeLanguageKind.JSON -> {
                JSON_LINE_REGEX.findAll(line).forEach { m ->
                    val v = m.value
                    val color = when {
                        v.startsWith("\"") -> if (nextNonWhitespaceChar(line, m.range.last + 1) == ':') palette.funcOrKey else palette.string
                        v == "true" || v == "false" || v == "null" -> palette.keyword
                        else -> palette.number
                    }
                    addStyle(SpanStyle(color = color), m.range.first, m.range.last + 1)
                }
            }
            CodeLanguageKind.XML_HTML -> {
                XML_TOKEN_REGEX.findAll(line).forEach { m ->
                    val v = m.value
                    val color = when {
                        v.startsWith("<!--") -> palette.comment
                        v.startsWith("<") || v.endsWith(">") -> palette.tag
                        v.startsWith("\"") || v.startsWith("'") -> palette.string
                        else -> palette.funcOrKey
                    }
                    addStyle(SpanStyle(color = color), m.range.first, m.range.last + 1)
                }
            }
            CodeLanguageKind.TOML_INI, CodeLanguageKind.YAML -> {
                val trimmed = line.trimStart()
                if (trimmed.startsWith("#") || trimmed.startsWith(";")) {
                    addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), 0, line.length)
                } else if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
                    addStyle(SpanStyle(color = palette.annotation, fontWeight = FontWeight.SemiBold), 0, line.length)
                } else {
                    val sepIdx = line.indexOfFirst { it == '=' || (lang == CodeLanguageKind.YAML && it == ':') }
                    if (sepIdx > 0) {
                        addStyle(SpanStyle(color = palette.funcOrKey, fontWeight = FontWeight.Medium), 0, sepIdx)
                        val rest = line.substring(sepIdx + 1)
                        val commentIdx = rest.indexOf(" #")
                        val valEnd = if (commentIdx >= 0) sepIdx + 1 + commentIdx else line.length
                        val rawVal = line.substring(sepIdx + 1, valEnd).trim()
                        val valColor = when {
                            rawVal.startsWith("\"") || rawVal.startsWith("'") -> palette.string
                            rawVal.equals("true", true) || rawVal.equals("false", true) || rawVal.equals("null", true) -> palette.keyword
                            rawVal.toDoubleOrNull() != null -> palette.number
                            else -> palette.string
                        }
                        if (valEnd > sepIdx + 1) {
                            addStyle(SpanStyle(color = valColor), sepIdx + 1, valEnd)
                        }
                        if (commentIdx >= 0) {
                            addStyle(SpanStyle(color = palette.comment), valEnd, line.length)
                        }
                    }
                }
            }
            CodeLanguageKind.LOG -> {
                LOG_TIMESTAMP_REGEX.find(line)?.let { m ->
                    addStyle(SpanStyle(color = palette.comment), m.range.first, m.range.last + 1)
                }
                var lineSeverityColor: Color? = null
                LOG_LEVEL_REGEX.findAll(line).forEach { m ->
                    val lvl = (m.groups[1]?.value ?: m.groups[2]?.value).orEmpty().uppercase()
                    val c = when (lvl) {
                        "FATAL", "ERROR", "SEVERE", "EXCEPTION", "FAIL", "FAILED", "F", "E" -> palette.logError
                        "WARN", "WARNING", "W" -> palette.logWarn
                        "INFO", "NOTICE", "I" -> palette.logInfo
                        else -> palette.typeName
                    }
                    if (lineSeverityColor == null && (c == palette.logError || c == palette.logWarn)) {
                        lineSeverityColor = c
                    }
                    addStyle(SpanStyle(color = c, fontWeight = FontWeight.Bold), m.range.first, m.range.last + 1)
                }
                if (lineSeverityColor == palette.logError && (line.contains("Exception") || line.trimStart().startsWith("at "))) {
                    addStyle(SpanStyle(color = palette.logError.copy(alpha = 0.9f)), 0, line.length)
                }
            }
            CodeLanguageKind.MARKDOWN -> {
                val trimmed = line.trimStart()
                when {
                    trimmed.startsWith("#") -> addStyle(SpanStyle(color = palette.funcOrKey, fontWeight = FontWeight.Bold), 0, line.length)
                    trimmed.startsWith(">") -> addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), 0, line.length)
                    trimmed.startsWith("```") -> addStyle(SpanStyle(color = palette.annotation), 0, line.length)
                    else -> {
                        Regex("`[^`]+`|\\*\\*[^*]+\\*\\*|\\[[^\\]]+\\]\\([^)]+\\)").findAll(line).forEach { m ->
                            val v = m.value
                            val style = when {
                                v.startsWith("`") -> SpanStyle(color = palette.string)
                                v.startsWith("**") -> SpanStyle(color = palette.keyword, fontWeight = FontWeight.Bold)
                                else -> SpanStyle(color = palette.funcOrKey, textDecoration = TextDecoration.Underline)
                            }
                            addStyle(style, m.range.first, m.range.last + 1)
                        }
                    }
                }
            }
            else -> {
                val usesHashComment = lang in setOf(CodeLanguageKind.PYTHON, CodeLanguageKind.SHELL, CodeLanguageKind.RUBY)
                val usesSqlComment = lang in setOf(CodeLanguageKind.SQL, CodeLanguageKind.LUA)
                for (m in CODE_LINE_REGEX.findAll(line)) {
                    val v = m.value
                    val isComment = (v.startsWith("//") && !usesHashComment && !usesSqlComment) ||
                        (v.startsWith("#") && usesHashComment) ||
                        (v.startsWith("--") && usesSqlComment)
                    if (isComment) {
                        addStyle(SpanStyle(color = palette.comment, fontStyle = FontStyle.Italic), m.range.first, line.length)
                        break
                    }
                    val color: Color? = when {
                        v.startsWith("\"") || v.startsWith("'") || v.startsWith("`") -> palette.string
                        v.startsWith("@") -> palette.annotation
                        v.startsWith("$") -> palette.funcOrKey
                        v[0].isDigit() -> palette.number
                        lang == CodeLanguageKind.SQL && v.lowercase() in SQL_KEYWORDS -> palette.keyword
                        lang == CodeLanguageKind.SHELL && (v in SHELL_KEYWORDS || v.lowercase() in SHELL_KEYWORDS) -> palette.keyword
                        v in COMMON_KEYWORDS -> palette.keyword
                        v[0].isUpperCase() && v.length > 1 -> palette.typeName
                        nextNonWhitespaceChar(line, m.range.last + 1) == '(' -> palette.funcOrKey
                        else -> null
                    }
                    if (color != null) {
                        val bold = color == palette.keyword
                        addStyle(
                            SpanStyle(color = color, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal),
                            m.range.first,
                            m.range.last + 1
                        )
                    }
                }
            }
        }
    }

    // Highlight query pencarian bila aktif
    if (searchQuery.isNotEmpty() && line.isNotEmpty()) {
        var idx = line.indexOf(searchQuery, startIndex = 0, ignoreCase = true)
        val bg = if (isActiveMatchLine) palette.searchActiveBg else palette.searchHitBg
        while (idx >= 0) {
            addStyle(
                SpanStyle(background = bg, fontWeight = FontWeight.SemiBold),
                idx,
                (idx + searchQuery.length).coerceAtMost(line.length)
            )
            idx = line.indexOf(searchQuery, startIndex = idx + searchQuery.length, ignoreCase = true)
        }
    }
}

/**
 * VisualTransformation 1:1 (tanpa mengubah panjang karakter) agar BasicTextField di mode Edit
 * tetap mendapat syntax highlighting ringan untuk file berukuran wajar (<= 80 KB).
 */
class CodeSyntaxVisualTransformation(
    private val lang: CodeLanguageKind,
    private val palette: SyntaxPalette,
    private val searchQuery: String = ""
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty() || raw.length > 80_000) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val highlighted = buildAnnotatedString {
            val lines = raw.split('\n')
            lines.forEachIndexed { idx, line ->
                append(highlightSingleLine(line, lang, palette, searchQuery))
                if (idx < lines.lastIndex) append('\n')
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
    }
}

// ================= Markdown Rendered Helper =================

private val MD_INLINE_RE = Regex("\\*\\*([^*]+)\\*\\*|\\*([^*]+)\\*|`([^`]+)`|\\[([^\\]]+)\\]\\(([^)]+)\\)")

fun renderMarkdownRich(src: String, palette: SyntaxPalette): AnnotatedString = buildAnnotatedString {
    fun AnnotatedString.Builder.appendMdInline(line: String) {
        var last = 0
        MD_INLINE_RE.findAll(line).forEach { m ->
            if (m.range.first > last) append(line.substring(last, m.range.first))
            when {
                m.groups[1] != null -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
                m.groups[2] != null -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(m.groupValues[2]) }
                m.groups[3] != null -> withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        color = palette.string,
                        background = palette.gutterBg
                    )
                ) { append(" ${m.groupValues[3]} ") }
                else -> withStyle(SpanStyle(color = palette.funcOrKey, textDecoration = TextDecoration.Underline)) {
                    append(m.groupValues[4])
                }
            }
            last = m.range.last + 1
        }
        if (last < line.length) append(line.substring(last))
    }

    var inFence = false
    for (raw in src.lineSequence()) {
        val line = raw.trimEnd()
        if (line.trimStart().startsWith("```")) {
            inFence = !inFence
            continue
        }
        if (inFence) {
            withStyle(SpanStyle(fontFamily = FontFamily.Monospace, color = palette.typeName, background = palette.gutterBg)) {
                append("  $line")
            }
            append("\n")
            continue
        }
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("#") -> {
                val lvl = trimmed.takeWhile { it == '#' }.length.coerceIn(1, 6)
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = (19 - lvl * 2).coerceAtLeast(12).sp, color = palette.funcOrKey)) {
                    appendMdInline(trimmed.drop(lvl).trim())
                }
                append("\n")
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("+ ") -> {
                append("  • ")
                appendMdInline(trimmed.drop(2))
                append("\n")
            }
            trimmed.startsWith(">") -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = palette.comment)) {
                    append("▎ ")
                    appendMdInline(trimmed.drop(1).trim())
                    append("\n")
                }
            }
            trimmed.matches(Regex("^(-{3,}|\\*{3,}|_{3,})$")) -> {
                withStyle(SpanStyle(color = palette.gutterText)) { append("────────────────────────\n") }
            }
            else -> {
                appendMdInline(line)
                append("\n")
            }
        }
    }
}

// ================= Komponen 1: Code & Text Preview Card (Untuk Panel Kanan PreviewPane) =================

@Composable
fun CodeTextPreviewSection(
    file: File,
    snapshot: LoadedCodeSnapshot,
    borderColor: Color,
    accentBlue: Color = Color(0xFF0067C0),
    onOpenEditor: (File) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val palette = rememberSyntaxPalette()
    val lang = remember(file.name) { detectCodeLanguage(file.name) }

    var wordWrap by remember { mutableStateOf(false) }
    var showLineNumbers by remember { mutableStateOf(true) }
    var useFormattedMode by remember(file.absolutePath) {
        mutableStateOf(lang == CodeLanguageKind.MARKDOWN || (lang == CodeLanguageKind.JSON && snapshot.formattedJson != null))
    }
    var showMiniFind by remember(file.absolutePath) { mutableStateOf(false) }
    var findQuery by remember(file.absolutePath) { mutableStateOf("") }

    if (snapshot.isBinarySuspect) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                tr("File ini terdeteksi berisi data biner, bukan teks biasa."),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                modifier = Modifier.padding(10.dp)
            )
        }
        return
    }

    val displayedText = remember(snapshot, lang, useFormattedMode) {
        if (lang == CodeLanguageKind.JSON && useFormattedMode && snapshot.formattedJson != null) {
            snapshot.formattedJson
        } else {
            snapshot.rawText
        }
    }

    val lines = remember(displayedText) {
        if (displayedText.isEmpty()) listOf("") else displayedText.split('\n')
    }

    val matchedLineIndices = remember(lines, findQuery) {
        if (findQuery.isBlank()) emptyList()
        else lines.mapIndexedNotNull { idx, line -> if (line.contains(findQuery, ignoreCase = true)) idx else null }
    }
    var activeMatchCursor by remember(matchedLineIndices) { mutableStateOf(0) }
    val listState = rememberLazyListState()

    LaunchedEffect(activeMatchCursor, matchedLineIndices) {
        if (matchedLineIndices.isNotEmpty()) {
            val targetLine = matchedLineIndices[activeMatchCursor.coerceIn(0, matchedLineIndices.lastIndex)]
            listState.animateScrollToItem(targetLine)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
        // Header badge bahasa + meta baris/EOL + tombol aksi cepat
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = accentBlue.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        lang.badge,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = accentBlue,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    "${lines.size}${if (snapshot.isTruncated) "+" else ""} ln · ${snapshot.lineEnding}",
                    fontSize = 10.sp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (lang == CodeLanguageKind.MARKDOWN || (lang == CodeLanguageKind.JSON && snapshot.formattedJson != null)) {
                    IconButton(
                        onClick = { useFormattedMode = !useFormattedMode },
                        modifier = Modifier.size(26.dp)
                    ) {
                        Icon(
                            if (useFormattedMode) Icons.Rounded.Code else Icons.Rounded.AutoFixHigh,
                            contentDescription = tr("Format / Raw"),
                            tint = if (useFormattedMode) accentBlue else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
                IconButton(
                    onClick = { showMiniFind = !showMiniFind; if (!showMiniFind) findQuery = "" },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        Icons.Rounded.Search,
                        contentDescription = tr("Search"),
                        tint = if (showMiniFind) accentBlue else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(
                    onClick = { wordWrap = !wordWrap },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        Icons.AutoMirrored.Rounded.WrapText,
                        contentDescription = tr("Word Wrap"),
                        tint = if (wordWrap) accentBlue else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(
                    onClick = { showLineNumbers = !showLineNumbers },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        Icons.Rounded.FormatListNumbered,
                        contentDescription = tr("Line Numbers"),
                        tint = if (showLineNumbers) accentBlue else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(displayedText))
                        Toast.makeText(context, tr("Teks disalin ke clipboard"), Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        Icons.Rounded.ContentCopy,
                        contentDescription = tr("Copy"),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }

        // Bar pencarian mini di dalam PreviewPane
        if (showMiniFind) {
            Surface(
                color = palette.gutterBg,
                shape = RoundedCornerShape(6.dp),
                border = BorderStroke(1.dp, borderColor),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(14.dp), tint = palette.gutterText)
                    BasicTextField(
                        value = findQuery,
                        onValueChange = { findQuery = it; activeMatchCursor = 0 },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 11.sp, color = palette.codeText, fontFamily = FontFamily.Monospace),
                        cursorBrush = SolidColor(accentBlue),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            if (findQuery.isEmpty()) {
                                Text(tr("Cari teks..."), fontSize = 11.sp, color = palette.gutterText)
                            }
                            inner()
                        }
                    )
                    if (findQuery.isNotEmpty()) {
                        Text(
                            if (matchedLineIndices.isEmpty()) "0" else "${activeMatchCursor + 1}/${matchedLineIndices.size}",
                            fontSize = 10.sp,
                            color = palette.gutterText
                        )
                        IconButton(
                            onClick = {
                                if (matchedLineIndices.isNotEmpty()) {
                                    activeMatchCursor = (activeMatchCursor - 1 + matchedLineIndices.size) % matchedLineIndices.size
                                }
                            },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                        IconButton(
                            onClick = {
                                if (matchedLineIndices.isNotEmpty()) {
                                    activeMatchCursor = (activeMatchCursor + 1) % matchedLineIndices.size
                                }
                            },
                            modifier = Modifier.size(20.dp)
                        ) {
                            Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        // Body kode / Markdown
        Surface(
            color = palette.codeBg,
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.fillMaxWidth().height(340.dp)
        ) {
            if (displayedText.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(tr("(File kosong)"), fontSize = 11.sp, color = palette.gutterText)
                }
            } else if (lang == CodeLanguageKind.MARKDOWN && useFormattedMode && findQuery.isBlank()) {
                val renderedMd = remember(displayedText, palette) { renderMarkdownRich(displayedText, palette) }
                SelectionContainer {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(renderedMd, fontSize = 12.sp, color = palette.codeText, lineHeight = 17.sp)
                    }
                }
            } else {
                val gutterDigits = remember(lines.size) { lines.size.toString().length.coerceAtLeast(2) }
                val gutterWidthDp = remember(gutterDigits) { (gutterDigits * 8 + 14).dp }
                val activeMatchLine = matchedLineIndices.getOrNull(activeMatchCursor) ?: -1
                val horizScroll = rememberScrollState()

                SelectionContainer {
                    val listModifier = if (wordWrap) {
                        Modifier.fillMaxSize()
                    } else {
                        Modifier.fillMaxSize().horizontalScroll(horizScroll)
                    }
                    LazyColumn(
                        state = listState,
                        modifier = listModifier,
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        itemsIndexed(lines) { idx, lineText ->
                            val isActiveHit = idx == activeMatchLine
                            Row(
                                modifier = Modifier
                                    .then(if (wordWrap) Modifier.fillMaxWidth() else Modifier)
                                    .background(if (isActiveHit) accentBlue.copy(alpha = 0.14f) else Color.Transparent),
                                verticalAlignment = Alignment.Top
                            ) {
                                if (showLineNumbers) {
                                    Text(
                                        text = "${idx + 1}",
                                        fontSize = 10.sp,
                                        lineHeight = 15.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = palette.gutterText,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier
                                            .width(gutterWidthDp)
                                            .background(palette.gutterBg)
                                            .padding(end = 6.dp, start = 4.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                } else {
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                val styledLine = remember(lineText, lang, palette, findQuery, isActiveHit) {
                                    highlightSingleLine(lineText, lang, palette, findQuery, isActiveHit)
                                }
                                Text(
                                    text = styledLine,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp,
                                    color = palette.codeText,
                                    fontFamily = FontFamily.Monospace,
                                    softWrap = wordWrap,
                                    modifier = Modifier.padding(end = 10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        if (snapshot.isTruncated) {
            Text(
                tr("Menampilkan 24 KB pertama di pratinjau cepat. Buka Viewer/Editor penuh untuk seluruh isi."),
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.58f)
            )
        }

        if (snapshot.jsonFact != null) {
            Text("JSON: ${snapshot.jsonFact}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
        }

        OutlinedButton(
            onClick = { onOpenEditor(file) },
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.OpenInFull, contentDescription = null, modifier = Modifier.size(15.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(tr("Buka Code Viewer & Editor"), fontSize = 12.sp)
        }
    }
}

// ================= Komponen 2: Full-Screen Desktop-Grade Code Viewer & Editor Dialog =================

@Composable
fun CodeEditorDialog(
    fileName: String,
    initialContent: String,
    isLoading: Boolean,
    cardBg: Color,
    borderColor: Color,
    accentBlue: Color = Color(0xFF0067C0),
    subtitleBadge: String? = null,
    startInEditMode: Boolean = false,
    onDismiss: () -> Unit,
    onSave: suspend (String) -> Pair<Boolean, String>
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val palette = rememberSyntaxPalette()
    val lang = remember(fileName) { detectCodeLanguage(fileName) }

    var isEditMode by remember { mutableStateOf(startInEditMode) }
    var tfValue by remember(initialContent) { mutableStateOf(TextFieldValue(initialContent)) }
    var savedBaseline by remember(initialContent) { mutableStateOf(initialContent) }
    val isDirty = tfValue.text != savedBaseline

    var wordWrap by remember { mutableStateOf(true) }
    var showLineNumbers by remember { mutableStateOf(true) }
    var fontSizeSp by remember { mutableStateOf(13) }
    var renderMarkdownMode by remember { mutableStateOf(false) }

    var showFindBar by remember { mutableStateOf(false) }
    var showReplaceRow by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var showDiscardConfirm by remember { mutableStateOf(false) }

    val textContent = tfValue.text
    val lines = remember(textContent) {
        if (textContent.isEmpty()) listOf("") else textContent.split('\n')
    }

    // Hitung posisi kursor (Ln, Col)
    val cursorLineAndCol = remember(tfValue.selection, textContent) {
        val pos = tfValue.selection.start.coerceIn(0, textContent.length)
        var ln = 1
        var lastNewline = -1
        for (i in 0 until pos) {
            if (textContent[i] == '\n') {
                ln++
                lastNewline = i
            }
        }
        ln to (pos - lastNewline)
    }

    // Daftar offset kemunculan query pencarian
    val matchRanges = remember(textContent, findQuery) {
        if (findQuery.isEmpty()) emptyList()
        else {
            val out = ArrayList<IntRange>()
            var idx = textContent.indexOf(findQuery, 0, ignoreCase = true)
            while (idx >= 0 && out.size < 2000) {
                out.add(idx until (idx + findQuery.length))
                idx = textContent.indexOf(findQuery, idx + findQuery.length, ignoreCase = true)
            }
            out
        }
    }
    var activeMatchIdx by remember(matchRanges) { mutableStateOf(0) }

    val viewerListState = rememberLazyListState()

    fun jumpToMatch(index: Int) {
        if (matchRanges.isEmpty()) return
        val safeIdx = ((index % matchRanges.size) + matchRanges.size) % matchRanges.size
        activeMatchIdx = safeIdx
        val range = matchRanges[safeIdx]
        if (isEditMode) {
            tfValue = tfValue.copy(selection = TextRange(range.first, range.last + 1))
        } else {
            val lineNum = textContent.substring(0, range.first.coerceAtMost(textContent.length)).count { it == '\n' }
            scope.launch { viewerListState.animateScrollToItem(lineNum) }
        }
    }

    fun insertSnippet(snippet: String, cursorOffsetBack: Int = 0) {
        val start = tfValue.selection.min.coerceIn(0, tfValue.text.length)
        val end = tfValue.selection.max.coerceIn(0, tfValue.text.length)
        val updated = tfValue.text.substring(0, start) + snippet + tfValue.text.substring(end)
        val newCursor = (start + snippet.length - cursorOffsetBack).coerceIn(0, updated.length)
        tfValue = TextFieldValue(updated, TextRange(newCursor))
    }

    fun requestClose() {
        if (isDirty && !isLoading) showDiscardConfirm = true else onDismiss()
    }

    Dialog(
        onDismissRequest = { requestClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            shape = RoundedCornerShape(12.dp),
            color = cardBg,
            border = BorderStroke(1.dp, borderColor)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // 1. Top Toolbar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.Code,
                        contentDescription = null,
                        tint = accentBlue,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isDirty) "$fileName *" else fileName,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Surface(color = accentBlue.copy(alpha = 0.14f), shape = RoundedCornerShape(4.dp)) {
                                Text(
                                    lang.badge,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = accentBlue,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            if (subtitleBadge != null) {
                                Surface(color = Color(0xFF0288D1).copy(alpha = 0.15f), shape = RoundedCornerShape(4.dp)) {
                                    Text(
                                        subtitleBadge,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color(0xFF0288D1),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Mode Switch: Viewer vs Editor
                    FilterChip(
                        selected = !isEditMode,
                        onClick = { isEditMode = false },
                        label = { Text(tr("Preview"), fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Visibility, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        modifier = Modifier.height(30.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    FilterChip(
                        selected = isEditMode,
                        onClick = { isEditMode = true; renderMarkdownMode = false },
                        label = { Text(tr("Edit"), fontSize = 11.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(14.dp)) },
                        modifier = Modifier.height(30.dp)
                    )

                    if (!isEditMode && lang == CodeLanguageKind.MARKDOWN) {
                        Spacer(modifier = Modifier.width(6.dp))
                        FilterChip(
                            selected = renderMarkdownMode,
                            onClick = { renderMarkdownMode = !renderMarkdownMode },
                            label = { Text("MD", fontSize = 11.sp) },
                            modifier = Modifier.height(30.dp)
                        )
                    }

                    if (isEditMode && lang == CodeLanguageKind.JSON) {
                        IconButton(
                            onClick = {
                                val trimmed = tfValue.text.trim()
                                val pretty = try {
                                    when {
                                        trimmed.startsWith("{") -> JSONObject(trimmed).toString(2).replace("\\/", "/")
                                        trimmed.startsWith("[") -> JSONArray(trimmed).toString(2).replace("\\/", "/")
                                        else -> null
                                    }
                                } catch (_: Exception) { null }
                                if (pretty != null) {
                                    tfValue = TextFieldValue(pretty, TextRange(0))
                                } else {
                                    Toast.makeText(context, tr("JSON tidak valid untuk diformat"), Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = tr("Format JSON"), modifier = Modifier.size(18.dp))
                        }
                    }

                    IconButton(onClick = { showFindBar = !showFindBar }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = tr("Search"),
                            tint = if (showFindBar) accentBlue else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { wordWrap = !wordWrap }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.AutoMirrored.Rounded.WrapText,
                            contentDescription = tr("Word Wrap"),
                            tint = if (wordWrap) accentBlue else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { showLineNumbers = !showLineNumbers }, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.Rounded.FormatListNumbered,
                            contentDescription = tr("Line Numbers"),
                            tint = if (showLineNumbers) accentBlue else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(onClick = { fontSizeSp = (fontSizeSp - 1).coerceAtLeast(10) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.TextDecrease, contentDescription = tr("Perkecil Font"), modifier = Modifier.size(17.dp))
                    }
                    IconButton(onClick = { fontSizeSp = (fontSizeSp + 1).coerceAtMost(20) }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Rounded.TextIncrease, contentDescription = tr("Perbesar Font"), modifier = Modifier.size(17.dp))
                    }
                    IconButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(tfValue.text))
                            Toast.makeText(context, tr("Teks disalin ke clipboard"), Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = tr("Copy"), modifier = Modifier.size(17.dp))
                    }

                    Spacer(modifier = Modifier.width(6.dp))
                    TextButton(onClick = { requestClose() }) { Text(tr("Tutup")) }
                    Spacer(modifier = Modifier.width(4.dp))
                    Button(
                        enabled = !isLoading && !isSaving && (isDirty || isEditMode),
                        onClick = {
                            scope.launch {
                                isSaving = true
                                val (ok, msg) = onSave(tfValue.text)
                                isSaving = false
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                if (ok) {
                                    savedBaseline = tfValue.text
                                }
                            }
                        }
                    ) {
                        if (isSaving) {
                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(tr("Save"))
                    }
                }

                HorizontalDivider(color = borderColor)

                // 2. Find & Replace Bar
                if (showFindBar) {
                    Surface(color = palette.gutterBg, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = findQuery,
                                    onValueChange = { findQuery = it; activeMatchIdx = 0 },
                                    placeholder = { Text(tr("Cari teks..."), fontSize = 12.sp) },
                                    singleLine = true,
                                    textStyle = TextStyle(fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                                    modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                )
                                Text(
                                    if (matchRanges.isEmpty()) "0/0" else "${activeMatchIdx + 1}/${matchRanges.size}",
                                    fontSize = 12.sp,
                                    color = palette.gutterText
                                )
                                IconButton(onClick = { jumpToMatch(activeMatchIdx - 1) }, enabled = matchRanges.isNotEmpty(), modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = tr("Prev"))
                                }
                                IconButton(onClick = { jumpToMatch(activeMatchIdx + 1) }, enabled = matchRanges.isNotEmpty(), modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = tr("Next"))
                                }
                                if (isEditMode) {
                                    FilterChip(
                                        selected = showReplaceRow,
                                        onClick = { showReplaceRow = !showReplaceRow },
                                        label = { Text(tr("Replace"), fontSize = 11.sp) }
                                    )
                                }
                                IconButton(onClick = { showFindBar = false; findQuery = "" }, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Rounded.Close, contentDescription = tr("Tutup"), modifier = Modifier.size(18.dp))
                                }
                            }

                            if (isEditMode && showReplaceRow) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = replaceQuery,
                                        onValueChange = { replaceQuery = it },
                                        placeholder = { Text(tr("Ganti dengan..."), fontSize = 12.sp) },
                                        singleLine = true,
                                        textStyle = TextStyle(fontSize = 12.sp, fontFamily = FontFamily.Monospace),
                                        modifier = Modifier.weight(1f).heightIn(min = 44.dp)
                                    )
                                    OutlinedButton(
                                        enabled = matchRanges.isNotEmpty(),
                                        onClick = {
                                            val r = matchRanges.getOrNull(activeMatchIdx) ?: return@OutlinedButton
                                            val updated = textContent.substring(0, r.first) + replaceQuery + textContent.substring(r.last + 1)
                                            tfValue = TextFieldValue(updated, TextRange(r.first + replaceQuery.length))
                                        }
                                    ) { Text(tr("Replace"), fontSize = 12.sp) }
                                    Button(
                                        enabled = findQuery.isNotEmpty() && matchRanges.isNotEmpty(),
                                        onClick = {
                                            val count = matchRanges.size
                                            val updated = textContent.replace(findQuery, replaceQuery, ignoreCase = true)
                                            tfValue = TextFieldValue(updated, TextRange(0))
                                            Toast.makeText(context, "$count item diganti", Toast.LENGTH_SHORT).show()
                                        }
                                    ) { Text(tr("Replace All"), fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = borderColor)
                }

                // 3. Quick Coding Accessory Bar (Sangat membantu di layar sentuh Tablet!)
                if (isEditMode && !isLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.gutterBg)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val quickKeys = listOf(
                            "⇥ Tab" to ("    " to 0),
                            "{ }" to ("{}" to 1),
                            "( )" to ("()" to 1),
                            "[ ]" to ("[]" to 1),
                            "\" \"" to ("\"\"" to 1),
                            "' '" to ("''" to 1),
                            "=" to (" = " to 0),
                            "->" to (" -> " to 0),
                            ";" to (";" to 0),
                            "/" to ("/" to 0)
                        )
                        quickKeys.forEach { (label, pair) ->
                            Surface(
                                color = palette.codeBg,
                                shape = RoundedCornerShape(5.dp),
                                border = BorderStroke(1.dp, borderColor),
                                modifier = Modifier.clickable { insertSnippet(pair.first, pair.second) }
                            ) {
                                Text(
                                    label,
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.codeText,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = borderColor)
                }

                // 4. Main Content Area
                Box(modifier = Modifier.weight(1f).fillMaxWidth().background(palette.codeBg)) {
                    if (isLoading) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = accentBlue)
                        }
                    } else if (!isEditMode && lang == CodeLanguageKind.MARKDOWN && renderMarkdownMode && findQuery.isBlank()) {
                        val md = remember(textContent, palette) { renderMarkdownRich(textContent, palette) }
                        SelectionContainer {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(18.dp)
                            ) {
                                Text(md, fontSize = (fontSizeSp + 1).sp, lineHeight = (fontSizeSp + 7).sp, color = palette.codeText)
                            }
                        }
                    } else if (!isEditMode) {
                        // High-Performance 120fps LazyColumn Code Viewer dengan Line Numbers selalu rata per baris
                        val gutterDigits = remember(lines.size) { lines.size.toString().length.coerceAtLeast(3) }
                        val gutterWidthDp = remember(gutterDigits, fontSizeSp) { (gutterDigits * (fontSizeSp * 0.68f).toInt() + 18).dp }
                        val activeLineIdx = remember(matchRanges, activeMatchIdx, textContent) {
                            val r = matchRanges.getOrNull(activeMatchIdx)
                            if (r == null) -1 else textContent.substring(0, r.first.coerceAtMost(textContent.length)).count { it == '\n' }
                        }
                        val hScroll = rememberScrollState()

                        SelectionContainer {
                            val mod = if (wordWrap) Modifier.fillMaxSize() else Modifier.fillMaxSize().horizontalScroll(hScroll)
                            LazyColumn(
                                state = viewerListState,
                                modifier = mod,
                                contentPadding = PaddingValues(vertical = 8.dp)
                            ) {
                                itemsIndexed(lines) { idx, lineText ->
                                    val isHitLine = idx == activeLineIdx
                                    Row(
                                        modifier = Modifier
                                            .then(if (wordWrap) Modifier.fillMaxWidth() else Modifier)
                                            .background(if (isHitLine) accentBlue.copy(alpha = 0.16f) else Color.Transparent),
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        if (showLineNumbers) {
                                            Text(
                                                text = "${idx + 1}",
                                                fontSize = (fontSizeSp - 1).sp,
                                                lineHeight = (fontSizeSp + 5).sp,
                                                fontFamily = FontFamily.Monospace,
                                                color = palette.gutterText,
                                                textAlign = TextAlign.End,
                                                modifier = Modifier
                                                    .width(gutterWidthDp)
                                                    .background(palette.gutterBg)
                                                    .padding(end = 8.dp, start = 6.dp)
                                            )
                                            Spacer(modifier = Modifier.width(10.dp))
                                        } else {
                                            Spacer(modifier = Modifier.width(12.dp))
                                        }
                                        val styled = remember(lineText, lang, palette, findQuery, isHitLine) {
                                            highlightSingleLine(lineText, lang, palette, findQuery, isHitLine)
                                        }
                                        Text(
                                            text = styled,
                                            fontSize = fontSizeSp.sp,
                                            lineHeight = (fontSizeSp + 5).sp,
                                            color = palette.codeText,
                                            fontFamily = FontFamily.Monospace,
                                            softWrap = wordWrap,
                                            modifier = Modifier.padding(end = 16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // Mode Edit: Live Syntax VisualTransformation + Synchronized Scrollable Gutter
                        val vScroll = rememberScrollState()
                        val hScroll = rememberScrollState()
                        val visualTransform = remember(lang, palette, findQuery) {
                            CodeSyntaxVisualTransformation(lang, palette, findQuery)
                        }
                        val gutterDigits = remember(lines.size) { lines.size.toString().length.coerceAtLeast(3) }
                        val gutterWidthDp = remember(gutterDigits, fontSizeSp) { (gutterDigits * (fontSizeSp * 0.68f).toInt() + 18).dp }
                        val gutterString = remember(lines.size) {
                            buildString(lines.size * 5) {
                                for (i in 1..lines.size) {
                                    append(i)
                                    if (i < lines.size) append('\n')
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(vScroll)
                        ) {
                            if (showLineNumbers && (!wordWrap || lines.size <= 4000)) {
                                Text(
                                    text = gutterString,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp + 6).sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = palette.gutterText,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier
                                        .width(gutterWidthDp)
                                        .fillMaxHeight()
                                        .background(palette.gutterBg)
                                        .padding(top = 10.dp, bottom = 10.dp, end = 8.dp, start = 6.dp)
                                )
                            }
                            BasicTextField(
                                value = tfValue,
                                onValueChange = { tfValue = it },
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = fontSizeSp.sp,
                                    lineHeight = (fontSizeSp + 6).sp,
                                    color = palette.codeText
                                ),
                                cursorBrush = SolidColor(accentBlue),
                                visualTransformation = visualTransform,
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 500.dp)
                                    .then(if (!wordWrap) Modifier.horizontalScroll(hScroll) else Modifier)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // 5. Status Bar ala VS Code / Desktop Editor
                HorizontalDivider(color = borderColor)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(palette.gutterBg)
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (isEditMode) "Ln ${cursorLineAndCol.first}, Col ${cursorLineAndCol.second}" else tr("Read-Only Preview"),
                            fontSize = 11.sp,
                            color = palette.gutterText,
                            fontFamily = FontFamily.Monospace
                        )
                        Text(
                            "${lines.size} lines · ${formatSize(textContent.toByteArray(StandardCharsets.UTF_8).size.toLong())}",
                            fontSize = 11.sp,
                            color = palette.gutterText
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("UTF-8", fontSize = 11.sp, color = palette.gutterText)
                        Text("${fontSizeSp}sp", fontSize = 11.sp, color = palette.gutterText)
                        Text(lang.badge, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = accentBlue)
                    }
                }
            }
        }
    }

    if (showDiscardConfirm) {
        AlertDialog(
            onDismissRequest = { showDiscardConfirm = false },
            title = { Text(tr("Perubahan belum disimpan")) },
            text = { Text(tr("Ada perubahan yang belum disimpan. Tutup tanpa menyimpan?"), fontSize = 13.sp) },
            confirmButton = {
                TextButton(onClick = { showDiscardConfirm = false; onDismiss() }) {
                    Text(tr("Buang Perubahan"), color = Color(0xFFE53935))
                }
            },
            dismissButton = {
                TextButton(onClick = { showDiscardConfirm = false }) { Text(tr("Batal")) }
            }
        )
    }
}
