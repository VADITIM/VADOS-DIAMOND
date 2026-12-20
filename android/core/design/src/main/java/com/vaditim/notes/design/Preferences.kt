package com.vaditim.notes.design

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import com.vaditim.notes.vault.Tokens

enum class TextSize(val scale: Float) { SMALL(0.87f), MEDIUM(1f), LARGE(1.2f) }

enum class PaperTone { DARK, LIGHT }

enum class TextFace { SANS, SERIF, MONO }

enum class LineSpacing(val scale: Float) { TIGHT(0.86f), NORMAL(1f), LOOSE(1.24f) }

enum class GraphLabels { AUTO, ALWAYS, NEVER }

enum class GraphStyle { WEB, GALAXY }

object Preferences {
    private var store: SharedPreferences? = null

    fun install(context: Context) {
        if (store != null) return
        val opened = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        store = opened
        accentHex.value = opened.getString(ACCENT, null) ?: Design.tokens.string("palette.accent")
        isBannerShown.value = opened.getBoolean(BANNER_SHOWN, false)
        isBannerMoving.value = opened.getBoolean(BANNER_MOVING, true)
        isBannerMovingInCanvas.value = opened.getBoolean(BANNER_MOVING_IN_CANVAS, true)
        isBannerCut.value = opened.getBoolean(BANNER_CUT, true)
        bannerOpacity.value = opened.getFloat(BANNER_OPACITY, Design.tokens.number("background.opacity").toFloat())
        bannerHex.value = opened.getString(BANNER_COLOR, null) ?: Design.tokens.strings("background.colors").first()
        showsAttachments.value = opened.getBoolean(SHOWS_ATTACHMENTS, true)
        showsExtensions.value = opened.getBoolean(SHOWS_EXTENSIONS, true)
        textSize.value = opened.getString(TEXT_SIZE, null)?.let { saved -> TextSize.entries.firstOrNull { it.name == saved } } ?: TextSize.MEDIUM
        isStyledWhileTyping.value = opened.getBoolean(STYLED_WHILE_TYPING, true)
        isMarkdownRendered.value = opened.getBoolean(MARKDOWN_RENDERED, false)
        textFace.value = opened.getString(TEXT_FACE, null)?.let { saved -> TextFace.entries.firstOrNull { it.name == saved } } ?: TextFace.SANS
        lineSpacing.value = opened.getString(LINE_SPACING, null)?.let { saved -> LineSpacing.entries.firstOrNull { it.name == saved } } ?: LineSpacing.NORMAL
        paperTone.value = opened.getString(PAPER_TONE, null)?.let { saved -> PaperTone.entries.firstOrNull { it.name == saved } }
            ?: if (Design.tokens.string("page.default_style") == "light") PaperTone.LIGHT else PaperTone.DARK
        showsGuides.value = opened.getBoolean(SHOWS_GUIDES, true)
        repository.value = opened.getString(REPOSITORY, "") ?: ""
        branch.value = opened.getString(BRANCH, null) ?: DEFAULT_BRANCH
        token.value = opened.getString(TOKEN, "") ?: ""
        vaultFolder.value = opened.getString(VAULT_FOLDER, null) ?: folderFor(repository.value).also { if (it.isNotEmpty()) opened.edit().putString(VAULT_FOLDER, it).apply() }
        showsOrphans.value = opened.getBoolean(SHOWS_ORPHANS, true)
        showsUnresolved.value = opened.getBoolean(SHOWS_UNRESOLVED, true)
        graphLabels.value = opened.getString(GRAPH_LABELS, null)?.let { saved -> GraphLabels.entries.firstOrNull { it.name == saved } } ?: GraphLabels.AUTO
        graphStyle.value = opened.getString(GRAPH_STYLE, null)?.let { saved -> GraphStyle.entries.firstOrNull { it.name == saved } } ?: GraphStyle.WEB
        galaxyGrouping.value = opened.getString(GALAXY_GROUPING, null)?.let { saved -> com.vaditim.notes.vault.GalaxyGrouping.entries.firstOrNull { it.name == saved } } ?: com.vaditim.notes.vault.GalaxyGrouping.FOLDER
        linkDistance.value = opened.getFloat(LINK_DISTANCE, DEFAULT_LINK_DISTANCE)
        repelStrength.value = opened.getFloat(REPEL_STRENGTH, DEFAULT_REPEL_STRENGTH)
        hiddenPaths.value = opened.getStringSet(HIDDEN_PATHS, emptySet())?.toSet() ?: emptySet()
    }

