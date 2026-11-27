package emsoft.weather.core.testing

import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Zegar testowy z ręcznie przesuwanym czasem. */
class MutableClock(
    private var current: Instant,
    private val zone: ZoneId = ZoneOffset.UTC,
) : Clock() {
    override fun instant(): Instant = current

    override fun getZone(): ZoneId = zone

    override fun withZone(zone: ZoneId): Clock = MutableClock(current, zone)

    fun set(instant: Instant) {
        current = instant
    }

    fun advanceBy(duration: Duration) {
        current = current.plus(duration)
    }
}
