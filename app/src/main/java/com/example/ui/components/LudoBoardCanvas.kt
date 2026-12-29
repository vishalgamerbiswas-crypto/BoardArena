package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.game.LudoBoardLayout
import com.example.game.LudoBoardState
import com.example.game.LudoEngine
import com.example.game.PlayerColor
import com.example.game.PlayerInfo
import com.example.ui.theme.ArenaEmerald
import com.example.ui.theme.BoardLineDark
import com.example.ui.theme.BoardParchment
import com.example.ui.theme.BoardParchmentAlt
import com.example.ui.theme.BoardWalnut
import com.example.ui.theme.BoardWalnutDark
import com.example.ui.theme.SafeStarGold
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

// ---------------------------------------------------------------------------
// 1. Classic 15x15 Square Track Coordinates (2, 3, or 4 Players)
// ---------------------------------------------------------------------------
private val SQUARE_TRACK_CELLS: List<Pair<Int, Int>> = listOf(
    // Arm 0 (Top-Left, entering rightward at (1,6))
    1 to 6, 2 to 6, 3 to 6, 4 to 6, 5 to 6,
    6 to 5, 6 to 4, 6 to 3, 6 to 2, 6 to 1, 6 to 0,
    7 to 0,
    8 to 0,
    // Arm 1 (Top-Right, entering downward at (8,1))
    8 to 1, 8 to 2, 8 to 3, 8 to 4, 8 to 5,
    9 to 6, 10 to 6, 11 to 6, 12 to 6, 13 to 6, 14 to 6,
    14 to 7,
    14 to 8,
    // Arm 2 (Bottom-Right, entering leftward at (13,8))
    13 to 8, 12 to 8, 11 to 8, 10 to 8, 9 to 8,
    8 to 9, 8 to 10, 8 to 11, 8 to 12, 8 to 13, 8 to 14,
    7 to 14,
    6 to 14,
    // Arm 3 (Bottom-Left, entering upward at (6,13))
    6 to 13, 6 to 12, 6 to 11, 6 to 10, 6 to 9,
    5 to 8, 4 to 8, 3 to 8, 2 to 8, 1 to 8, 0 to 8,
    0 to 7,
    0 to 6
)

private fun squareHomeStretchCell(seat: Int, stretchIdx: Int): Pair<Int, Int> = when (seat) {
    0 -> (1 + stretchIdx) to 7       // Left -> Center
    1 -> 7 to (1 + stretchIdx)       // Top -> Center
    2 -> (13 - stretchIdx) to 7      // Right -> Center
    else -> 7 to (13 - stretchIdx)   // Bottom -> Center
}

private fun squareYardRect(seat: Int, originX: Float, originY: Float, cell: Float): Rect = when (seat) {
    0 -> Rect(originX, originY, originX + 6 * cell, originY + 6 * cell)
    1 -> Rect(originX + 9 * cell, originY, originX + 15 * cell, originY + 6 * cell)
    2 -> Rect(originX + 9 * cell, originY + 9 * cell, originX + 15 * cell, originY + 15 * cell)
    else -> Rect(originX, originY + 9 * cell, originX + 6 * cell, originY + 15 * cell)
}

private class SquareGeometry(val originX: Float, val originY: Float, val cell: Float) {
    val center = Offset(originX + 7.5f * cell, originY + 7.5f * cell)

    fun cellCenter(col: Int, row: Int): Offset =
        Offset(originX + (col + 0.5f) * cell, originY + (row + 0.5f) * cell)

    fun yardRect(seat: Int): Rect = squareYardRect(seat, originX, originY, cell)

    fun yardSlotCenter(seat: Int, tokenIndex: Int): Offset {
        val rect = yardRect(seat)
        val inner = rect.deflate(cell * 1.15f)
        val dx = inner.width * 0.25f
        val dy = inner.height * 0.25f
        val cx = rect.center.x
        val cy = rect.center.y - cell * 0.14f
        return when (tokenIndex) {
            0 -> Offset(cx - dx, cy - dy)
            1 -> Offset(cx + dx, cy - dy)
            2 -> Offset(cx - dx, cy + dy)
            else -> Offset(cx + dx, cy + dy)
        }
    }

    fun homeSlotCenter(seat: Int, tokenIndex: Int): Offset {
        val shift = (tokenIndex - 1.5f) * cell * 0.30f
        return when (seat) {
            0 -> Offset(center.x - cell * 0.72f, center.y + shift)
            1 -> Offset(center.x + shift, center.y - cell * 0.72f)
            2 -> Offset(center.x + cell * 0.72f, center.y + shift)
            else -> Offset(center.x + shift, center.y + cell * 0.72f)
        }
    }

