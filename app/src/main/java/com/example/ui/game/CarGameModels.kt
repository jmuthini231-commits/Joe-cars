package com.example.ui.game

import android.content.Context
import androidx.compose.ui.graphics.Color
import com.example.ui.theme.AmberPrimary
import com.example.ui.theme.CoralTertiary
import com.example.ui.theme.TealSecondary

enum class GamePhase {
    MENU,
    PLAYING,
    PAUSED,
    GAME_OVER
}

enum class CarBodyStyle {
    GT_COUPE,
    TRACK_WEDGE,
    HYPER_W16,
    DRIFT_WING,
    ELECTRIC_AERO,
    ARMORED_SUV
}

enum class CarLivery(
    val id: String,
    val displayName: String,
    val category: String,
    val bodyColor: Color,
    val accentColor: Color,
    val glowColor: Color,
    val handlingTag: String,
    val bodyStyle: CarBodyStyle,
    // Display stats (0..100)
    val speedStat: Int,
    val handlingStat: Int,
    val nitroStat: Int,
    val armorStat: Int,
    // Real physics multipliers
    val maxSpeedMult: Float,
    val agilityMult: Float,
    val accelMult: Float,
    val nitroGainMult: Float,
    val damageTakenMult: Float,
    val hasGtWing: Boolean = true
) {
    AMBER_GT(
        id = "amber_gt",
        displayName = "Amber GT",
        category = "Grand Tourer",
        bodyColor = AmberPrimary,
        accentColor = Color(0xFFFFE0A3),
        glowColor = Color(0x66FFB547),
        handlingTag = "Balanced",
        bodyStyle = CarBodyStyle.GT_COUPE,
        speedStat = 84,
        handlingStat = 82,
        nitroStat = 78,
        armorStat = 76,
        maxSpeedMult = 1.0f,
        agilityMult = 1.0f,
        accelMult = 1.0f,
        nitroGainMult = 1.0f,
        damageTakenMult = 1.0f
    ),
    TEAL_APEX(
        id = "teal_apex",
        displayName = "Teal Apex",
        category = "Track Special",
        bodyColor = TealSecondary,
        accentColor = Color(0xFFA8FFF0),
        glowColor = Color(0x662EE6C5),
        handlingTag = "Razor Sharp",
        bodyStyle = CarBodyStyle.TRACK_WEDGE,
        speedStat = 88,
        handlingStat = 96,
        nitroStat = 84,
        armorStat = 68,
        maxSpeedMult = 1.04f,
        agilityMult = 1.18f,
        accelMult = 1.08f,
        nitroGainMult = 1.08f,
        damageTakenMult = 1.05f
    ),
    CORAL_RS(
        id = "coral_rs",
        displayName = "Solari V12",
        category = "Italian Hypercar",
        bodyColor = CoralTertiary,
        accentColor = Color(0xFFFFC9C9),
        glowColor = Color(0x66FF6B6B),
        handlingTag = "V12 Scream",
        bodyStyle = CarBodyStyle.TRACK_WEDGE,
        speedStat = 94,
        handlingStat = 88,
        nitroStat = 90,
        armorStat = 65,
        maxSpeedMult = 1.10f,
        agilityMult = 1.06f,
        accelMult = 1.14f,
        nitroGainMult = 1.12f,
        damageTakenMult = 1.05f
    ),
    VEYRA_W16(
        id = "veyra_w16",
        displayName = "Veyra W16",
        category = "Quad-Turbo Hypercar",
        bodyColor = Color(0xFF3A7BFF),
        accentColor = Color(0xFFC4DCFF),
        glowColor = Color(0x663A7BFF),
        handlingTag = "Top Speed",
        bodyStyle = CarBodyStyle.HYPER_W16,
        speedStat = 99,
        handlingStat = 86,
        nitroStat = 95,
        armorStat = 78,
        maxSpeedMult = 1.18f,
        agilityMult = 1.02f,
        accelMult = 1.22f,
        nitroGainMult = 1.18f,
        damageTakenMult = 0.88f
    ),
    KAGE_DRIFT(
        id = "kage_drift",
        displayName = "Kage GT-R",
        category = "Drift Legend",
        bodyColor = Color(0xFF7AE582),
        accentColor = Color(0xFFDCFFE0),
        glowColor = Color(0x667AE582),
        handlingTag = "Drift King",
        bodyStyle = CarBodyStyle.DRIFT_WING,
        speedStat = 89,
        handlingStat = 94,
        nitroStat = 92,
        armorStat = 74,
        maxSpeedMult = 1.06f,
        agilityMult = 1.22f,
        accelMult = 1.10f,
        nitroGainMult = 1.32f,
        damageTakenMult = 0.95f
    ),
    PHANTOM_EV(
        id = "phantom_ev",
        displayName = "Phantom EV",
        category = "Electric Hypercar",
        bodyColor = Color(0xFFE2E8F0),
        accentColor = Color(0xFF38BDF8),
        glowColor = Color(0x6638BDF8),
        handlingTag = "Instant Torque",
        bodyStyle = CarBodyStyle.ELECTRIC_AERO,
        speedStat = 96,
        handlingStat = 92,
        nitroStat = 99,
        armorStat = 72,
        maxSpeedMult = 1.14f,
        agilityMult = 1.14f,
        accelMult = 1.30f,
        nitroGainMult = 1.40f,
        damageTakenMult = 0.95f
    ),
    TITAN_SUV(
        id = "titan_suv",
        displayName = "Titan V8",
        category = "Armored Luxury SUV",
        bodyColor = Color(0xFFD4A373),
        accentColor = Color(0xFF282D3A),
        glowColor = Color(0x66D4A373),
        handlingTag = "Heavy Tank",
        bodyStyle = CarBodyStyle.ARMORED_SUV,
        speedStat = 82,
        handlingStat = 74,
        nitroStat = 86,
        armorStat = 99,
        maxSpeedMult = 0.98f,
        agilityMult = 0.90f,
        accelMult = 1.06f,
        nitroGainMult = 1.10f,
        damageTakenMult = 0.45f,
        hasGtWing = false
    );

    companion object {
        fun fromId(id: String?): CarLivery =
            entries.firstOrNull { it.id == id } ?: VEYRA_W16
    }
}

