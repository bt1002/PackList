package com.packlist.app.data

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/** All the packing rules, with no Android code so they can be unit tested. */
object PackLogic {
    fun newId(): String = UUID.randomUUID().toString()

    fun sameName(a: String, b: String): Boolean = key(a) == key(b)
    private fun key(name: String) = name.trim().lowercase().replace(Regex("\\s+"), " ")

    fun parseDate(iso: String?): LocalDate? = iso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    /** Days including both ends; 1 when the trip has no usable dates. */
    fun tripDays(start: String?, end: String?): Int {
        val s = parseDate(start) ?: return 1
        val e = parseDate(end) ?: return 1
        return (ChronoUnit.DAYS.between(s, e) + 1).coerceIn(1, 365).toInt()
    }

    fun isPast(trip: Trip, today: LocalDate): Boolean =
        (parseDate(trip.endDate) ?: parseDate(trip.startDate))?.isBefore(today) ?: false

    /** Is this pack a match for a trip with these type tags? */
    fun isSuggested(pack: Pack, tripTags: List<String>): Boolean =
        pack.everyTrip || pack.tags.any { t -> tripTags.any { sameName(it, t) } }

    /**
     * Is this pack ticked before the user touches it? On a new trip ([trip] null) that's every
     * suggested pack. On an existing trip it's the packs in use, plus matches for types just added.
     */
    fun startsSelected(pack: Pack, trip: Trip?, tripTags: List<String>): Boolean {
        if (trip == null) return isSuggested(pack, tripTags)
        val newTags = tripTags.filter { tag -> trip.tags.none { sameName(it, tag) } }
        return pack.id in trip.packIds || pack.tags.any { t -> newTags.any { sameName(it, t) } }
    }

    /** Trip types that bring no items, because no pack with anything in it is tagged with them. */
    fun tagsWithoutItems(state: AppState, tripTags: List<String>): List<String> = tripTags.filter { tag ->
        state.packs.none { p -> p.items.isNotEmpty() && p.tags.any { sameName(it, tag) } }
    }

    /**
     * How many to pack of a per-day item, rounded up. The washer multiplier only touches clothes:
     * a washing machine doesn't mean fewer daily pills or contact lenses.
     */
    fun perDayQuantity(rate: Int, days: Int, category: String, washPercent: Int): Int {
        val percent = if (category == CLOTHES) washPercent else 100
        return ((rate * days * percent + 99) / 100).coerceAtLeast(1)
    }

    private fun toTripItem(item: PackItem, days: Int, washPercent: Int) = TripItem(
        id = newId(),
        name = item.name.trim(),
        category = item.category,
        quantity = if (item.perDay) perDayQuantity(item.quantity, days, item.category, washPercent)
        else item.quantity.coerceAtLeast(1),
        perDayRate = if (item.perDay) item.quantity else null,
    )

    /**
     * Adds packs to a list. The same item in several packs appears once, with the largest
     * quantity. Items already in [existing] are left exactly as they are, checkmarks included.
     */
    fun mergePacks(existing: List<TripItem>, packs: List<Pack>, days: Int, washPercent: Int = 100): List<TripItem> {
        val already = existing.map { key(it.name) }.toSet()
        val added = LinkedHashMap<String, TripItem>()
        packs.flatMap { it.items }.filter { it.name.isNotBlank() }.forEach { item ->
            val k = key(item.name)
            if (k in already) return@forEach
            val next = toTripItem(item, days, washPercent)
            val current = added[k]
            if (current == null || next.quantity > current.quantity) added[k] = next
        }
        return existing + added.values
    }

    /** Re-scales per-day items after a date or washer change. Needing more of something un-checks it. */
    fun rescale(items: List<TripItem>, days: Int, washPercent: Int = 100): List<TripItem> = items.map { item ->
        val rate = item.perDayRate ?: return@map item
        val quantity = perDayQuantity(rate, days, item.category, washPercent)
        item.copy(quantity = quantity, packed = item.packed && quantity <= item.quantity)
    }

    /** Stands in for a pack id when filtering for items that none of the trip's packs have. */
    const val NO_PACK = ""

    /** The trip's items in any of [categories] and from any of [packIds]. Empty means no limit. */
    fun filterItems(state: AppState, trip: Trip, categories: Collection<String>, packIds: Collection<String>): List<TripItem> {
        val inCategory = trip.items.filter { categories.isEmpty() || it.category in categories }
        if (packIds.isEmpty()) return inCategory
        val packs = state.packs.filter { it.id in trip.packIds }
        val chosen = packs.filter { it.id in packIds }.flatMap { it.items }.map { key(it.name) }.toSet()
        val inAnyPack = packs.flatMap { it.items }.map { key(it.name) }.toSet()
        return inCategory.filter {
            val k = key(it.name)
            k in chosen || (NO_PACK in packIds && k !in inAnyPack)
        }
    }

