package app.mytube.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/*
 * The greeting splash: shown only on the first open. A dark obsidian card with a crimson accent and a
 * single Continue button. Once the user taps Continue the flag is saved and the app opens normally.
 */

private const val GREETING_PHOTO = "https://cdn.phototourl.com/member/2026-12-19-c7367058-97da-4edc-9f1a-b5f4940223eb.png"

private val Obsidian = Color(0xFF02060E)
private val SurfaceLow = Color(0xFF161C25)
private val OnSurface = Color(0xFFEBF1FE)
private val OnVariant = Color(0xFFA5ABB8)
private val Crimson = Color(0xFFC50337)
private val Outline = Color(0xFF2E3035)

@Composable
fun GreetingSplash(app: AppState) {
    var busy by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().background(Obsidian)) {
        // soft ambient depth behind the card
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.size(384.dp).align(Alignment.TopStart).offset(x = (-96).dp, y = 160.dp)
                    .clip(CircleShape).background(Crimson.copy(alpha = 0.30f)).blur(96.dp),
            )
            Box(
                Modifier.size(384.dp).align(Alignment.BottomEnd).offset(x = 64.dp, y = (-128).dp)
                    .clip(CircleShape).background(SurfaceLow.copy(alpha = 0.75f)).blur(96.dp),
            )
        }
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AnimatedVisibility(
                visible = true,
                enter = fadeIn(tween(420)) + scaleIn(initialScale = 0.95f, animationSpec = tween(420)),
            ) {
                Column(
                    Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(horizontal = 24.dp)
                        .clip(Round(24.dp)).background(SurfaceLow.copy(alpha = 0.45f))
                        .border(1.dp, Color.White.copy(alpha = 0.12f), Round(24.dp))
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // crimson hairline
                    Box(Modifier.width(40.dp).height(4.dp).clip(Round(2.dp)).background(Crimson))
                    Text(
                        tr("Thank You for Being With Us!"), fontSize = 28.sp, lineHeight = 34.sp,
                        fontWeight = FontWeight.Bold, color = OnSurface, textAlign = TextAlign.Center,
                        letterSpacing = (-0.25).sp,
                    )
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(Round(12.dp))
                            .border(0.5.dp, Crimson.copy(alpha = 0.75f), Round(12.dp)),
                    ) {
                        AsyncImage(GREETING_PHOTO, tr("The creator of the app"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    }
                    Text(
                        tr("Thank you for choosing our application and being a valuable part of our journey. Your support, trust, and encouragement mean everything to us."),
                        fontSize = 15.sp, lineHeight = 24.sp, color = OnVariant, textAlign = TextAlign.Center,
                    )
                    Text(
                        tr("We sincerely appreciate your time and hope you enjoy every moment of using our app. We will continue working hard to bring you a better, smoother, and more enjoyable experience."),
                        fontSize = 15.sp, lineHeight = 24.sp, color = OnVariant, textAlign = TextAlign.Center,
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("With gratitude & appreciation,"), fontSize = 13.sp, lineHeight = 18.sp, color = OnVariant)
                        Text(tr("— Videsh Karmakar"), fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = OnSurface)
                    }
                    Button(
                        onClick = { if (!busy) { busy = true; app.store.settings.update { it.copy(greeted = true) } } },
                        enabled = !busy,
                        shape = Round(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Crimson, contentColor = Color.White),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Text(tr("Continue"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.width(8.dp))
                        Icon(Sym.ChevronRight.fill, null, Modifier.size(18.dp))
                    }
                }
            }
        }
    }
}