    val accentHex = mutableStateOf("#FFDD1B")
    val isBannerShown = mutableStateOf(false)
    val isBannerMoving = mutableStateOf(true)
    val isBannerMovingInCanvas = mutableStateOf(true)
    val isBannerCut = mutableStateOf(true)
    val bannerOpacity = mutableStateOf(0.08f)
    val bannerHex = mutableStateOf("#F0F0F0")
    val showsAttachments = mutableStateOf(true)
    val showsExtensions = mutableStateOf(true)
    val textSize = mutableStateOf(TextSize.MEDIUM)
    val isStyledWhileTyping = mutableStateOf(true)
    val isMarkdownRendered = mutableStateOf(false)
    val textFace = mutableStateOf(TextFace.SANS)
    val lineSpacing = mutableStateOf(LineSpacing.NORMAL)
    val vaultFolder = mutableStateOf("")
    val paperTone = mutableStateOf(PaperTone.DARK)
    val showsGuides = mutableStateOf(true)
    val repository = mutableStateOf("")
    val branch = mutableStateOf(DEFAULT_BRANCH)
    val token = mutableStateOf("")
    val showsOrphans = mutableStateOf(true)
    val showsUnresolved = mutableStateOf(true)
    val graphLabels = mutableStateOf(GraphLabels.AUTO)
    val graphStyle = mutableStateOf(GraphStyle.WEB)
    val galaxyGrouping = mutableStateOf(com.vaditim.notes.vault.GalaxyGrouping.FOLDER)
    val linkDistance = mutableStateOf(DEFAULT_LINK_DISTANCE)
    val repelStrength = mutableStateOf(DEFAULT_REPEL_STRENGTH)
    val hiddenPaths = mutableStateOf(setOf<String>())
    val linkDistanceRange = 30f..180f
    val repelStrengthRange = 80f..720f

    val accent: Color get() = Color(Tokens.parseColor(accentHex.value))
    val bannerColor: Color get() = Color(Tokens.parseColor(bannerHex.value))

    val accentChoices: List<String> by lazy { Design.tokens.strings("accents") }
    val bannerChoices: List<String> by lazy { Design.tokens.strings("background.colors") }
    val bannerOpacityRange: ClosedFloatingPointRange<Float> by lazy {
        Design.tokens.numbers("background.opacity_range").let { it[0].toFloat()..it[1].toFloat() }
    }

    fun setAccent(hex: String) = save(accentHex, hex, ACCENT)
    fun setBannerShown(value: Boolean) = save(isBannerShown, value, BANNER_SHOWN)
    fun setBannerMoving(value: Boolean) = save(isBannerMoving, value, BANNER_MOVING)
    fun setBannerMovingInCanvas(value: Boolean) = save(isBannerMovingInCanvas, value, BANNER_MOVING_IN_CANVAS)
    fun setBannerCut(value: Boolean) = save(isBannerCut, value, BANNER_CUT)
    fun setBannerOpacity(value: Float) = save(bannerOpacity, value.coerceIn(bannerOpacityRange), BANNER_OPACITY)
    fun setBannerColor(hex: String) = save(bannerHex, hex, BANNER_COLOR)
    fun setShowsAttachments(value: Boolean) = save(showsAttachments, value, SHOWS_ATTACHMENTS)
    fun setShowsExtensions(value: Boolean) = save(showsExtensions, value, SHOWS_EXTENSIONS)
    fun setTextSize(value: TextSize) = save(textSize, value, TEXT_SIZE)
    fun setStyledWhileTyping(value: Boolean) = save(isStyledWhileTyping, value, STYLED_WHILE_TYPING)
    fun setMarkdownRendered(value: Boolean) = save(isMarkdownRendered, value, MARKDOWN_RENDERED)
    fun setTextFace(value: TextFace) = save(textFace, value, TEXT_FACE)
    fun setLineSpacing(value: LineSpacing) = save(lineSpacing, value, LINE_SPACING)

    fun adoptRepositoryFolder() {
        val folder = folderFor(repository.value)
        if (folder.isNotEmpty() && folder != vaultFolder.value) save(vaultFolder, folder, VAULT_FOLDER)
    }

    fun folderFor(repository: String): String {
        val name = repository.trim().removePrefix("https://github.com/").trim('/')
        if (!REPOSITORY_SHAPE.matches(name)) return ""
        return name.substringAfter('/').removeSuffix(".git")
    }

