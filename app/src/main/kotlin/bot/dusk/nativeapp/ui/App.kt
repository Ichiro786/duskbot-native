package bot.dusk.nativeapp.ui

import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.semantics.semantics
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import bot.dusk.nativeapp.ui.theme.Backdrop
import bot.dusk.nativeapp.ui.theme.LocalBackdrop
import androidx.compose.animation.SharedTransitionLayout
import bot.dusk.nativeapp.ui.common.LocalScreenScope
import bot.dusk.nativeapp.ui.common.LocalSharedScope
import bot.dusk.nativeapp.ui.common.ScreenMotion
import bot.dusk.nativeapp.ui.common.chatToHome
import bot.dusk.nativeapp.ui.common.homeToChat
import bot.dusk.nativeapp.ui.computer.BrowserScreen
import bot.dusk.nativeapp.ui.computer.DesktopViewerScreen
import bot.dusk.nativeapp.ui.common.LocalMenus
import bot.dusk.nativeapp.ui.common.MenuLayer
import bot.dusk.nativeapp.ui.common.Menus
import bot.dusk.nativeapp.ui.profile.AgentPage

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.navArgument
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import bot.dusk.nativeapp.AppModel
import bot.dusk.nativeapp.data.Appearance
import bot.dusk.nativeapp.ui.chat.ChatScreen
import bot.dusk.nativeapp.ui.home.HomeScreen
import bot.dusk.nativeapp.ui.pair.CodeScreen
import bot.dusk.nativeapp.ui.pair.PairLanding
import bot.dusk.nativeapp.ui.pair.ScannerScreen
import bot.dusk.nativeapp.ui.profile.CreateBotScreen
import bot.dusk.nativeapp.ui.profile.ProfileScreen
import bot.dusk.nativeapp.ui.search.SearchScreen
import bot.dusk.nativeapp.ui.settings.AboutScreen
import bot.dusk.nativeapp.ui.settings.AccountScreen
import bot.dusk.nativeapp.ui.settings.AppearanceScreen
import bot.dusk.nativeapp.ui.settings.ConnectionLogScreen
import bot.dusk.nativeapp.ui.settings.InstaBoxScreen
import bot.dusk.nativeapp.ui.settings.PhonesScreen
import bot.dusk.nativeapp.ui.settings.PlacesScreen
import bot.dusk.nativeapp.ui.settings.ProviderScreen
import bot.dusk.nativeapp.ui.settings.ProvidersScreen
import bot.dusk.nativeapp.ui.settings.RoutinesScreen
import bot.dusk.nativeapp.ui.settings.McpServersScreen
import bot.dusk.nativeapp.ui.settings.PluginDetailScreen
import bot.dusk.nativeapp.ui.settings.PluginsScreen
import bot.dusk.nativeapp.ui.settings.SettingsScreen
import bot.dusk.nativeapp.ui.settings.AdvancedSettingsScreen
import bot.dusk.nativeapp.ui.settings.FeedbackScreen
import bot.dusk.nativeapp.ui.call.LiveCallScreen
import bot.dusk.nativeapp.ui.call.VoiceCallSettingsScreen
import bot.dusk.nativeapp.ui.settings.NotificationsInboxScreen
import bot.dusk.nativeapp.ui.settings.TemplatesScreen
import bot.dusk.nativeapp.ui.settings.UpdatesScreen
import bot.dusk.nativeapp.ui.settings.VaultScreen
import bot.dusk.nativeapp.ui.theme.DuskTheme

object Routes {
    const val PAIR = "pair"
    const val SCAN = "pair/scan"
    const val CODE = "pair/code"
    const val HOME = "home"
    const val SEARCH = "search"
    const val CHAT = "chat/{botId}?thread={thread}&message={message}"
    const val ROOM = "room/{roomId}?message={message}"
    const val PROFILE = "profile/{botId}"
    const val CREATE = "create"
    const val SETTINGS = "settings"
    const val APPEARANCE = "settings/appearance"
    const val PLACES = "settings/places"
    const val ROUTINES = "settings/routines?bot={bot}"
    const val PHONES = "settings/phones"
    const val CONNECTORS = "settings/connectors"
    const val PHONE_APPS = "settings/connectors/phone"
    const val CHAT_APPS = "settings/connectors/chat/{botId}"
    const val ABOUT = "settings/about"
    const val ACCOUNT = "settings/account"
    const val INSTABOX = "settings/instabox/{placeId}"
    const val CONNECTION_LOG = "settings/connection-log"
    const val PROVIDERS = "settings/providers"
    const val PROVIDER = "settings/providers/{id}"
    const val PLUGINS = "settings/plugins"
    const val PLUGIN_DETAIL = "settings/plugins/{appId}"
    const val MCP_SERVERS = "settings/mcp"
    const val TEMPLATES = "settings/templates"
    const val INBOX = "settings/inbox"
    const val VAULT = "settings/vault"
    const val ADVANCED = "settings/advanced"
    const val FEEDBACK = "settings/feedback"
    const val UPDATES = "settings/updates"
    const val LIVE_CALL = "call/{botId}?thread={thread}"
    const val VOICE_CALLS = "settings/voice-calls"
    const val DESKTOP_VIEWER = "desktop?bot={bot}"
    const val BROWSER = "browser/{botId}?thread={thread}&url={url}"
    const val AGENT = "agent/{botId}/{page}"