    fun tokenPosition(seat: Int, tokenIndex: Int, steps: Int): Offset = when {
        steps == 0 -> yardSlotCenter(seat, tokenIndex)
        steps == LudoBoardLayout.SQUARE.homeSteps -> homeSlotCenter(seat, tokenIndex)
        steps in 1..LudoBoardLayout.SQUARE.homeEntrySteps -> {
            val g = LudoEngine.toGlobalTrackIndex(seat, steps, LudoBoardLayout.SQUARE) ?: 0
            val (c, r) = SQUARE_TRACK_CELLS[g]
            cellCenter(c, r)
        }
        else -> {
            val stretchIdx = (steps - LudoBoardLayout.SQUARE.homeEntrySteps - 1).coerceIn(0, 4)
            val (c, r) = squareHomeStretchCell(seat, stretchIdx)
            cellCenter(c, r)
        }
    }
}

// ---------------------------------------------------------------------------
// 2. Circular 6-Zone Geometry (5 or 6 Players)
// ---------------------------------------------------------------------------
private class CircularGeometry(
    val center: Offset,
    val cell: Float,
    val rInner: Float
) {
    fun armAngleRad(arm: Int): Float = ((-90.0 + arm * 60.0) * PI / 180.0).toFloat()

    fun cellCenter(arm: Int, col: Int, row: Int): Offset {
        val theta = armAngleRad(arm)
        val ux = cos(theta); val uy = sin(theta)
        val vx = -uy; val vy = ux
        val r = rInner + (row + 0.5f) * cell
        return Offset(center.x + ux * r + vx * (col * cell), center.y + uy * r + vy * (col * cell))
    }

    fun cellCorners(arm: Int, col: Int, row: Int): List<Offset> {
        val theta = armAngleRad(arm)
        val ux = cos(theta); val uy = sin(theta)
        val vx = -uy; val vy = ux
        val r0 = rInner + row * cell
        val r1 = rInner + (row + 1) * cell
        val l0 = (col - 0.5f) * cell
        val l1 = (col + 0.5f) * cell
        return listOf(
            Offset(center.x + ux * r0 + vx * l0, center.y + uy * r0 + vy * l0),
            Offset(center.x + ux * r1 + vx * l0, center.y + uy * r1 + vy * l0),
            Offset(center.x + ux * r1 + vx * l1, center.y + uy * r1 + vy * l1),
            Offset(center.x + ux * r0 + vx * l1, center.y + uy * r0 + vy * l1)
        )
    }

    fun trackIndexToCell(trackIndex: Int): Triple<Int, Int, Int> {
        val total = LudoBoardLayout.CIRCULAR.totalTrackCells
        val normalized = ((trackIndex % total) + total) % total
        val arm = normalized / LudoBoardLayout.CIRCULAR.cellsPerArm
        val local = normalized % LudoBoardLayout.CIRCULAR.cellsPerArm
        return when {
            local in 0..5 -> Triple(arm, -1, local)
            local == 6 -> Triple(arm, 0, 5)
            else -> Triple(arm, 1, 12 - local)
        }
    }

    fun yardCenter(arm: Int): Offset {
        val angle = armAngleRad(arm) + (30.0 * PI / 180.0).toFloat()
        val r = rInner + 3.72f * cell
        return Offset(center.x + cos(angle) * r, center.y + sin(angle) * r)
    }

    fun yardSlotCenter(arm: Int, tokenIndex: Int): Offset {
        val yc = yardCenter(arm)
        val d = cell * 0.58f
        val offsets = listOf(
            Offset(-d, -d * 0.85f),
            Offset(d, -d * 0.85f),
            Offset(-d, d * 0.85f),
            Offset(d, d * 0.85f)
        )
        val o = offsets.getOrElse(tokenIndex) { Offset.Zero }
        return Offset(yc.x + o.x, yc.y + o.y)
    }

    fun homeSlotCenter(arm: Int, tokenIndex: Int): Offset {
        val theta = armAngleRad(arm)
        val r = rInner * 0.58f
        val ux = cos(theta); val uy = sin(theta)
        val vx = -uy; val vy = ux
        val shift = (tokenIndex - 1.5f) * cell * 0.24f
        return Offset(center.x + ux * r + vx * shift, center.y + uy * r + vy * shift)
    }

    fun tokenPosition(seat: Int, tokenIndex: Int, steps: Int): Offset = when {
        steps == 0 -> yardSlotCenter(seat, tokenIndex)
        steps == LudoBoardLayout.CIRCULAR.homeSteps -> homeSlotCenter(seat, tokenIndex)
        steps in 1..LudoBoardLayout.CIRCULAR.homeEntrySteps -> {
            val g = LudoEngine.toGlobalTrackIndex(seat, steps, LudoBoardLayout.CIRCULAR) ?: 0
            val (arm, col, row) = trackIndexToCell(g)
            cellCenter(arm, col, row)
        }
        else -> {
            val stretchIdx = (steps - LudoBoardLayout.CIRCULAR.homeEntrySteps - 1).coerceIn(0, 4)
            cellCenter(seat, 0, 4 - stretchIdx)
        }
    }
}

