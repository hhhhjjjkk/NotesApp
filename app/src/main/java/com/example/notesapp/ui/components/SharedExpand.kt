package com.example.notesapp.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize

/**
 * 展开进度（保留字段以兼容调用方；共享元素放大时两个位移均为 0）。
 */
data class ExpandState(
    val p: Float,
    val upShiftPx: Float = 0f,
    val downShiftPx: Float = 0f
)

/**
 * 编辑页打开/关闭过渡（v3.14.0）：**整张卡片原地放大成全屏**（共享元素转场）。
 *
 * 这是用户最终确认要的效果：点中的那张小卡片四角向外扩展到屏幕四角，
 * 卡片内容连续放大、变成详情页。返回时反向缩回那张卡片。
 *
 * ## 实现（左上角为原点缩放 + 平移补偿）
 * 编辑页整页（含 Scaffold 背景、顶栏、正文、底栏）作为被缩放对象：
 * - p = 0：scaleX/scaleY = 卡片宽高占屏比，并把缩放后的页面平移到卡片左上角
 *          → 整页**精确等于被点击的卡片矩形**（四角重合）
 * - p = 1：scale = 1、平移 = 0 → 铺满全屏
 *
 * 由于卡片通常只占屏高约 10%，p 很小时文字确实会小 —— 这正是「卡片放大」该有的样子
 * （就像放大一张小图），不是缺陷。关键是首页在整个动画期间保持可见（见 NavHost
 * 的 homeExit），窗口外始终是列表，才看得出「卡片长大」。
 *
 * 几何验算（p=0）：页面横跨 [left·W, left·W + w·W]、纵跨 [top·H, top·H + h·H]，
 * 与卡片四边完全重合；p=1 精确铺满。
 *
 * 曲线与时长反编译自云析公告转场：cubic-bezier(0.4, 0, 0.2, 1)，300ms。
 */
// 参数反编译自云析 App 公告详情页的共享元素转场（SharedTransitionLayout + sharedBounds）：
//   boundsAnimationSpec = tween(300ms), easing = cubic-bezier(0.4, 0, 0.2, 1)
// 即卡片矩形平滑变形到全屏，用 Material 标准缓动。这里用手工 scale 复刻同一参数。
private val ExpandEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private const val ExpandDuration = 300

@Composable
fun SharedExpandBox(
    from: Rect?,
    closing: Boolean,
    onClosed: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable androidx.compose.foundation.layout.BoxScope.(state: ExpandState) -> Unit
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val progress = remember { Animatable(0f) }

    // key 用原始浮点值而非 Rect 实例，避免外层每帧新建 Rect 导致 effect 反复重启、
    // animateTo 被打断（那样动画看起来「没播」）。
    LaunchedEffect(from?.left, from?.top, from?.width, from?.height, size) {
        if (from == null) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        // 尺寸未测量时必须等待，不能 snapTo(1f)：首帧 size 为 Zero，若此时置 1，
        // 等 onSizeChanged 送来真实尺寸后 animateTo(1f) 就是 1→1，动画会被静默吃掉。
        if (size.width == 0 || size.height == 0) return@LaunchedEffect
        progress.animateTo(1f, tween(ExpandDuration, easing = ExpandEasing))
    }

    LaunchedEffect(closing) {
        if (!closing) return@LaunchedEffect
        // 缩回卡片后再 pop；alpha 淡到 0，不留残影
        progress.animateTo(0f, tween(ExpandDuration, easing = ExpandEasing))
        onClosed()
    }

    val p = progress.value
    val local = from

    if (local == null || size.width == 0 || size.height == 0) {
        Box(modifier = modifier.onSizeChanged { size = it }) {
            content(ExpandState(1f))
        }
        return
    }

    val w = local.width   // 卡片宽占屏比
    val h = local.height  // 卡片高占屏比

    Box(
        modifier = modifier
            .onSizeChanged { size = it }
            .graphicsLayer {
                transformOrigin = TransformOrigin(0f, 0f)
                scaleX = w + (1f - w) * p
                scaleY = h + (1f - h) * p
                // 平移补偿：p=0 把缩放后的页面推到卡片左上角，p=1 归零
                translationX = local.left * size.width * (1f - p)
                translationY = local.top * size.height * (1f - p)
                // 打开全程不透明（卡片本就是实心的，淡入会显得空）；关闭淡到 0 防残影
                alpha = if (closing) p else 1f
            }
    ) {
        content(ExpandState(p))
    }
}