    fun chat(botId: String, thread: String? = null, message: String? = null) =
        "chat/$botId" + listOfNotNull(thread?.let { "thread=$it" }, message?.let { "message=$it" }).joinToString("&").let { if (it.isEmpty()) "" else "?$it" }
    fun room(roomId: String, message: String? = null) = "room/$roomId" + (message?.let { "?message=${android.net.Uri.encode(it)}" } ?: "")
    fun profile(botId: String) = "profile/$botId"
    fun browser(botId: String, thread: String?, url: String? = null): String {
        val params = listOfNotNull(
            thread?.let { "thread=${android.net.Uri.encode(it)}" },
            url?.takeIf { it.isNotBlank() }?.let { "url=${android.net.Uri.encode(it)}" },
        )
        return "browser/$botId" + if (params.isEmpty()) "" else "?${params.joinToString("&")}"
    }
    fun agent(botId: String, page: String) = "agent/$botId/$page"
    fun instabox(placeId: String) = "settings/instabox/$placeId"
    fun provider(id: String) = "settings/providers/$id"
    fun chatApps(botId: String) = "settings/connectors/chat/$botId"
    fun pluginDetail(appId: String) = "settings/plugins/${android.net.Uri.encode(appId)}"
    fun liveCall(botId: String, thread: String? = null) = "call/$botId" + (thread?.let { "?thread=${android.net.Uri.encode(it)}" } ?: "")
    fun desktopViewer(botId: String? = null) = "desktop" + (botId?.let { "?bot=${android.net.Uri.encode(it)}" } ?: "")
    fun routines(botId: String? = null) = "settings/routines" + (botId?.let { "?bot=$it" } ?: "")
}

val LocalSnackbar = staticCompositionLocalOf { SnackbarHostState() }
val LocalModel = staticCompositionLocalOf<AppModel> { error("no model") }

@Composable
fun AppRoot(model: AppModel) {
    val appearance by model.appearance.collectAsStateWithLifecycle()
    val places by model.places.collectAsStateWithLifecycle()
    val settled = appearance ?: return
    val vault = places ?: return
    DuskTheme(settled) {
        val snackbar = remember { SnackbarHostState() }
        val menus = remember { Menus() }
        val backdrop = remember { Backdrop() }
        val appContext = androidx.compose.ui.platform.LocalContext.current
        val budget = remember { bot.dusk.nativeapp.ui.theme.GlassBudget.of(appContext) }
        val nav = rememberNavController()
        CompositionLocalProvider(LocalSnackbar provides snackbar, LocalModel provides model, LocalMenus provides menus, LocalBackdrop provides backdrop, bot.dusk.nativeapp.ui.theme.LocalGlassBudget provides budget) {
            // Test tags double as resource ids, so UiAutomator (the Macrobenchmark) can find rows and the transcript.
            Surface(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }.testTag("app"), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
            Box(Modifier.fillMaxSize()) {
                Graph(nav, model, settled, start = if (vault.places.isEmpty()) Routes.PAIR else Routes.HOME)
                SnackbarHost(snackbar, Modifier.align(androidx.compose.ui.Alignment.BottomCenter))
                bot.dusk.nativeapp.ui.settings.PreparedMessagePrompt(model)
                MenuLayer(menus)
            }
            }
            Errors(model, snackbar)
            OpenLinks(model, nav)
            Warmup(model)
        }
    }
}

/**
 * Work the first chat open would otherwise do on the main thread, done on a background thread instead (ChatWarmup):
 * after the first frame, every font weight the UI draws is loaded once (each is a variable-font instance, made on first
 * use), and each time the workspace's chats change the likely-next chats' timelines and reply shapes are built.
 */
