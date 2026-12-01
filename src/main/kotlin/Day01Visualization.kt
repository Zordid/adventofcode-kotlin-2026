import utils.FrameScope
import utils.KPixelGameEngine
import utils.VideoRecorder
import utils.product
import java.awt.Color
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.system.exitProcess

private const val WIDTH = 320
private const val HEIGHT = 200

private const val COLUMNS = 7
private const val COLUMN_WIDTH = 44
private const val LEFT = 8
private const val FLOOR = 182
private const val BELT = 24

private const val CRATES_PER_ROW = 10
private const val CRATE_PITCH = 4

private const val SLOW_IDS = 20
private const val MAX_BATCH = 15

private const val BENCH_CRATE_WIDTH = 28
private const val BENCH_CRATE_HEIGHT = 12
private const val FRAMES_PER_DIGIT = 18

/** How much of the endless epilogue ends up in a recording. */
private const val RECORDED_EPILOGUE_FRAMES = 8 * 50

private const val RAIL = 113
private const val WAGONS = 6
private const val WAGON_PITCH = 32
private const val LOCO_WIDTH = 34
private const val TRAIN_LENGTH = WAGONS * WAGON_PITCH + LOCO_WIDTH
private const val TRAIN_STOP = (WIDTH - TRAIN_LENGTH) / 2

/** Made-up IDs with the same shape as the real puzzle input - safe to show on stream. */
private fun fakeIds(random: Random = Random(2026)): List<Int> {
    val idsPerCount = mapOf(1 to 2, 2 to 1, 3 to 170, 4 to 163, 5 to 161, 6 to 2, 7 to 1)
    val counts = idsPerCount.flatMap { (count, ids) -> List(ids) { count } }
    val ids = (100..999).shuffled(random).take(counts.size)
    val idsWithCount = ids.zip(counts)
    val stream = idsWithCount.flatMap { (id, count) -> List(count) { id } }.shuffled(random).toMutableList()

    // stage the intro: one ID climbs all the way to column 5, another one to column 3
    val hero = idsWithCount.first { it.second == 5 }.first
    val sidekick = idsWithCount.first { it.second == 3 }.first
    val cues = mapOf(
        2 to hero, 5 to hero, 8 to hero, 12 to hero, 17 to hero,
        6 to sidekick, 10 to sidekick, 15 to sidekick,
    )
    stream.removeAll(cues.values.toSet())
    cues.toSortedMap().forEach { (position, id) -> stream.add(position, id) }
    return stream
}

private class Crate(val id: Int) {
    var count = 0
    var slot = 0
    var x = WIDTH / 2.0
    var y = BELT - 3.0
    var width = 3.0
    var height = 3.0
    var flash = 0.0

    /** Position on the workbench - only set for the copies flying up there. */
    var bench: Pair<Int, Int>? = null

    private val targetX
        get() = bench?.first?.toDouble()
            ?: (LEFT + (count - 1) * COLUMN_WIDTH + slot % CRATES_PER_ROW * CRATE_PITCH).toDouble()
    private val targetY
        get() = bench?.second?.toDouble()
            ?: (FLOOR - CRATE_PITCH * (slot / CRATES_PER_ROW + 1)).toDouble()

    fun move() {
        x += (targetX - x) * 0.25
        y += (targetY - y) * 0.25
        if (bench != null) {
            width += (BENCH_CRATE_WIDTH - width) * 0.2
            height += (BENCH_CRATE_HEIGHT - height) * 0.2
        }
        flash = (flash - 0.08).coerceAtLeast(0.0)
    }
}

private class Mote(var x: Double, var y: Double, val speed: Double)

private class Spark(var x: Double, var y: Double, val dx: Double, var dy: Double, var life: Int)

/** One line on the workbench: three crates and their slot machine. */
private class Equation(val title: String, val top: Int, val crates: List<Crate>) {
    val result = crates.map { it.id }.product().toString()
    var spinning = false
    var locked = 0
}

private class Puff(val x: Double, var y: Double, var life: Int = 30)

/** The Christmas train: six wagons pulled to the right by a locomotive. */
private class Train {
    var x = -TRAIN_LENGTH.toDouble()
    val cargo = mutableListOf<Crate>()

    val left get() = x.roundToInt()

    /** Where the cargo of a wagon belongs - wagon 0 is the last one. */
    fun seat(wagon: Int) = (left + wagon * WAGON_PITCH + 1) to (RAIL - 19)