// ---------------------------------------------------------------------------
// Unified Dynamic Ludo Board Canvas (Auto-switches Square 2-4 vs Circular 5-6)
// ---------------------------------------------------------------------------
@Composable
fun LudoBoardCanvas(
    players: List<PlayerInfo>,
    boardState: LudoBoardState,
    activePlayerIndex: Int,
    canInteract: Boolean,
    connectedUids: List<String> = emptyList(),
    showConnectionDots: Boolean = false,
    onTokenTapped: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val layout = LudoBoardLayout.forPlayerCount(players.size)
    val activePlayer = players.getOrNull(activePlayerIndex)
    val seatColorMap = players.associate { it.seatIndex to it.color }

    val pulseTransition = rememberInfiniteTransition(label = "ludo_active_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(720, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "active_glow"
    )

    // Smooth step-by-step token hop animation driven by moveSequence changes
    val moveProgress = remember { Animatable(1f) }
    LaunchedEffect(boardState.moveSequence) {
        if (boardState.moveSequence > 0 && boardState.lastMovedTokenIndex >= 0) {
            val delta = abs(boardState.lastToSteps - boardState.lastFromSteps).coerceIn(1, 6)
            moveProgress.snapTo(0f)
            moveProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = (180 + delta * 115).coerceIn(280, 820),
                    easing = FastOutSlowInEasing
                )
            )
        } else {
            moveProgress.snapTo(1f)
        }
    }

    val semanticsLabel = if (layout == LudoBoardLayout.SQUARE) {
        "Square 4-zone Ludo board for ${players.size} players"
    } else {
        "Circular 6-zone Ludo board for ${players.size} players"
    }
    val boardTag = if (layout == LudoBoardLayout.SQUARE) "ludo_square_board" else "ludo_circular_board"

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = semanticsLabel }
            .testTag(boardTag)
            .pointerInput(players, boardState, activePlayerIndex, canInteract, layout) {
                if (!canInteract || !boardState.awaitingMoveSelection || activePlayer == null) return@pointerInput
                detectTapGestures { tap ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val minDim = min(w, h)
                    val tokens = boardState.tokensFor(activePlayer.color)
                    var bestIdx = -1
                    var bestDist = Float.MAX_VALUE
                    val threshold: Float

                    if (layout == LudoBoardLayout.SQUARE) {
                        val pad = minDim * 0.03f
                        val inner = minDim - pad * 2f
                        val cell = inner / 15f
                        val ox = (w - minDim) / 2f + pad
                        val oy = (h - minDim) / 2f + pad
                        val geo = SquareGeometry(ox, oy, cell)
                        threshold = cell * 1.45f
                        for (idx in boardState.movableTokenIndices) {
                            val pos = geo.tokenPosition(activePlayer.seatIndex, idx, tokens[idx])
                            val d = hypot(tap.x - pos.x, tap.y - pos.y)
                            if (d < threshold && d < bestDist) {
                                bestDist = d
                                bestIdx = idx
                            }
                        }
                    } else {
                        val boardR = minDim * 0.475f
                        val cell = boardR / 9.2f
                        val geo = CircularGeometry(Offset(w / 2f, h / 2f), cell, 3f * cell)
                        threshold = cell * 1.45f
                        for (idx in boardState.movableTokenIndices) {
                            val pos = geo.tokenPosition(activePlayer.seatIndex, idx, tokens[idx])
                            val d = hypot(tap.x - pos.x, tap.y - pos.y)
                            if (d < threshold && d < bestDist) {
                                bestDist = d
                                bestIdx = idx
                            }
                        }
                    }
                    if (bestIdx >= 0) onTokenTapped(bestIdx)
                }
            }
    ) {
        if (layout == LudoBoardLayout.SQUARE) {
            drawSquareLudoBoard(
                players = players,
                seatColorMap = seatColorMap,
                boardState = boardState,
                activePlayer = activePlayer,
                canInteract = canInteract,
                connectedUids = connectedUids,
                showConnectionDots = showConnectionDots,
                pulse = pulse,
                animProgress = moveProgress.value
            )
        } else {
            drawCircularLudoBoard(
                players = players,
                seatColorMap = seatColorMap,
                boardState = boardState,
                activePlayer = activePlayer,
                canInteract = canInteract,
                connectedUids = connectedUids,
                showConnectionDots = showConnectionDots,
                pulse = pulse,
                animProgress = moveProgress.value
            )
        }
    }
}