@Composable
private fun Warmup(model: AppModel) {
    val resolver = androidx.compose.ui.platform.LocalFontFamilyResolver.current
    LaunchedEffect(resolver) {
        androidx.compose.runtime.withFrameNanos { }
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            bot.dusk.nativeapp.ui.theme.DuskType.weights.forEach { (family, weight) ->
                runCatching { resolver.resolve(family, androidx.compose.ui.text.font.FontWeight(weight)) }
            }
        }
    }
    val workspace by model.workspace.collectAsStateWithLifecycle()
    LaunchedEffect(workspace) {
        val ws = workspace ?: return@LaunchedEffect
        // The first pass runs as soon as the kept chats are shown (a quick tap after launch should find them warm);
        // later passes wait for the state to settle, and a newer state cancels an older pass.
        var warmed = false
        ws.state.filter { it.loaded }.collectLatest { s ->
            if (warmed) kotlinx.coroutines.delay(120)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { bot.dusk.nativeapp.ui.chat.ChatWarmup.prewarm(s) }
            warmed = true
        }
    }
}

@Composable
private fun Errors(model: AppModel, snackbar: SnackbarHostState) {
    val workspace by model.workspace.collectAsStateWithLifecycle()
    LaunchedEffect(workspace) {
        workspace?.errors?.collect { snackbar.showSnackbar(it) }
    }
    LaunchedEffect(Unit) {
        model.problems.collect { snackbar.showSnackbar(it) }
    }
}

