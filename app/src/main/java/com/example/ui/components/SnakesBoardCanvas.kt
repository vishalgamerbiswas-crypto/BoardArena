package com.example.ui.components

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.game.PlayerInfo
import com.example.game.SnakesBoardState
import com.example.game.SnakesEngine
import com.example.ui.theme.BoardJadeCell
import com.example.ui.theme.BoardLineDark
import com.example.ui.theme.BoardParchment
import com.example.ui.theme.BoardSandCell
import com.example.ui.theme.BoardWalnut
import com.example.ui.theme.BoardWalnutDark
import com.example.ui.theme.LadderWood
import com.example.ui.theme.LadderWoodDark
import com.example.ui.theme.SafeStarGold
import com.example.ui.theme.SnakeCoral
import com.example.ui.theme.SnakeEmerald
import com.example.ui.theme.SnakeViolet
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

@Composable
fun SnakesBoardCanvas(
    players: List<PlayerInfo>,
    boardState: SnakesBoardState,
    activePlayerIndex: Int,
    modifier: Modifier = Modifier
) {
    val activeColor = players.getOrNull(activePlayerIndex)?.color
    val moveProgress = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(1f) }
    androidx.compose.runtime.LaunchedEffect(
        boardState.lastMovedColor,
        boardState.lastFromSquare,
        boardState.lastToSquare
    ) {
        if (boardState.lastMovedColor.isNotEmpty() && boardState.lastToSquare > 0 && boardState.lastFromSquare != boardState.lastToSquare) {
            moveProgress.snapTo(0f)
            moveProgress.animateTo(
                targetValue = 1f,
                animationSpec = androidx.compose.animation.core.tween(
                    durationMillis = 520,
                    easing = androidx.compose.animation.core.FastOutSlowInEasing
                )
            )
        } else {
            moveProgress.snapTo(1f)
        }
    }
    val animT = moveProgress.value

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = "Shared 10 by 10 Snakes and Ladders board from 1 to 100" }
            .testTag("snakes_board_canvas")
    ) {
        val boardSize = min(size.width, size.height)
        val framePad = boardSize * 0.028f
        val innerSize = boardSize - framePad * 2f
        val cell = innerSize / SnakesEngine.GRID_DIM
        val originX = (size.width - boardSize) / 2f + framePad
        val originY = (size.height - boardSize) / 2f + framePad

        // 1. Walnut board frame
        drawRoundRect(
            brush = Brush.linearGradient(listOf(BoardWalnut, BoardWalnutDark)),
            topLeft = Offset(originX - framePad, originY - framePad),
            size = Size(boardSize, boardSize),
            cornerRadius = CornerRadius(framePad * 1.4f, framePad * 1.4f)
        )
        drawRoundRect(
            color = SafeStarGold.copy(alpha = 0.72f),
            topLeft = Offset(originX - framePad * 0.45f, originY - framePad * 0.45f),
            size = Size(innerSize + framePad * 0.9f, innerSize + framePad * 0.9f),
            cornerRadius = CornerRadius(framePad * 0.8f, framePad * 0.8f),
            style = Stroke(width = framePad * 0.16f)
        )

        fun squareCenter(square: Int): Offset {
            val (col, rowFromBottom) = SnakesEngine.squareToGrid(square)
            val rowFromTop = (SnakesEngine.GRID_DIM - 1) - rowFromBottom
            return Offset(
                x = originX + (col + 0.5f) * cell,
                y = originY + (rowFromTop + 0.5f) * cell
            )
        }

        // 2. Draw 100 serpentine squares
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = cell * 0.28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }

        for (sq in 1..100) {
            val (col, rowFromBottom) = SnakesEngine.squareToGrid(sq)
            val rowFromTop = (SnakesEngine.GRID_DIM - 1) - rowFromBottom
            val topLeft = Offset(originX + col * cell, originY + rowFromTop * cell)
            val bg = when {
                sq == 100 -> Color(0xFFFDE68A)
                sq == 1 -> Color(0xFFBBF7D0)
                sq in SnakesEngine.LADDERS.keys -> Color(0xFFE0F2FE)
                sq in SnakesEngine.SNAKES.keys -> Color(0xFFFFE4E6)
                (rowFromBottom + col) % 3 == 0 -> BoardJadeCell
                (rowFromBottom + col) % 3 == 1 -> BoardSandCell
                else -> BoardParchment
            }
            drawRect(color = bg, topLeft = topLeft, size = Size(cell, cell))
            drawRect(
                color = BoardLineDark.copy(alpha = 0.28f),
                topLeft = topLeft,
                size = Size(cell, cell),
                style = Stroke(width = cell * 0.025f)
            )
            textPaint.color = when {
                sq == 100 -> android.graphics.Color.rgb(120, 65, 0)
                sq in SnakesEngine.SNAKES.keys -> android.graphics.Color.rgb(159, 18, 57)
                sq in SnakesEngine.LADDERS.keys -> android.graphics.Color.rgb(3, 105, 161)
                else -> android.graphics.Color.rgb(68, 52, 38)
            }
            drawContext.canvas.nativeCanvas.drawText(
                sq.toString(),
                topLeft.x + cell * 0.09f,
                topLeft.y + cell * 0.30f,
                textPaint
            )
        }

        // 3. Draw golden wooden ladders
        SnakesEngine.LADDERS.forEach { (bottom, top) ->
            drawLadder(
                start = squareCenter(bottom),
                end = squareCenter(top),
                cell = cell
            )
        }

        // 4. Draw stylized winding snakes
        val snakePalette = listOf(SnakeEmerald, SnakeCoral, SnakeViolet)
        SnakesEngine.SNAKES.entries.forEachIndexed { idx, (head, tail) ->
            drawSnake(
                head = squareCenter(head),
                tail = squareCenter(tail),
                cell = cell,
                bodyColor = snakePalette[idx % snakePalette.size],
                curveSign = if (idx % 2 == 0) 1f else -1f
            )
        }

        // 5. Draw up to 10 distinct player tokens neatly clustered on shared squares
        val bySquare = players.filter { boardState.positionFor(it.color) > 0 }
            .groupBy { boardState.positionFor(it.color) }

        bySquare.forEach { (sq, group) ->
            val center = squareCenter(sq)
            val cols = when {
                group.size == 1 -> 1
                group.size <= 4 -> 2
                else -> 3
            }
            val tokenR = when {
                group.size == 1 -> cell * 0.28f
                group.size <= 4 -> cell * 0.20f
                else -> cell * 0.155f
            }
            val spacing = tokenR * 1.95f
            val rows = (group.size + cols - 1) / cols
            group.forEachIndexed { idx, player ->
                val r = idx / cols
                val c = idx % cols
                val ox = (c - (cols - 1) / 2f) * spacing
                val oy = (r - (rows - 1) / 2f) * spacing + cell * 0.10f
                val isMoving = animT < 1f && player.color.name == boardState.lastMovedColor
                val (pos, hopLift) = if (isMoving) {
                    val startCenter = if (boardState.lastFromSquare > 0) squareCenter(boardState.lastFromSquare) else Offset(originX + cell * 0.5f, originY + innerSize + cell * 0.25f)
                    val endCenter = Offset(center.x + ox, center.y + oy)
                    val arc = kotlin.math.sin(animT * Math.PI).toFloat() * cell * 0.45f
                    Offset(
                        startCenter.x + (endCenter.x - startCenter.x) * animT,
                        startCenter.y + (endCenter.y - startCenter.y) * animT - arc
                    ) to (kotlin.math.sin(animT * Math.PI).toFloat() * 0.20f)
                } else {
                    Offset(center.x + ox, center.y + oy) to 0f
                }
                val isActive = player.color == activeColor
                val drawR = tokenR * (1f + hopLift)

                if (isActive) {
                    drawCircle(
                        color = SafeStarGold.copy(alpha = 0.55f),
                        radius = drawR * 1.42f,
                        center = pos
                    )
                }
                drawCircle(
                    color = Color.Black.copy(alpha = 0.32f),
                    radius = drawR,
                    center = Offset(pos.x, pos.y + cell * 0.03f + hopLift * cell * 0.9f)
                )
                drawCircle(color = Color.White, radius = drawR, center = pos)
                drawCircle(color = player.color.color, radius = drawR * 0.78f, center = pos)
                drawCircle(
                    color = Color.White.copy(alpha = 0.45f),
                    radius = drawR * 0.26f,
                    center = Offset(pos.x - drawR * 0.2f, pos.y - drawR * 0.2f)
                )
            }
        }
    }
}