// ---------------------------------------------------------------------------
// Square Board Renderer (2, 3, or 4 Players — Original Royal Tabletop Style)
// ---------------------------------------------------------------------------
private fun DrawScope.drawSquareLudoBoard(
    players: List<PlayerInfo>,
    seatColorMap: Map<Int, PlayerColor>,
    boardState: LudoBoardState,
    activePlayer: PlayerInfo?,
    canInteract: Boolean,
    connectedUids: List<String>,
    showConnectionDots: Boolean,
    pulse: Float,
    animProgress: Float
) {
    val minDim = min(size.width, size.height)
    val framePad = minDim * 0.03f
    val inner = minDim - framePad * 2f
    val cell = inner / 15f
    val ox = (size.width - minDim) / 2f + framePad
    val oy = (size.height - minDim) / 2f + framePad
    val geo = SquareGeometry(ox, oy, cell)

    // Outer walnut beveled frame + satin brass trim
    drawRoundRect(
        brush = Brush.linearGradient(listOf(BoardWalnut, BoardWalnutDark)),
        topLeft = Offset(ox - framePad, oy - framePad),
        size = Size(minDim, minDim),
        cornerRadius = CornerRadius(framePad * 1.4f, framePad * 1.4f)
    )
    drawRoundRect(
        color = SafeStarGold.copy(alpha = 0.78f),
        topLeft = Offset(ox - framePad * 0.35f, oy - framePad * 0.35f),
        size = Size(inner + framePad * 0.7f, inner + framePad * 0.7f),
        cornerRadius = CornerRadius(framePad * 0.7f, framePad * 0.7f),
        style = Stroke(width = cell * 0.12f)
    )

    // Inner parchment base
    drawRect(color = BoardParchment, topLeft = Offset(ox, oy), size = Size(inner, inner))

    // 1. Draw the 52 shared main track cells
    val safeIndices = LudoEngine.safeTrackIndices(LudoBoardLayout.SQUARE)
    SQUARE_TRACK_CELLS.forEachIndexed { idx, (col, row) ->
        val tl = Offset(ox + col * cell, oy + row * cell)
        val isStart = idx % 13 == 0
        val startSeat = idx / 13
        val startColor = if (isStart) seatColorMap[startSeat]?.color?.copy(alpha = 0.88f) else null
        val fill = startColor ?: if (idx % 2 == 0) BoardParchment else BoardParchmentAlt

        drawRect(color = fill, topLeft = tl, size = Size(cell, cell))
        drawRect(
            color = BoardLineDark.copy(alpha = 0.42f),
            topLeft = tl,
            size = Size(cell, cell),
            style = Stroke(width = cell * 0.045f)
        )
        if (idx in safeIndices) {
            drawStar(
                center = geo.cellCenter(col, row),
                outerR = cell * 0.32f,
                innerR = cell * 0.14f,
                color = if (isStart) Color.White else SafeStarGold
            )
        }
    }

    // 2. Draw 4 colored Home Stretches
    for (seat in 0 until 4) {
        val c = seatColorMap[seat]?.color ?: Color(0xFF94A3B8).copy(alpha = 0.32f)
        for (s in 0 until 5) {
            val (col, row) = squareHomeStretchCell(seat, s)
            val tl = Offset(ox + col * cell, oy + row * cell)
            drawRect(color = c.copy(alpha = if (seatColorMap.containsKey(seat)) 0.84f else 0.28f), topLeft = tl, size = Size(cell, cell))
            drawRect(color = BoardParchment.copy(alpha = 0.85f), topLeft = tl, size = Size(cell, cell), style = Stroke(width = cell * 0.05f))
        }
    }

    // 3. Center HOME medallion (3x3 square divided into 4 jewel triangles)
    val cLeft = ox + 6 * cell
    val cTop = oy + 6 * cell
    val cRight = ox + 9 * cell
    val cBottom = oy + 9 * cell
    val center = geo.center
    val triangles = listOf(
        0 to listOf(Offset(cLeft, cTop), Offset(cLeft, cBottom)),
        1 to listOf(Offset(cLeft, cTop), Offset(cRight, cTop)),
        2 to listOf(Offset(cRight, cTop), Offset(cRight, cBottom)),
        3 to listOf(Offset(cLeft, cBottom), Offset(cRight, cBottom))
    )
    triangles.forEach { (seat, pts) ->
        val p = Path().apply {
            moveTo(center.x, center.y)
            lineTo(pts[0].x, pts[0].y)
            lineTo(pts[1].x, pts[1].y)
            close()
        }
        val color = seatColorMap[seat]?.color ?: Color(0xFF64748B)
        drawPath(p, color = color.copy(alpha = if (seatColorMap.containsKey(seat)) 0.94f else 0.36f))
        drawPath(p, color = BoardParchment, style = Stroke(width = cell * 0.06f))
    }
    drawCircle(color = BoardWalnutDark, radius = cell * 0.56f, center = center)
    drawCircle(color = SafeStarGold, radius = cell * 0.50f, center = center, style = Stroke(width = cell * 0.07f))
    drawStar(center = center, outerR = cell * 0.30f, innerR = cell * 0.14f, color = SafeStarGold)

    // 4. Draw 4 Corner Home Zones with player-specific anchored TURN indicator!
    for (seat in 0 until 4) {
        val rect = geo.yardRect(seat)
        val player = players.firstOrNull { it.seatIndex == seat }
        val isActive = player != null && activePlayer?.seatIndex == seat
        val zoneColor = player?.color?.color ?: Color(0xFF64748B)

        // Base satin tint
        drawRect(
            brush = Brush.linearGradient(
                colors = if (player != null) {
                    listOf(lerp(zoneColor, Color.Black, 0.22f), zoneColor.copy(alpha = 0.92f))
                } else {
                    listOf(Color(0xFF283447), Color(0xFF1E293B))
                },
                start = rect.topLeft,
                end = rect.bottomRight
            ),
            topLeft = rect.topLeft,
            size = rect.size
        )

        // Active turn pulsing glow halo around the active player's home area!
        if (isActive) {
            drawRect(
                color = Color.White.copy(alpha = 0.32f + pulse * 0.58f),
                topLeft = rect.topLeft + Offset(cell * 0.1f, cell * 0.1f),
                size = Size(rect.width - cell * 0.2f, rect.height - cell * 0.2f),
                style = Stroke(width = cell * (0.20f + pulse * 0.12f))
            )
            drawRect(
                color = SafeStarGold.copy(alpha = 0.55f + pulse * 0.45f),
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = cell * 0.13f)
            )
        } else {
            drawRect(
                color = BoardWalnutDark.copy(alpha = 0.55f),
                topLeft = rect.topLeft,
                size = rect.size,
                style = Stroke(width = cell * 0.08f)
            )
        }

        // Inner inlaid ivory tray
        val tray = rect.deflate(cell * 0.72f)
        drawRoundRect(
            color = if (player != null) BoardParchment else Color(0xFF334155).copy(alpha = 0.5f),
            topLeft = tray.topLeft,
            size = tray.size,
            cornerRadius = CornerRadius(cell * 0.55f, cell * 0.55f)
        )
        drawRoundRect(
            color = if (isActive) zoneColor else zoneColor.copy(alpha = 0.4f),
            topLeft = tray.topLeft,
            size = tray.size,
            cornerRadius = CornerRadius(cell * 0.55f, cell * 0.55f),
            style = Stroke(width = cell * 0.08f)
        )

        // 4 recessed token pedestals
        for (t in 0 until 4) {
            val sc = geo.yardSlotCenter(seat, t)
            drawCircle(color = zoneColor.copy(alpha = 0.18f), radius = cell * 0.54f, center = sc)
            drawCircle(color = zoneColor.copy(alpha = 0.58f), radius = cell * 0.54f, center = sc, style = Stroke(width = cell * 0.07f))
        }

        // Player name + anchored "TURN" badge right inside/above their home zone
        if (player != null) {
            val isOnline = !showConnectionDots || connectedUids.contains(player.uid)
            val homeCount = boardState.finishedCount(player.color)
            val pillTop = rect.bottom - cell * 0.72f
            val pillW = cell * 4.7f
            val pillH = cell * 0.66f
            val pillX = rect.center.x - pillW / 2f

            drawRoundRect(
                color = if (isActive) SafeStarGold else Color(0xCC0F172A),
                topLeft = Offset(pillX, pillTop),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
            )
            if (showConnectionDots) {
                drawCircle(
                    color = if (isOnline) ArenaEmerald else Color(0xFF94A3B8),
                    radius = pillH * 0.22f,
                    center = Offset(pillX + pillH * 0.46f, pillTop + pillH / 2f)
                )
            }
            drawContext.canvas.nativeCanvas.apply {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isActive) android.graphics.Color.rgb(28, 18, 0) else android.graphics.Color.WHITE
                    textSize = cell * 0.36f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val label = if (isActive) {
                    "▶ ${player.name.take(8).uppercase()} • TURN"
                } else {
                    "${player.name.take(9)} • $homeCount/4"
                }
                drawText(label, rect.center.x + (if (showConnectionDots) cell * 0.14f else 0f), pillTop + pillH * 0.70f, p)
            }
        } else {
            drawStar(center = rect.center, outerR = cell * 0.9f, innerR = cell * 0.4f, color = Color.White.copy(alpha = 0.12f))
        }
    }

    // 5. Render Tokens (with smooth hop-by-hop arc animation!)
    renderTokens(
        players = players,
        layout = LudoBoardLayout.SQUARE,
        boardState = boardState,
        activePlayer = activePlayer,
        canInteract = canInteract,
        cell = cell,
        pulse = pulse,
        animProgress = animProgress,
        positionOf = { seat, tIdx, steps -> geo.tokenPosition(seat, tIdx, steps) }
    )
}

