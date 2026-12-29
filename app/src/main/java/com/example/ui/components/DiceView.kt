package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.ArenaGold
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class Vec3(val x: Float, val y: Float, val z: Float) {
    fun rotate(rx: Float, ry: Float, rz: Float): Vec3 {
        // Rotate around X
        val cosX = cos(rx); val sinX = sin(rx)
        val y1 = y * cosX - z * sinX
        val z1 = y * sinX + z * cosX
        // Rotate around Y
        val cosY = cos(ry); val sinY = sin(ry)
        val x2 = x * cosY + z1 * sinY
        val z2 = -x * sinY + z1 * cosY
        // Rotate around Z
        val cosZ = cos(rz); val sinZ = sin(rz)
        val x3 = x2 * cosZ - y1 * sinZ
        val y3 = x2 * sinZ + y1 * cosZ
        return Vec3(x3, y3, z2)
    }

    fun dot(other: Vec3): Float = x * other.x + y * other.y + z * other.z
    fun normalized(): Vec3 {
        val len = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
        return Vec3(x / len, y / len, z / len)
    }
}

private data class DiceFaceDef(
    val value: Int,
    val normal: Vec3,
    val uAxis: Vec3,
    val vAxis: Vec3
)

// Classic opposite-sum-to-7 die orientation: 1↔6, 2↔5, 3↔4
private val CUBE_FACES = listOf(
    DiceFaceDef(1, Vec3(0f, 0f, 1f), Vec3(1f, 0f, 0f), Vec3(0f, 1f, 0f)),    // front (+Z)
    DiceFaceDef(6, Vec3(0f, 0f, -1f), Vec3(-1f, 0f, 0f), Vec3(0f, 1f, 0f)),  // back (-Z)
    DiceFaceDef(2, Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f), Vec3(0f, 1f, 0f)),   // right (+X)
    DiceFaceDef(5, Vec3(-1f, 0f, 0f), Vec3(0f, 0f, 1f), Vec3(0f, 1f, 0f)),   // left (-X)
    DiceFaceDef(3, Vec3(0f, -1f, 0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, 1f)),   // top (-Y)
    DiceFaceDef(4, Vec3(0f, 1f, 0f), Vec3(1f, 0f, 0f), Vec3(0f, 0f, -1f))    // bottom (+Y)
)

/**
 * Target resting Euler angles (with slight 3/4 isometric tilt so adjacent bevelled
 * cube faces remain visible like a real physical die resting on the tabletop).
 */
private fun targetAnglesForFace(face: Int): Triple<Float, Float, Float> {
    val tiltX = 0.24f
    val tiltY = -0.26f
    return when (face.coerceIn(1, 6)) {
        1 -> Triple(tiltX, tiltY, 0f)
        6 -> Triple(tiltX, PI.toFloat() + tiltY, 0f)
        2 -> Triple(tiltX, (-PI / 2.0).toFloat() + tiltY, 0f)
        5 -> Triple(tiltX, (PI / 2.0).toFloat() + tiltY, 0f)
        3 -> Triple((PI / 2.0).toFloat() + tiltX * 0.4f, tiltY * 0.6f, 0f)
        4 -> Triple((-PI / 2.0).toFloat() + tiltX * 0.4f, tiltY * 0.6f, 0f)
        else -> Triple(tiltX, tiltY, 0f)
    }
}

private val PIP_LAYOUTS: Map<Int, List<Pair<Float, Float>>> = mapOf(
    1 to listOf(0f to 0f),
    2 to listOf(-0.48f to -0.48f, 0.48f to 0.48f),
    3 to listOf(-0.50f to -0.50f, 0f to 0f, 0.50f to 0.50f),
    4 to listOf(-0.48f to -0.48f, 0.48f to -0.48f, -0.48f to 0.48f, 0.48f to 0.48f),
    5 to listOf(-0.50f to -0.50f, 0.50f to -0.50f, 0f to 0f, -0.50f to 0.50f, 0.50f to 0.50f),
    6 to listOf(
        -0.48f to -0.52f, 0.48f to -0.52f,
        -0.48f to 0f, 0.48f to 0f,
        -0.48f to 0.52f, 0.48f to 0.52f
    )
)

/**
 * Physical 3D projected rounded cube die with directional Lambertian shading,
 * realistic recessed pips (1–6), elevation ground shadow, multi-axis tumbling roll,
 * damped bounce landing, and strict double-tap prevention.
 */
