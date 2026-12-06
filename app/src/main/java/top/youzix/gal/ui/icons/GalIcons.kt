package top.youzix.gal.ui.icons

import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ChevronBackward
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Clear
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Edit
import top.yukonga.miuix.kmp.icon.symbol.Error1
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.File
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Folder
import top.yukonga.miuix.kmp.icon.symbol.HomeScreen
import top.yukonga.miuix.kmp.icon.symbol.Image
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.Install
import top.yukonga.miuix.kmp.icon.symbol.Layers
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Profile
import top.yukonga.miuix.kmp.icon.symbol.Recent
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Router
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Share
import top.yukonga.miuix.kmp.icon.symbol.Starred
import top.yukonga.miuix.kmp.icon.symbol.Tags
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.icon.symbol.Update
import top.yukonga.miuix.kmp.icon.symbol.UploadCloud
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.toImageVector
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * Central icon map for GalNook-Miuix.
 *
 * All icons come from Miuix's built-in variable symbol set so the whole app keeps a consistent
 * HyperOS/OS4 icon language. Use [GalIcons.byKey] when a screen needs to resolve a tab.
 */
object GalIcons {
    val home: VariableSymbol = MiuixIcons.Symbol.HomeScreen
    val search: VariableSymbol = MiuixIcons.Symbol.Search
    val routes: VariableSymbol = MiuixIcons.Symbol.Router
    val profile: VariableSymbol = MiuixIcons.Symbol.Profile

    val back: VariableSymbol = MiuixIcons.Symbol.ChevronBackward
    val forward: VariableSymbol = MiuixIcons.Symbol.ChevronForward
    val close: VariableSymbol = MiuixIcons.Symbol.Close1
    val clear: VariableSymbol = MiuixIcons.Symbol.Clear
    val more: VariableSymbol = MiuixIcons.Symbol.More
    val add: VariableSymbol = MiuixIcons.Symbol.Add
    val check: VariableSymbol = MiuixIcons.Symbol.Ok
    val filter: VariableSymbol = MiuixIcons.Symbol.Filter
    val refresh: VariableSymbol = MiuixIcons.Symbol.Refresh
    val download: VariableSymbol = MiuixIcons.Symbol.Download
    val upload: VariableSymbol = MiuixIcons.Symbol.UploadCloud
    val settings: VariableSymbol = MiuixIcons.Symbol.Settings
    val info: VariableSymbol = MiuixIcons.Symbol.Info
    val error: VariableSymbol = MiuixIcons.Symbol.Error1
    val share: VariableSymbol = MiuixIcons.Symbol.Share
    val link: VariableSymbol = MiuixIcons.Symbol.Link
    val layers: VariableSymbol = MiuixIcons.Symbol.Layers
    val folder: VariableSymbol = MiuixIcons.Symbol.Folder
    val file: VariableSymbol = MiuixIcons.Symbol.File
    val image: VariableSymbol = MiuixIcons.Symbol.Image
    val play: VariableSymbol = MiuixIcons.Symbol.Play
    val edit: VariableSymbol = MiuixIcons.Symbol.Edit
    val delete: VariableSymbol = MiuixIcons.Symbol.Delete
    val tags: VariableSymbol = MiuixIcons.Symbol.Tags
    val recent: VariableSymbol = MiuixIcons.Symbol.Recent
    val theme: VariableSymbol = MiuixIcons.Symbol.Theme
    val favorites: VariableSymbol = MiuixIcons.Symbol.Favorites
    val favoritesFill: VariableSymbol = MiuixIcons.Symbol.FavoritesFill
    val star: VariableSymbol = MiuixIcons.Symbol.Starred
    val install: VariableSymbol = MiuixIcons.Symbol.Install
    val update: VariableSymbol = MiuixIcons.Symbol.Update
    val expandLess: VariableSymbol = MiuixIcons.Symbol.ExpandLess
    val expandMore: VariableSymbol = MiuixIcons.Symbol.ExpandMore1
    val list: VariableSymbol = MiuixIcons.Symbol.ListView
    val backAlt: VariableSymbol = MiuixIcons.Symbol.Back

    /** Resolves the tab icon key used by [top.youzix.gal.ui.navigation.GalTabs]. */
    fun byKey(key: String): VariableSymbol = when (key) {
        "home" -> home
        "search" -> search
        "routes" -> routes
        else -> profile
    }

    /** Resolves the bottom-bar icon by the tab key in [top.youzix.gal.ui.navigation.GalTabs]. */
    fun imageVectorByKey(key: String): ImageVector = when (key) {
        "home" -> Vectors.home
        "search" -> Vectors.search
        "routes" -> Vectors.routes
        else -> Vectors.profile
    }

    /** Miuix text-field/navigation-bar APIs take an ImageVector. */
    object Vectors {
        val home: ImageVector by lazy { GalIcons.home.toImageVector() }
        val search: ImageVector by lazy { GalIcons.search.toImageVector() }
        val routes: ImageVector by lazy { GalIcons.routes.toImageVector() }
        val profile: ImageVector by lazy { GalIcons.profile.toImageVector() }
        val settings: ImageVector by lazy { GalIcons.settings.toImageVector() }
    }
}