private fun DrawScope.drawLadder(start: Offset, end: Offset, cell: Float) {
    val dx = end.x - start.x
    val dy = end.y - start.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    val halfWidth = cell * 0.20f

    val s1 = Offset(start.x + nx * halfWidth, start.y + ny * halfWidth)
    val e1 = Offset(end.x + nx * halfWidth, end.y + ny * halfWidth)
    val s2 = Offset(start.x - nx * halfWidth, start.y - ny * halfWidth)
    val e2 = Offset(end.x - nx * halfWidth, end.y - ny * halfWidth)

    val railWidth = cell * 0.10f
    // Shadow
    val sh = Offset(cell * 0.05f, cell * 0.06f)
    drawLine(Color.Black.copy(alpha = 0.2f), s1 + sh, e1 + sh, strokeWidth = railWidth, cap = StrokeCap.Round)
    drawLine(Color.Black.copy(alpha = 0.2f), s2 + sh, e2 + sh, strokeWidth = railWidth, cap = StrokeCap.Round)

    // Rungs
    val rungs = (len / (cell * 0.46f)).toInt().coerceIn(3, 12)
    for (i in 1 until rungs) {
        val t = i.toFloat() / rungs
        val p1 = Offset(s1.x + (e1.x - s1.x) * t, s1.y + (e1.y - s1.y) * t)
        val p2 = Offset(s2.x + (e2.x - s2.x) * t, s2.y + (e2.y - s2.y) * t)
        drawLine(LadderWoodDark, p1, p2, strokeWidth = railWidth * 0.95f, cap = StrokeCap.Round)
        drawLine(LadderWood, p1, p2, strokeWidth = railWidth * 0.55f, cap = StrokeCap.Round)
    }
    // Rails
    drawLine(LadderWoodDark, s1, e1, strokeWidth = railWidth, cap = StrokeCap.Round)
    drawLine(LadderWood, s1, e1, strokeWidth = railWidth * 0.55f, cap = StrokeCap.Round)
    drawLine(LadderWoodDark, s2, e2, strokeWidth = railWidth, cap = StrokeCap.Round)
    drawLine(LadderWood, s2, e2, strokeWidth = railWidth * 0.55f, cap = StrokeCap.Round)
}