@Composable
fun DiceView(
    value: Int,
    accentColor: Color,
    isRolling: Boolean,
    enabled: Boolean,
    size: Dp = 80.dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val safeValue = value.coerceIn(0, 6)
    val initialAngles = remember { targetAnglesForFace(if (safeValue == 0) 5 else safeValue) }
    val rotX = remember { Animatable(initialAngles.first) }
    val rotY = remember { Animatable(initialAngles.second) }
    val rotZ = remember { Animatable(initialAngles.third) }
    val lift = remember { Animatable(0f) }

    val pulseTransition = rememberInfiniteTransition(label = "dice_ready_pulse")
    val readyGlow by pulseTransition.animateFloat(
        initialValue = 0.25f,
        targetValue = if (enabled && !isRolling) 0.85f else 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ready_glow"
    )

    // Multi-axis tumbling animation while rolling
    LaunchedEffect(isRolling) {
        if (isRolling) {
            coroutineScope {
                launch { lift.animateTo(1f, tween(150, easing = FastOutSlowInEasing)) }
                while (true) {
                    val tx = rotX.value + 0.58f
                    val ty = rotY.value + 0.82f
                    val tz = rotZ.value + 0.36f
                    rotX.snapTo(tx)
                    rotY.snapTo(ty)
                    rotZ.snapTo(tz)
                    delay(24L)
                }
            }
        }
    }

    // Smooth simultaneous landing rotation & bounce once roll result settles
    LaunchedEffect(isRolling, safeValue) {
        if (!isRolling && safeValue in 1..6) {
            val (tx, ty, tz) = targetAnglesForFace(safeValue)
            val twoPi = (2.0 * PI).toFloat()
            val nx = tx + kotlin.math.round((rotX.value - tx) / twoPi) * twoPi
            val ny = ty + kotlin.math.round((rotY.value - ty) / twoPi) * twoPi
            val nz = tz + kotlin.math.round((rotZ.value - tz) / twoPi) * twoPi
            coroutineScope {
                launch { rotX.animateTo(nx, spring(dampingRatio = 0.66f, stiffness = Spring.StiffnessMediumLow)) }
                launch { rotY.animateTo(ny, spring(dampingRatio = 0.66f, stiffness = Spring.StiffnessMediumLow)) }
                launch { rotZ.animateTo(nz, spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow)) }
                launch { lift.animateTo(0f, spring(dampingRatio = 0.50f, stiffness = Spring.StiffnessMedium)) }
            }
        } else if (!isRolling && safeValue == 0) {
            lift.animateTo(0f, tween(160))
        }
    }

    val interactive = enabled && !isRolling

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clickable(
                enabled = interactive,
                role = Role.Button,
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, color = accentColor),
                onClick = {
                    if (interactive) onClick()
                }
            )
            .semantics {
                contentDescription = when {
                    isRolling -> "Dice rolling"
                    safeValue == 0 -> "Tap 3D dice to roll"
                    else -> "3D dice showing $safeValue"
                }
            }
            .testTag("dice_button")
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            val baseHalf = this.size.minDimension * 0.285f
            val elevation = lift.value
            val scale = 1f + elevation * 0.20f
            val drawCenter = Offset(cx, cy - elevation * this.size.minDimension * 0.08f)
            val cameraDist = baseHalf * 4.4f
            val lightDir = Vec3(-0.42f, -0.78f, 0.90f).normalized()

            // Active turn glow ring beneath the physical die
            if (enabled && !isRolling) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            (if (safeValue == 6) ArenaGold else accentColor).copy(alpha = readyGlow * 0.45f),
                            Color.Transparent
                        ),
                        center = Offset(cx, cy + this.size.minDimension * 0.08f),
                        radius = this.size.minDimension * 0.52f
                    ),
                    radius = this.size.minDimension * 0.52f,
                    center = Offset(cx, cy + this.size.minDimension * 0.08f)
                )
            }

            // Realistic grounded contact shadow that softens & widens when die lifts
            val shadowRadiusX = baseHalf * (1.26f + elevation * 0.28f)
            val shadowRadiusY = baseHalf * (0.58f + elevation * 0.10f)
            drawOval(
                color = Color.Black.copy(alpha = 0.36f - elevation * 0.14f),
                topLeft = Offset(cx - shadowRadiusX, cy + baseHalf * 0.92f - shadowRadiusY * 0.5f),
                size = androidx.compose.ui.geometry.Size(shadowRadiusX * 2f, shadowRadiusY * 1.4f)
            )

            fun project(v: Vec3): Offset {
                val r = v.rotate(rotX.value, rotY.value, rotZ.value)
                val perspective = cameraDist / (cameraDist - r.z * baseHalf)
                return Offset(
                    drawCenter.x + r.x * baseHalf * scale * perspective,
                    drawCenter.y + r.y * baseHalf * scale * perspective
                )
            }

            // Compute visible cube faces (back-face culled + depth sorted)
            val visibleFaces = CUBE_FACES.mapNotNull { face ->
                val rn = face.normal.rotate(rotX.value, rotY.value, rotZ.value)
                if (rn.z <= 0.02f) return@mapNotNull null
                val depth = rn.z
                Triple(face, rn, depth)
            }.sortedBy { it.third }

            // Draw each visible rounded face with beveled brass-ivory rim and shaded pips
            visibleFaces.forEach { (face, rn, _) ->
                val n = face.normal
                val u = face.uAxis
                val v = face.vAxis
                val c = 0.92f // rounded inset factor for softer cube edges
                val cornerPoints = listOf(
                    project(Vec3(n.x - u.x * c - v.x * c, n.y - u.y * c - v.y * c, n.z - u.z * c - v.z * c)),
                    project(Vec3(n.x + u.x * c - v.x * c, n.y + u.y * c - v.y * c, n.z + u.z * c - v.z * c)),
                    project(Vec3(n.x + u.x * c + v.x * c, n.y + u.y * c + v.y * c, n.z + u.z * c + v.z * c)),
                    project(Vec3(n.x - u.x * c + v.x * c, n.y - u.y * c + v.y * c, n.z - u.z * c + v.z * c))
                )

                val light = rn.normalized().dot(lightDir).coerceIn(0f, 1f)
                val baseIvory = Color(0xFFFDF8ED)
                val shadeIvory = Color(0xFFCBBBA0)
                val faceFill = lerp(shadeIvory, baseIvory, 0.25f + light * 0.75f)
                val rimColor = if (safeValue == 6 && face.value == 6) {
                    ArenaGold
                } else {
                    lerp(Color(0xFF9C896C), Color(0xFFFFFFFF), light * 0.72f)
                }

                // Soft beveled outer body (thicker stroke with round join creates 3D rounded cube silhouette!)
                val outerPath = Path().apply {
                    moveTo(cornerPoints[0].x, cornerPoints[0].y)
                    for (i in 1..3) lineTo(cornerPoints[i].x, cornerPoints[i].y)
                    close()
                }
                drawPath(
                    path = outerPath,
                    color = lerp(Color(0xFF7D6B52), Color(0xFFEAE0CA), light),
                    style = Stroke(width = baseHalf * 0.28f, join = StrokeJoin.Round)
                )
                drawPath(path = outerPath, color = faceFill)
                drawPath(
                    path = outerPath,
                    color = rimColor.copy(alpha = 0.75f),
                    style = Stroke(width = baseHalf * 0.06f, join = StrokeJoin.Round)
                )

                // Draw perspective-correct recessed glossy pips
                val pipPositions = PIP_LAYOUTS[face.value] ?: emptyList()
                val pipColor = when (face.value) {
                    1 -> Color(0xFFC81E45)
                    6 -> Color(0xFFB57B00)
                    else -> Color(0xFF1F2937)
                }
                val pipScale = baseHalf * 0.165f * scale * (0.65f + 0.35f * rn.z.coerceIn(0f, 1f))
                pipPositions.forEach { (pu, pv) ->
                    val worldPip = Vec3(
                        n.x * 1.005f + u.x * pu + v.x * pv,
                        n.y * 1.005f + u.y * pu + v.y * pv,
                        n.z * 1.005f + u.z * pu + v.z * pv
                    )
                    val pp = project(worldPip)
                    drawPip(pp, pipScale, pipColor, accentColor)
                }
            }
        }
    }
}

private fun DrawScope.drawPip(
    center: Offset,
    radius: Float,
    pipColor: Color,
    accentColor: Color
) {
    // Inner carved rim highlight (bottom-right)
    drawCircle(
        color = Color.White.copy(alpha = 0.45f),
        radius = radius * 1.08f,
        center = Offset(center.x + radius * 0.14f, center.y + radius * 0.14f)
    )
    // Recessed cavity shade
    drawCircle(
        color = lerp(pipColor, Color.Black, 0.30f),
        radius = radius,
        center = center
    )
    // Glossy inner bead
    drawCircle(
        color = pipColor,
        radius = radius * 0.84f,
        center = Offset(center.x + radius * 0.04f, center.y + radius * 0.04f)
    )
    // Subtle specular glint
    drawCircle(
        color = lerp(Color.White, accentColor, 0.15f).copy(alpha = 0.55f),
        radius = radius * 0.28f,
        center = Offset(center.x - radius * 0.22f, center.y - radius * 0.24f)
    )
}
