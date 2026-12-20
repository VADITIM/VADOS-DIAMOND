package com.vaditim.notes.vault

data class CodeLanguage(
    val name: String,
    val keywords: Set<String>,
    val types: Set<String> = emptySet(),
    val lineComments: List<String> = emptyList(),
    val blockComment: Pair<String, String>? = null,
    val quotes: String = "\"'",
    val isCaseFree: Boolean = false,
)

object CodeLanguages {
    private val cStyle = listOf("//")
    private val cBlock = "/*" to "*/"
    private val hashLine = listOf("#")

    private fun words(text: String): Set<String> = text.split(' ').filter { it.isNotEmpty() }.toSet()

    private val kotlin = CodeLanguage(
        "kotlin",
        words("package import class interface object fun val var if else when for while do return break continue try catch finally throw is in as by get set init constructor companion data enum sealed open abstract override private protected public internal inline suspend lateinit const typealias this super null true false where out vararg reified operator infix tailrec annotation value"),
        words("Int Long Short Byte Float Double Boolean Char String Unit Any Nothing List Map Set Array MutableList MutableMap MutableSet Pair"),
        cStyle, cBlock, "\"'",
    )
    private val swift = CodeLanguage(
        "swift",
        words("import class struct enum protocol extension func var let if else guard switch case default for while repeat return break continue throw throws rethrows try catch do in is as self Self super nil true false init deinit static private fileprivate internal public open override mutating where async await some any inout defer"),
        words("Int Double Float Bool String Character Array Dictionary Set Optional Void Any"),
        cStyle, cBlock, "\"",
    )
    private val java = CodeLanguage(
        "java",
        words("package import class interface enum extends implements new return if else switch case default for while do break continue try catch finally throw throws static final abstract public private protected void this super null true false instanceof synchronized volatile transient var record"),
        words("int long short byte float double boolean char String Object Integer List Map Set"),
        cStyle, cBlock,
    )
    private val javascript = CodeLanguage(
        "javascript",
        words("import export from default function return if else switch case for while do break continue try catch finally throw new delete typeof instanceof in of var let const class extends super this null undefined true false async await yield static get set"),
        words("Array Object String Number Boolean Promise Map Set Date JSON Math console window document"),
        cStyle, cBlock, "\"'`",
    )
    private val typescript = javascript.copy(
        name = "typescript",
        keywords = javascript.keywords + words("interface type enum implements namespace declare readonly private public protected abstract as keyof unknown never any"),
        types = javascript.types + words("string number boolean void object Record Partial"),
    )
    private val python = CodeLanguage(
        "python",
        words("def class return if elif else for while break continue pass import from as with try except finally raise lambda yield global nonlocal assert del in is not and or None True False async await match case self"),
        words("int float str bool list dict set tuple bytes object print len range"),
        hashLine, null, "\"'",
    )
    private val rust = CodeLanguage(
        "rust",
        words("fn let mut const static struct enum trait impl pub use mod crate super self Self match if else loop while for in return break continue as ref move where async await dyn unsafe extern type true false"),
        words("i8 i16 i32 i64 i128 isize u8 u16 u32 u64 u128 usize f32 f64 bool char str String Vec Option Result Box Some None Ok Err"),
        cStyle, cBlock, "\"",
    )
    private val go = CodeLanguage(
        "go",
        words("package import func var const type struct interface map chan go defer select switch case default if else for range return break continue fallthrough goto nil true false"),
        words("int int8 int16 int32 int64 uint uint8 uint16 uint32 uint64 float32 float64 string bool byte rune error any"),
        cStyle, cBlock, "\"'`",
    )
    private val c = CodeLanguage(
        "c",
        words("auto break case const continue default do else enum extern for goto if inline register restrict return sizeof static struct switch typedef union volatile while include define ifdef ifndef endif class namespace template typename public private protected virtual override new delete this nullptr true false using"),
        words("int long short char float double void bool unsigned signed size_t std string vector"),
        cStyle, cBlock,
    )
    private val csharp = java.copy(name = "csharp", keywords = java.keywords + words("using namespace struct out ref params readonly async await var get set internal sealed override virtual base"))
    private val shell = CodeLanguage(
        "shell",
        words("if then else elif fi for while until do done case esac in function return local export source echo exit set unset cd sudo"),
        emptySet(), hashLine, null, "\"'",
    )
    private val sql = CodeLanguage(
        "sql",
        words("select from where insert into values update set delete create table drop alter add index view join left right inner outer on group by order having limit offset as and or not null is in like between union distinct primary key foreign references default case when then else end"),
        words("int integer text varchar char boolean date timestamp real float numeric"),
        listOf("--"), cBlock, "'\"", isCaseFree = true,
    )
    private val json = CodeLanguage("json", words("true false null"), emptySet(), emptyList(), null, "\"")
    private val yaml = CodeLanguage("yaml", words("true false null yes no on off"), emptySet(), hashLine, null, "\"'")
    private val css = CodeLanguage("css", words("important media import from to keyframes root"), emptySet(), emptyList(), cBlock, "\"'")
    private val html = CodeLanguage("html", emptySet(), emptySet(), emptyList(), "<!--" to "-->", "\"'")
    private val dart = javascript.copy(name = "dart", keywords = javascript.keywords + words("void final late required dynamic factory mixin with part library"))

