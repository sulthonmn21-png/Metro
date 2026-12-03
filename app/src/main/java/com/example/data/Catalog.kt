package com.example.data

import androidx.compose.ui.graphics.Color

enum class RunnerCharacter(
    val id: String,
    val displayName: String,
    val tagline: String,
    val price: Int,
    val jacketColor: Color,
    val accentColor: Color,
    val capColor: Color,
    val trailColor: Color
) {
    RAKA(
        id = "raka",
        displayName = "Raka",
        tagline = "Pelari metro cepat dengan hoodie merah jalanan",
        price = 0,
        jacketColor = Color(0xFFFF3D57),
        accentColor = Color(0xFF00E5FF),
        capColor = Color(0xFFFFC400),
        trailColor = Color(0xFF00E5FF)
    ),
    SINTA(
        id = "sinta",
        displayName = "Sinta",
        tagline = "Seniman grafiti neon dengan refleks kilat",
        price = 250,
        jacketColor = Color(0xFFFF2E7E),
        accentColor = Color(0xFFB388FF),
        capColor = Color(0xFF00E5FF),
        trailColor = Color(0xFFFF2E7E)
    ),
    BIMA(
        id = "bima",
        displayName = "Bima",
        tagline = "Juara parkour malam bertenaga emas",
        price = 600,
        jacketColor = Color(0xFF212B61),
        accentColor = Color(0xFFFFD600),
        capColor = Color(0xFFFF6D00),
        trailColor = Color(0xFFFFD600)
    ),
    KIRA(
        id = "kira",
        displayName = "Kira",
        tagline = "Kurir siber futuristik berkecepatan tinggi",
        price = 1000,
        jacketColor = Color(0xFF00C853),
        accentColor = Color(0xFF64FFDA),
        capColor = Color(0xFF1DE9B6),
        trailColor = Color(0xFF00E676)
    );

    companion object {
        fun fromId(id: String): RunnerCharacter = entries.firstOrNull { it.id == id } ?: RAKA
    }
}

enum class HoverboardStyle(
    val id: String,
    val displayName: String,
    val description: String,
    val price: Int,
    val deckColor: Color,
    val trimColor: Color,
    val glowColor: Color
) {
    CLASSIC(
        id = "classic",
        displayName = "Metro Classic",
        description = "Papan standar andal penahan 1 benturan",
        price = 0,
        deckColor = Color(0xFFFF6D00),
        trimColor = Color(0xFFFFD600),
        glowColor = Color(0xFFFFAB40)
    ),
    KILAT(
        id = "kilat",
        displayName = "Kilat Biru",
        description = "Papan plasma elektrik berlapis cahaya cyan",
        price = 300,
        deckColor = Color(0xFF00B0FF),
        trimColor = Color(0xFF84FFFF),
        glowColor = Color(0xFF00E5FF)
    ),
    NAGA(
        id = "naga",
        displayName = "Api Naga",
        description = "Papan merah bara dengan jejak api panas",
        price = 650,
        deckColor = Color(0xFFD50000),
        trimColor = Color(0xFFFFD600),
        glowColor = Color(0xFFFF5252)
    ),
    PELANGI(
        id = "pelangi",
        displayName = "Pelangi Neon",
        description = "Edisi kolektor grafiti bercahaya magenta",
        price = 1100,
        deckColor = Color(0xFFAA00FF),
        trimColor = Color(0xFF00E676),
        glowColor = Color(0xFFFF4081)
    );

    companion object {
        fun fromId(id: String): HoverboardStyle = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

enum class PowerUpKind(
    val title: String,
    val description: String,
    val accentColor: Color
) {
    MAGNET("Magnet Koin", "Tarik semua koin di 3 jalur secara otomatis", Color(0xFFFF2E7E)),
    JETPACK("Jetpack Roket", "Terbang di atas rel sambil panen jalur koin", Color(0xFFFF6D00)),
    SNEAKERS("Sepatu Super", "Lompatan jauh lebih tinggi melewati atap kereta", Color(0xFF00E676)),
    DOUBLE_SCORE("Skor 2x Lipat", "Gandakan perolehan skor selama aktif", Color(0xFF00E5FF));

    fun durationSeconds(level: Int): Float = 7.5f + (level.coerceIn(1, 5) - 1) * 2.2f

    fun upgradeCost(currentLevel: Int): Int = when (currentLevel) {
        1 -> 150
        2 -> 350
        3 -> 650
        4 -> 1000
        else -> 0
    }
}
