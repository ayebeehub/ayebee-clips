package me.ayebee.sop.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import me.ayebee.sop.R

/**
 * 3-second launch screen showcasing the full AyeBee CLIPS twilight logo.
 */
@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val alpha = remember { Animatable(0f) }
    val scale = remember { Animatable(0.92f) }
    val progress = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        launch { scale.animateTo(1f, tween(550, easing = FastOutSlowInEasing)) }
        launch { progress.animateTo(1f, tween(3000, easing = LinearEasing)) }
        delay(3000L)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SopColors.Twilight)
            .padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .alpha(alpha.value)
                .scale(scale.value),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(id = R.drawable.ayebee_clips_logo),
                contentDescription = "AyeBee CLIPS logo",
                modifier = Modifier
                    .size(230.dp)
                    .clip(RoundedCornerShape(32.dp)),
                contentScale = ContentScale.Fit,
            )
            Spacer(modifier = Modifier.height(22.dp))
            WordmarkTitle(fontSize = 28.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Cloud Loathing Image Processing Suite",
                color = SopColors.TextMuted,
                fontSize = 12.sp,
                letterSpacing = 0.3.sp,
            )
            Spacer(modifier = Modifier.height(28.dp))
            Box(
                modifier = Modifier
                    .width(150.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0x33FFFFFF)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress.value)
                        .clip(RoundedCornerShape(4.dp))
                        .background(SopColors.SageMint),
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "100% offline • On-device only",
                color = SopColors.SageMint,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}
