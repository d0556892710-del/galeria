package com.galeria.app.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.store by preferencesDataStore("photos_settings")

data class AppSettings(
    val theme: ThemeMode = ThemeMode.System,
    val glass: GlassMode = GlassMode.Clear,
    /** How see-through the glass is: 0 = least, 1 = most (0.5 = the standard look). */
    val glassClarity: Float = .5f,
    /** Hidden and Recently Deleted always need the fingerprint or screen lock (no switch, like iPhone's default). */
    val lockAlbums: Boolean = true,
    /** Photos open filling the screen, under the buttons ("Zoom Photos to Fill"). */
    val photoFill: PhotoFill = PhotoFill.Full,
    val showHidden: Boolean = true,
    val gridLevel: Int = 1,
    val aspectGrid: Boolean = false,
    val sort: SortMode = SortMode.Captured,
    val askedManageMedia: Boolean = false,
    val recentSearches: List<String> = emptyList(),
    val viewed: List<Long> = emptyList(),
    val edited: Set<Long> = emptySet(),
    /** Newest photos at the top (scroll down for older). Off = the iPhone order, newest at the bottom. */
    val newestFirst: Boolean = true,
    val hiddenAlbums: Set<Long> = emptySet(),
    val pinned: List<String> = DefaultPinned,
    /** The tab bar shrinks to Years · Months · All when scrolling down (true) or up (false). */
    val shrinkOnScrollDown: Boolean = true,
    /** The ↑↓ fast scroller sits on the left edge instead of the right. */
    val scrollerOnLeft: Boolean = false,
    /** Collections: the order of the sections, and which ones are hidden ("Customize & Reorder"). */
    val sections: List<String> = DefaultSections,
    val sectionsHidden: Set<String> = emptySet(),
    /** The glass lens and the glass on every surface (LensConfig.encode); null = defaults. */
    val lens: String? = null,
    /** The iPhone's profile sheet ("View Options", "Featured"…). */
    val autoPlay: Boolean = true,
    val loopVideos: Boolean = true,
    val fullHdr: Boolean = true,
    val ratings: Boolean = false,
    val featured: Boolean = true,
    val holidays: Boolean = true,
    /** Filter menu › View Options › Show: Screenshots. */
    val showScreenshots: Boolean = true,
    /** Collections › … layout row: large tiles, small tiles (default), or rows. */
    val collectionsLarge: Boolean = false,
    val collectionsRows: Boolean = false,
    /** Draw the glass of version 4.12 instead of the glass fitted to the iPhone (to compare). */
    val glassBefore: Boolean = false,
)

/** The switches of the profile sheet, by name (stored as flag_<name>). */
object Flags { const val AutoPlay = "auto_play"; const val Loop = "loop_videos"; const val Hdr = "full_hdr"; const val Ratings = "ratings"; const val Featured = "featured"; const val Holidays = "holidays"; const val Screenshots = "show_screenshots"; const val CollLarge = "coll_large"; const val CollRows = "coll_rows"; const val GlassBefore = "glass_before" }

/** Collections, in iPhone's order (People & Pets left out on purpose). */
val DefaultSections = listOf("memories", "pinned", "albums", "featured", "recent", "trips", "media", "utilities")

/** Known sections in the saved order; a new one (from an update) goes where iPhone has it. */
fun normalizeSections(saved: List<String>): List<String> {
    val out = saved.filter { it in DefaultSections }.distinct().toMutableList()
    DefaultSections.forEachIndexed { i, id ->
        if (id in out) return@forEachIndexed
        val before = DefaultSections.take(i).lastOrNull { it in out }
        out.add(if (before == null) 0 else out.indexOf(before) + 1, id)
    }
    return out
}

// iPhone: Favourites, Recently Saved, Map, then media types.
val DefaultPinned = listOf("fav", "saved", "map", "videos", "shots")

class SettingsStore(private val context: Context) {
    private object K {
        val theme = stringPreferencesKey("theme")
        val glass = stringPreferencesKey("glass")
        val clarity = androidx.datastore.preferences.core.floatPreferencesKey("glass_clarity")
        val fill = stringPreferencesKey("photo_fill")
        val lock = booleanPreferencesKey("lock_albums")
        val showHidden = booleanPreferencesKey("show_hidden")
        val grid = intPreferencesKey("grid_level")
        val aspect = booleanPreferencesKey("aspect_grid")
        val sort = stringPreferencesKey("sort")
        val asked = booleanPreferencesKey("asked_manage_media")
        val searches = stringPreferencesKey("recent_searches")
        val viewed = stringPreferencesKey("viewed")
        val edited = stringSetPreferencesKey("edited")
        val newestFirst = booleanPreferencesKey("newest_first")
        val hiddenAlbums = stringSetPreferencesKey("hidden_albums")
        val pinned = stringPreferencesKey("pinned")
        val shrinkDown = booleanPreferencesKey("shrink_on_scroll_down")
        val scrollerLeft = booleanPreferencesKey("scroller_on_left")
        val sections = stringPreferencesKey("sections")
        val sectionsHidden = stringSetPreferencesKey("sections_hidden")
        val lens = stringPreferencesKey("glass_lens")
    }

    val flow: Flow<AppSettings> = context.store.data.map { p -> p.toSettings() }