// ---------------------------------------------------------------------------
// Circular Board Renderer (5 or 6 Players — Original 6-Zone Ring Style)
// ---------------------------------------------------------------------------
private fun DrawScope.drawCircularLudoBoard(
    players: List<PlayerInfo>,
    seatColorMap: Map<Int, PlayerColor>,
    boardState: LudoBoardState,
    activePlayer: PlayerInfo?,
    canInteract: Boolean,
    connectedUids: List<String>,
    showConnectionDots: Boolean,
    pulse: Float,
    animProgress: Float
) {
    val minDim = min(size.width, size.height)
    val center = Offset(size.width / 2f, size.height / 2f)
    val outerR = minDim * 0.492f
    val boardR = minDim * 0.475f
    val cell = boardR / 9.2f
    val geo = CircularGeometry(center, cell, 3f * cell)

    // Layered walnut & brass circular tabletop bezel
    drawCircle(
        brush = Brush.radialGradient(listOf(BoardWalnut, BoardWalnutDark), center, outerR),
        radius = outerR,
        center = center
    )
    drawCircle(
        color = SafeStarGold.copy(alpha = 0.80f),
        radius = outerR - cell * 0.14f,
        center = center,
        style = Stroke(width = cell * 0.12f)
    )
    drawCircle(
        brush = Brush.radialGradient(listOf(Color(0xFF283C57), Color(0xFF131D2E)), center, boardR),
        radius = boardR * 0.99f,
        center = center
    )
    // Subtle decorative concentric ring inlays
    drawCircle(color = SafeStarGold.copy(alpha = 0.14f), radius = boardR * 0.90f, center = center, style = Stroke(width = cell * 0.05f))
    drawCircle(color = SafeStarGold.copy(alpha = 0.10f), radius = boardR * 0.62f, center = center, style = Stroke(width = cell * 0.04f))

    // 1. Draw 6 radial player Home Zones around the circular perimeter with anchored turn badges
    for (arm in 0 until 6) {
        val player = players.firstOrNull { it.seatIndex == arm }
        val isActive = player != null && activePlayer?.seatIndex == arm
        val zoneColor = player?.color?.color ?: Color(0xFF475569)
        val yc = geo.yardCenter(arm)
        val padR = cell * 1.56f

        if (isActive) {
            drawCircle(
                color = SafeStarGold.copy(alpha = 0.34f + pulse * 0.42f),
                radius = padR * (1.12f + pulse * 0.08f),
                center = yc
            )
            drawCircle(
                color = Color.White,
                radius = padR * 1.07f,
                center = yc,
                style = Stroke(width = cell * 0.13f)
            )
        }
        drawCircle(
            color = if (player != null) zoneColor.copy(alpha = 0.86f) else Color(0xFF1E293B).copy(alpha = 0.55f),
            radius = padR,
            center = yc
        )
        drawCircle(
            color = if (player != null) BoardParchment else Color(0xFF334155).copy(alpha = 0.42f),
            radius = padR * 0.82f,
            center = yc
        )
        for (t in 0 until 4) {
            val slot = geo.yardSlotCenter(arm, t)
            drawCircle(color = zoneColor.copy(alpha = 0.22f), radius = cell * 0.40f, center = slot)
            drawCircle(color = zoneColor.copy(alpha = 0.58f), radius = cell * 0.40f, center = slot, style = Stroke(width = cell * 0.06f))
        }

        if (player != null) {
            val isOnline = !showConnectionDots || connectedUids.contains(player.uid)
            val pillW = cell * 3.1f
            val pillH = cell * 0.58f
            val pillCenter = Offset(yc.x, yc.y + padR * 0.90f)
            drawRoundRect(
                color = if (isActive) SafeStarGold else Color(0xDD0F172A),
                topLeft = Offset(pillCenter.x - pillW / 2f, pillCenter.y - pillH / 2f),
                size = Size(pillW, pillH),
                cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
            )
            if (showConnectionDots) {
                drawCircle(
                    color = if (isOnline) ArenaEmerald else Color(0xFF94A3B8),
                    radius = pillH * 0.20f,
                    center = Offset(pillCenter.x - pillW / 2f + pillH * 0.45f, pillCenter.y)
                )
            }
            drawContext.canvas.nativeCanvas.apply {
                val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (isActive) android.graphics.Color.rgb(28, 18, 0) else android.graphics.Color.WHITE
                    textSize = cell * 0.34f
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                }
                val txt = if (isActive) "▶ ${player.name.take(6).uppercase()}" else player.name.take(7)
                drawText(txt, pillCenter.x + (if (showConnectionDots) cell * 0.14f else 0f), pillCenter.y + p.textSize * 0.35f, p)
            }
        }
    }

    // 2. Draw all 78 main track cells
    val safeIndices = LudoEngine.safeTrackIndices(LudoBoardLayout.CIRCULAR)
    for (idx in 0 until LudoBoardLayout.CIRCULAR.totalTrackCells) {
        val (arm, col, row) = geo.trackIndexToCell(idx)
        val isStart = (idx % 13) == 8
        val startColor = if (isStart) seatColorMap[arm]?.color?.copy(alpha = 0.88f) ?: Color(0xFF94A3B8) else null
        val fill = startColor ?: if (idx % 2 == 0) BoardParchment else BoardParchmentAlt

        drawQuad(geo.cellCorners(arm, col, row), fill, BoardLineDark.copy(alpha = 0.6f), cell * 0.05f)
        if (idx in safeIndices) {
            drawStar(geo.cellCenter(arm, col, row), cell * 0.30f, cell * 0.13f, if (isStart) Color.White else SafeStarGold)
        }
    }

    // 3. Draw 6 colored Home Stretches
    for (arm in 0 until 6) {
        val c = seatColorMap[arm]?.color ?: Color(0xFF64748B).copy(alpha = 0.35f)
        for (row in 0..4) {
            drawQuad(
                geo.cellCorners(arm, 0, row),
                c.copy(alpha = if (seatColorMap.containsKey(arm)) 0.84f else 0.25f),
                BoardParchment.copy(alpha = 0.85f),
                cell * 0.055f
            )
        }
    }

    // 4. Center hexagonal HOME medallion
    for (arm in 0 until 6) {
        val tPrev = geo.armAngleRad(arm) - (30.0 * PI / 180.0).toFloat()
        val tNext = geo.armAngleRad(arm) + (30.0 * PI / 180.0).toFloat()
        val v1 = Offset(center.x + cos(tPrev) * geo.rInner, center.y + sin(tPrev) * geo.rInner)
        val v2 = Offset(center.x + cos(tNext) * geo.rInner, center.y + sin(tNext) * geo.rInner)
        val tri = Path().apply {
            moveTo(center.x, center.y)
            lineTo(v1.x, v1.y)
            lineTo(v2.x, v2.y)
            close()
        }
        val color = seatColorMap[arm]?.color ?: Color(0xFF475569)
        drawPath(tri, color = color.copy(alpha = if (seatColorMap.containsKey(arm)) 0.94f else 0.42f))
        drawPath(tri, color = BoardParchment.copy(alpha = 0.82f), style = Stroke(width = cell * 0.055f))
    }
    drawCircle(color = BoardWalnutDark, radius = cell * 0.72f, center = center)
    drawCircle(color = SafeStarGold, radius = cell * 0.66f, center = center, style = Stroke(width = cell * 0.08f))
    drawStar(center = center, outerR = cell * 0.40f, innerR = cell * 0.19f, color = SafeStarGold)

    // 5. Render Tokens (with smooth hop-by-hop arc animation!)
    renderTokens(
        players = players,
        layout = LudoBoardLayout.CIRCULAR,
        boardState = boardState,
        activePlayer = activePlayer,
        canInteract = canInteract,
        cell = cell,
        pulse = pulse,
        animProgress = animProgress,
        positionOf = { seat, tIdx, steps -> geo.tokenPosition(seat, tIdx, steps) }
    )
}

