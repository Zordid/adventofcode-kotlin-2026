import utils.FrameScope
import utils.KPixelGameEngine
import utils.VideoRecorder
import java.awt.Color
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.system.exitProcess

private const val WIDTH = 320
private const val HEIGHT = 200

private const val WAYPOINTS = "roygbv"

/** The program is shown as a mosaic with one tiny tile per instruction. */
private const val COLUMNS = 78
private const val PITCH = 4
private const val MOSAIC_LEFT = (WIDTH - COLUMNS * PITCH) / 2
private const val MOSAIC_TOP = 16

private const val RAIL = 130
private const val SPACING = 18

/** The camera never scrolls faster than this, otherwise the track would just strobe. */
private const val SCROLL_CAP = 24.0

/** Above this speed the waypoints blur into one colorful band. */
private const val BLUR_SPEED = 28.0

private const val SLOW_STEPS = 12
private const val MAX_BATCH = 15

/** How much of the endless epilogue ends up in a recording. */
private const val RECORDED_EPILOGUE_FRAMES = 6 * 50

private fun slotX(slot: Int) = MOSAIC_LEFT + slot % COLUMNS * PITCH
private fun slotY(slot: Int) = MOSAIC_TOP + slot / COLUMNS * PITCH

/** Distance from a waypoint (0..5) to the next waypoint of the given color: 1..6. */
private fun distanceTo(from: Int, color: Char) = (WAYPOINTS.indexOf(color) - from).mod(6).let { if (it == 0) 6 else it }

/** Made-up program with the same shape as the real puzzle input - safe to show on stream. */
private fun fakeProgram(random: Random = Random(2026)): String {
    val counts = mapOf('g' to 300, 'r' to 220, 'o' to 160, 'v' to 140, 'b' to 140, 'y' to 40)
    return counts.flatMap { (color, count) -> List(count) { color } }.shuffled(random).joinToString("")
}

/** The Elves' trick: always take the instruction that moves the robot furthest. */
private fun rearranged(program: String): String {
    val remaining = program.groupingBy { it }.eachCount().toMutableMap()
    var pos = 0
    return buildString {
        while (remaining.isNotEmpty()) {
            val pick = remaining.keys.maxBy { distanceTo(pos, it) }
            append(pick)
            pos = WAYPOINTS.indexOf(pick)
            if (remaining.merge(pick, -1, Int::plus) == 0) remaining.remove(pick)
        }
    }
}

/** One instruction of the program. */
private class Cell(val color: Char, var slot: Int) {
    var x = slotX(slot).toDouble()
    var y = -8.0 - Random.nextInt(40)
    var delay = slot / 10
    var flash = 0.0

    fun move() {
        if (delay > 0) {
            delay--
        } else {
            x += (slotX(slot) - x) * 0.12
            y += (slotY(slot) - y) * 0.12
        }
        flash = (flash - 0.05).coerceAtLeast(0.0)
    }
}

private class Glitter(var x: Double, var y: Double, val dx: Double, var dy: Double, var life: Int, val color: Color)

private class Popup(val x: Int, var y: Double, val text: String, var life: Int = 30)