    private fun Preferences.toSettings() = AppSettings(
        theme = runCatching { ThemeMode.valueOf(this[K.theme] ?: "System") }.getOrDefault(ThemeMode.System),
        glass = runCatching { GlassMode.valueOf(this[K.glass] ?: "Clear") }.getOrDefault(GlassMode.Clear),
        glassClarity = (this[K.clarity] ?: .5f).coerceIn(0f, 1f),
        lockAlbums = true,
        photoFill = runCatching { PhotoFill.valueOf(this[K.fill] ?: "Full") }.getOrDefault(PhotoFill.Full),
        showHidden = this[K.showHidden] ?: true,
        gridLevel = this[K.grid] ?: 1,
        aspectGrid = this[K.aspect] ?: false,
        sort = runCatching { SortMode.valueOf(this[K.sort] ?: "Captured") }.getOrDefault(SortMode.Captured),
        askedManageMedia = this[K.asked] ?: false,
        recentSearches = (this[K.searches] ?: "").split('\u0001').filter { it.isNotBlank() },
        viewed = (this[K.viewed] ?: "").split(',').mapNotNull { it.toLongOrNull() },
        edited = (this[K.edited] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet(),
        newestFirst = this[K.newestFirst] ?: true,
        hiddenAlbums = (this[K.hiddenAlbums] ?: emptySet()).mapNotNull { it.toLongOrNull() }.toSet(),
        shrinkOnScrollDown = this[K.shrinkDown] ?: true,
        scrollerOnLeft = this[K.scrollerLeft] ?: false,
        pinned = (this[K.pinned]?.split(',')?.filter { it.isNotBlank() } ?: DefaultPinned).distinct(),
        sections = normalizeSections(this[K.sections]?.split(',')?.filter { it.isNotBlank() } ?: DefaultSections),
        sectionsHidden = (this[K.sectionsHidden] ?: emptySet()).filter { it in DefaultSections }.toSet(),
        lens = this[K.lens],
        autoPlay = this[flag(Flags.AutoPlay)] ?: true,
        loopVideos = this[flag(Flags.Loop)] ?: true,
        fullHdr = this[flag(Flags.Hdr)] ?: true,
        ratings = this[flag(Flags.Ratings)] ?: false,
        featured = this[flag(Flags.Featured)] ?: true,
        holidays = this[flag(Flags.Holidays)] ?: true,
        showScreenshots = this[flag(Flags.Screenshots)] ?: true,
        collectionsLarge = this[flag(Flags.CollLarge)] ?: false,
        collectionsRows = this[flag(Flags.CollRows)] ?: false,
        glassBefore = this[flag(Flags.GlassBefore)] ?: false,
    )

    private fun flag(name: String) = booleanPreferencesKey("flag_$name")
    suspend fun setFlag(name: String, v: Boolean) = context.store.edit { it[flag(name)] = v }

    suspend fun setTheme(v: ThemeMode) = context.store.edit { it[K.theme] = v.name }
    suspend fun setGlass(v: GlassMode) = context.store.edit { it[K.glass] = v.name }
    suspend fun setGlassClarity(v: Float) = context.store.edit { it[K.clarity] = v.coerceIn(0f, 1f) }
    suspend fun setPhotoFill(v: PhotoFill) = context.store.edit { it[K.fill] = v.name }
    suspend fun setLock(v: Boolean) = context.store.edit { it[K.lock] = v }
    suspend fun setShowHidden(v: Boolean) = context.store.edit { it[K.showHidden] = v }
    suspend fun setGrid(level: Int, aspect: Boolean) = context.store.edit { it[K.grid] = level; it[K.aspect] = aspect }
    suspend fun setSort(v: SortMode) = context.store.edit { it[K.sort] = v.name }
    suspend fun setAsked() = context.store.edit { it[K.asked] = true }

    suspend fun setEdited(id: Long, on: Boolean) = context.store.edit { p ->
        val cur = (p[K.edited] ?: emptySet()).toMutableSet()
        if (on) cur += id.toString() else cur -= id.toString()
        p[K.edited] = cur
    }

    suspend fun setLens(v: String) = context.store.edit { it[K.lens] = v }
    suspend fun setShrinkDown(v: Boolean) = context.store.edit { it[K.shrinkDown] = v }
    suspend fun setScrollerLeft(v: Boolean) = context.store.edit { it[K.scrollerLeft] = v }
    suspend fun setNewestFirst(v: Boolean) = context.store.edit { it[K.newestFirst] = v }
    suspend fun setAlbumHidden(id: Long, hidden: Boolean) = context.store.edit { p ->
        val cur = (p[K.hiddenAlbums] ?: emptySet()).toMutableSet()
        if (hidden) cur += id.toString() else cur -= id.toString()
        p[K.hiddenAlbums] = cur
    }
    suspend fun setPinned(keys: List<String>) = context.store.edit { it[K.pinned] = keys.distinct().joinToString(",") }
    suspend fun setSections(order: List<String>) = context.store.edit { it[K.sections] = normalizeSections(order).joinToString(",") }
    suspend fun setSectionHidden(id: String, hidden: Boolean) = context.store.edit { p ->
        val cur = (p[K.sectionsHidden] ?: emptySet()).toMutableSet()
        if (hidden) cur += id else cur -= id
        p[K.sectionsHidden] = cur
    }

    suspend fun addSearch(q: String) = context.store.edit { p ->
        val cur = (p[K.searches] ?: "").split('\u0001').filter { it.isNotBlank() && !it.equals(q, true) }
        p[K.searches] = (listOf(q) + cur).take(8).joinToString("\u0001")
    }
    suspend fun clearSearches() = context.store.edit { it.remove(K.searches) }

    suspend fun addViewed(id: Long) = context.store.edit { p ->
        val cur = (p[K.viewed] ?: "").split(',').mapNotNull { it.toLongOrNull() }.filter { it != id }
        p[K.viewed] = (listOf(id) + cur).take(60).joinToString(",")
    }
}