private fun DrawScope.renderTokens(
    players: List<PlayerInfo>,
    layout: LudoBoardLayout,
    boardState: LudoBoardState,
    activePlayer: PlayerInfo?,
    canInteract: Boolean,
    cell: Float,
    pulse: Float,
    animProgress: Float,
    positionOf: (seat: Int, tokenIndex: Int, steps: Int) -> Offset
) {
    data class TokenRender(
        val player: PlayerInfo,
        val tokenIndex: Int,
        val steps: Int,
        val pos: Offset,
        val isMovable: Boolean,
        val hopElevation: Float
    )

    val all = mutableListOf<TokenRender>()
    for (player in players) {
        val stepsList = boardState.tokensFor(player.color)
        for (tIdx in stepsList.indices) {
            val steps = stepsList[tIdx]
            val isAnimTarget = animProgress < 1f &&
                boardState.lastMovedColor == player.color.name &&
                boardState.lastMovedTokenIndex == tIdx

            val (renderPos, hopElevation) = if (isAnimTarget) {
                val from = boardState.lastFromSteps
                val to = boardState.lastToSteps
                if (from == 0 || to == 0 || to <= from) {
                    val p0 = positionOf(player.seatIndex, tIdx, from)
                    val p1 = positionOf(player.seatIndex, tIdx, to)
                    val arc = sin(animProgress * PI).toFloat()
                    Offset(p0.x + (p1.x - p0.x) * animProgress, p0.y + (p1.y - p0.y) * animProgress) to arc
                } else {
                    val span = (to - from).toFloat()
                    val exact = from + span * animProgress
                    val stepA = exact.toInt().coerceIn(from, to)
                    val stepB = (stepA + 1).coerceIn(from, to)
                    val frac = exact - stepA
                    val p0 = positionOf(player.seatIndex, tIdx, stepA)
                    val p1 = positionOf(player.seatIndex, tIdx, stepB)
                    val hop = sin(frac * PI).toFloat()
                    Offset(p0.x + (p1.x - p0.x) * frac, p0.y + (p1.y - p0.y) * frac) to hop
                }
            } else {
                positionOf(player.seatIndex, tIdx, steps) to 0f
            }

            val isMovable = canInteract &&
                boardState.awaitingMoveSelection &&
                activePlayer?.color == player.color &&
                tIdx in boardState.movableTokenIndices

            all.add(TokenRender(player, tIdx, steps, renderPos, isMovable, hopElevation))
        }
    }

    // Offset stacked tokens slightly so every pawn remains visible
    val groups = mutableListOf<MutableList<TokenRender>>()
    for (tr in all) {
        val g = groups.firstOrNull { grp ->
            tr.steps != 0 && tr.steps != layout.homeSteps && tr.hopElevation == 0f &&
                hypot(grp.first().pos.x - tr.pos.x, grp.first().pos.y - tr.pos.y) < cell * 0.24f
        }
        if (g != null) g.add(tr) else groups.add(mutableListOf(tr))
    }

    val drawList = mutableListOf<Pair<TokenRender, Offset>>()
    for (g in groups) {
        if (g.size == 1) {
            drawList.add(g[0] to g[0].pos)
        } else {
            val fanR = cell * 0.22f
            g.forEachIndexed { idx, tr ->
                val ang = (2.0 * PI * idx / g.size).toFloat()
                drawList.add(tr to Offset(tr.pos.x + cos(ang) * fanR, tr.pos.y + sin(ang) * fanR))
            }
        }
    }

    drawList.sortedWith(compareBy({ it.first.hopElevation > 0f }, { it.first.isMovable })).forEach { (tr, basePos) ->
        val liftY = tr.hopElevation * cell * 0.58f
        val pos = Offset(basePos.x, basePos.y - liftY)
        val r = (if (tr.isMovable) cell * 0.42f * (0.94f + pulse * 0.14f) else cell * 0.35f) *
            (1f + tr.hopElevation * 0.22f)

        // Pulsing selection halo
        if (tr.isMovable) {
            drawCircle(
                color = SafeStarGold.copy(alpha = 0.35f + pulse * 0.30f),
                radius = r * (1.45f + pulse * 0.22f),
                center = pos
            )
            drawCircle(
                color = Color.White,
                radius = r * 1.24f,
                center = pos,
                style = Stroke(width = cell * 0.085f)
            )
        }
        // Contact shadow (stays on board surface during hop!)
        drawCircle(
            color = Color.Black.copy(alpha = 0.36f - tr.hopElevation * 0.14f),
            radius = r * (0.94f - tr.hopElevation * 0.12f),
            center = Offset(basePos.x, basePos.y + cell * 0.08f)
        )
        // Metallic outer rim + sculpted pawn jewel
        drawCircle(color = Color.White, radius = r, center = pos)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(lerp(tr.player.color.color, Color.White, 0.28f), tr.player.color.color, lerp(tr.player.color.color, Color.Black, 0.28f)),
                center = Offset(pos.x - r * 0.24f, pos.y - r * 0.24f),
                radius = r * 1.15f
            ),
            radius = r * 0.80f,
            center = pos
        )
        // Crown inner bead
        drawCircle(
            color = Color.White.copy(alpha = 0.82f),
            radius = r * 0.30f,
            center = pos,
            style = Stroke(width = cell * 0.045f)
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.50f),
            radius = r * 0.18f,
            center = Offset(pos.x - r * 0.22f, pos.y - r * 0.24f)
        )
    }
}

private fun DrawScope.drawQuad(
    corners: List<Offset>,
    fillColor: Color,
    strokeColor: Color,
    strokeWidth: Float
) {
    val path = Path().apply {
        moveTo(corners[0].x, corners[0].y)
        lineTo(corners[1].x, corners[1].y)
        lineTo(corners[2].x, corners[2].y)
        lineTo(corners[3].x, corners[3].y)
        close()
    }
    drawPath(path, color = fillColor)
    drawPath(path, color = strokeColor, style = Stroke(width = strokeWidth))
}

private fun DrawScope.drawStar(
    center: Offset,
    outerR: Float,
    innerR: Float,
    color: Color
) {
    val path = Path()
    for (i in 0 until 10) {
        val r = if (i % 2 == 0) outerR else innerR
        val angle = ((-90.0 + i * 36.0) * PI / 180.0).toFloat()
        val x = center.x + cos(angle) * r
        val y = center.y + sin(angle) * r
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color = color)
}