    private val byName: Map<String, CodeLanguage> = buildMap {
        fun put(language: CodeLanguage, vararg aliases: String) {
            put(language.name, language)
            aliases.forEach { put(it, language) }
        }
        put(kotlin, "kt", "kts")
        put(swift)
        put(java)
        put(javascript, "js", "jsx", "mjs", "node")
        put(typescript, "ts", "tsx")
        put(python, "py", "python3")
        put(rust, "rs")
        put(go, "golang")
        put(c, "h", "cpp", "c++", "cc", "hpp", "objc", "objective-c")
        put(csharp, "cs", "c#")
        put(shell, "sh", "bash", "zsh", "console", "powershell", "ps1")
        put(sql, "postgres", "sqlite", "mysql")
        put(json, "json5", "jsonc")
        put(yaml, "yml", "toml", "ini")
        put(css, "scss", "less")
        put(html, "xml", "svg", "vue")
        put(dart)
    }

    val names: List<String> get() = listOf("kotlin", "swift", "java", "javascript", "typescript", "python", "rust", "go", "c", "csharp", "shell", "sql", "json", "yaml", "css", "html", "dart")

    fun of(info: String): CodeLanguage? = byName[info.trim().split(' ', '\t', '{').first().lowercase()]

    fun spans(language: CodeLanguage, line: String, offset: Int, isInsideComment: Boolean, spans: MutableList<MarkdownSpan>): Boolean {
        var index = 0
        var inComment = isInsideComment
        while (index < line.length) {
            val block = language.blockComment
            if (inComment && block != null) {
                val close = line.indexOf(block.second, index)
                val end = if (close < 0) line.length else close + block.second.length
                spans += MarkdownSpan(offset + index, offset + end, MarkdownStyle.CODE_COMMENT)
                index = end
                inComment = close < 0
                continue
            }
            if (block != null && line.startsWith(block.first, index)) {
                inComment = true
                continue
            }
            if (language.lineComments.any { line.startsWith(it, index) }) {
                spans += MarkdownSpan(offset + index, offset + line.length, MarkdownStyle.CODE_COMMENT)
                break
            }
            val character = line[index]
            when {
                character in language.quotes -> {
                    var end = index + 1
                    while (end < line.length && line[end] != character) end += if (line[end] == '\\') 2 else 1
                    end = (end + 1).coerceAtMost(line.length)
                    spans += MarkdownSpan(offset + index, offset + end, MarkdownStyle.CODE_STRING)
                    index = end
                }
                character.isDigit() && (index == 0 || !isWordCharacter(line[index - 1])) -> {
                    var end = index + 1
                    while (end < line.length && (line[end].isLetterOrDigit() || line[end] == '.' || line[end] == '_')) end++
                    spans += MarkdownSpan(offset + index, offset + end, MarkdownStyle.CODE_NUMBER)
                    index = end
                }
                isWordCharacter(character) -> {
                    var end = index + 1
                    while (end < line.length && isWordCharacter(line[end])) end++
                    val word = line.substring(index, end)
                    val key = if (language.isCaseFree) word.lowercase() else word
                    when {
                        key in language.keywords -> spans += MarkdownSpan(offset + index, offset + end, MarkdownStyle.CODE_KEYWORD)
                        key in language.types -> spans += MarkdownSpan(offset + index, offset + end, MarkdownStyle.CODE_TYPE)
                        end < line.length && line[end] == '(' -> spans += MarkdownSpan(offset + index, offset + end, MarkdownStyle.CODE_CALL)
                    }
                    index = end
                }
                language === html && character == '<' -> {
                    var end = index + 1
                    if (end < line.length && line[end] == '/') end++
                    while (end < line.length && (line[end].isLetterOrDigit() || line[end] == '-' || line[end] == ':')) end++
                    if (end > index + 1) spans += MarkdownSpan(offset + index, offset + end, MarkdownStyle.CODE_KEYWORD)
                    index = end
                }
                else -> index++
            }
        }
        return inComment
    }

    private fun isWordCharacter(character: Char): Boolean = character.isLetterOrDigit() || character == '_' || character == '$'
}
