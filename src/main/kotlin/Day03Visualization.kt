import de.zordid.kpge.FrameScope
import de.zordid.kpge.stage.VideoRecorder
import de.zordid.kpge.stage.Visualization
import de.zordid.kpge.stage.visualize
import java.awt.Color
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val WIDTH = 320
private const val HEIGHT = 200

private const val COLUMNS = 96
private const val ROWS = 56
private const val CELL = 3
private const val MAP_LEFT = (WIDTH - COLUMNS * CELL) / 2
private const val MAP_TOP = 14

private const val FOG_BLOCK = 4
private const val OUTLINE_LIFE = 50
private const val SLOW_SQUARES = 4
private const val MAX_BATCH = 4

/** A square is defined by one corner and the vector to the next corner - the other two follow by turning right. */
private class Square(val x: Int, val y: Int, val dx: Int, val dy: Int) {
    val rotated get() = dy > 0

    val corners
        get() = listOf(
            x to y,
            x + dx to y + dy,
            x + dx - dy to y + dy + dx,
            x - dy to y + dx,
        )
}

private class Outline(val square: Square, var life: Int = OUTLINE_LIFE)

private class Tracer(val square: Square) {
    var progress = 0.0
}

private class Note(val x: Int, var y: Double, val text: String, var life: Int = 30)

private class Drop(var x: Double, var y: Double, val speed: Double)

/**
 * Made-up forest - safe to show on stream. Random trees, plus a few "artificial" patches:
 * lattices of evenly spaced trees, some of them planted at an angle.
 */
private fun fakeForest(random: Random = Random(2026)): Array<BooleanArray> {
    val forest = Array(ROWS) { BooleanArray(COLUMNS) }
    repeat(COLUMNS * ROWS * 45 / 1000) { forest[random.nextInt(ROWS)][random.nextInt(COLUMNS)] = true }

    fun plant(x0: Int, y0: Int, nx: Int, ny: Int, vx: Int, vy: Int) {
        for (i in 0 until nx) for (j in 0 until ny) {
            val x = x0 + i * vx - j * vy
            val y = y0 + i * vy + j * vx
            if (x in 0 until COLUMNS && y in 0 until ROWS) forest[y][x] = true
        }
    }

    plant(5, 4, 6, 5, 4, 0)
    plant(66, 6, 5, 5, 3, 0)
    plant(8, 34, 5, 4, 5, 0)

    plant(40, 6, 4, 4, 3, 1)
    plant(70, 30, 4, 4, 4, 2)
    plant(44, 38, 5, 3, 2, 1)
    return forest
}

/** Finds every square exactly once: by its corner and the (right/down-pointing) vector of its first edge. */
private fun findSquares(forest: Array<BooleanArray>): List<Square> {
    fun tree(x: Int, y: Int) = y in 0 until ROWS && x in 0 until COLUMNS && forest[y][x]

    val squares = mutableListOf<Square>()
    for (y in 0 until ROWS) for (x in 0 until COLUMNS) {
        if (!forest[y][x]) continue
        for (dx in 1 until COLUMNS) for (dy in 0 until ROWS) {
            val square = Square(x, y, dx, dy)
            if (square.corners.all { (cx, cy) -> tree(cx, cy) }) squares += square
        }
    }
    return squares
}

private fun screen(corner: Pair<Int, Int>) = (MAP_LEFT + corner.first * CELL + 1) to (MAP_TOP + corner.second * CELL + 1)

