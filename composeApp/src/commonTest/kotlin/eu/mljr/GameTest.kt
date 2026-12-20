package eu.mljr

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals

class GameTest {
    // Straightforward reference: count the 8 neighbours, cells outside the board are dead.
    private fun referenceStep(b: Array<BooleanArray>, rule: Int): Array<BooleanArray> {
        val survive = when (rule) {
            0 -> setOf(2, 3)
            1 -> setOf(3)
            2 -> setOf(1, 3)
            else -> setOf(3, 4)
        }
        val w = b.size
        val h = b[0].size
        return Array(w) { x ->
            BooleanArray(h) { y ->
                var n = 0
                for (dx in -1..1) for (dy in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val nx = x + dx
                    val ny = y + dy
                    if (nx in 0 until w && ny in 0 until h && b[nx][ny]) n++
                }
                if (b[x][y]) n in survive else n == 3
            }
        }
    }

    private fun snapshot(g: Game) = Array(g.width) { x -> BooleanArray(g.height) { y -> g.isAlive(x, y) } }

    @Test
    fun matchesReferenceForEveryRule() {
        for (rule in 0..3) {
            val rnd = Random(42 + rule)
            val g = Game(37, 23, rule)
            val live = buildList { for (x in 0 until 37) for (y in 0 until 23) if (rnd.nextFloat() < 0.35f) add(x to y) }
            g.initialize(live)
            var ref = snapshot(g)
            repeat(30) { gen ->
                g.advance()
                ref = referenceStep(ref, rule)
                assertEquals(ref.map { it.toList() }, snapshot(g).map { it.toList() }, "rule $rule generation ${gen + 1}")
            }
        }
    }

    @Test
    fun blinkerOscillates() {
        val g = Game(5, 5, listOf(1 to 2, 2 to 2, 3 to 2))
        g.advance()
        assertEquals("2,1\n2,2\n2,3\n", g.toString())
        g.advance()
        assertEquals("1,2\n2,2\n3,2\n", g.toString())
    }

    @Test
    fun cornersAndEdgesCountOutsideAsDead() {
        // block in the corner is stable
        val g = Game(4, 4, listOf(0 to 0, 0 to 1, 1 to 0, 1 to 1))
        g.advance(5)
        assertEquals("0,0\n0,1\n1,0\n1,1\n", g.toString())
    }

    @Test
    fun setClampsOntoTheBoardAndGetTreatsOutsideAsDead() {
        val g = Game(3, 3)
        g.set(-5 to 10, CellState.ALIVE)
        assertEquals(CellState.ALIVE, g get (0 to 2))
        assertEquals(CellState.DEAD, g get (-1 to 2))
    }
}
