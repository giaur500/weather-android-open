package emsoft.weather.core.designsystem.sky

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Model ławic chmur (tło nieba) — czysta matematyka, bez Androida. */
class CloudDeckTest {
    private val width = 411f
    private val height = 900f

    private fun deck(cover: CloudCover) = CloudDeck(cover, width, height)

    @Test
    fun `overcast is four banks one under another and farther banks drift slower`() {
        val deck = deck(CloudCover.OVERCAST)
        assertEquals(4, deck.banks.size)
        assertEquals(deck.banks, deck.banks.sortedBy { it.baseline })
        assertEquals(deck.banks, deck.banks.sortedBy { it.speed })
        assertTrue(deck.banks.all { it.speed in 2.0..7.0 }, "powoli")
    }

    @Test
    fun `banks slide horizontally to the right and loop without a seam`() {
        val deck = deck(CloudCover.OVERCAST)
        assertTrue(deck.tileWidth >= 2 * width)
        deck.banks.forEach { bank ->
            assertEquals(bank.speed.toFloat(), deck.offsetAt(bank, 11.0) - deck.offsetAt(bank, 10.0), 1e-3f)
            assertEquals(deck.offsetAt(bank, 3.0), deck.offsetAt(bank, 3.0 + deck.tileWidth / bank.speed), 1e-2f)
            assertTrue(deck.offsetAt(bank, 1_000.0) in 0f..deck.tileWidth)
        }
    }

    @Test
    fun `clouds are big soft puffs, not small cloudlets`() {
        deck(CloudCover.OVERCAST).banks.forEach { bank ->
            bank.puffs.forEach { puff ->
                assertTrue(puff.rx >= CloudDeck.PUFF_RADIUS.start * width - 1e-3f, "kłąb ${puff.rx} dp")
            }
            assertTrue(bank.blur >= 10f, "miękki brzeg: ${bank.blur} dp")
            assertTrue(bank.depth > 100f, "ławica zanika w dół na ${bank.depth} dp")
        }
    }

    @Test
    fun `overcast covers the whole width of the sky and partly leaves clear gaps`() {
        fun covered(bank: CloudDeck.Bank, x: Float) = bank.puffs.any { x in (it.dx - it.rx)..(it.dx + it.rx) }
        val step = 5f
        deck(CloudCover.OVERCAST).banks.forEach { bank ->
            // ciągła ławica — także na łączeniu pasa (kłęby z drugiego końca)
            val tile = deck(CloudCover.OVERCAST).tileWidth
            val gaps = generateSequence(0f) { it + step }.takeWhile { it < tile }.count { x ->
                !covered(bank, x) && !covered(bank, x + tile) && !covered(bank, x - tile)
            }
            assertEquals(0, gaps, "dziury w ciągłej ławicy")
        }
        deck(CloudCover.PARTLY).banks.forEach { bank ->
            val tile = deck(CloudCover.PARTLY).tileWidth
            val clear = generateSequence(0f) { it + step }.takeWhile { it < tile }.count { !covered(bank, it) }
            assertTrue(clear * step > 0.2f * tile, "prześwity: ${clear * step} dp z $tile")
        }
    }

    @Test
    fun `the same seed gives the same sky`() {
        val a = deck(CloudCover.OVERCAST).banks.map { bank -> bank.puffs.map { it.dx to it.rx } }
        val b = deck(CloudCover.OVERCAST).banks.map { bank -> bank.puffs.map { it.dx to it.rx } }
        assertEquals(a, b)
    }

    @Test
    fun `cloud boundary always stays below the title bar`() {
        // telefon, telefon z wysokim paskiem stanu, niski ekran w poziomie, tablet
        listOf(
            Triple(411f, 900f, 88f), Triple(411f, 900f, 130f), Triple(800f, 380f, 64f), Triple(900f, 1200f, 88f),
        ).forEach { (width, height, clearTop) ->
            CloudCover.entries.forEach { cover ->
                val deck = CloudDeck(cover, width, height, clearTop)
                deck.banks.forEach { bank ->
                    val edge = bank.top - BLUR_REACH * bank.blur
                    assertTrue(edge >= clearTop + CloudDeck.EDGE_GAP - 1e-3f, "$cover $width×$height: granica $edge, pasek $clearTop")
                }
                // najwyższa ławica zaczyna się tuż pod paskiem, nie gdzieś niżej
                val first = deck.banks.first()
                assertEquals(clearTop + CloudDeck.EDGE_GAP, first.top - BLUR_REACH * first.blur, 1e-3f)
            }
        }
    }
}