    /** What leaves the list if [removed] comes off the trip: its items, unless a pack in [remaining] has them too. */
    fun itemsOnlyFrom(items: List<TripItem>, removed: List<Pack>, remaining: List<Pack>): List<TripItem> {
        val keep = remaining.flatMap { it.items }.map { key(it.name) }.toSet()
        val drop = removed.flatMap { it.items }.map { key(it.name) }.toSet() - keep
        return items.filter { key(it.name) in drop }
    }

    /**
     * Creates the trip, or updates it when [tripId] already exists. [packIds] is every pack the
     * trip should use: newly chosen packs add their items and deselected ones take theirs away.
     */
    fun saveTrip(
        state: AppState, tripId: String, name: String, start: String?, end: String?,
        tags: List<String>, packIds: List<String>, washer: Multiplier? = null,
    ): AppState {
        val old = state.trips.firstOrNull { it.id == tripId }
        val days = tripDays(start, end)
        val percent = washer?.percent ?: 100
        val oldIds = old?.packIds.orEmpty()
        val newPacks = state.packs.filter { it.id in packIds && it.id !in oldIds }
        val removed = state.packs.filter { it.id in oldIds && it.id !in packIds }
        val dropped = itemsOnlyFrom(old?.items.orEmpty(), removed, state.packs.filter { it.id in packIds })
            .map { it.id }.toSet()
        val removedIds = removed.map { it.id }.toSet()
        val kept = old?.items.orEmpty().filterNot { it.id in dropped }.let { 
            if (old != null && (old.days != days || old.washPercent != percent)) rescale(it, days, percent) else it
         }
        val trip = Trip(
            id = tripId, name = name.trim(), startDate = start, endDate = end, tags = tags,
            packIds = oldIds.filterNot { it in removedIds } + newPacks.map { it.id },
            items = mergePacks(kept, newPacks, days, percent), washer = washer,
            skipped = old?.skipped.orEmpty(),
        )
        return if (old == null) state.copy(trips = state.trips + trip)
        else state.copy(trips = state.trips.map { if (it.id == tripId) trip else it })
    }

    private fun AppState.mapTrip(id: String, f: (Trip) -> Trip) =
        copy(trips = trips.map { if (it.id == id) f(it) else it })

    private fun AppState.mapPack(id: String, f: (Pack) -> Pack) =
        copy(packs = packs.map { if (it.id == id) f(it) else it })

    fun updatePack(state: AppState, packId: String, f: (Pack) -> Pack): AppState = state.mapPack(packId, f)

    fun updateTrip(state: AppState, tripId: String, f: (Trip) -> Trip): AppState = state.mapTrip(tripId, f)

    fun togglePacked(state: AppState, tripId: String, itemId: String): AppState = state.mapTrip(tripId) { t ->
        t.copy(items = t.items.map { if (it.id == itemId) it.copy(packed = !it.packed) else it })
    }

    /**
     * Adds or edits an item on a trip, and saves it to a pack too when [alsoPackId] is given.
     * Adding a name that's already listed updates that line instead of duplicating it.
     */
    fun putTripItem(
        state: AppState, tripId: String, draft: ItemDraft, itemId: String? = null, alsoPackId: String? = null,
        today: LocalDate = LocalDate.now(),
    ): AppState {
        if (draft.name.isBlank()) return state
        val withTrip = state.mapTrip(tripId) { trip ->
            val fresh = toTripItem(draft.toPackItem(), trip.days, trip.washPercent)
            val match = trip.items.firstOrNull { it.id == itemId }
                ?: trip.items.firstOrNull { itemId == null && sameName(it.name, fresh.name) }
            if (match == null) trip.copy(items = trip.items + fresh)
            else {
                val packed = match.packed && fresh.quantity <= match.quantity
                trip.copy(items = trip.items.map {
                    if (it.id == match.id) fresh.copy(id = match.id, packed = packed) else it
                })
            }
        }
        return if (alsoPackId == null) withTrip else putPackItem(withTrip, alsoPackId, draft, today = today)
    }

    /** Current and upcoming trips that use this pack but don't list [name] yet. */
    fun tripsMissing(state: AppState, packId: String, name: String, today: LocalDate): List<Trip> =
        state.trips.filter { t ->
            packId in t.packIds && !isPast(t, today) && t.items.none { sameName(it.name, name) }
        }

