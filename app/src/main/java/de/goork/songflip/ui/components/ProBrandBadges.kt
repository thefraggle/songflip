package de.goork.songflip.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.goork.songflip.R
import de.goork.songflip.ui.theme.StatePausedAmber
import de.goork.songflip.ui.theme.StatePausedAmberLight

@Composable
fun SongFlipLogoBadge(
    size: Dp = 34.dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    Image(
        painter = painterResource(R.drawable.ic_songflip_logo),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
    )
}

@Composable
fun SongFlipProLogoBadge(
    size: Dp = 38.dp,
    cornerRadius: Dp = 10.dp,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(cornerRadius)
    Image(
        painter = painterResource(R.drawable.ic_songflip_pro_logo),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(shape)
            .border(1.dp, StatePausedAmber.copy(alpha = 0.35f), shape)
    )
}

@Composable
fun ProCrownIcon(
    size: Dp = 14.dp,
    tint: Color = Color.Unspecified,
    modifier: Modifier = Modifier
) {
    val resolvedTint = if (tint != Color.Unspecified) {
        tint
    } else if (isSystemInDarkTheme()) {
        StatePausedAmber
    } else {
        StatePausedAmberLight
    }
    Icon(
        painter = painterResource(R.drawable.ic_pro_crown),
        contentDescription = null,
        tint = resolvedTint,
        modifier = modifier.size(size)
    )
}
