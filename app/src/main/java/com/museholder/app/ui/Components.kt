package com.museholder.app.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.museholder.app.ui.theme.avatarColorFor
import com.museholder.app.ui.theme.initialOf

/**
 * Komponen bersama gaya mockup UI baru: avatar huruf, avatar bertumpuk,
 * pill status, dan indikator mengetik tiga titik ala Muse.
 */

/** Lingkaran avatar dengan huruf pertama nama tampilan. */
@Composable
fun AccountAvatar(
    accountId: String,
    displayName: String,
    size: Dp = 52.dp,
    fontSize: Int = 22
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(avatarColorFor(accountId)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            initialOf(displayName),
            color = Color.White,
            fontFamily = FontFamily.Serif,
            fontWeight = FontWeight.Medium,
            fontSize = fontSize.sp
        )
    }
}

/** Avatar bertumpuk (header grup): tiap avatar menimpa sebagian sebelumnya. */
@Composable
fun StackedAvatars(
    accounts: List<Pair<String, String>>,
    size: Dp = 44.dp
) {
    Row {
        accounts.forEachIndexed { index, (id, name) ->
            Box(
                modifier = Modifier.offset(x = (-12).dp * index)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.size(size)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        AccountAvatar(
                            accountId = id,
                            displayName = name,
                            size = size - 4.dp,
                            fontSize = (size.value * 0.42).toInt()
                        )
                    }
                }
            }
        }
    }
}

/** Pill status kecil: "Aktif" (hijau) atau "Tersimpan" (abu). */
@Composable
fun StatusPill(
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (active) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = if (active) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val dot = if (active) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bg,
        shape = CircleShape,
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(dot)
            )
            Text(
                if (active) "Aktif" else "Tersimpan",
                style = MaterialTheme.typography.labelMedium,
                color = fg
            )
        }
    }
}

/**
 * Indikator mengetik ala Muse: tiga titik clay naik-turun bergantian.
 * Ditampilkan saat aplikasi menunggu balasan.
 */
@Composable
fun TypingDots(
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "typing")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "typingProgress"
    )
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0..2) {
            // Tiap titik tertinggal 0,16 putaran dari sebelumnya.
            val phase = (progress + i * 0.16f) % 1f
            val up = if (phase < 0.5f) phase * 2f else (1f - phase) * 2f
            Box(
                modifier = Modifier
                    .offset(y = (-6f * up).dp)
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(
                        MaterialTheme.colorScheme.primary.copy(
                            alpha = 0.35f + 0.65f * up
                        )
                    )
            )
        }
    }
}