    /** Moves the train, taking the cargo along. */
    fun driveTo(newX: Double) {
        x = newX
        cargo.forEachIndexed { index, crate ->
            // the first cargo sits right behind the locomotive
            val seat = seat(WAGONS - 1 - index)
            crate.bench = seat
            crate.x = seat.first.toDouble()
            crate.y = seat.second.toDouble()
        }
    }
}

/** A copy that takes off from the original's position, which stays on its shelf. */
private fun Crate.copyForBench(target: Pair<Int, Int>) = Crate(id).also {
    it.count = count
    it.x = x
    it.y = y
    it.flash = 1.0
    it.bench = target
}

class Day01Visualization(
    private val ids: List<Int> = fakeIds(),
    private val recorder: VideoRecorder? = null,
) : KPixelGameEngine("Dusty Shed") {

    private val crates = LinkedHashMap<Int, Crate>()
    private val columns = Array(COLUMNS + 1) { arrayOfNulls<Crate>(ids.size) }
    private val motes = List(60) {
        Mote(Random.nextDouble(WIDTH.toDouble()), Random.nextDouble(HEIGHT.toDouble()), Random.nextDouble(0.05, 0.25))
    }

    private val equations = mutableListOf<Equation>()
    private val benched = mutableListOf<Crate>()
    private val sparks = mutableListOf<Spark>()

    private val puffs = mutableListOf<Puff>()

    private var train: Train? = null
    private var banner: String? = null
    private var read = 0
    private var focus: Crate? = null
    private var loners = emptyList<Crate>()
    private var dim = 0.0
    private var tick = 0
    private var epilogueFrames = 0

    private val script = frameSequence {
        // Act 1: slow motion
        for (id in ids.take(SLOW_IDS)) {
            focus = count(id)
            animate(22)
        }
        focus = null

        // Act 2: time warp
        var next = SLOW_IDS
        var batch = 1
        while (next < ids.size) {
            ids.subList(next, (next + batch).coerceAtMost(ids.size)).forEach(::count)
            next += batch
            if (tick % 8 == 0 && batch < MAX_BATCH) batch++
            animate(1)
        }
        compact()
        animate(80)

        // Act 3: the reveal
        val byCount = crates.values.sortedBy { it.count }
        loners = byCount.take(3) + byCount.takeLast(3)
        repeat(60) {
            dim = (it + 1) / 60.0
            animate(1)
        }
        animate(150)

        // Act 4: the workbench
        solveOnBench("1: MOST COMMON", top = 30, loners.takeLast(3))
        animate(40)
        solveOnBench("2: LEAST COMMON", top = 66, loners.take(3))

        repeat(8) {
            equations.forEach { burst(Random.nextInt(160, 290), it.top + 18, 25) }
            animate(20)
        }

        // Act 5: the Christmas train
        christmasTrain()

        // epilogue: the dust never settles
        while (true) {
            epilogueFrames++
            animate(1)
        }
    }

    private suspend fun FrameScope.solveOnBench(title: String, top: Int, chosen: List<Crate>) {
        val equation = Equation(title, top, chosen)
        equations += equation
        chosen.forEachIndexed { index, crate ->
            benched += crate.copyForBench(target = (10 + index * 44) to (top + 11))
            animate(25)
        }
        equation.spinning = true
        animate(40)
        repeat(equation.result.length) {
            equation.locked++
            burst(156 + it * 16, top + 18, 8)
            animate(FRAMES_PER_DIGIT)
        }
    }

    private suspend fun FrameScope.christmasTrain() {
        val train = Train()
        this@Day01Visualization.train = train
        banner = "THE CHRISTMAS TRAIN"

        // arrive and brake gently
        while (train.x < TRAIN_STOP) {
            val step = ((TRAIN_STOP - train.x) * 0.05).coerceAtLeast(0.5)
            train.driveTo((train.x + step).coerceAtMost(TRAIN_STOP.toDouble()))
            animate(1)
        }
        animate(30)

        // load the six types, filling the wagons from the front
        banner = "LOADING SIX TYPES"
        (loners.takeLast(3) + loners.take(3)).forEachIndexed { index, type ->
            val loaded = type.copyForBench(target = train.seat(WAGONS - 1 - index))
            train.cargo += loaded
            benched += loaded
            animate(30)
        }
        animate(40)

        banner = "ALL ABOARD!"
        burst(WIDTH / 2, 20, 60)
        animate(60)

        // depart, getting faster and faster
        var speed = 0.0
        while (train.x < WIDTH) {
            speed += 0.08
            train.driveTo(train.x + speed)
            animate(1)
        }

        benched.removeAll(train.cargo.toSet())
        this@Day01Visualization.train = null
        banner = "SEE YOU TOMORROW!"
    }

    private fun burst(x: Int, y: Int, amount: Int) {
        repeat(amount) {
            sparks += Spark(
                x.toDouble(), y.toDouble(),
                dx = Random.nextDouble(-1.5, 1.5),
                dy = Random.nextDouble(-2.0, 0.5),
                life = Random.nextInt(10, 35),
            )
        }
    }

    /** Reads one ID: its crate hops one column to the right. */
    private fun count(id: Int): Crate {
        val crate = crates.getOrPut(id) { Crate(id) }
        if (crate.count > 0) columns[crate.count][crate.slot] = null
        crate.count++
        val column = columns[crate.count]
        crate.slot = column.indexOfFirst { it == null }
        column[crate.slot] = crate
        crate.flash = 1.0
        read++
        return crate
    }

    /** Closes all gaps in the towers. */
    private fun compact() {
        for (column in columns) {
            val remaining = column.filterNotNull()
            column.fill(null)
            remaining.forEachIndexed { slot, crate ->
                crate.slot = slot
                column[slot] = crate
            }
        }
    }

    private suspend fun FrameScope.animate(frames: Int) {
        repeat(frames) {
            tick++
            crates.values.forEach { it.move() }
            benched.forEach { it.move() }
            render()
            frame()
        }
    }

    private fun render() {
        clear()
        drawDust()
        drawShed()
        drawTrain()
        drawBench()
        crates.values.forEach { drawCrate(it) }
        benched.forEach { drawCrate(it) }
        focus?.let { drawString(it.x.roundToInt() - 10, it.y.roundToInt() - 11, "${it.id}", Color.WHITE) }
        if (loners.isNotEmpty()) drawReveal()
        drawSparks()
        banner?.let { drawString((WIDTH - it.length * 8) / 2, 14, it, Color.WHITE) }
    }

    private fun drawTrain() {
        // smoke goes first, so it never covers anything important
        puffs.removeAll { it.life <= 0 }
        for (puff in puffs) {
            puff.y -= 0.3
            puff.life--
            drawCircle(puff.x.roundToInt(), puff.y.roundToInt(), 1 + (30 - puff.life) / 12, Color.GRAY)
        }

        val train = train ?: return
        drawLine(0, RAIL, WIDTH - 1, RAIL, Color.GRAY)

        repeat(WAGONS) {
            val x = train.left + it * WAGON_PITCH
            fillRect(x, RAIL - 7, 30, 2, WOOD)
            fillRect(x + 30, RAIL - 6, 2, 1, Color.GRAY) // coupler
            drawWheel(x + 5)
            drawWheel(x + 24)
        }

        val loco = train.left + WAGONS * WAGON_PITCH
        fillRect(loco, RAIL - 19, 12, 14, DARK_RED) // cab
        fillRect(loco + 3, RAIL - 16, 6, 5, GOLD) // window
        fillRect(loco + 12, RAIL - 14, 19, 9, RED) // boiler
        fillRect(loco + 23, RAIL - 19, 5, 5, Color.GRAY) // chimney
        fillRect(loco + 31, RAIL - 8, 3, 3, Color.LIGHT_GRAY) // buffer
        for (offset in listOf(5, 17, 27)) drawWheel(loco + offset)

        if (tick % 6 == 0 && loco + 25 in 0 until WIDTH)
            puffs += Puff(loco + 25.0, RAIL - 21.0)
    }

    private fun drawWheel(x: Int) {
        val y = RAIL - 3
        drawCircle(x, y, 2, Color.LIGHT_GRAY)
        // a single spoke that turns while the train is moving
        val (dx, dy) = SPOKES[Math.floorMod((train?.left ?: 0) / 2, SPOKES.size)]
        draw(x + dx, y + dy, Color.WHITE)
    }

    private fun drawDust() {
        for (mote in motes) {
            mote.y = (mote.y + mote.speed) % HEIGHT
            mote.x = (mote.x + mote.speed / 2) % WIDTH
            draw(mote.x.toInt(), mote.y.toInt(), DUST)
        }
    }

    private fun drawShed() {
        drawString(4, 4, "THE DUSTY SHED", GOLD)
        val progress = "CONTAINERS $read/${ids.size}"
        drawString(WIDTH - 4 - progress.length * 8, 4, progress, Color.LIGHT_GRAY)

        // conveyor belt
        for (x in 0 until WIDTH)
            draw(x, BELT, if ((x + tick / 2) % 6 < 3) WOOD else DUST)

        // faint separators between the bins
        for (bin in 1 until COLUMNS) {
            val x = LEFT + bin * COLUMN_WIDTH - 3
            drawLine(x, RAIL + 3, x, HEIGHT - 1, SEPARATOR, Pattern.DOTTED)
        }

        drawLine(0, FLOOR, WIDTH - 1, FLOOR, WOOD)
        for (count in 1..COLUMNS) {
            val left = LEFT + (count - 1) * COLUMN_WIDTH
            val size = columns[count].count { it != null }.toString()
            drawString(left + 12, FLOOR + 2, "${count}x", GOLD)
            drawString(left + 20 - size.length * 4, FLOOR + 10, size, Color.GRAY)
        }
    }

    private fun drawCrate(crate: Crate) {
        val base = gradientColor(WOOD, GOLD, (crate.count - 1) / (COLUMNS - 1.0))
        val lit = gradientColor(base, Color.WHITE, crate.flash)
        val color = if (crate in loners || crate.bench != null) lit else gradientColor(lit, DUST, dim)
        val x = crate.x.roundToInt()
        val y = crate.y.roundToInt()
        fillRect(x, y, crate.width.roundToInt(), crate.height.roundToInt(), color)
        // the label appears once the crate has grown large enough to hold it
        if (crate.width > BENCH_CRATE_WIDTH - 2)
            drawString(x + 2, y + 2, "${crate.id}", Color.BLACK)
    }

    private fun drawBench() {
        for (equation in equations) {
            val textY = equation.top + 13
            drawString(10, equation.top, equation.title, Color.LIGHT_GRAY)
            drawLine(8, textY + 11, WIDTH - 9, textY + 11, WOOD)

            if (!equation.spinning) continue
            drawString(40, textY, "x", Color.WHITE)
            drawString(84, textY, "x", Color.WHITE)
            drawString(133, textY, "=", Color.WHITE)
            equation.result.forEachIndexed { index, digit ->
                val done = index < equation.locked
                val shown = if (done) digit else '0' + (tick / 2 + index * 3) % 10
                drawString(150 + index * 16, textY - 7, "$shown", if (done) GOLD else Color.GRAY, scale = 2)
            }
        }
    }

    private fun drawSparks() {
        sparks.removeAll { it.life <= 0 }
        for (spark in sparks) {
            spark.x += spark.dx
            spark.y += spark.dy
            spark.dy += 0.12
            spark.life--
            draw(spark.x.roundToInt(), spark.y.roundToInt(), if (spark.life % 4 < 2) GOLD else Color.WHITE)
        }
    }

    private fun drawReveal() {
        val color = gradientColor(Color.BLACK, Color.WHITE, dim)
        // the captions make way for the train
        if (train == null) {
            drawString(LEFT, 100, "LEAST COMMON", color)
            drawString(WIDTH - LEFT - 88, 100, "MOST COMMON", color)
        }

        loners.groupBy { it.count }.values.forEach { column ->
            column.forEachIndexed { index, crate ->
                val labelX = LEFT + (crate.count - 1) * COLUMN_WIDTH + 8
                drawString(labelX, 150 - index * 11, "${crate.id}", color)
                if (tick / 12 % 2 == 0)
                    drawCircle(crate.x.roundToInt() + 1, crate.y.roundToInt() + 1, 4, color)
            }
        }
    }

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
        val WOOD = Color(150, 90, 45)
        val GOLD = Color(255, 205, 60)
        val DUST = Color(60, 50, 40)
        val SEPARATOR = Color(90, 72, 54)
        val RED = Color(200, 40, 40)
        val DARK_RED = Color(130, 25, 25)
        val SPOKES = listOf(0 to -1, 1 to 0, 0 to 1, -1 to 0)
    }
}

fun main() {
    var recorder: VideoRecorder? = null
    // uncomment to render a video file instead of just watching the animation:
//    recorder = VideoRecorder(File("build/day01-visualization.mp4"), WIDTH, HEIGHT)

    with(Day01Visualization(recorder = recorder)) {
        if (recorder != null) limitFps = 1000 // no waiting - the video has its own frame rate
        construct(WIDTH, HEIGHT, pixelWidth = 4)
        start()
    }
}
