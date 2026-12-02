package kr.dot.wherepark.data

import android.content.Context
import kr.dot.wherepark.core.Car
import kr.dot.wherepark.core.isMine

/** Bluetooth address <-> car, phone-local only (the server never sees addresses). */
object CarLinkStore {
    private const val KEY = "wp_links"

    fun address(ctx: Context, carId: String): String? = Prefs.obj(ctx, KEY).let { if (it.has(carId)) it.getString(carId) else null }

    fun carOf(ctx: Context, address: String): String? {
        val o = Prefs.obj(ctx, KEY)
        return o.keys().asSequence().firstOrNull { o.getString(it) == address }
    }

    fun carIds(ctx: Context): List<String> = Prefs.obj(ctx, KEY).keys().asSequence().toList()

    fun set(ctx: Context, carId: String, address: String?) = synchronized(SyncQueue) {
        val o = Prefs.obj(ctx, KEY)
        if (address != null) o.keys().asSequence().filter { o.getString(it) == address }.toList().forEach { o.remove(it) }
        if (address == null) o.remove(carId) else o.put(carId, address)
        Prefs.put(ctx, KEY, o)
    }
}

/** The one-time "link this car's Bluetooth too?" ask after joining a group; phone-local. */
object LinkAsk {
    private const val GROUP = "wp_link_ask_group"
    private const val ASKED = "wp_link_asked"

    /** Called right after a join; the ask itself waits until the group's cars have arrived. */
    fun arm(ctx: Context, groupId: String) = Prefs.put(ctx, GROUP, groupId, sync = true)

    /** First car of the armed group that is someone else's, unlinked here and never asked about; disarms when none is left. */
    fun next(ctx: Context, cars: List<Car>, meId: String?): Car? {
        val g = Prefs.sp(ctx).getString(GROUP, null) ?: return null
        val c = pick(cars, g, meId, CarLinkStore.carIds(ctx).toSet(), Prefs.arr(ctx, ASKED).let { a -> (0 until a.length()).map(a::getString) }.toSet())
        if (c == null) Prefs.put(ctx, GROUP, null)
        return c
    }

    fun markAsked(ctx: Context, carId: String) = synchronized(SyncQueue) {
        val a = Prefs.arr(ctx, ASKED)
        a.put(carId)
        Prefs.put(ctx, ASKED, a)
    }

    internal fun pick(cars: List<Car>, groupId: String, meId: String?, linked: Set<String>, asked: Set<String>): Car? =
        cars.firstOrNull { groupId in it.groups && !it.isMine(meId) && it.id !in linked && it.id !in asked }
}
