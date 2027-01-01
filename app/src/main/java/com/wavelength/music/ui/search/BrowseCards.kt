package com.wavelength.music.ui.search

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun BrowseCard(category: BrowseCategory, modifier: Modifier, onOpen: (String) -> Unit) {
    val color = Color(category.shade)
    Box(modifier.heightIn(min = 94.dp).clip(RoundedCornerShape(12.dp))
        .background(Brush.linearGradient(listOf(color, androidx.compose.ui.graphics.lerp(color, Color.Black, .42f))))
        .clickable { onOpen(category.title) }) {
        Canvas(Modifier.matchParentSize()) {
            val center = Offset(size.width * .93f, size.height * .89f)
            val radius = size.minDimension * .56f
            drawCircle(Color.Black.copy(alpha = .33f), radius, center)
            for (i in 3..8) drawCircle(Color.White.copy(alpha = .16f), radius * i / 9, center, style = Stroke(1.dp.toPx()))
            drawCircle(color, radius * .29f, center)
            drawCircle(Color.White, radius * .055f, center)
        }
        Column(Modifier.padding(13.dp)) {
            Text(category.title, color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            if (category.limit <= 20) Text("AzMusic picks", color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
internal fun LanguageBar(language: String, select: (String) -> Unit, options: List<String> = browseLanguages) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items((options + language).distinct(), key = { it }) { name ->
            FilterChip(selected = language == name, onClick = { select(name) }, shape = CircleShape,
                label = { Text(name) }, colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = .8f)))
        }
    }
}