    /** Items in the trip's packs that aren't on its list and weren't deliberately left off. */
    fun missingItems(state: AppState, trip: Trip): List<TripItem> =
        mergePacks(trip.items, state.packs.filter { it.id in trip.packIds }, trip.days, trip.washPercent)
            .drop(trip.items.size)
            .filter { item -> trip.skipped.none { sameName(it, item.name) } }

    fun addMissingItems(state: AppState, tripId: String): AppState =
        state.mapTrip(tripId) { it.copy(items = it.items + missingItems(state, it)) }

    fun skipMissingItems(state: AppState, tripId: String): AppState =
        state.mapTrip(tripId) { t -> t.copy(skipped = t.skipped + missingItems(state, t).map { it.name }) }

    /** Takes an item off a trip and remembers that, so its pack doesn't offer it back. */
    fun removeTripItem(state: AppState, tripId: String, item: TripItem): AppState = state.mapTrip(tripId) { t ->
        t.copy(items = t.items.filterNot { it.id == item.id }, skipped = t.skipped + item.name)
    }

    fun restoreTripItem(state: AppState, tripId: String, item: TripItem): AppState = state.mapTrip(tripId) { t ->
        t.copy(items = t.items + item, skipped = t.skipped.filterNot { sameName(it, item.name) })
    }

    /** Everything in the trip's packs that isn't on its list is added; nothing already listed changes. */
    fun addMissing(state: AppState, tripId: String): AppState = state.mapTrip(tripId) { t ->
        t.copy(items = mergePacks(t.items, state.packs.filter { it.id in t.packIds }, t.days, t.washPercent))
    }

    /**
     * Adds or edits a pack item. A new item also goes onto current and upcoming trips using the
     * pack. Edits stay in the pack, so they can't overwrite what was adjusted on a trip.
     */
    fun putPackItem(
        state: AppState, packId: String, draft: ItemDraft, itemId: String? = null,
        today: LocalDate = LocalDate.now(),
    ): AppState {
        if (draft.name.isBlank()) return state
        val missing = if (itemId == null) tripsMissing(state, packId, draft.name, today).map { it.id } else emptyList()
        val added = Pack(items = listOf(draft.toPackItem()))
        val withTrips = state.copy(trips = state.trips.map { t ->
            if (t.id in missing) t.copy(items = mergePacks(t.items, listOf(added), t.days, t.washPercent)) else t
        })
        return withTrips.mapPack(packId) { pack ->
            val fresh = draft.toPackItem()
            val match = pack.items.firstOrNull { it.id == itemId }
                ?: pack.items.firstOrNull { itemId == null && sameName(it.name, fresh.name) }
            if (match == null) pack.copy(items = pack.items + fresh)
            else pack.copy(items = pack.items.map { if (it.id == match.id) fresh.copy(id = match.id) else it })
        }
    }

    private fun ItemDraft.toPackItem() =
        PackItem(newId(), name.trim(), category, quantity.coerceIn(1, 99), perDay)

    /** Turns a finished list into a new reusable pack, keeping per-day items per-day. */
    fun tripAsPack(trip: Trip, packId: String, name: String): Pack = Pack(
        id = packId, name = name.trim(), tags = trip.tags,
        items = trip.items.map {
            PackItem(newId(), it.name, it.category, it.perDayRate ?: it.quantity, it.perDayRate != null)
        },
    )

    fun duplicatePack(pack: Pack, packId: String): Pack = pack.copy(
        id = packId, name = "${pack.name} copy", everyTrip = false,
        items = pack.items.map { it.copy(id = newId()) },
    )

    fun addTag(state: AppState, tag: String): AppState {
        val t = tag.trim()
        return if (t.isEmpty() || state.tags.any { sameName(it, t) }) state else state.copy(tags = state.tags + t)
    }

    fun deleteTag(state: AppState, tag: String): AppState {
        fun List<String>.without() = filterNot { sameName(it, tag) }
        return state.copy(
            packs = state.packs.map { it.copy(tags = it.tags.without()) },
            trips = state.trips.map { it.copy(tags = it.tags.without()) },
            tags = state.tags.without(),
        )
    }

    /** Adds a washer choice, or replaces the one with the same id. Trips keep the copy they have. */
    fun putMultiplier(state: AppState, choice: Multiplier): AppState {
        val m = choice.copy(name = choice.name.trim(), percent = choice.percent.coerceIn(5, 200))
        if (m.name.isEmpty()) return state
        return state.copy(
            multipliers = if (state.multipliers.any { it.id == m.id }) state.multipliers.map { if (it.id == m.id) m else it }
            else state.multipliers + m,
        )
    }

    /** Reads the build number CI writes into the release notes. */
    fun releaseVersion(notes: String?): Int? =
        Regex("versionCode:\\s*(\\d+)").find(notes.orEmpty())?.groupValues?.get(1)?.toIntOrNull()
}