enum class TrafficType(
    val bodyColor: Color,
    val roofColor: Color,
    val widthFactor: Float,
    val heightFactor: Float,
    val baseSpeedFactor: Float
) {
    SEDAN(
        bodyColor = Color(0xFF3E4A5E),
        roofColor = Color(0xFF283140),
        widthFactor = 0.56f,
        heightFactor = 1.68f,
        baseSpeedFactor = 0.52f
    ),
    COUPE(
        bodyColor = Color(0xFF5A3F6E),
        roofColor = Color(0xFF3B2849),
        widthFactor = 0.54f,
        heightFactor = 1.56f,
        baseSpeedFactor = 0.62f
    ),
    TRUCK(
        bodyColor = Color(0xFF475258),
        roofColor = Color(0xFF6B7880),
        widthFactor = 0.68f,
        heightFactor = 2.55f,
        baseSpeedFactor = 0.40f
    ),
    BARRIER(
        bodyColor = Color(0xFFFF8C42),
        roofColor = Color(0xFF2B2D35),
        widthFactor = 0.72f,
        heightFactor = 0.46f,
        baseSpeedFactor = 1.0f // Moves strictly with road surface
    )
}

enum class PickupType {
    COIN,
    NITRO,
    SHIELD
}

data class TrafficEntity(
    val id: Long,
    val lane: Int,
    /** Vertical position in normalized screen heights (0 = top edge, 1 = bottom edge). */
    val y: Float,
    val type: TrafficType,
    val speedFactor: Float,
    val nearMissAwarded: Boolean = false,
    val smashed: Boolean = false
)

data class PickupEntity(
    val id: Long,
    val lane: Int,
    val y: Float,
    val type: PickupType,
    val pulsePhase: Float
)

data class Particle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val life: Float,
    val maxLife: Float,
    val size: Float,
    val color: Color
)

data class FloatingCallout(
    val id: Long,
    val text: String,
    /** Normalized lane-space X (0 = road left, 1 = road right). */
    val x: Float,
    val y: Float,
    val life: Float,
    val maxLife: Float,
    val color: Color
)

data class GameStats(
    val bestScore: Int = 0,
    val bestDistanceMeters: Int = 0,
    val totalCoins: Int = 0,
    val selectedLivery: CarLivery = CarLivery.AMBER_GT
)

class GameStatsStore(context: Context, userId: String) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "prism_drift_stats_${userId.take(24)}",
        Context.MODE_PRIVATE
    )

    fun load(): GameStats = GameStats(
        bestScore = prefs.getInt(KEY_BEST_SCORE, 0),
        bestDistanceMeters = prefs.getInt(KEY_BEST_DISTANCE, 0),
        totalCoins = prefs.getInt(KEY_TOTAL_COINS, 0),
        selectedLivery = CarLivery.fromId(prefs.getString(KEY_LIVERY, null))
    )

    fun saveLivery(livery: CarLivery) {
        prefs.edit().putString(KEY_LIVERY, livery.id).apply()
    }

    fun recordRun(score: Int, distanceMeters: Int, coinsEarned: Int): GameStats {
        val current = load()
        val updated = current.copy(
            bestScore = maxOf(current.bestScore, score),
            bestDistanceMeters = maxOf(current.bestDistanceMeters, distanceMeters),
            totalCoins = current.totalCoins + coinsEarned
        )
        prefs.edit()
            .putInt(KEY_BEST_SCORE, updated.bestScore)
            .putInt(KEY_BEST_DISTANCE, updated.bestDistanceMeters)
            .putInt(KEY_TOTAL_COINS, updated.totalCoins)
            .apply()
        return updated
    }

    private companion object {
        const val KEY_BEST_SCORE = "best_score"
        const val KEY_BEST_DISTANCE = "best_distance"
        const val KEY_TOTAL_COINS = "total_coins"
        const val KEY_LIVERY = "selected_livery"
    }
}
