package app.mytube.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

/*
 * Developer credit, a page of its own opened from the side menu. One quiet column: the photo, the name,
 * then the sections in order with hairline dividers between them. No filled cards, no uppercase tracked
 * labels, no exclamation marks; the type does the work.
 */

private const val CREDIT_PAGE_PHOTO = "https://cdn.phototourl.com/member/2026-11-17-5a49e987-e682-44a4-be07-82fb958b4929.png"

private val PHILOSOPHY = listOf(
    "Innovation" to "Exploring creative ideas and turning them into useful solutions.",
    "Simplicity" to "Keeping the experience intuitive, accessible and easy to navigate.",
    "Performance" to "Prioritising efficiency, stability and smooth operation.",
    "User experience" to "Making every interaction thoughtful and convenient.",
    "Continuous improvement" to "Refining existing features and adding valuable enhancements.",
)

@Composable
fun DeveloperCreditScreen(app: AppState) {
    val c = MaterialTheme.colorScheme
    Narrow {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 48.dp),
        ) {
            // who: name, role, photo and one plain line
            item {
                Text(
                    tr("Developer credit"), fontSize = 12.sp, lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium, color = c.onSurfaceVariant,
                )
                Text(
                    "Videsh Karmakar", Modifier.padding(top = 4.dp), fontSize = 28.sp, lineHeight = 36.sp,
                    fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, color = c.onSurface,
                )
                Text(
                    tr("Independent developer · Founder · Creative technologist"), Modifier.padding(top = 4.dp),
                    fontSize = 14.sp, lineHeight = 20.sp, color = c.onSurfaceVariant,
                )
                Box(
                    Modifier.padding(top = 20.dp).fillMaxWidth().aspectRatio(1106f / 622f)
                        .clip(Round(16.dp)).background(c.surfaceContainer).border(1.dp, c.outline, Round(16.dp)),
                ) {
                    AsyncImage(CREDIT_PAGE_PHOTO, "Videsh Karmakar", Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Text(
                    tr("MYtube is designed, developed and maintained by Videsh Karmakar. Every feature, interface and detail is built around one goal: a modern, reliable and easy app."),
                    Modifier.padding(top = 20.dp), fontSize = 14.sp, lineHeight = 22.sp, color = c.onSurface,
                )
            }
            // about the development
            item {
                CreditSection(tr("About the development")) {
                    CreditBody(tr("The aim is to turn ideas into practical, reliable and easy-to-use software. Every part of MYtube is shaped with care for usability, performance, interface design and accessibility."))
                    CreditBody(tr("From the first concept and creative direction to implementation and ongoing refinement, the work is guided by quality, simplicity and steady improvement."))
                }
            }
            // design philosophy
            item {
                CreditSection(tr("Design philosophy and creative vision")) {
                    CreditBody(tr("Good software should feel natural, useful and pleasant to use. Five ideas guide the design of MYtube."))
                    Column(Modifier.fillMaxWidth().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        for ((title, line) in PHILOSOPHY) {
                            Column(Modifier.fillMaxWidth()) {
                                Text(title, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, color = c.onSurface)
                                Text(tr(line), Modifier.padding(top = 2.dp), fontSize = 13.sp, lineHeight = 19.sp, color = c.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            // development commitment
            item {
                CreditSection(tr("Development commitment")) {
                    CreditBody(tr("Development does not stop at the first release. It is an ongoing process of learning, improving and refining."))
                    CreditBody(tr("Future work includes new features, compatibility updates, security, performance and bug fixes. The goal is an app that keeps pace with technology and with what users expect."))
                }
            }
            // personal message
            item {
                CreditSection(tr("A personal message from the developer")) {
                    CreditBody(tr("Every project starts with an idea. Turning that idea into something real takes creativity, patience and many hours of effort."))
                    CreditBody(tr("MYtube is more than code. It is a journey of learning, independent development and turning imagination into reality."))
                    CreditBody(tr("As an independent developer, I believe small improvements add up. I will keep learning, keep creating and keep making MYtube better with every update."))
                    CreditBody(tr("Thank you to everyone who downloaded, used, supported and trusted this app. Your feedback and support are the motivation to keep going."))
                    Text(
                        tr("Built with care."), Modifier.padding(top = 12.dp), fontSize = 14.sp, lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium, color = c.onSurface,
                    )
                }
            }
            // the facts
            item {
                CreditSection(tr("Developer information")) {
                    CreditInfoRow(tr("Developer"), "Videsh Karmakar")
                    CreditInfoRow(tr("Role"), tr("Independent app developer · Founder · UI/UX designer"))
                    CreditInfoRow(tr("Contribution"), tr("Concept · Creative direction · UI/UX design · Development · Optimisation · Maintenance"))
                    CreditInfoRow(tr("Philosophy"), tr("Innovation, quality, simplicity and continuous improvement"))
                }
            }
            // the quiet foot
            item {
                Column(Modifier.fillMaxWidth()) {
                    HorizontalDivider(Modifier.padding(top = 28.dp), color = c.outline)
                    Text(
                        tr("A creation by Videsh Karmakar"), Modifier.padding(top = 20.dp), fontSize = 14.sp, lineHeight = 20.sp,
                        fontWeight = FontWeight.Medium, color = c.onSurface,
                    )
                    Text(
                        tr("© 2026 Videsh Karmakar. All rights reserved."), Modifier.padding(top = 4.dp), fontSize = 12.sp,
                        lineHeight = 16.sp, color = c.onSurfaceVariant,
                    )
                    Text(
                        tr("Thank you for using MYtube."), Modifier.padding(top = 12.dp), fontSize = 13.sp, lineHeight = 18.sp,
                        color = c.onSurfaceVariant,
                    )
                }
            }
        }
        }
    }
}

/** one section: a hairline above, the heading in sentence case, then its words */
@Composable
private fun CreditSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    val c = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(Modifier.padding(top = 28.dp), color = c.outline)
        Text(
            title, Modifier.padding(top = 20.dp), fontSize = 16.sp, lineHeight = 22.sp,
            fontWeight = FontWeight.SemiBold, color = c.onSurface,
        )
        content()
    }
}

@Composable
private fun CreditBody(text: String) {
    Text(
        text, Modifier.padding(top = 8.dp), fontSize = 14.sp, lineHeight = 22.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun CreditInfoRow(label: String, value: String) {
    val c = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            label, Modifier.width(112.dp), fontSize = 12.sp, lineHeight = 18.sp,
            fontWeight = FontWeight.Medium, color = c.onSurfaceVariant,
        )
        Text(
            value, Modifier.weight(1f).padding(start = 12.dp), fontSize = 14.sp, lineHeight = 20.sp,
            color = c.onSurface,
        )
    }
}