class Day03Visualization(
    private val forest: Array<BooleanArray> = fakeForest(),
    recorder: VideoRecorder? = null,
) : Visualization("Foggy Forest", recorder) {

    private val trees = forest.flatMapIndexed { y, row -> row.indices.filter { row[it] }.map { x -> x to y } }
    private val allSquares = findSquares(forest)
    private val alignedSquares = allSquares.filter { !it.rotated }

    private val hits = Array(ROWS) { IntArray(COLUMNS) }
    private val flash = Array(ROWS) { DoubleArray(COLUMNS) }

    private val outlines = mutableListOf<Outline>()
    private val notes = mutableListOf<Note>()
    private val drops = List(70) {
        Drop(random.nextDouble(WIDTH.toDouble()), random.nextDouble(HEIGHT.toDouble()), random.nextDouble(2.0, 4.0))
    }

    private var part = 1
    private var count = 0
    private var result1: Int? = null
    private var banner: String? = null
    private var revealed = 0
    private var scanY: Int? = null
    private var focus: Pair<Int, Int>? = null
    private var tracer: Tracer? = null
    private var caption: Pair<Pair<Int, Int>, String>? = null
    private var fog = 0.35
    private var boost = 0.0

    override suspend fun FrameScope.story() {
        chapter("The foggy forest")
        scene("Growing")
        // the forest grows out of the mist, row by row
        banner = "THE FOGGY FOREST"
        while (revealed < ROWS) {
            revealed++
            trees.filter { it.second == revealed - 1 }.forEach { (x, y) -> flash[y][x] = 1.0 }
            animate(2)
        }
        animate(60)

        chapter("Part 1: aligned squares")
        // Part 1: only squares that are aligned with the grid
        banner = "PART 1: ALIGNED SQUARES"
        scan(alignedSquares) { true }
        scene("Result")
        result1 = count
        celebrate()
        animate(90)

        chapter("Part 2: rotated squares")
        scene("The mist thickens")
        // Part 2: the Elves allow rotated squares as well
        part = 2
        banner = "PART 2: ROTATED SQUARES TOO!"
        reset()
        boost = 1.0
        animate(100)
        scan(allSquares) { it.rotated }
        scene("Result")
        celebrate()
        banner = "${String.format(Locale.ROOT, "%.1f", count / result1!!.toDouble())}X AS MANY SQUARES!"
        animate(150)

        chapter("See you tomorrow")
        scene("The mist swallows all")
        // the mist rolls in and swallows everything
        banner = "SEE YOU TOMORROW!"
        while (fog < 2.4) {
            fog += 0.006
            animate(1)
        }

        scene("Rain")
        // epilogue: the rain never stops
        epilogue()
    }

    private fun reset() {
        count = 0
        hits.forEach { it.fill(0) }
        flash.forEach { it.fill(0.0) }
        outlines.clear()
    }

    /** The first few squares in slow motion, then a scan line sweeping over the forest in a time warp. */
    private suspend fun FrameScope.scan(squares: List<Square>, isSlow: (Square) -> Boolean) {
        var slowShown = 0
        var pending = 0
        var warpFrames = 0
        for (square in squares) {
            if (slowShown < SLOW_SQUARES && isSlow(square)) {
                slowShown++
                scene("Square $slowShown up close")
                slowReveal(square)
                continue
            }
            if (slowShown == SLOW_SQUARES) scene("Time warp")
            scanY = square.y
            reveal(square)
            if (++pending >= (1 + warpFrames / 40).coerceAtMost(MAX_BATCH)) {
                pending = 0
                warpFrames++
                animate(1)
            }
        }
        animate(40)
        scanY = null
    }

    private suspend fun FrameScope.slowReveal(square: Square) {
        val start = square.x to square.y
        scanY = square.y
        focus = start
        caption = start to "v=(${square.dx},${square.dy})"
        animate(20)

        val trace = Tracer(square)
        tracer = trace
        repeat(40) {
            trace.progress = (it + 1) / 10.0
            animate(1)
        }
        tracer = null
        focus = null
        caption = null

        reveal(square)
        val (cx, cy) = screen(square.corners.reduce { a, b -> (a.first + b.first) / 2 to (a.second + b.second) / 2 })
        notes += Note(cx, cy - 4.0, "+1")
        square.corners.forEach { (x, y) ->
            val (sx, sy) = screen(x to y)
            burst(sx, sy, 8, if (square.rotated) CYAN else GOLD)
        }
        animate(25)
    }

    private fun reveal(square: Square) {
        count++
        outlines += Outline(square)
        square.corners.forEach { (x, y) ->
            hits[y][x]++
            flash[y][x] = 1.0
        }
    }

    private suspend fun FrameScope.celebrate() {
        repeat(4) {
            burst(random.nextInt(40, 280), random.nextInt(150, 180), 25, GOLD)
            animate(15)
        }
    }

    override fun update() {
        boost = (boost - 0.012).coerceAtLeast(0.0)
        flash.forEach { row -> for (x in row.indices) if (row[x] > 0) row[x] = (row[x] - 0.05).coerceAtLeast(0.0) }
        outlines.forEach { it.life-- }
        outlines.removeAll { it.life <= 0 }
        for (drop in drops) {
            drop.y += drop.speed
            drop.x -= drop.speed / 4
            if (drop.y > HEIGHT) {
                drop.y = -4.0
                drop.x = random.nextDouble(WIDTH + 20.0)
            }
        }
    }

    override fun render() {
        clear(BACKGROUND)
        drawTrees()
        drawOutlines()
        drawTracer()
        drawScan()
        drawFog()
        drawRain()
        drawSparks()
        drawTexts()
    }

    private fun drawTrees() {
        for ((x, y) in trees) {
            if (y >= revealed) continue
            val base = gradientColor(TREE, GOLD, (hits[y][x] / 3.0).coerceAtMost(1.0))
            val color = gradientColor(base, Color.WHITE, flash[y][x])
            val sx = MAP_LEFT + x * CELL
            val sy = MAP_TOP + y * CELL
            draw(sx + 1, sy, color)
            draw(sx, sy + 1, color)
            draw(sx + 1, sy + 1, color)
            draw(sx + 2, sy + 1, color)
            draw(sx + 1, sy + 2, TRUNK)
        }
    }

    private fun drawOutlines() {
        for (outline in outlines) {
            val base = if (outline.square.rotated) CYAN else GOLD
            val color = gradientColor(BACKGROUND, base, outline.life / OUTLINE_LIFE.toDouble())
            val points = outline.square.corners.map { screen(it) }
            for (i in points.indices) {
                val (x1, y1) = points[i]
                val (x2, y2) = points[(i + 1) % 4]
                drawLine(x1, y1, x2, y2, color)
            }
        }
    }

    private fun drawTracer() {
        focus?.let { (x, y) ->
            val (sx, sy) = screen(x to y)
            drawCircle(sx, sy, 5 + tick / 4 % 3, Color.WHITE)
        }
        tracer?.let { trace ->
            val points = trace.square.corners.map { screen(it) }
            for (i in 0 until 4) {
                val part = (trace.progress - i).coerceIn(0.0, 1.0)
                if (part <= 0.0) break
                val (x1, y1) = points[i]
                val (x2, y2) = points[(i + 1) % 4]
                drawLine(x1, y1, x1 + ((x2 - x1) * part).roundToInt(), y1 + ((y2 - y1) * part).roundToInt(), Color.WHITE)
                if (part >= 1.0) fillRect(x2 - 1, y2 - 1, 3, 3, Color.WHITE)
            }
        }
    }

    private fun drawScan() {
        val y = scanY ?: return
        val sy = MAP_TOP + y * CELL + 1
        drawLine(MAP_LEFT - 4, sy, MAP_LEFT + COLUMNS * CELL + 3, sy, SCAN)
    }

    /** Drifting mist, made of soft blocks. Everything it covers fades, but only the texts stay above it. */
    private fun drawFog() {
        val density = fog + boost
        pixelMode = PixelMode.ALPHA
        val t = tick.toDouble()
        for (bx in 0 until COLUMNS * CELL / FOG_BLOCK + 2) {
            for (by in 0 until (HEIGHT - MAP_TOP) / FOG_BLOCK) {
                val v = sin(bx * 0.21 + t * 0.013) + sin(by * 0.33 - t * 0.009 + bx * 0.07) + sin((bx + by) * 0.13 + t * 0.006)
                val n = (v + 3) / 6
                val alpha = ((n * n * 110 + 10) * density).toInt().coerceIn(0, 235)
                fillRect(MAP_LEFT - 4 + bx * FOG_BLOCK, MAP_TOP + by * FOG_BLOCK, FOG_BLOCK, FOG_BLOCK, Color(215, 225, 235, alpha))
            }
        }
        pixelMode = PixelMode.NORMAL
    }

    private fun drawRain() {
        for (drop in drops) {
            val x = drop.x.roundToInt()
            val y = drop.y.roundToInt()
            draw(x, y, RAIN)
            draw(x, y + 1, RAIN)
        }
    }

    private fun drawTexts() {
        banner?.let { drawString(4, 4, it, Color.WHITE) }
        val trees = "TREES ${trees.size}"
        drawString(WIDTH - 4 - trees.length * 8, 4, trees, Color.GRAY)

        caption?.let { (corner, text) ->
            val (x, y) = screen(corner)
            drawString((x + 6).coerceAtMost(WIDTH - text.length * 8), (y - 12).coerceAtLeast(MAP_TOP), text, Color.WHITE)
        }

        notes.removeAll { it.life <= 0 }
        for (note in notes) {
            note.y -= 0.4
            note.life--
            drawString(note.x - note.text.length * 4, note.y.roundToInt(), note.text, gradientColor(Color.BLACK, Color.WHITE, note.life / 30.0))
        }

        counter(8, "PART 1", (result1 ?: count).toString(), if (part == 1) GOLD else Color.LIGHT_GRAY)
        if (part == 2) counter(168, "PART 2", count.toString(), GOLD)
        else counter(168, "PART 2", "???", SOIL)
    }

    private fun counter(x: Int, title: String, value: String, color: Color) {
        drawString(x, 190, title, Color.GRAY)
        drawString(x + 56, 184, value, color, scale = 2)
    }

    private companion object {
        val BACKGROUND = Color(10, 14, 22)
        val TREE = Color(40, 130, 60)
        val TRUNK = Color(110, 70, 40)
        val GOLD = Color(255, 205, 60)
        val CYAN = Color(80, 220, 255)
        val SOIL = Color(90, 62, 40)
        val SCAN = Color(90, 110, 130)
        val RAIN = Color(100, 130, 170)
    }
}

fun main(args: Array<String>) = visualize(args, "day03-visualization") { recorder, _ ->
    Day03Visualization(recorder = recorder)
}
