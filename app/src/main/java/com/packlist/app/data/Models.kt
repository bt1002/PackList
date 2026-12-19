package com.packlist.app.data

// Every field has a default so Gson uses the no-arg constructor and older saves keep loading.

/** One line of a reusable pack. [quantity] is per day when [perDay] is set, otherwise a fixed count. */
data class PackItem(
    val id: String = "",
    val name: String = "",
    val category: String = "Other",
    val quantity: Int = 1,
    val perDay: Boolean = false,
)

/** A reusable template. Trips copy its items, so checking things off never changes the pack. */
data class Pack(
    val id: String = "",
    val name: String = "",
    val tags: List<String> = emptyList(),
    val items: List<PackItem> = emptyList(),
    /** Suggested for every trip, whatever its type. */
    val everyTrip: Boolean = false,
)

/** A washing machine choice. [percent] scales per-day clothes: 50 means pack half as many. */
data class Multiplier(
    val id: String = "",
    val name: String = "",
    val percent: Int = 100,
) : java.io.Serializable {
    /** "×0.5" */
    val label: String get() = "×" + percent.toBigDecimal().movePointLeft(2).stripTrailingZeros().toPlainString()
}

data class TripItem(
    val id: String = "",
    val name: String = "",
    val category: String = "Other",
    val quantity: Int = 1,
    val packed: Boolean = false,
    /** Amount per day, so the quantity can follow a date change. Null for a fixed count. */
    val perDayRate: Int? = null,
)

data class Trip(
    val id: String = "",
    val name: String = "",
    val startDate: String? = null, // yyyy-MM-dd
    val endDate: String? = null,
    val tags: List<String> = emptyList(),
    val packIds: List<String> = emptyList(),
    val items: List<TripItem> = emptyList(),
    /** A copy of the chosen multiplier, so editing the choices never changes a list. Null is ×1. */
    val washer: Multiplier? = null,
    /** Pack items deliberately left off this trip, so they aren't offered again. */
    val skipped: List<String> = emptyList(),
) {
    val packedCount: Int get() = items.count { it.packed }
    val washPercent: Int get() = washer?.percent ?: 100
    val days: Int get() = PackLogic.tripDays(startDate, endDate)
}

data class AppState(
    val packs: List<Pack> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val tags: List<String> = emptyList(),
    val multipliers: List<Multiplier> = DEFAULT_MULTIPLIERS,
)

/** What the add/edit item dialog produces, for trips and packs alike. */
data class ItemDraft(
    val name: String,
    val category: String,
    val quantity: Int,
    val perDay: Boolean,
)

val DEFAULT_MULTIPLIERS = listOf(
    Multiplier("wash-once", "One wash", 50),
    Multiplier("washer-nearby", "Washer nearby", 35),
    Multiplier("washer-in-room", "Washer in room", 25),
)

/** The category that washer multipliers apply to. */
const val CLOTHES = "Clothes"

val CATEGORIES = listOf(CLOTHES, "Toiletries", "Tech", "Documents", "Gear", "Food", "Health", "Other")
