package top.youzix.gal.ui.navigation

import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavKey

/**
 * Every destination in GalNook-Miuix.
 *
 * The whole hierarchy is [Serializable] so `rememberNavBackStack<GalRoute>` can persist the
 * back stack across configuration changes and process death.
 */
@Serializable
sealed interface GalRoute : NavKey {

    // ---- Root tabs -------------------------------------------------------
    @Serializable data object Home : GalRoute
    @Serializable data object Works : GalRoute
    @Serializable data object Routes : GalRoute
    @Serializable data object Profile : GalRoute

    // ---- Browse / detail -------------------------------------------------
    @Serializable data class Detail(val workId: String) : GalRoute
    @Serializable data class TagWorks(val tagId: String, val tagName: String) : GalRoute
    @Serializable data class WorkRoutes(val workId: String) : GalRoute
    @Serializable data object Downloads : GalRoute

    // ---- Account / cloud -------------------------------------------------
    @Serializable data object UserCenter : GalRoute
    @Serializable data object UserCenterFiles : GalRoute
    @Serializable data object UserCenterUpload : GalRoute
    @Serializable data object UserCenterDownload : GalRoute
    @Serializable data object Auth : GalRoute
    @Serializable data object PanAccounts : GalRoute
    @Serializable data class PanLogin(val siteId: String) : GalRoute
    @Serializable data class PanResolve(val url: String) : GalRoute

    // ---- Settings --------------------------------------------------------
    @Serializable data object Settings : GalRoute
    @Serializable data object SettingsAppearance : GalRoute
    @Serializable data object SettingsContent : GalRoute
    @Serializable data object SettingsGeneral : GalRoute
    @Serializable data object SettingsPan : GalRoute
    @Serializable data object SettingsPermissions : GalRoute
    @Serializable data object SettingsProxy : GalRoute
    @Serializable data object SettingsAbout : GalRoute
    @Serializable data object SettingsThanks : GalRoute
}

/** Routes that own the bottom navigation bar. */
val GalTopLevelRoutes: List<GalRoute> = listOf(
    GalRoute.Home,
    GalRoute.Works,
    GalRoute.Routes,
    GalRoute.Profile,
)

/** Tab metadata for the bottom navigation bar. */
data class GalTab(
    val route: GalRoute,
    val label: String,
    val icon: String,
)

val GalTabs: List<GalTab> = listOf(
    GalTab(GalRoute.Home, "首页", "home"),
    GalTab(GalRoute.Works, "作品", "search"),
    GalTab(GalRoute.Routes, "攻略", "routes"),
    GalTab(GalRoute.Profile, "我的", "profile"),
)
