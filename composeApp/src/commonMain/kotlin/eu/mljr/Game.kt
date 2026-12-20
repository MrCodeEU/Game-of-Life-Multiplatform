package eu.mljr

import GameTimer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import kotlin.concurrent.Volatile
import kotlin.math.*
import kotlin.random.Random

/*
    This is the main logic of the game. The board is a flat BooleanArray (index = x * height + y)
    and a step writes the next generation into a second array, then swaps the two. Cells outside
    the board count as dead. Nothing is allocated per step, and only one Compose state value
    (generation) changes per step, so the UI redraws once per generation instead of tracking
    250,000 separate cell states.
 */
enum class GameState {
    PAUSED, RUNNING;
}

enum class CellState {
    ALIVE, DEAD;

    operator fun not() = if (this == DEAD) ALIVE else DEAD
}

operator fun Pair<Int, Int>.plus(o: Pair<Int, Int>): Pair<Int, Int> = Pair(first + o.first, second + o.second)

data class Game(val width: Int, val height: Int, var rule: Int = 0) {
    @Volatile
    private var cells = BooleanArray(width * height)
    private var next = BooleanArray(width * height)

    // Bumped on every change to the board; the board canvas reads it so it redraws.
    var generation by mutableIntStateOf(0)
        private set

    private var speed = 300f
    private var timer = GameTimer(onTick = {
        step()
    }, interval = max(10, speed.toLong()))

    //Constructor for initialization
    constructor(width: Int, height: Int, liveCells: List<Pair<Int, Int>>) : this(width, height) {
        initialize(liveCells)
    }

    // Survival neighbour counts per rule, as a bit mask (bit n set = survives with n neighbours).
    private fun survives(rule: Int): Int = when (rule) {
        0 -> (1 shl 2) or (1 shl 3) // Conway (23/3)
        1 -> (1 shl 3)              // 3/3
        2 -> (1 shl 1) or (1 shl 3) // 13/3
        3 -> (1 shl 3) or (1 shl 4) // 34/3
        else -> throw IndexOutOfBoundsException("There exists no rule with index $rule")
    }

    // calculate next board content
    private fun step() {
        val cur = cells
        val out = next
        val survive = survives(rule)
        val h = height
        for (x in 0 until width) {
            val col = x * h
            val left = col - h
            val right = col + h
            val hasLeft = x > 0
            val hasRight = x < width - 1
            for (y in 0 until h) {
                val hasUp = y > 0
                val hasDown = y < h - 1
                var n = 0
                if (hasLeft) {
                    if (hasUp && cur[left + y - 1]) n++
                    if (cur[left + y]) n++
                    if (hasDown && cur[left + y + 1]) n++
                }
                if (hasUp && cur[col + y - 1]) n++
                if (hasDown && cur[col + y + 1]) n++
                if (hasRight) {
                    if (hasUp && cur[right + y - 1]) n++
                    if (cur[right + y]) n++
                    if (hasDown && cur[right + y + 1]) n++
                }
                // every rule: a dead cell with exactly three live neighbours is born
                out[col + y] = if (cur[col + y]) (survive shr n) and 1 == 1 else n == 3
            }
        }
        next = cur
        cells = out
        generation++
    }

    // Runs n generations synchronously (tests and benchmarks).
    fun advance(n: Int = 1) = repeat(n) { step() }

    fun startGame() {
        timer.stop()
        timer = GameTimer(onTick = {
            step()
        }, interval = max(10, speed.toLong()))
        timer.start()
    }

    fun stopGame() {
        timer.stop()
    }

    fun changeSpeed(f: Float, gameState: GameState) {
        speed = f
        if (gameState == GameState.RUNNING) {
            stopGame()
            startGame()
        }
    }

    // Fast path for drawing: no Pair, no clamping. Outside the board is dead.
    fun isAlive(x: Int, y: Int): Boolean =
        x in 0 until width && y in 0 until height && cells[x * height + y]

    infix fun get(i: Pair<Int, Int>): CellState =
        if (isAlive(i.first, i.second)) CellState.ALIVE else CellState.DEAD

    // Coordinates outside the board are clamped onto its edge (as before).
    fun set(i: Pair<Int, Int>, state: CellState) {
        val x = i.first.coerceIn(0, width - 1)
        val y = i.second.coerceIn(0, height - 1)
        cells[x * height + y] = state == CellState.ALIVE
        generation++
    }

    fun resetGame() {
        stopGame()
        cells.fill(false)
        generation++
    }

    fun random(gameState: GameState, offset: Pair<Int, Int> = Pair(250, 250)) {
        stopGame()
        val x = min(width, 200)
        val y = min(height, 200)
        val c = cells
        for (w in max(0, offset.first - x / 2 - 1)..min(width - 1, offset.first + x / 2 - 1)) {
            for (h in max(0, offset.second - y / 2 - 1)..min(height - 1, offset.second + y / 2 - 1)) {
                c[w * height + h] = Random.nextFloat() < 0.33
            }
        }
        generation++
        if (gameState == GameState.RUNNING) startGame()
    }

    private fun place(offset: Pair<Int, Int>, gameState: GameState, pattern: List<Pair<Int, Int>>) {
        stopGame()
        pattern.forEach { set(offset + it, CellState.ALIVE) }
        if (gameState == GameState.RUNNING) startGame()
    }

    fun addGliderGun(offset: Pair<Int, Int> = Pair(width / 2, height / 2), gameState: GameState) =
        place(offset, gameState, GLIDER_GUN)

    fun addGlider(offset: Pair<Int, Int> = Pair(width / 2, height / 2), gameState: GameState) =
        place(offset, gameState, GLIDER)

    fun addPentomino(offset: Pair<Int, Int> = Pair(width / 2, height / 2), gameState: GameState) =
        place(offset, gameState, PENTOMINO)

    fun initialize(liveCells: List<Pair<Int, Int>>) {
        liveCells.forEach { set(it, CellState.ALIVE) }
    }

    override fun toString(): String {
        val sb = StringBuilder()
        for (w in 0 until width) {
            for (h in 0 until height) {
                if (cells[w * height + h]) sb.appendLine("$w,$h")
            }
        }
        return sb.toString()
    }

    private companion object {
        val GLIDER_GUN = listOf(
            2 to 8, 2 to 9, 3 to 9, 3 to 8, 12 to 8, 12 to 9, 12 to 10, 13 to 11, 14 to 12,
            15 to 12, 17 to 11, 18 to 10, 18 to 9, 18 to 8, 19 to 9, 16 to 9, 17 to 7, 15 to 6,
            14 to 6, 13 to 7, 22 to 8, 22 to 7, 22 to 6, 23 to 6, 23 to 7, 23 to 8, 24 to 9,
            24 to 5, 26 to 5, 26 to 4, 26 to 9, 26 to 10, 36 to 6, 36 to 7, 37 to 7, 37 to 6,
        )
        val GLIDER = listOf(3 to 2, 4 to 3, 4 to 4, 3 to 4, 2 to 4)
        val PENTOMINO = listOf(38 to 24, 39 to 25, 39 to 24, 39 to 23, 40 to 23)
    }
}