@Composable
private fun OpenLinks(model: AppModel, nav: NavHostController) {
    val pair by model.pair.collectAsStateWithLifecycle()
    val places by model.places.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        model.open.collect { target ->
            if (places?.places.isNullOrEmpty()) return@collect
            when {
                target.pluginId != null -> nav.navigate(Routes.pluginDetail(target.pluginId)) { launchSingleTop = true }
                target.installUrl != null -> nav.navigate(Routes.TEMPLATES) { launchSingleTop = true }
                target.openAccount -> nav.navigate(Routes.ACCOUNT) { launchSingleTop = true }
                target.botId != null -> nav.navigate(Routes.chat(target.botId, target.threadId)) { launchSingleTop = true }
                target.roomId != null -> nav.navigate(Routes.room(target.roomId)) { launchSingleTop = true }
            }
            model.opened()
        }
    }
    LaunchedEffect(pair, places?.places?.size) {
        val count = places?.places?.size ?: 0
        if (pair is bot.dusk.nativeapp.PairState.Working || pair is bot.dusk.nativeapp.PairState.Failed) {
            if (nav.currentDestination?.route?.startsWith("pair") != true) nav.navigate(Routes.PAIR)
        } else if (count > 0 && nav.currentDestination?.route?.startsWith("pair") == true) {
            nav.navigate(Routes.HOME) { popUpTo(0) }
        }
    }
}

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun Graph(nav: NavHostController, model: AppModel, appearance: Appearance, start: String) {
    val still = appearance.reducedMotion
    SharedTransitionLayout {
    CompositionLocalProvider(LocalSharedScope provides this) {
    NavHost(
        nav, startDestination = start,
        enterTransition = { if (homeToChat(Routes.HOME)) ScreenMotion.chatEnter(still) else ScreenMotion.enter(still) },
        exitTransition = { if (homeToChat(Routes.HOME)) ScreenMotion.homeExit(still) else ScreenMotion.exit(still) },
        popEnterTransition = { if (chatToHome(Routes.HOME)) ScreenMotion.homePopEnter(still) else ScreenMotion.popEnter(still) },
        popExitTransition = { if (chatToHome(Routes.HOME)) ScreenMotion.chatPopExit(still) else ScreenMotion.popExit(still) },
    ) {
        composable(Routes.PAIR) { PairLanding(model, onScan = { nav.navigate(Routes.SCAN) }, onCode = { nav.navigate(Routes.CODE) }, onBack = if (nav.previousBackStackEntry != null) ({ nav.popBackStack() }) else null) }
        composable(Routes.SCAN) { ScannerScreen(model, onBack = { nav.popBackStack() }, onCode = { nav.navigate(Routes.CODE) { popUpTo(Routes.PAIR) } }) }
        composable(Routes.CODE) { CodeScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.HOME) {
            CompositionLocalProvider(LocalScreenScope provides this) {
            HomeScreen(
                model,
                openBot = { nav.navigate(Routes.chat(it)) },
                openRoom = { nav.navigate(Routes.room(it)) },
                openSearch = { nav.navigate(Routes.SEARCH) },
                openSettings = { nav.navigate(Routes.SETTINGS) },
                createBot = { nav.navigate(Routes.CREATE) },
                addPlace = { nav.navigate(Routes.PAIR) },
                openProfile = { nav.navigate(Routes.profile(it)) },
            )
            }
        }
        composable(Routes.SEARCH) {
            SearchScreen(
                model,
                onBack = { nav.popBackStack() },
                open = { hit ->
                    val bot = hit.botId
                    val group = hit.groupId
                    when {
                        bot != null -> nav.navigate(Routes.chat(bot, hit.threadId, hit.messageId))
                        group != null -> nav.navigate(Routes.room(group, hit.messageId))
                    }
                },
                openBot = { nav.navigate(Routes.chat(it)) },
                openRoom = { nav.navigate(Routes.room(it)) },
            )
        }
        composable(Routes.CHAT, arguments = listOf(navArgument("thread") { type = NavType.StringType; nullable = true; defaultValue = null }, navArgument("message") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            val botId = entry.arguments?.getString("botId") ?: return@composable
            CompositionLocalProvider(LocalScreenScope provides this) {
            ChatScreen(
                model, botId = botId, roomId = null,
                thread = entry.arguments?.getString("thread"), focusMessage = entry.arguments?.getString("message"),
                onBack = { nav.popBackStack() }, openProfile = { nav.navigate(Routes.profile(botId)) },
                openBrowser = { thread, url -> nav.navigate(Routes.browser(botId, thread, url)) },
                openPlugin = { appId -> nav.navigate(Routes.pluginDetail(appId)) },
                openDesktop = { nav.navigate(Routes.desktopViewer(botId)) },
                openCall = { thread -> nav.navigate(Routes.liveCall(botId, thread)) },
                openProviders = { nav.navigate(Routes.PROVIDERS) },
            )
            }
        }
        composable(Routes.ROOM, arguments = listOf(navArgument("message") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            val roomId = entry.arguments?.getString("roomId") ?: return@composable
            CompositionLocalProvider(LocalScreenScope provides this) {
                ChatScreen(
                    model, botId = null, roomId = roomId, thread = null, focusMessage = entry.arguments?.getString("message"), onBack = { nav.popBackStack() }, openProfile = {},
                    openBotChat = { id -> nav.navigate(Routes.chat(id)) },
                )
            }
        }
        composable(Routes.PROFILE) { entry ->
            val botId = entry.arguments?.getString("botId") ?: return@composable
            ProfileScreen(
                model, botId,
                onBack = { nav.popBackStack() },
                openRoutines = { nav.navigate(Routes.routines(botId)) },
                openChat = { thread -> nav.navigate(Routes.chat(botId, thread)) { popUpTo(Routes.HOME) } },
                openAgent = { page -> nav.navigate(Routes.agent(botId, page)) },
                onDeleted = { nav.navigate(Routes.HOME) { popUpTo(Routes.HOME) { inclusive = false } } },
                onDuplicated = { newId -> nav.navigate(Routes.chat(newId)) { popUpTo(Routes.HOME) } },
                openCall = { thread -> nav.navigate(Routes.liveCall(botId, thread)) },
            )
        }
        composable(Routes.CREATE) { CreateBotScreen(model, onBack = { nav.popBackStack() }, created = { nav.navigate(Routes.chat(it)) { popUpTo(Routes.HOME) } }) }
        composable(Routes.SETTINGS) {
            SettingsScreen(
                model, onBack = { nav.popBackStack() },
                open = { route -> nav.navigate(route) },
            )
        }
        composable(Routes.APPEARANCE) { AppearanceScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.PLACES) {
            PlacesScreen(model, onBack = { nav.popBackStack() }, addPlace = { nav.navigate(Routes.PAIR) }, openInstaBox = { nav.navigate(Routes.instabox(it)) }, openLog = { nav.navigate(Routes.CONNECTION_LOG) })
        }
        composable(Routes.INSTABOX) { entry ->
            val placeId = entry.arguments?.getString("placeId") ?: return@composable
            InstaBoxScreen(model, placeId, onBack = { nav.popBackStack() }, openLog = { nav.navigate(Routes.CONNECTION_LOG) })
        }
        composable(Routes.CONNECTION_LOG) { ConnectionLogScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.PROVIDERS) { ProvidersScreen(model, onBack = { nav.popBackStack() }, open = { nav.navigate(Routes.provider(it)) }) }
        composable(Routes.PLUGINS) {
            PluginsScreen(
                model,
                onBack = { nav.popBackStack() },
                openApp = { appId -> nav.navigate(Routes.pluginDetail(appId)) },
                openMcp = { nav.navigate(Routes.MCP_SERVERS) },
                openTemplates = { nav.navigate(Routes.TEMPLATES) },
            )
        }
        composable(Routes.PLUGIN_DETAIL) { entry ->
            val appId = entry.arguments?.getString("appId") ?: return@composable
            PluginDetailScreen(
                model,
                appId = appId,
                onBack = { nav.popBackStack() },
                openMcp = { nav.navigate(Routes.MCP_SERVERS) },
            )
        }
        composable(Routes.MCP_SERVERS) { McpServersScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.TEMPLATES) {
            TemplatesScreen(
                model,
                onBack = { nav.popBackStack() },
                openBot = { botId -> nav.navigate(Routes.chat(botId)) { popUpTo(Routes.HOME) } },
            )
        }
        composable(Routes.PROVIDER) { entry ->
            val id = entry.arguments?.getString("id") ?: return@composable
            ProviderScreen(model, id, onBack = { nav.popBackStack() })
        }
        composable(Routes.ROUTINES, arguments = listOf(navArgument("bot") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            RoutinesScreen(
                model,
                botId = entry.arguments?.getString("bot"),
                onBack = { nav.popBackStack() },
                openResult = { bId, rId, tId ->
                    when {
                        bId != null -> nav.navigate(Routes.chat(bId, tId))
                        rId != null -> nav.navigate(Routes.room(rId))
                    }
                },
            )
        }
        composable(Routes.INBOX) {
            NotificationsInboxScreen(
                model,
                onBack = { nav.popBackStack() },
                openTarget = { bId, rId, tId ->
                    when {
                        bId != null -> nav.navigate(Routes.chat(bId, tId))
                        rId != null -> nav.navigate(Routes.room(rId))
                    }
                },
            )
        }
        composable(Routes.VAULT) { VaultScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.ADVANCED) { AdvancedSettingsScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.FEEDBACK) { FeedbackScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.UPDATES) { UpdatesScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.LIVE_CALL, arguments = listOf(navArgument("thread") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            val botId = entry.arguments?.getString("botId") ?: return@composable
            LiveCallScreen(model, botId, onBack = { nav.popBackStack() }, openSetup = { nav.navigate(Routes.VOICE_CALLS) })
        }
        composable(Routes.VOICE_CALLS) {
            VoiceCallSettingsScreen(model, onBack = { nav.popBackStack() })
        }
        composable(Routes.DESKTOP_VIEWER, arguments = listOf(navArgument("bot") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
            DesktopViewerScreen(model, entry.arguments?.getString("bot"), onBack = { nav.popBackStack() })
        }
        composable(Routes.PHONES) { PhonesScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.CONNECTORS) {
            bot.dusk.nativeapp.ui.settings.ConnectorsScreen(
                model, onBack = { nav.popBackStack() },
                openPhoneApps = { nav.navigate(Routes.PHONE_APPS) }, openChatApps = { nav.navigate(Routes.chatApps(it)) },
                openPlugins = { nav.navigate(Routes.PLUGINS) }, openPhones = { nav.navigate(Routes.PHONES) },
            )
        }
        composable(Routes.PHONE_APPS) { bot.dusk.nativeapp.ui.settings.PhoneAppsScreen(model, onBack = { nav.popBackStack() }) }
        composable(Routes.CHAT_APPS) { entry ->
            bot.dusk.nativeapp.ui.settings.ChatAppsScreen(model, entry.arguments?.getString("botId").orEmpty(), onBack = { nav.popBackStack() })
        }
        composable(Routes.ABOUT) { AboutScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.ACCOUNT) { AccountScreen(model, onBack = { nav.popBackStack() }) }
        composable(
            Routes.BROWSER,
            arguments = listOf(
                navArgument("thread") { type = NavType.StringType; nullable = true; defaultValue = null },
                navArgument("url") { type = NavType.StringType; nullable = true; defaultValue = null },
            ),
        ) { entry ->
            val botId = entry.arguments?.getString("botId") ?: return@composable
            BrowserScreen(
                model, botId, entry.arguments?.getString("thread"),
                onBack = { nav.popBackStack() },
                startUrl = entry.arguments?.getString("url"),
            )
        }
        composable(Routes.AGENT) { entry ->
            val botId = entry.arguments?.getString("botId") ?: return@composable
            AgentPage(model, botId, entry.arguments?.getString("page").orEmpty(), onBack = { nav.popBackStack() })
        }
    }
    }
    }
}
