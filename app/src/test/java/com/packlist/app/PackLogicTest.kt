package com.packlist.app

import com.packlist.app.data.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PackLogicTest {
    private val base = Pack("base", "Essentials", everyTrip = true, items = listOf(
        PackItem("1", "Socks", "Clothes", 1, perDay = true), PackItem("2", "Charger", "Tech")))
    private val beach = Pack("beach", "Beach", listOf("Beach"), listOf(
        PackItem("3", "Swimsuit", "Clothes", 2), PackItem("4", " charger ", "Tech", 3)))
    private val start = AppState(listOf(base, beach), tags = listOf("Beach"))

    private fun trip(packs: List<String> = listOf("base", "beach"), end: String = "2026-07-05") =
        PackLogic.saveTrip(start, "t", " Maui ", "2026-07-01", end, listOf("Beach"), packs)
    private fun AppState.item(name: String) = trips[0].items.single { it.name == name }

    @Test fun daysCountBothEnds() {
        assertEquals(5, PackLogic.tripDays("2026-07-01", "2026-07-05"))
        assertEquals(1, PackLogic.tripDays("2026-07-01", "2026-07-01"))
        assertEquals(1, PackLogic.tripDays(null, null))
        assertEquals(1, PackLogic.tripDays("2026-07-05", "2026-07-01"))
        assertEquals(1, PackLogic.tripDays("junk", "2026-07-01"))
    }

    @Test fun suggestsByTagAndEveryTrip() {
        assertTrue(PackLogic.isSuggested(base, emptyList()))
        assertTrue(PackLogic.isSuggested(beach, listOf("beach")))
        assertFalse(PackLogic.isSuggested(beach, listOf("Camping")))
    }

    @Test fun mergesDuplicatesAndScalesPerDay() {
        val s = trip()
        assertEquals("Maui", s.trips[0].name)
        assertEquals(3, s.trips[0].items.size)
        assertEquals(5, s.item("Socks").quantity)
        assertEquals(3, s.item("charger").quantity)
    }

    @Test fun checkingOffNeverChangesThePack() {
        val s = trip()
        val t = PackLogic.togglePacked(s, "t", s.item("Socks").id)
        assertTrue(t.item("Socks").packed)
        assertEquals(start.packs, t.packs)
    }

    @Test fun itemCanStayOnTripOrGoToPackToo() {
        val draft = ItemDraft("Snorkel", "Gear", 1, false)
        val tripOnly = PackLogic.putTripItem(trip(), "t", draft)
        assertEquals(1, tripOnly.item("Snorkel").quantity)
        assertEquals(start.packs, tripOnly.packs)
        val both = PackLogic.putTripItem(trip(), "t", draft, alsoPackId = "beach")
        assertTrue(both.packs[1].items.any { it.name == "Snorkel" })
        assertEquals(base, both.packs[0])
    }

    @Test fun addingSameNameUpdatesInsteadOfDuplicating() {
        val s = PackLogic.putTripItem(trip(), "t", ItemDraft("SOCKS", "Clothes", 9, false))
        assertEquals(3, s.trips[0].items.size)
        assertEquals(9, s.item("SOCKS").quantity)
    }

    @Test fun editingKeepsIdAndCheckmarkUnlessMoreNeeded() {
        val s0 = trip(); val id = s0.item("Swimsuit").id
        val s = PackLogic.togglePacked(s0, "t", id)
        val less = PackLogic.putTripItem(s, "t", ItemDraft("Trunks", "Clothes", 1, false), id)
        assertEquals(id, less.item("Trunks").id); assertTrue(less.item("Trunks").packed)
        assertFalse(PackLogic.putTripItem(s, "t", ItemDraft("Trunks", "Clothes", 5, false), id).item("Trunks").packed)
    }

    @Test fun longerTripRescalesAndUnchecks() {
        var s = trip()
        s = PackLogic.togglePacked(s, "t", s.item("Socks").id)
        s = PackLogic.togglePacked(s, "t", s.item("Swimsuit").id)
        val longer = PackLogic.saveTrip(s, "t", "Maui", "2026-07-01", "2026-07-08", listOf("Beach"), listOf("base", "beach"))
        assertEquals(1, longer.trips.size)
        assertEquals(8, longer.item("Socks").quantity)
        assertFalse(longer.item("Socks").packed)
        assertTrue(longer.item("Swimsuit").packed)
    }

    @Test fun addingPackLaterKeepsExistingItems() {
        var s = trip(listOf("base"))
        s = PackLogic.togglePacked(s, "t", s.item("Charger").id)
        s = PackLogic.saveTrip(s, "t", "Maui", "2026-07-01", "2026-07-05", emptyList(), listOf("base", "beach"))
        assertEquals(listOf("base", "beach"), s.trips[0].packIds)
        assertTrue(s.item("Charger").packed); assertEquals(1, s.item("Charger").quantity)
        assertEquals(3, s.trips[0].items.size)
    }

    @Test fun tripBecomesReusablePack() {
        val p = PackLogic.tripAsPack(trip().trips[0], "new", "Maui list")
        assertEquals(listOf("Beach"), p.tags)
        assertEquals(1, p.items.first { it.name == "Socks" }.quantity)
        assertTrue(p.items.first { it.name == "Socks" }.perDay)
    }

    @Test fun tags() {
        assertEquals(1, PackLogic.addTag(start, " beach ").tags.size)
        assertEquals(2, PackLogic.addTag(start, "Ski").tags.size)
        val d = PackLogic.deleteTag(trip(), "Beach")
        assertTrue(d.tags.isEmpty() && d.packs[1].tags.isEmpty() && d.trips[0].tags.isEmpty())
    }

    private val half = Multiplier("h", "One wash", 50)
    private fun wash(s: AppState, m: Multiplier?, end: String = "2026-07-05") =
        PackLogic.saveTrip(s, "t", "Maui", "2026-07-01", end, listOf("Beach"), listOf("base", "beach"), m)

    @Test fun washerScalesPerDayClothesAndRoundsUp() {
        val s = wash(start, half)
        assertEquals(3, s.item("Socks").quantity) // 5 days x 0.5
        assertEquals(2, s.item("Swimsuit").quantity) // fixed count
        assertEquals(1, PackLogic.perDayQuantity(1, 1, "Clothes", 5))
        assertEquals(4, PackLogic.perDayQuantity(1, 10, "Clothes", 35))
        assertEquals(10, PackLogic.perDayQuantity(1, 10, "Health", 25))
    }

    @Test fun changingWasherRescalesAndUnchecksWhenMoreNeeded() {
        var s = trip()
        s = PackLogic.togglePacked(s, "t", s.item("Socks").id)
        s = wash(s, half)
        assertEquals(3, s.item("Socks").quantity); assertTrue(s.item("Socks").packed)
        s = wash(s, null)
        assertEquals(5, s.item("Socks").quantity); assertFalse(s.item("Socks").packed)
    }

    @Test fun washerAppliesToItemsAddedLaterAndPackKeepsRate() {
        val s = PackLogic.putTripItem(wash(start, half), "t", ItemDraft("Shirts", "Clothes", 2, true), alsoPackId = "base")
        assertEquals(5, s.item("Shirts").quantity)
        assertEquals(2, s.packs[0].items.last().quantity)
        assertEquals(1, PackLogic.tripAsPack(s.trips[0], "n", "n").items.first { it.name == "Socks" }.quantity)
    }

    private val during = LocalDate.parse("2026-07-03")
    private val hat = ItemDraft("Hats", "Clothes", 1, true)

    @Test fun newPackItemReachesUpcomingTripsUsingThatPack() {
        val s0 = wash(start, half)
        val s = PackLogic.putPackItem(s0, "base", hat, today = during)
        assertEquals(3, s.item("Hats").quantity); assertFalse(s.item("Hats").packed)
        assertEquals("Hats", s.packs[0].items.last().name)
        assertEquals(s0.trips[0].items, s.trips[0].items.dropLast(1))
        assertEquals(s0.trips, PackLogic.putPackItem(s0, "base", hat, today = LocalDate.parse("2026-08-01")).trips)
        val other = trip(listOf("beach"))
        assertEquals(other.trips, PackLogic.putPackItem(other, "base", hat, today = during).trips)
    }

    @Test fun packChangesNeverOverwriteTripItems() {
        val s = trip()
        assertEquals(s.trips, PackLogic.putPackItem(s, "base", ItemDraft("socks", "Clothes", 4, true), today = during).trips)
        assertEquals(s.trips, PackLogic.putPackItem(s, "base", hat, "1", during).trips)
    }

    @Test fun savingFromOneTripDoesNotDuplicateThere() {
        val s = PackLogic.putTripItem(trip(), "t", hat, alsoPackId = "base", today = during)
        assertEquals(5, s.item("Hats").quantity)
    }

    @Test fun addMissingCatchesUpAnOlderTrip() {
        val s0 = trip()
        val late = PackLogic.updatePack(s0, "base") { it.copy(items = it.items + PackItem("9", "Razor", "Toiletries")) }
        val s = PackLogic.addMissing(late, "t")
        assertEquals(s0.trips[0].items, s.trips[0].items.dropLast(1)); assertEquals("Razor", s.trips[0].items.last().name)
        assertEquals(s, PackLogic.addMissing(s, "t"))
    }

    @Test fun deselectingPackRemovesOnlyItsOwnItems() {
        var s = PackLogic.putTripItem(trip(), "t", ItemDraft("Book", "Other", 1, false))
        s = PackLogic.togglePacked(s, "t", s.item("Socks").id)
        val r = PackLogic.saveTrip(s, "t", "Maui", "2026-07-01", "2026-07-05", listOf("Beach"), listOf("base"))
        assertEquals(listOf("base"), r.trips[0].packIds)
        // Swimsuit goes; charger is in Essentials too, and Book was added by hand.
        assertEquals(s.trips[0].items.filterNot { it.name == "Swimsuit" }, r.trips[0].items)
        assertEquals(s.packs, r.packs)
        val again = PackLogic.saveTrip(r, "t", "Maui", "2026-07-01", "2026-07-05", listOf("Beach"), listOf("base", "beach"))
        assertEquals(2, again.item("Swimsuit").quantity)
        val none = PackLogic.saveTrip(s, "t", "Maui", "2026-07-01", "2026-07-05", emptyList(), emptyList())
        assertEquals(listOf("Book"), none.trips[0].items.map { it.name })
    }

    @Test fun deletingAPackLeavesTripsAlone() {
        val s = trip().let { it.copy(packs = it.packs.filterNot { p -> p.id == "beach" }) }
        val r = PackLogic.saveTrip(s, "t", "Maui", "2026-07-01", "2026-07-05", emptyList(), listOf("base"))
        assertEquals(s.trips[0].items, r.trips[0].items)
    }

    @Test fun healthItemAddedToStarterEssentials() {
        val s0 = StarterPacks.state(); val ess = s0.packs[0].id
        val vitamins = ItemDraft("Vitamins", "Health", 1, true)
        val s1 = PackLogic.saveTrip(s0, "t", "Maui", "2026-07-01", "2026-07-05", emptyList(), listOf(ess), half)
        // Added now: lands on the trip by itself, also after a save and reload.
        val now = StateJson.read(StateJson.write(PackLogic.putPackItem(s1, ess, vitamins, today = during)))!!
        assertEquals("Health", now.item("Vitamins").category); assertEquals(5, now.item("Vitamins").quantity)
        // Added by an older version: only in the pack, so the trip offers it.
        val old = PackLogic.updatePack(s1, ess) { it.copy(items = it.items + PackItem("v", "Vitamins", "Health", 1, true)) }
        assertEquals(listOf("Vitamins"), PackLogic.missingItems(old, old.trips[0]).map { it.name })
        val added = PackLogic.addMissingItems(old, "t")
        assertEquals(5, added.item("Vitamins").quantity)
        assertTrue(PackLogic.missingItems(added, added.trips[0]).isEmpty())
        val left = PackLogic.skipMissingItems(old, "t")
        assertTrue(PackLogic.missingItems(left, left.trips[0]).isEmpty())
        assertEquals(old.trips[0].items, left.trips[0].items)
    }

    @Test fun removedItemIsNotOfferedBack() {
        val s = trip(); val socks = s.item("Socks")
        val r = PackLogic.removeTripItem(s, "t", socks)
        assertTrue(PackLogic.missingItems(r, r.trips[0]).isEmpty())
        val u = PackLogic.restoreTripItem(r, "t", socks)
        assertTrue(u.trips[0].skipped.isEmpty()); assertEquals(socks, u.item("Socks"))
    }

    @Test fun addingTypeToExistingTripSelectsItsPacks() {
        val ski = Pack("ski", "Ski", listOf("Ski"), listOf(PackItem("g", "Goggles", "Gear")))
        val s = trip().let { it.copy(packs = it.packs + ski) }
        val t = s.trips[0]
        assertFalse(PackLogic.startsSelected(ski, t, listOf("Beach")))
        assertTrue(PackLogic.startsSelected(ski, t, listOf("Beach", "ski")))
        assertTrue(PackLogic.startsSelected(beach, t, emptyList())) // in use, so removing the type keeps it
        assertTrue(PackLogic.startsSelected(ski, null, listOf("Ski")))
        // A matching pack that was left off a trip stays off when the trip is edited for another reason.
        val without = trip(listOf("base")).trips[0]
        assertFalse(PackLogic.startsSelected(beach, without, listOf("Beach", "Ski")))

        val tags = listOf("Beach", "Ski")
        val chosen = s.packs.filter { PackLogic.startsSelected(it, t, tags) }.map { it.id }
        val r = PackLogic.saveTrip(s, "t", "Maui", "2026-07-01", "2026-07-05", tags, chosen)
        assertEquals(1, r.item("Goggles").quantity)
        assertEquals(t.items, r.trips[0].items.dropLast(1))
    }

    @Test fun typesWithNoItemsAreReported() {
        val s = start.copy(packs = start.packs + Pack("e", "Empty", listOf("Ski")))
        assertEquals(listOf("Ski", "New"), PackLogic.tagsWithoutItems(s, listOf("beach", "Ski", "New")))
    }

    @Test fun filtersByCategoryAndPacks() {
        val s = PackLogic.putTripItem(trip(), "t", ItemDraft("Book", "Other", 1, false)); val t = s.trips[0]
        fun names(c: String?, vararg p: String) = PackLogic.filterItems(s, t, listOfNotNull(c), p.toList()).map { it.name.trim().lowercase() }.toSet()
        assertEquals(t.items, PackLogic.filterItems(s, t, emptyList(), emptyList()))
        assertEquals(listOf("Socks", "Swimsuit", "Book"),
            PackLogic.filterItems(s, t, listOf("Clothes", "Other"), emptyList()).map { it.name })
        assertEquals(setOf("socks", "swimsuit"), names("Clothes"))
        assertEquals(setOf("socks", "charger"), names(null, "base"))
        assertEquals(setOf("swimsuit", "charger"), names(null, "beach")) // in both packs, so it shows under both
        assertEquals(setOf("socks", "swimsuit", "charger"), names(null, "base", "beach"))
        assertEquals(setOf("book"), names(null, PackLogic.NO_PACK))
        assertEquals(setOf("socks"), names("Clothes", "base"))
        assertEquals(emptySet<String>(), names("Other", "base"))
    }

    @Test fun washerChoices() {
        val added = PackLogic.putMultiplier(start, half)
        assertEquals(4, added.multipliers.size)
        val edited = PackLogic.putMultiplier(wash(added, half), half.copy(percent = 75))
        assertEquals(4, edited.multipliers.size); assertEquals(50, edited.trips[0].washPercent)
        assertEquals(4, PackLogic.deleteTag(added, "Beach").multipliers.size)
        assertEquals("×0.5", half.label); assertEquals("×0.35", half.copy(percent = 35).label)
        assertEquals("×1", half.copy(percent = 100).label)
    }

    @Test fun savesFromFirstVersionStillLoad() {
        val old = """{"packs":[],"trips":[{"id":"a","name":"Old","tags":[],"packIds":[],"items":[]}],"tags":["Beach"]}"""
        val s = StateJson.read(old)!!
        assertEquals(3, s.multipliers.size); assertNull(s.trips[0].washer); assertEquals(100, s.trips[0].washPercent)
        val w = wash(start, half); assertEquals(w, StateJson.read(StateJson.write(w)))
    }

    @Test fun pastTrips() {
        val t = trip().trips[0]
        assertFalse(PackLogic.isPast(t, LocalDate.parse("2026-07-05")))
        assertTrue(PackLogic.isPast(t, LocalDate.parse("2026-07-06")))
        assertFalse(PackLogic.isPast(Trip("x"), LocalDate.parse("2026-07-06")))
    }

    @Test fun jsonRoundTripAndBadFiles() {
        val s = trip()
        assertEquals(s, StateJson.read(StateJson.write(s)))
        assertEquals(5, StateJson.read(StateJson.write(StarterPacks.state()))!!.packs.size)
        for (bad in listOf("", "hi", "[]", "{}", """{"packs":null,"trips":[]}""",
            """{"packs":[{"id":"a","items":null}],"trips":[]}""", """{"packs":[],"trips":[{"name":"x"}]}"""))
            assertNull(bad, StateJson.read(bad))
    }

    @Test fun readsReleaseVersion() {
        assertEquals(42, PackLogic.releaseVersion("versionCode: 42 (built from abc1234)"))
        assertNull(PackLogic.releaseVersion("nothing")); assertNull(PackLogic.releaseVersion(null))
    }
}