    fun setPaperTone(value: PaperTone) = save(paperTone, value, PAPER_TONE)
    fun setShowsGuides(value: Boolean) = save(showsGuides, value, SHOWS_GUIDES)
    fun setRepository(value: String) = save(repository, value.trim(), REPOSITORY)
    fun setBranch(value: String) = save(branch, value.trim().ifEmpty { DEFAULT_BRANCH }, BRANCH)
    fun setToken(value: String) = save(token, value.trim(), TOKEN)
    fun setShowsOrphans(value: Boolean) = save(showsOrphans, value, SHOWS_ORPHANS)
    fun setShowsUnresolved(value: Boolean) = save(showsUnresolved, value, SHOWS_UNRESOLVED)
    fun setGraphLabels(value: GraphLabels) = save(graphLabels, value, GRAPH_LABELS)
    fun setGraphStyle(value: GraphStyle) = save(graphStyle, value, GRAPH_STYLE)
    fun setGalaxyGrouping(value: com.vaditim.notes.vault.GalaxyGrouping) = save(galaxyGrouping, value, GALAXY_GROUPING)
    fun setLinkDistance(value: Float) = save(linkDistance, value.coerceIn(linkDistanceRange), LINK_DISTANCE)
    fun setRepelStrength(value: Float) = save(repelStrength, value.coerceIn(repelStrengthRange), REPEL_STRENGTH)

    fun setHidden(path: String, isHidden: Boolean) {
        val next = if (isHidden) hiddenPaths.value + path else hiddenPaths.value - path
        hiddenPaths.value = next
        store?.edit()?.putStringSet(HIDDEN_PATHS, next)?.apply()
    }

    fun moveHidden(from: String, to: String) {
        val next = hiddenPaths.value.map { if (it == from || it.startsWith("$from/")) to + it.removePrefix(from) else it }.toSet()
        if (next == hiddenPaths.value) return
        hiddenPaths.value = next
        store?.edit()?.putStringSet(HIDDEN_PATHS, next)?.apply()
    }

    private fun <Value> save(state: MutableState<Value>, value: Value, key: String) {
        state.value = value
        val editor = store?.edit() ?: return
        when (value) {
            is Boolean -> editor.putBoolean(key, value)
            is Float -> editor.putFloat(key, value)
            is Enum<*> -> editor.putString(key, value.name)
            else -> editor.putString(key, value.toString())
        }
        editor.apply()
    }

    private const val FILE = "preferences"
    private const val GRAPH_STYLE = "graph_style"
    private const val GALAXY_GROUPING = "galaxy_grouping"
    private const val ACCENT = "accent"
    private const val BANNER_SHOWN = "banner_shown"
    private const val BANNER_MOVING = "banner_moving"
    private const val BANNER_MOVING_IN_CANVAS = "banner_moving_in_canvas"
    private const val BANNER_OPACITY = "banner_opacity"
    private const val BANNER_CUT = "banner_cut"
    private const val BANNER_COLOR = "banner_color"
    private const val SHOWS_ATTACHMENTS = "shows_attachments"
    private const val SHOWS_EXTENSIONS = "shows_extensions"
    private const val TEXT_SIZE = "text_size"
    private const val STYLED_WHILE_TYPING = "styled_while_typing"
    private const val PAPER_TONE = "paper_tone"
    private const val SHOWS_GUIDES = "shows_guides"
    private const val REPOSITORY = "repository"
    private const val BRANCH = "branch"
    private const val TOKEN = "token"
    private const val SHOWS_ORPHANS = "shows_orphans"
    private const val SHOWS_UNRESOLVED = "shows_unresolved"
    private const val GRAPH_LABELS = "graph_labels"
    private const val LINK_DISTANCE = "link_distance"
    private const val REPEL_STRENGTH = "repel_strength"
    private const val HIDDEN_PATHS = "hidden_paths"
    private const val DEFAULT_BRANCH = "main"
    private const val MARKDOWN_RENDERED = "markdown_rendered"
    private const val TEXT_FACE = "text_face"
    private const val LINE_SPACING = "line_spacing"
    private const val VAULT_FOLDER = "vault_folder"
    private val REPOSITORY_SHAPE = Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")
    const val DEFAULT_LINK_DISTANCE = 70f
    const val DEFAULT_REPEL_STRENGTH = 260f
}