private fun DrawScope.drawSnake(
    head: Offset,
    tail: Offset,
    cell: Float,
    bodyColor: Color,
    curveSign: Float
) {
    val dx = tail.x - head.x
    val dy = tail.y - head.y
    val len = hypot(dx, dy).coerceAtLeast(1f)
    val nx = -dy / len
    val ny = dx / len
    val sway = cell * 0.55f * curveSign

    val c1 = Offset(head.x + dx * 0.30f + nx * sway, head.y + dy * 0.30f + ny * sway)
    val c2 = Offset(head.x + dx * 0.70f - nx * sway, head.y + dy * 0.70f - ny * sway)

    val path = Path().apply {
        moveTo(head.x, head.y)
        cubicTo(c1.x, c1.y, c2.x, c2.y, tail.x, tail.y)
    }
    // Shadow
    val shadowPath = Path().apply {
        moveTo(head.x + 3f, head.y + 4f)
        cubicTo(c1.x + 3f, c1.y + 4f, c2.x + 3f, c2.y + 4f, tail.x + 3f, tail.y + 4f)
    }
    drawPath(shadowPath, color = Color.Black.copy(alpha = 0.22f), style = Stroke(width = cell * 0.24f, cap = StrokeCap.Round))
    drawPath(path, color = bodyColor.copy(alpha = 0.92f), style = Stroke(width = cell * 0.21f, cap = StrokeCap.Round))
    drawPath(
        path,
        color = Color(0xFFFDE68A).copy(alpha = 0.52f),
        style = Stroke(width = cell * 0.08f, cap = StrokeCap.Round)
    )

    // Serpent head
    val angle = atan2(head.y - c1.y, head.x - c1.x)
    val headR = cell * 0.21f
    drawCircle(color = bodyColor, radius = headR, center = head)
    // Forked tongue
    val tx = head.x + cos(angle) * (headR * 1.45f)
    val ty = head.y + sin(angle) * (headR * 1.45f)
    drawLine(
        color = Color(0xFFFB7185),
        start = Offset(head.x + cos(angle) * headR * 0.8f, head.y + sin(angle) * headR * 0.8f),
        end = Offset(tx, ty),
        strokeWidth = cell * 0.04f,
        cap = StrokeCap.Round
    )
    // Eyes
    val ex = -sin(angle) * headR * 0.42f
    val ey = cos(angle) * headR * 0.42f
    val fx = cos(angle) * headR * 0.24f
    val fy = sin(angle) * headR * 0.24f
    val eye1 = Offset(head.x + fx + ex, head.y + fy + ey)
    val eye2 = Offset(head.x + fx - ex, head.y + fy - ey)
    drawCircle(Color.White, radius = cell * 0.065f, center = eye1)
    drawCircle(Color.White, radius = cell * 0.065f, center = eye2)
    drawCircle(Color.Black, radius = cell * 0.032f, center = eye1)
    drawCircle(Color.Black, radius = cell * 0.032f, center = eye2)
}