class Day02Visualization(
    private val program: String = fakeProgram(),
    private val recorder: VideoRecorder? = null,
) : KPixelGameEngine("Fulminating Farmland") {

    private val cells = program.mapIndexed { slot, color -> Cell(color, slot) }
    private var bySlot = cells.toTypedArray()

    private val glitter = mutableListOf<Glitter>()
    private val popups = mutableListOf<Popup>()

    private var part = 1
    private var result1: Int? = null
    private var running = false
    private var cursor = 0
    private var distance = 0
    private var waypoint = 0
    private var robotPos = 0.0
    private var robotExit = 0.0
    private var scroll = 0.0
    private var speed = 0.0
    private var storm = 0.0
    private var tick = 0
    private var epilogueFrames = 0
    private var banner: String? = null

    private val script = frameSequence {
        // the program rains down from the clouds
        banner = "THE ROBOT'S PROGRAM"
        animate(150)

        // Part 1: follow the program, exactly as written
        banner = "PART 1: FOLLOW THE PROGRAM"
        running = true
        runProgram()
        result1 = distance
        celebrate()
        animate(120)

        // Part 2: rearrange the program - farthest first
        part = 2
        banner = "PART 2: FARTHEST FIRST!"
        running = false
        reset()
        lightning()
        rearrangeProgram()
        animate(100)

        running = true
        runProgram()
        celebrate()
        val first = result1!!
        banner = "+${((distance - first) * 100.0 / first).roundToInt()}% FURTHER!"
        repeat(6) {
            lightning()
            animate(30)
        }
        animate(60)

        // the robot rides off into the sunset
        banner = "SEE YOU TOMORROW!"
        var exitSpeed = 0.0
        while (robotExit < WIDTH) {
            exitSpeed += 0.08
            robotExit += exitSpeed
            animate(1)
        }

        // epilogue: the thunder never stops
        while (true) {
            epilogueFrames++
            if (Random.nextInt(150) == 0) lightning()
            animate(1)
        }
    }

    /** Back to the start for the next part. */
    private fun reset() {
        cursor = 0
        distance = 0
        waypoint = 0
        robotPos = 0.0
        scroll = 0.0
        speed = 0.0
        cells.forEach { it.flash = 0.0 }
    }

    /** Executes the program in the current order of the mosaic: first in slow motion, then in a time warp. */
    private suspend fun FrameScope.runProgram() {
        for (slot in 0 until SLOW_STEPS) {
            val color = bySlot[slot].color
            val moved = step(color)
            while (waypoint - robotPos > 0.0) animate(1)
            arrived(moved, color)
            animate(6)
        }

        var batch = 1
        while (cursor < bySlot.size) {
            repeat(batch) { if (cursor < bySlot.size) step(bySlot[cursor].color) }
            if (tick % 8 == 0 && batch < MAX_BATCH) batch++
            animate(1)
        }
        while (waypoint - robotPos > 0.0) animate(1)
        animate(30)
    }

    /** The tiles fly to their new places: all r first, then all the others in reverse order. */
    private suspend fun FrameScope.rearrangeProgram() {
        val queues = cells.groupBy { it.color }.mapValues { (_, cells) -> cells.iterator() }
        val sorted = rearranged(program).mapIndexed { slot, color ->
            queues.getValue(color).next().also {
                it.slot = slot
                it.delay = slot / COLUMNS * 2 + Random.nextInt(6)
            }
        }
        bySlot = sorted.toTypedArray()
        animate(120)
    }

    /** Moves the robot to the next waypoint of the given color. */
    private fun step(color: Char): Int {
        val moved = distanceTo(waypoint % 6, color)
        waypoint += moved
        distance += moved
        bySlot[cursor].flash = 1.0
        cursor++
        return moved
    }

    private fun arrived(moved: Int, color: Char) {
        popups += Popup(centerX, RAIL - 36.0, "+$moved")
        burst(centerX, RAIL, 12, colorOf(color))
    }

    private suspend fun FrameScope.celebrate() {
        repeat(4) {
            burst(Random.nextInt(60, 260), Random.nextInt(150, 175), 25, GOLD)
            animate(15)
        }
    }

    private fun lightning() {
        storm = 1.0
    }

    private fun burst(x: Int, y: Int, amount: Int, color: Color) {
        repeat(amount) {
            glitter += Glitter(
                x.toDouble(), y.toDouble(),
                dx = Random.nextDouble(-1.5, 1.5),
                dy = Random.nextDouble(-2.0, 0.5),
                life = Random.nextInt(10, 35),
                color = color,
            )
        }
    }

    private val centerX get() = WIDTH / 2 + robotExit.roundToInt()

    private suspend fun FrameScope.animate(frames: Int) {
        repeat(frames) {
            tick++

            val before = robotPos
            val remaining = waypoint - robotPos
            robotPos = if (abs(remaining) < 0.03) waypoint.toDouble() else robotPos + remaining * 0.18
            speed = (robotPos - before) * SPACING
            scroll += speed.coerceAtMost(SCROLL_CAP)
            if (abs(speed) <= BLUR_SPEED) alignTrack()

            storm = (storm - 0.04).coerceAtLeast(0.0)
            cells.forEach { it.move() }
            render()
            frame()
        }
    }

    /**
     * The camera lags behind during the time warp. The track repeats every six waypoints, so once things
     * calm down, it only needs to slide to the nearest alignment to put the robot exactly on its waypoint.
     */
    private fun alignTrack() {
        val period = (WAYPOINTS.length * SPACING).toDouble()
        var error = (robotPos * SPACING - scroll) % period
        if (error > period / 2) error -= period
        if (error < -period / 2) error += period
        scroll += if (abs(error) < 0.5) error else error * 0.2
    }

    private fun render() {
        clear(gradientColor(Color.BLACK, STORM, storm))
        drawHeader()
        drawMosaic()
        drawTrack()
        drawRobot()
        drawCounters()
        drawGlitter()
        drawBolt()
        banner?.let { drawString((WIDTH - it.length * 8) / 2, 188, it, Color.WHITE) }
    }

    private fun drawHeader() {
        drawString(4, 4, "FULMINATING FARMLAND", GOLD)
        val label = "PART $part"
        drawString(WIDTH - 4 - label.length * 8, 4, label, Color.LIGHT_GRAY)
        val progress = "INSTRUCTIONS $cursor/${program.length}"
        drawString(MOSAIC_LEFT, MOSAIC_TOP + (program.length / COLUMNS + 1) * PITCH + 3, progress, Color.GRAY)
    }

    private fun drawMosaic() {
        for (cell in cells) {
            val base = colorOf(cell.color)
            val color = if (running && cell.slot < cursor) gradientColor(base, Color.BLACK, 0.75) else base
            fillRect(cell.x.roundToInt(), cell.y.roundToInt(), 3, 3, gradientColor(color, Color.WHITE, cell.flash))
        }
        if (running && cursor < bySlot.size && tick / 6 % 2 == 0) {
            val next = bySlot[cursor]
            drawRect(next.x.roundToInt() - 1, next.y.roundToInt() - 1, 5, 5, Color.WHITE)
        }
    }

    private fun drawTrack() {
        fillRect(0, RAIL + 3, WIDTH, 3, SOIL)
        drawLine(0, RAIL + 2, WIDTH - 1, RAIL + 2, Color.GRAY)

        val blur = abs(speed) > BLUR_SPEED
        val first = Math.floorDiv(scroll.roundToInt() - WIDTH / 2 - SPACING, SPACING)
        val last = Math.floorDiv(scroll.roundToInt() + WIDTH / 2 + SPACING, SPACING)
        for (k in first..last) {
            val x = WIDTH / 2 + k * SPACING - scroll.roundToInt()
            val color = colorOf(WAYPOINTS[k.mod(6)])
            if (blur) {
                fillRect(x - SPACING / 2, RAIL - 3, SPACING, 6, color)
            } else {
                fillCircle(x, RAIL, 5, color)
                drawString(x - 3, RAIL + 8, "${WAYPOINTS[k.mod(6)]}", gradientColor(color, Color.BLACK, 0.4))
            }
        }
    }

    private fun drawRobot() {
        val x = centerX
        val nextColor = bySlot.getOrNull(cursor)?.takeIf { running }?.let { colorOf(it.color) } ?: Color.GRAY

        fillRect(x - 9, RAIL - 18, 18, 9, Color.LIGHT_GRAY) // body
        fillRect(x - 9, RAIL - 15, 18, 2, Color.GRAY) // stripe
        fillRect(x - 5, RAIL - 24, 10, 6, ROBOT_HEAD) // head
        draw(x - 2, RAIL - 22, Color.WHITE)
        draw(x + 2, RAIL - 22, Color.WHITE)
        drawLine(x, RAIL - 25, x, RAIL - 28, Color.GRAY) // antenna
        fillCircle(x, RAIL - 29, 2, if (tick / 8 % 2 == 0) nextColor else gradientColor(nextColor, Color.BLACK, 0.5))

        // two wheels with a single turning spoke
        val (dx, dy) = SPOKES[Math.floorMod(((scroll + robotExit) / 3).toInt(), SPOKES.size)]
        for (offset in listOf(-5, 5)) {
            drawCircle(x + offset, RAIL - 6, 3, Color.GRAY)
            draw(x + offset + dx * 2, RAIL - 6 + dy * 2, Color.WHITE)
        }

        popups.removeAll { it.life <= 0 }
        for (popup in popups) {
            popup.y -= 0.4
            popup.life--
            drawString(popup.x - popup.text.length * 4, popup.y.roundToInt(), popup.text, gradientColor(Color.BLACK, Color.WHITE, popup.life / 30.0))
        }
    }

    private fun drawCounters() {
        val first = result1 ?: distance
        counter(80, "PART 1", first.toString(), if (part == 1) GOLD else Color.LIGHT_GRAY)
        if (part == 2) counter(240, "PART 2", distance.toString(), GOLD)
        else counter(240, "PART 2", "????", SOIL)
    }

    private fun counter(centerX: Int, title: String, value: String, color: Color) {
        drawString(centerX - title.length * 4, 154, title, Color.GRAY)
        drawString(centerX - value.length * 8, 165, value, color, scale = 2)
    }

    private fun drawGlitter() {
        glitter.removeAll { it.life <= 0 }
        for (spark in glitter) {
            spark.x += spark.dx
            spark.y += spark.dy
            spark.dy += 0.12
            spark.life--
            draw(spark.x.roundToInt(), spark.y.roundToInt(), if (spark.life % 4 < 2) spark.color else Color.WHITE)
        }
    }

    private fun drawBolt() {
        if (storm < 0.6) return
        val random = Random(tick / 3)
        var x = random.nextInt(40, WIDTH - 40)
        var y = 0
        while (y < RAIL - 40) {
            val nx = x + random.nextInt(-10, 11)
            val ny = y + random.nextInt(8, 16)
            drawLine(x, y, nx, ny, Color.WHITE)
            x = nx
            y = ny
        }
    }

    private fun colorOf(color: Char) = COLORS.getValue(color)

    override fun onUpdate(elapsedTime: Long, frame: Long) {
        script.use()
        recorder?.let {
            it.write(saveBuffer())
            if (epilogueFrames >= RECORDED_EPILOGUE_FRAMES) stop()
        }
    }

    override fun onStop(elapsedTime: Long, frame: Long) {
        recorder?.let {
            it.close()
            println("Recorded $frame frames to ${it.file.absolutePath}")
            exitProcess(0)
        }
    }

    private companion object {
        val COLORS = mapOf(
            'r' to Color(225, 55, 55),
            'o' to Color(255, 140, 30),
            'y' to Color(250, 220, 60),
            'g' to Color(60, 200, 90),
            'b' to Color(60, 120, 245),
            'v' to Color(170, 85, 225),
        )
        val GOLD = Color(255, 205, 60)
        val SOIL = Color(90, 62, 40)
        val STORM = Color(70, 70, 110)
        val ROBOT_HEAD = Color(120, 140, 170)
        val SPOKES = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
    }
}

fun main() {
    var recorder: VideoRecorder? = null
    // uncomment to render a video file instead of just watching the animation:
//    recorder = VideoRecorder(java.io.File("build/day02-visualization.mp4"), WIDTH, HEIGHT)

    with(Day02Visualization(recorder = recorder)) {
        if (recorder != null) limitFps = 1000 // no waiting - the video has its own frame rate
        construct(WIDTH, HEIGHT, pixelWidth = 4)
        start()
    }
}
