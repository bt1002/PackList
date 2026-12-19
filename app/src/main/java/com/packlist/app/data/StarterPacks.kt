package com.packlist.app.data

/** Example packs for a first launch. They're ordinary packs: edit or delete them freely. */
object StarterPacks {
    private fun item(name: String, category: String, quantity: Int = 1, perDay: Boolean = false) =
        PackItem(PackLogic.newId(), name, category, quantity, perDay)

    private fun pack(name: String, tags: List<String>, everyTrip: Boolean, vararg items: PackItem) =
        Pack(PackLogic.newId(), name, tags, items.toList(), everyTrip)

    fun state() = AppState(
        tags = listOf("Beach", "Camping", "Work", "Flying", "Road trip", "Cold weather"),
        packs = listOf(
            pack(
                "Essentials", emptyList(), true,
                item("Underwear", "Clothes", perDay = true),
                item("Socks", "Clothes", perDay = true),
                item("Shirts", "Clothes", perDay = true),
                item("Pajamas", "Clothes"),
                item("Toothbrush", "Toiletries"),
                item("Toothpaste", "Toiletries"),
                item("Deodorant", "Toiletries"),
                item("Phone charger", "Tech"),
                item("Wallet and ID", "Documents"),
            ),
            pack(
                "Beach", listOf("Beach"), false,
                item("Swimsuit", "Clothes", 2),
                item("Sandals", "Clothes"),
                item("Sun hat", "Clothes"),
                item("Sunscreen", "Toiletries"),
                item("Beach towel", "Gear"),
                item("Sunglasses", "Gear"),
            ),
            pack(
                "Camping", listOf("Camping"), false,
                item("Tent", "Gear"),
                item("Sleeping bag", "Gear"),
                item("Sleeping pad", "Gear"),
                item("Headlamp", "Gear"),
                item("Water bottle", "Gear"),
                item("Rain jacket", "Clothes"),
                item("Bug spray", "Toiletries"),
                item("First aid kit", "Health"),
            ),
            pack(
                "Work travel", listOf("Work"), false,
                item("Laptop", "Tech"),
                item("Laptop charger", "Tech"),
                item("Dress shirt", "Clothes", perDay = true),
                item("Dress shoes", "Clothes"),
                item("Work badge", "Documents"),
            ),
            pack(
                "Flight kit", listOf("Flying"), false,
                item("Headphones", "Tech"),
                item("Power bank", "Tech"),
                item("Neck pillow", "Gear"),
                item("Snacks", "Food"),
                item("Boarding pass", "Documents"),
            ),
        ),
    )
}
