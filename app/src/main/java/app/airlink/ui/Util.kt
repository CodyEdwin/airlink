package app.airlink.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import java.util.Locale

fun formatBytes(bytes: Long): String {
    if (bytes < 0) return "—"
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) {
        return if (mb >= 100.0) String.format(Locale.US, "%.0f MB", mb)
        else String.format(Locale.US, "%.1f MB", mb)
    }
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun formatSpeed(bytesPerSecond: Long): String {
    if (bytesPerSecond <= 0L) return ""
    return formatBytes(bytesPerSecond) + "/s"
}

fun initialsOf(name: String): String {
    val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase(Locale.US)
        else -> (parts[0].take(1) + parts[1].take(1)).uppercase(Locale.US)
    }
}

fun avatarBrush(seed: String): Brush {
    val palettes = listOf(
        listOf(Color(0xFF22D3EE), Color(0xFF6366F1)),
        listOf(Color(0xFFF472B6), Color(0xFFA855F7)),
        listOf(Color(0xFF34D399), Color(0xFF0EA5E9)),
        listOf(Color(0xFFFBBF24), Color(0xFFF97316)),
        listOf(Color(0xFF60A5FA), Color(0xFF8B5CF6))
    )
    val index = ((seed.hashCode() % palettes.size) + palettes.size) % palettes.size
    return Brush.linearGradient(palettes[index])
}

fun fileTypeLabel(name: String, mime: String): String {
    val extension = name.substringAfterLast('.', "").uppercase(Locale.US)
    if (extension.length in 1..4 && extension.none { it.isDigit() }) return extension
    return when {
        mime.startsWith("image/") -> "IMG"
        mime.startsWith("video/") -> "VID"
        mime.startsWith("audio/") -> "AUD"
        mime.startsWith("text/") -> "TXT"
        mime.contains("pdf") -> "PDF"
        mime.contains("zip") || mime.contains("compressed") -> "ZIP"
        else -> "FILE"
    }
}

fun fileBadgeColor(name: String, mime: String): Color = when {
    mime.startsWith("image/") -> Color(0xFF38BDF8)
    mime.startsWith("video/") -> Color(0xFFC084FC)
    mime.startsWith("audio/") -> Color(0xFFF472B6)
    mime.startsWith("text/") -> Color(0xFF94A3B8)
    mime.contains("pdf") -> Color(0xFFFB7185)
    mime.contains("zip") || name.endsWith(".apk", true) -> Color(0xFFFBBF24)
    else -> Color(0xFF5EEAD4)
}
