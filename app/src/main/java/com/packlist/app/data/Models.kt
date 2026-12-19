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
) {
    val packedCount: Int get() = items.count { it.packed }
    val days: Int get() = PackLogic.tripDays(startDate, endDate)
}

data class AppState(
    val packs: List<Pack> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val tags: List<String> = emptyList(),
)

/** What the add/edit item dialog produces, for trips and packs alike. */
data class ItemDraft(
    val name: String,
    val category: String,
    val quantity: Int,
    val perDay: Boolean,
)

val CATEGORIES = listOf("Clothes", "Toiletries", "Tech", "Documents", "Gear", "Food", "Health", "Other")
