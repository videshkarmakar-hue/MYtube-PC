package app.mytube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/* one quiet column for the side menu's "MYtube Info" page. A banner at the top, then the name, then the
 * sections with hairline dividers between them. No filled cards, no uppercase tracked labels, no exclamation
 * marks; the type does the work. */

private const val INFOBANNER = "https://cdn.phototourl.com/member/2026-12-25-8a7fd05e-3c78-419a-8eb1-c00aee067b31.jpg"

@Composable
fun MytubeInfoScreen(app: AppState) {
    val c = MaterialTheme.colorScheme
    Narrow {
        val scroll = rememberScrollState()
        Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().fillMaxHeight().verticalScroll(scroll)
            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 48.dp)) {
            // banner and name
            Box(Modifier.fillMaxWidth().aspectRatio(2f / 1f).clip(Round(16.dp)).background(c.surfaceContainer)) {
                AsyncImage(INFOBANNER, "MYtube", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
            Text(
                tr("About MYtube"), Modifier.padding(top = 28.dp), fontSize = 26.sp, lineHeight = 32.sp,
                fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, color = c.onSurface,
            )
            HorizontalDivider(Modifier.padding(vertical = 18.dp), color = c.outline)

            // one-line mark
            Text(
                tr("MYtube — Your Entertainment, Your Way."),
                fontSize = 13.sp, lineHeight = 18.sp, color = c.onSurfaceVariant, fontWeight = FontWeight.Medium,
                maxLines = 1, modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(20.dp))

            IntroSection("Welcome to MYtube", tr("Built as an alternative to the traditional YouTube Premium experience, MYtube brings your favourite videos, music, entertainment, and digital content together in one place. Discover content, explore new interests, enjoy your favourite creators, and experience a cleaner, more convenient way to watch videos. With its focus on simplicity, accessibility, and user experience, MYtube aims to make everyday streaming more enjoyable."))

            WhatOffersSection()

            VisionSection()

            ClosingSection()
        }
    }
}

@Composable
private fun IntroSection(lead: String, body: String) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        Text(lead, Modifier.padding(top = 0.dp), fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface)
        Text(body, Modifier.padding(top = 10.dp), fontSize = 14.sp, lineHeight = 22.sp, color = c.onSurfaceVariant)
    }
}

@Composable
private fun WhatOffersSection() {
    val c = MaterialTheme.colorScheme
    val items = listOf(
        tr("Video Streaming") to tr("Explore and enjoy videos across a wide range of categories and interests."),
        tr("Music & Entertainment") to tr("Discover music, performances, entertainment, and more."),
        tr("Ad-Free Experience") to tr("Enjoy an uninterrupted viewing experience where supported."),
        tr("Background Playback") to tr("Keep enjoying supported audio and video content while using other apps."),
        tr("Modern Interface") to tr("Experience a clean, minimal, and user-friendly design."),
        tr("Personalized Discovery") to tr("Find content that matches your interests and viewing preferences."),
        tr("Convenient Streaming") to tr("Enjoy your favourite content with a smooth and accessible experience."),
    )
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.padding(top = 28.dp), color = c.outline)
        Text(
            tr("What MYtube Offers"), Modifier.padding(top = 20.dp), fontSize = 16.sp, lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold, color = c.onSurface,
        )
        Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
            items.forEachIndexed { i, (head, line) ->
                Row(Modifier.fillMaxWidth().padding(top = if (i == 0) 0.dp else 12.dp)) {
                    Box(Modifier.size(6.dp).clip(Round(3.dp)).background(c.primary))
                    Text(head, Modifier.padding(start = 12.dp), fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = c.onSurface)
                    Text(line, Modifier.padding(start = 12.dp, top = 2.dp), fontSize = 14.sp, lineHeight = 22.sp, color = c.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun VisionSection() {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.padding(top = 28.dp), color = c.outline)
        Text(
            tr("Our Vision"), Modifier.padding(top = 20.dp), fontSize = 16.sp, lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold, color = c.onSurface,
        )
        Text(
            tr("At MYtube, our vision is to redefine everyday video streaming by making digital entertainment more convenient, accessible, and enjoyable. We believe great entertainment should come with a great user experience."),
            Modifier.padding(top = 10.dp), fontSize = 14.sp, lineHeight = 22.sp, color = c.onSurfaceVariant,
        )
        Text(
            tr("Your Videos. Your Music. Your MYtube."),
            Modifier.padding(top = 16.dp), fontSize = 15.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium,
            color = c.onSurface,
        )
        Text(
            tr("From music and entertainment to educational videos, creative content, and everyday discoveries, MYtube brings your digital viewing experience closer to the way you want it."),
            Modifier.padding(top = 8.dp), fontSize = 14.sp, lineHeight = 22.sp, color = c.onSurfaceVariant,
        )
    }
}

@Composable
private fun ClosingSection() {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.padding(top = 28.dp), color = c.outline)
        Text(
            tr("MYtube — Experience Streaming Without Limits."), Modifier.padding(top = 20.dp), fontSize = 22.sp,
            lineHeight = 28.sp, fontWeight = FontWeight.SemiBold, color = c.onSurface,
        )
        Text(
            tr("Watch. Listen. Discover. Enjoy."),
            Modifier.padding(top = 10.dp), fontSize = 15.sp, lineHeight = 22.sp, color = c.onSurfaceVariant,
        )
        Spacer(Modifier.height(28.dp))
        HorizontalDivider(Modifier.padding(vertical = 8.dp), color = c.outlineVariant)
        Text(
            tr("© 2026 MYtube. A cleaner, more convenient way to stream."),
            Modifier.padding(top = 14.dp), fontSize = 12.sp, lineHeight = 16.sp, color = c.onSurfaceVariant,
        )
    }
}
