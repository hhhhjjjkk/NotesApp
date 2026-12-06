package com.example.notesapp.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.notesapp.data.ThemeMode
import com.example.notesapp.ui.screens.EditorScreen
import com.example.notesapp.ui.screens.HomeScreen
import com.example.notesapp.ui.screens.SettingsScreen
import com.example.notesapp.ui.screens.TrashScreen
import com.example.notesapp.ui.viewmodel.NotesViewModel
import com.example.notesapp.ui.viewmodel.SettingsViewModel

// animSpeed 0f~1f → duration 450ms~150ms（默认更利落，仍可通过滑块调节）
private fun animDuration(animSpeed: Float): Int =
    (450 - (animSpeed * 300).toInt()).coerceIn(150, 450)

// 统一使用对称缓动曲线（先加速后减速），进入和退出速度感受完全一致
private val sharedEasing = FastOutSlowInEasing

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun NotesNavHost(
    navController: NavHostController,
    notesViewModel: NotesViewModel,
    settingsViewModel: SettingsViewModel,
    modifier: Modifier = Modifier,
    initialNoteId: Long = 0L,
    onNoteIdConsumed: () -> Unit = {}
) {
    val animSpeed by settingsViewModel.animSpeed.collectAsStateWithLifecycle()
    val duration = animDuration(animSpeed)
    // 编辑页不透明底色需要真实的明暗主题（不能用 Color.Transparent 判断深浅）
    val editorThemeMode by settingsViewModel.themeMode.collectAsStateWithLifecycle()
    val editorDarkTheme = when (editorThemeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    // fade 与 slide 同 duration，避免进入退出速度感受不一致
    val fadeDuration = (duration * 0.6f).toInt().coerceAtLeast(80)

    // 通知点击进入时跳转到对应笔记编辑页（支持冷启动与热启动两种场景）
    LaunchedEffect(initialNoteId) {
        if (initialNoteId > 0L) {
            navController.navigate(Screen.Editor.createRoute(initialNoteId))
            onNoteIdConsumed()
        }
    }

    // 进入退出共用同一缓动曲线和同一 duration，速度完全一致
    val enterSlideSpec = { tween<IntOffset>(duration, easing = sharedEasing) }
    val enterFadeSpec = { tween<Float>(fadeDuration, easing = sharedEasing) }
    val exitSlideSpec = { tween<IntOffset>(duration, easing = sharedEasing) }
    val exitFadeSpec = { tween<Float>(fadeDuration, easing = sharedEasing) }

    // 首页：不移动、被覆盖 / 被揭开——不要给首页整体加缩放或位移。
    // ⚠️ 踩坑记录（勿删）：v3.7.0 给首页加过 scaleIn/scaleOut 做「旧页轻缩」，
    // 用户随即反馈底部滑块上浮动画异常；恢复为 None 后正常。
    // 现在底栏已彻底移除重播机制（v3.11.2），首页侧更没有理由再做整体变换。
    // 首页只在「打开编辑页」时淡出（配合编辑页进场），
    // 「返回首页」时由 homePopEnter 淡回，与编辑页淡出交叉。
    val homeEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        fadeIn(tween(duration, easing = sharedEasing))
    }
    // 打开编辑页时底层首页淡出。用 targetState（去向）判断——
    // v3.10.2 误用了 initialState，前缀永远命中不了 Editor，导致首页从不淡出。
    // 淡出要比编辑页淡入更快（约一半时长），形成 cross-fade。
    // ⚠️ v3.14.1 关键修复：destination.route 是**具体值** "editor/123"，
    // 而 Screen.Editor.route 是**模板** "editor/{noteId}"，用 == 比较永远为 false！
    // 这就是「打开/关闭动画时首页列表消失」的隐藏根因：homeExit/homePopEnter 的
    // Editor 分支从未命中，首页在转场时立即被移除，动画在空白上播。
    // 必须用前缀匹配（或 hasRoute）。
    fun isEditor(route: String?) = route != null && route.startsWith("editor/")

    // 共享元素边界变形（反编译自云析公告转场：300ms + cubic-bezier(0.4,0,0.2,1)）。
    // ⚠️ 必须用固定时长 tween，不能用 spring（偶发「从下方冒回」的根因）：
    //   - spring 即使临界阻尼(1f)，打断时带**初速度**仍会冲过目标再弹回 → 偶发过冲；
    //   - spring 时长不固定，与 NavHost 固定的 300ms 占位转场不同步，会被提前 dispose。
    // tween 单调插值：无过冲、时长确定、与 300ms 转场完全同步；打断时从当前值继续插值不瞬移。
    val smoothBounds = androidx.compose.animation.BoundsTransform { _, _ ->
        androidx.compose.animation.core.tween<androidx.compose.ui.geometry.Rect>(
            300,
            easing = androidx.compose.animation.core.CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
        )
    }

    val homeExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        if (isEditor(targetState.destination.route)) {
            // 打开编辑页时首页必须全程保持可见：展开窗口外露出的应是首页内容。
            // fadeOut(tween(300), 1f) = alpha 1→1（不透明不变），转场撑到与云析式展开动画一致（300ms）。
            fadeOut(tween(300), 1f)
        } else {
            ExitTransition.None
        }
    }
    // 关闭编辑页返回时首页淡回。用 initialState（离场页）判断是否为编辑页。
    val homePopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        if (isEditor(initialState.destination.route)) {
            // 返回时首页同样全程保持可见，让编辑页收拢窗口外露出的是首页。
            fadeIn(tween(300), 1f)
        } else {
            EnterTransition.None
        }
    }
    val homePopExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        ExitTransition.None
    }

    // 二级页面：进入叠加轻 fade 让边缘更柔和；返回时仅滑动退出，避免页面变透明露出首页显得拖
    val secondaryEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(enterSlideSpec()) { fullWidth -> fullWidth } +
            fadeIn(enterFadeSpec())
    }
    val secondaryExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(exitSlideSpec()) { fullWidth -> -fullWidth } +
            fadeOut(exitFadeSpec())
    }
    val secondaryPopEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(enterSlideSpec()) { fullWidth -> -fullWidth }
    }
    val secondaryPopExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(exitSlideSpec()) { fullWidth -> fullWidth }
    }
    // ===== 编辑页打开动画：从被点击卡片的真实矩形「原地展开」到全屏 =====
    // 参考视频（AndVVM 虚拟机详情）：点列表卡片 → 卡片本身平滑放大成详情页，
    // 内容连续过渡。这正是 Material 的「共享元素转场」。
    //
    // 编辑页/设置/回收站过渡：官方 sharedBounds 共享元素转场（云析同款），
    // 边界变形由 smoothBounds 统一控制（300ms + 云析缓动），NavHost 只做占位过渡。


    // ⚠️ v3.14.3 修复「打开动画未播完就返回，卡片闪一下再弹回」：
    // 编辑页进出必须用**占位式 fade**（alpha 1→1，无视觉变化），把视觉完全交给 sharedBounds。
    // 之前用真淡入 fadeIn(tween(300))（alpha 0→1）与 sharedBounds 的边界变形叠加，
    // 打断时两套动画反向节奏不同步 → 卡片闪到中间态再弹回。
    // 占位 fade 既让容器保持到共享元素动画结束，又只有一套动画在反向，打断平滑。
    val editorEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        fadeIn(tween(300), 1f)
    }
    val editorPopExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        fadeOut(tween(300), 1f)
    }

    // 用官方 SharedTransitionLayout 承载卡片→详情页的共享元素转场（云析同款）。
    // sharedBounds 需要同时处于 SharedTransitionScope 与 AnimatedVisibilityScope 中；
    // 前者由这里提供，后者由 composable lambda 的接收者 AnimatedContentScope 提供。
    SharedTransitionLayout {
        val sharedTransitionScope = this
        NavHost(
            navController = navController,
            startDestination = Screen.Home.route,
            modifier = modifier
        ) {
        composable(
            route = Screen.Home.route,
            enterTransition = homeEnter,
            exitTransition = homeExit,
            popEnterTransition = homePopEnter,
            popExitTransition = homePopExit
        ) {
            // AnimatedContentScope 即 AnimatedVisibilityScope，配合外层 SharedTransitionScope
            // 构造共享元素包装器，传给 HomeScreen 给每张卡片做 sharedBounds。
            val animatedScope = this
            HomeScreen(
                viewModel = notesViewModel,
                settingsViewModel = settingsViewModel,
                sharedElement = { key, content ->
                    with(sharedTransitionScope) {
                        content(
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = key),
                                animatedVisibilityScope = animatedScope,
                                boundsTransform = smoothBounds
                            )
                        )
                    }
                },
                onNoteClick = { noteId, _, _, _, _ ->
                    navController.navigate(Screen.Editor.createRoute(noteId))
                },
                onAddClick = { _, _ ->
                    navController.navigate(Screen.Editor.createRoute(0L))
                },
                onSettingsClick = {
                    navController.navigate(Screen.Settings.route)
                },
                onTrashClick = {
                    navController.navigate(Screen.Trash.route)
                }
            )
        }

        composable(
            route = Screen.Editor.route,
            arguments = listOf(navArgument("noteId") { type = NavType.LongType }),
            enterTransition = editorEnter,
            exitTransition = secondaryExit,
            popEnterTransition = secondaryPopEnter,
            popExitTransition = editorPopExit
        ) { backStackEntry ->
            val noteId = backStackEntry.arguments?.getLong("noteId") ?: 0L
            val animatedScope = this
            EditorScreen(
                viewModel = notesViewModel,
                noteId = noteId,
                isDarkTheme = editorDarkTheme,
                // 与列表卡片相同的 key，触发边界变形（sharedBounds）转场
                sharedElement = { key, content ->
                    with(sharedTransitionScope) {
                        content(
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = key),
                                animatedVisibilityScope = animatedScope,
                                boundsTransform = smoothBounds
                            )
                        )
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.Settings.route,
            enterTransition = editorEnter,
            exitTransition = editorPopExit,
            popEnterTransition = editorEnter,
            popExitTransition = editorPopExit
        ) {
            val animatedScope = this
            SettingsScreen(
                viewModel = settingsViewModel,
                sharedElement = { key, content ->
                    with(sharedTransitionScope) {
                        content(
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = key),
                                animatedVisibilityScope = animatedScope,
                                boundsTransform = smoothBounds
                            )
                        )
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Screen.Trash.route,
            enterTransition = editorEnter,
            exitTransition = editorPopExit,
            popEnterTransition = editorEnter,
            popExitTransition = editorPopExit
        ) {
            val animatedScope = this
            TrashScreen(
                viewModel = notesViewModel,
                settingsViewModel = settingsViewModel,
                sharedElement = { key, content ->
                    with(sharedTransitionScope) {
                        content(
                            Modifier.sharedBounds(
                                rememberSharedContentState(key = key),
                                animatedVisibilityScope = animatedScope,
                                boundsTransform = smoothBounds
                            )
                        )
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }
    }
}
}
