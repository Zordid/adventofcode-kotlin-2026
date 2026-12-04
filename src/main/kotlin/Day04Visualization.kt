import de.zordid.kpge.FrameScope
import de.zordid.kpge.stage.Effects
import de.zordid.kpge.stage.FPS
import de.zordid.kpge.stage.Mixer
import de.zordid.kpge.stage.SparkStyle
import de.zordid.kpge.stage.Synth.noise
import de.zordid.kpge.stage.Synth.note
import de.zordid.kpge.stage.Synth.tone
import de.zordid.kpge.stage.Synth.voice
import de.zordid.kpge.stage.VideoRecorder
import de.zordid.kpge.stage.Visualization
import de.zordid.kpge.stage.Wave
import de.zordid.kpge.stage.visualize
import java.awt.Color
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val WIDTH = 320
private const val HEIGHT = 200

private const val COLORS_OF_BARCODES = "roygbv"

/** Made-up secret instructions and repetitions of the giant barcode. */
private const val SECRET_LENGTH = 61
private const val REPETITIONS = 22

private const val DECK = 172

/** The end of the video belongs to YouTube's end screen, which may cover up to its last 20 seconds. */
private const val END_SCREEN = 20 * FPS

/** The damaged barcode of the first idea. */
private const val GUESS_CODE = "?g??vg?"

/** How many checks of the first idea are shown step by step. */
private const val SLOW_CHECKS = 8

/** The barcode that explains the new idea - its shortest pattern length is four. */
private const val DEMO_CODE = "r?g??bg?r??v"

private const val PITCH = 4
private const val RIBBON_COLUMNS = 76
private const val GRID_TOP = 38
private const val GRID_BOTTOM = 166

private const val CONTAINER_COLUMNS = 6
private const val CONTAINER_PITCH_X = 52
private const val CONTAINER_PITCH_Y = 24
private const val CONTAINERS_TOP = 40
private const val CONTAINER_ROWS = 5

/** The music stays well behind the sound effects. */
private const val MUSIC_VOLUME = 0.4

/** Two positions that share a column but not their color. */
private class Conflict(val column: Int, val first: Int, val second: Int)

/** Puts slices of the given length underneath each other and looks for the first column with more than one color. */
private fun findConflict(code: String, width: Int): Conflict? {
    for (column in 0 until width) {
        var seen = -1
        for (i in column until code.length step width) {
            if (code[i] == '?') continue
            if (seen < 0) seen = i
            else if (code[seen] != code[i]) return Conflict(column, seen, i)
        }
    }
    return null
}

private fun instructionsNeeded(code: String) = (1..code.length).first { findConflict(code, it) == null }

/** The color a column has settled on, or `?` if any color will do. */
private fun instructionOf(code: String, width: Int, column: Int) =
    (column until code.length step width).map { code[it] }.firstOrNull { it != '?' } ?: '?'

private fun fakeSecret(random: Random) = List(SECRET_LENGTH) { COLORS_OF_BARCODES.random(random) }.joinToString("")

/** Made-up list of barcodes - safe to show on stream. One long repeating barcode, damaged and torn into pieces. */
private fun fakeBarcodes(random: Random = Random(2026)): List<String> {
    val secret = fakeSecret(random)
    var rest = secret.repeat(REPETITIONS).map { if (random.nextInt(100) < 55) '?' else it }.joinToString("")
    return buildList {
        while (rest.isNotEmpty()) {
            val length = random.nextInt(2, 9).coerceAtMost(rest.length)
            add(rest.take(length))
            rest = rest.drop(length)
        }
    }
}

/** The same barcodes as they were printed, before the storm hit them. */
private fun printedBarcodes(damaged: List<String>): List<String> {
    var rest = fakeSecret(Random(2026)).repeat(REPETITIONS)
    return damaged.map { code -> rest.take(code.length).also { rest = rest.drop(code.length) } }
}

private fun printsBarcode(instructions: String, code: String) =
    code.indices.all { code[it] == '?' || code[it] == instructions[it % instructions.length] }

/** Everything the recursion does, so it can be replayed. [spot] is the position of a `?`. */
private sealed interface Step {
    class Checked(val candidate: String) : Step
    class Branched(val spot: Int) : Step
    class Chose(val spot: Int, val color: Int) : Step
    class Returned(val spot: Int, val color: Int, val length: Int?) : Step
    class Completed(val spot: Int, val shortest: Int?) : Step
}

/**
 * The first approach: grow the instructions along the barcode and branch into all six colors at every `?`.
 * Only after all six came back, the shortest of them is handed up.
 */
private fun recursiveSearch(code: String, prefix: String, report: (Step) -> Unit): String? {
    fun fits(candidate: String) = printsBarcode(candidate, code).also { report(Step.Checked(candidate)) }

    if (prefix.isNotEmpty() && fits(prefix)) return prefix
    val remaining = code.drop(prefix.length)
    for (l in 1..remaining.lastIndex) {
        if (remaining[l - 1] != '?') {
            if (fits(prefix + remaining.take(l))) return prefix + remaining.take(l)
        } else {
            val start = prefix + remaining.take(l - 1)
            val spot = start.length
            report(Step.Branched(spot))
            val results = COLORS_OF_BARCODES.mapIndexed { i, color ->
                report(Step.Chose(spot, i))
                recursiveSearch(code, start + color, report).also { report(Step.Returned(spot, i, it?.length)) }
            }
            val best = results.minBy { it?.length ?: Int.MAX_VALUE }
            report(Step.Completed(spot, best?.length))
            return best
        }
    }
    return null
}

/** The sound effects only this day needs, see [Effects] for the common ones. */
private object Sfx {
    /** Every color has its own note. */
    private val pitches = mapOf('r' to 0, 'o' to 2, 'y' to 4, 'g' to 7, 'b' to 9, 'v' to 12)
    private val colorNotes = pitches.mapValues { (_, n) -> tone(note(n), 0.14, wave = Wave.PULSE, volume = 0.16) }
    private val printNotes = pitches.mapValues { (_, n) ->
        noise(0.04, 0.18, 0.7).with(tone(note(n - 12), 0.09, volume = 0.14), 0.02)
    }

    fun color(c: Char) = colorNotes.getValue(c)
    fun print(c: Char) = printNotes.getValue(c)

    private val columns = listOf(0, 4, 7, 12).map { tone(note(it), 0.35, wave = Wave.TRIANGLE, volume = 0.35, fade = 2.0) }
    fun fine(column: Int) = columns[column % columns.size]
    val clash = tone(note(-17), 0.35, volume = 0.14, fade = 0.4).with(tone(note(-16), 0.35, volume = 0.14, fade = 0.4))

    val parabola = tone(450.0, 0.75, 1100.0, Wave.SINE, 0.07, fade = 0.2) then
            tone(1100.0, 0.85, 400.0, Wave.SINE, 0.07, fade = 1.0)
}

/** Original little tunes, to stay in the background. */
private object Tunes {
    private const val SHANTY_MELODY = """
        A4 - D5 D5 - E5 | F5 - E5 D5 - A4 | C5 - C5 C5 - D5 | E5 - - C5 - . |
        A4 - D5 D5 - E5 | F5 - G5 A5 - F5 | E5 - D5 C5 - E5 | D5 - - - - . """
    private const val SHANTY_BASS = """
        D3 - . A2 - . | D3 - . F3 - . | C3 - . G2 - . | C3 - . E3 - . |
        D3 - . A2 - . | D3 - . F3 - . | A2 - . C3 - . | D3 - . A2 - . """

    /** A swaying sea shanty for the port. */
    val shanty = voice(SHANTY_MELODY, 0.19, Wave.TRIANGLE, 0.17, 0.8)
        .with(voice(SHANTY_BASS, 0.19, Wave.TRIANGLE, 0.22))

    /** The same shanty, in a working mood. */
    val working = voice(SHANTY_MELODY, 0.15, Wave.PULSE, 0.06)
        .with(voice(SHANTY_BASS, 0.15, Wave.TRIANGLE, 0.22))
        .with(voice(". . x . . x ".repeat(8), 0.15, volume = 0.05))

    /** Tick, tock: someone is thinking very hard. */
    val thinking = voice("A2 . . . E3 . . . | A2 . . . F3 . . . | A2 . . . E3 . . . | G2 . . . D#3 . . . ", 0.2, volume = 0.22)

    /** Calm and curious, for the new idea. */
    val puzzle = voice("C4 E4 G4 E4 | A3 C4 E4 C4 | F3 A3 C4 A3 | G3 B3 D4 B3", 0.27, Wave.TRIANGLE, 0.13)
        .with(voice("C3 - - - | A2 - - - | F2 - - - | G2 - - - ", 0.27, Wave.SINE, 0.16, 0.5))

    /** Driving on, length after length. */
    val chase = voice("D3 D3 . D3 D3 . D3 F3 | C3 C3 . C3 C3 . C3 E3 ", 0.13, Wave.TRIANGLE, 0.22)
        .with(voice(". . x . . . x . ".repeat(2), 0.13, volume = 0.06))
}

private enum class View { PIER, PRINTER, IDEA, GUESS, WORKS, CONTAINERS, GIANT, EUREKA, DEMO, PARABOLAS }

class Day04Visualization(
    private val barcodes: List<String> = fakeBarcodes(),
    recorder: VideoRecorder? = null,
    mixer: Mixer? = null,
) : Visualization("Perilous Pier", recorder, mixer, recordedEpilogue = END_SCREEN) {

    private class Tile(var x: Double, var y: Double) {
        var targetX = x
        var targetY = y
        var delay = 0

        fun moveTo(x: Int, y: Int, delay: Int = 0) {
            targetX = x.toDouble()
            targetY = y.toDouble()
            this.delay = delay
        }

        fun move(ease: Double) {
            if (delay > 0) {
                delay--
            } else {
                x += (targetX - x) * ease
                y += (targetY - y) * ease
            }
        }
    }

    /** The shortest length of a finished row travelling up to the color it belongs to. */
    private class HandUp(val fromRow: Int, val length: Int, var progress: Double = 0.0)

    private class Puff(var x: Double, var y: Double, var life: Int)

    /** A container somewhere on the pier, [barcode] being its place in the list. */
    private class Parked(val x: Int, val y: Int, val barcode: Int, val paint: Color)
    private class Drop(var x: Double, var y: Double, val speed: Double)
    private class Floating(val x: Int, var y: Double, val text: String, val color: Color, var life: Int = 40)
    private class Parabola(val x: Double, val width: Double, val height: Double, val color: Color) {
        var progress = 0.0
    }

    private val giant = barcodes.joinToString("")
    private val answer1 = barcodes.sumOf { instructionsNeeded(it) }
    private val answer2 = instructionsNeeded(giant)
    private val unknowns = giant.count { it == '?' }

    private val puffs = mutableListOf<Puff>()
    private val floating = mutableListOf<Floating>()
    private val parabolas = mutableListOf<Parabola>()
    private val drops = List(60) {
        Drop(random.nextDouble(WIDTH.toDouble()), random.nextDouble(HEIGHT.toDouble()), random.nextDouble(2.5, 4.5))
    }

    private val printedBarcodes = printedBarcodes(barcodes)

    private var view = View.PIER
    private var stormStruck = false
    private var banner: String? = null
    private var subtitle: String? = null
    private var viewStart = 0
    private var storm = 0.0
    private var shake = 0
    private var ease = 0.12

    private var part = 1
    private var total1 = 0
    private var total2: Int? = null

    // printer
    private var printed = 0

    // first idea
    private val trace = buildList { recursiveSearch(GUESS_CODE, "") { add(it) } }
    private val checks = trace.count { it is Step.Checked }

    /** The question marks the recursion branches at, one row of results for each. */
    private val branchSpots = trace.filterIsInstance<Step.Branched>().map { it.spot }.distinct().sorted()
    private val branched = BooleanArray(branchSpots.size)
    private val chosen = IntArray(branchSpots.size)
    private val results = List(branchSpots.size) { arrayOfNulls<Int>(6) }
    private var handUp: HandUp? = null
    private var neverReached = false
    private var attempt = ""
    private var tries = 0
    private var previousAttempt = ""
    private var printedCells = 0
    private var judged = false
    private var narration = listOf<Pair<String, Color>>()

    // containers of part 1
    private var repaired = 0
    private var listScroll = 0.0

    // giant barcode
    private val tiles: List<Tile> = run {
        // at first every barcode sits on its own line, in eight columns
        var line = 0
        barcodes.flatMap { code ->
            val x = 18 + line / 35 * 36
            val y = 28 + line % 35 * PITCH
            line++
            code.indices.map { Tile((x + it * PITCH).toDouble(), y.toDouble()) }
        }
    }
    private var chaos = false
    private var width = 0
    private var checked = 0
    private var conflict: Conflict? = null
    private var measured = false

    // demo
    private val demoTiles = List(DEMO_CODE.length) { Tile(demoX(it, DEMO_CODE.length).toDouble(), demoY(0).toDouble()) }
    private var demoWidth = 0
    private var demoChecked = 0
    private var demoConflict: Conflict? = null
    private var demoCut = false
    private var demoColors = ""
    private var thought = 0
    private var ideaStage = 0
    private var panel = listOf<Pair<String, Color>>()

    override suspend fun FrameScope.story() {
        intro()
        printerDemo()
        introduceIdea()
        firstIdea()
        itWorks()
        partOne()
        partTwo()
        eureka()
        newIdea()
        solveGiant()
        finale()
    }

    override val sparkStyle = SparkStyle(spread = 1.7, lift = 2.2, life = 10 until 40)

    override val musicVolume get() = MUSIC_VOLUME

    private fun enter(next: View) {
        view = next
        viewStart = tick
        floating.clear()
        subtitle = null
    }

    private suspend fun FrameScope.intro() {
        enter(View.PIER)
        chapter("The pier")
        scene("The train arrives")
        banner = null
        // the train slowly rolls to a stop, and so does the chugging
        var at = 0
        var gap = 9
        while (at < 180) {
            play(Effects.chug, 1.0 - at / 350.0, at)
            at += gap
            gap += 2
        }
        music(Tunes.shanty)
        play(Effects.whistle, delayFrames = 25)
        play(Effects.hiss, delayFrames = 195)
        animate(170)
        scene("The damaged barcodes")
        subtitle = "THE STORM DAMAGED THE BARCODES!"
        lightning()
        stormStruck = true
        pierContainers().forEach { burst(it.x + 24, it.y + 10, 10, GOLD) }
        animate(100)
    }

    private suspend fun FrameScope.printerDemo() {
        enter(View.PRINTER)
        chapter("The barcode printer")
        scene("It repeats its instructions")
        banner = "THE BARCODE PRINTER"
        subtitle = "IT REPEATS ITS INSTRUCTIONS"
        animate(30)
        repeat(14) {
            printed++
            play(Sfx.print("gvo"[(printed - 1) % 3]))
            animate(7)
        }
        scene("Pay per instruction")
        subtitle = "YOU PAY PER INSTRUCTION: BE BRIEF!"
        play(Effects.register)
        floating += Floating(220, 105.0, "ONLY $3", GOLD, 120)
        animate(100)
    }

    /** The first idea, as it came to mind: the unreadable spots need colors, so try them. */
    private suspend fun FrameScope.introduceIdea() {
        enter(View.IDEA)
        chapter("Part 1: an idea")
        scene("Fill every ? with a color")
        banner = "PART 1: AN IDEA"
        ideaStage = 0
        animate(70)
        ideaStage = 1
        play(Effects.thought)
        animate(130)
        scene("Six colors")
        ideaStage = 2
        repeat(6) {
            play(Sfx.color(COLORS_OF_BARCODES[it]), delayFrames = it * 9)
        }
        animate(130)
        scene("Let's try them")
        ideaStage = 3
        play(Effects.fits)
        animate(190)
    }

    /**
     * The recursion, exactly as horrible as it sounds: first step by step, then ever faster. The point to get across:
     * a fit is not the end. Every other color still has to be tried, and only the shortest is handed up.
     */
    private suspend fun FrameScope.firstIdea() {
        enter(View.GUESS)
        chapter("Part 1: recursion")
        scene("The first checks")
        banner = "PART 1: TRY THE COLORS"
        music(Tunes.thinking)
        subtitle = "RECURSION: FIND THE MINIMUM"
        narration = listOf("KNOWN COLOR: COPY IT." to Color.WHITE, "A ?: RECURSE WITH ALL SIX COLORS" to TERM)
        animate(170)

        // how many rows have been completed, per level of the recursion
        val completed = IntArray(branchSpots.size)
        val deepest = branchSpots.lastIndex
        var firstFit = true
        var lastColor = false
        var batch = 1
        for (step in trace) {
            // 0: step by step, 1: until the first row is full, 2: until a row above is full, 3: time warp
            val pace = when {
                tries <= SLOW_CHECKS -> 0
                completed[deepest] == 0 -> 1
                completed[deepest - 1] == 0 -> 2
                else -> 3
            }
            when (step) {
                is Step.Branched -> {
                    val level = branchSpots.indexOf(step.spot)
                    branched[level] = true
                    chosen[level] = -1
                    results[level].fill(null)
                }

                is Step.Chose -> {
                    val level = branchSpots.indexOf(step.spot)
                    // each further color of the first spot is a scene of its own
                    if (level == 0 && step.color > 0)
                        scene("Spot 1: ${COLOR_NAMES.getValue(COLORS_OF_BARCODES[step.color])}")
                    chosen[level] = step.color
                    for (below in level + 1..deepest) branched[below] = false
                    // the very last color deserves a close look again
                    if (level == 0 && step.color == COLORS_OF_BARCODES.lastIndex) {
                        lastColor = true
                        narration = listOf(
                            "NOW THE LAST COLOR AT SPOT 1:" to Color.WHITE,
                            "${COLOR_NAMES.getValue(COLORS_OF_BARCODES[step.color])}. WATCH CLOSELY!" to GOLD,
                        )
                        play(Effects.back)
                        animate(110)
                    }
                }

                is Step.Checked -> {
                    previousAttempt = attempt
                    attempt = step.candidate
                    tries++
                    val found = printsBarcode(attempt, GUESS_CODE)
                    when {
                        tries <= SLOW_CHECKS -> showCheck(found)
                        lastColor -> {
                            showCheck(found)
                            if (found) {
                                // it fits before the next question mark: the recursion returns right here
                                neverReached = true
                                narration = listOf("IT FITS BEFORE THE NEXT ?" to OK, "NOTHING DEEPER TO TRY!" to GOLD)
                                play(Effects.fits)
                                play(Effects.thought, delayFrames = 25)
                                animate(170)
                            }
                        }
                        pace < 3 -> {
                            printedCells = GUESS_CODE.length
                            judged = true
                            narration = listOf(step() to Color.WHITE, verdictOf(found))
                            play(Sfx.color(attempt[newestSpot()]))
                            if (found) play(Effects.fits, 0.8, 8)
                            animate(if (pace == 2) 3 else if (found) 28 else 17)
                        }

                        tries % batch == 0 -> {
                            printedCells = GUESS_CODE.length
                            judged = true
                            narration = listOf("...AND SO ON, AND ON..." to Color.LIGHT_GRAY)
                            if (tick % 3 == 0) play(Effects.length(tries / checks.toDouble()))
                            animate(1)
                            if (tick % 5 == 0 && batch < 12) batch++
                        }
                    }
                }

                is Step.Returned -> {
                    val level = branchSpots.indexOf(step.spot)
                    results[level][step.color] = step.length
                    val color = COLOR_NAMES.getValue(COLORS_OF_BARCODES[step.color])
                    val length = step.length ?: continue
                    when {
                        firstFit -> {
                            firstFit = false
                            scene("First fit: but is it the minimum?")
                            play(Effects.thought)
                            narration = listOf("$color FITS WITH $length." to OK, "BUT IS THAT THE MINIMUM?" to GOLD)
                            animate(130)
                            narration = listOf("BACKTRACKING: GO BACK UP AND" to TERM, "TRY ALL THE OTHER COLORS TOO!" to GOLD)
                            play(Effects.back)
                            animate(130)
                            scene("Backtracking: the other colors")
                        }

                        pace <= 1 -> {
                            narration = listOf("SPOT ${step.spot + 1}, $color: BEST IS $length" to GOLD)
                            play(Effects.thought, 0.7)
                            animate(25)
                        }

                        level == 1 && pace == 2 -> {
                            narration = listOf("SPOT ${step.spot + 1}, $color: BEST IS $length" to GOLD)
                            play(Effects.thought, 0.7)
                            animate(20)
                        }

                        level == 0 -> {
                            narration = listOf(
                                "ALL OF $color AT SPOT 1: BEST $length" to GOLD,
                                (if (step.color < 5) "NOW THE NEXT COLOR!" else "THAT WAS THE LAST COLOR!") to Color.WHITE,
                            )
                            play(Effects.thought)
                            val earlier = results[0].take(step.color).filterNotNull().minOrNull()
                            animate(if (earlier == null) 100 else if (length < earlier) 90 else 55)
                        }
                    }
                }

                is Step.Completed -> {
                    val level = branchSpots.indexOf(step.spot)
                    val shortest = step.shortest ?: continue
                    val first = completed[level]++ == 0
                    printedCells = GUESS_CODE.length
                    judged = true
                    when {
                        level == 0 -> {
                            narration = listOf("ALL BRANCHES SEARCHED." to Color.WHITE, "THE MINIMUM IS $shortest!" to OK)
                            play(Effects.fanfare)
                            celebrate()
                            animate(150)
                        }

                        first -> {
                            scene("Spot ${step.spot + 1} complete: hand it up")
                            narration = listOf("SPOT ${step.spot + 1}: ALL SIX TRIED." to Color.WHITE, "THE MINIMUM IS $shortest." to OK)
                            play(Effects.fits)
                            animate(110)
                            narration = listOf("RETURN IT ONE LEVEL UP:" to Color.WHITE, "THAT'S THE RECURSION!" to TERM)
                            handUp(level, shortest, 80)
                            animate(50)
                            scene("Filling the row above spot ${step.spot + 1}")
                        }

                        pace == 2 -> handUp(level, shortest, 12)
                        level == 1 -> handUp(level, shortest, 18)
                    }
                }
            }
        }
        scene("The global minimum")
        // the shortest instructions overall
        attempt = trace.filterIsInstance<Step.Checked>().map { it.candidate }
            .filter { printsBarcode(it, GUESS_CODE) }.minBy { it.length }
        previousAttempt = ""
        narration = listOf(
            "THE GLOBAL MINIMUM: ${attempt.length}" to OK,
            "$checks CHECKS FOR THIS ONE BARCODE" to Color.WHITE,
        )
        subtitle = "MINIMUM FOUND!"
        animate(120)
    }

    private suspend fun FrameScope.itWorks() {
        enter(View.WORKS)
        chapter("It works!")
        scene("Hoping for part 2")
        banner = null
        thought = 0
        play(Effects.fanfare)
        celebrate()
        animate(50)
        thought = 1
        play(Effects.thought)
        animate(110)
        thought = 2
        play(Effects.thought)
        animate(160)
        thought = 0
    }

    /** One check in all its steps: choose a color, print, compare. */
    private suspend fun FrameScope.showCheck(found: Boolean) {
        printedCells = 0
        judged = false
        narration = listOf(step() to Color.WHITE)
        if (narration.first().first.startsWith("BACK")) play(Effects.back)
        play(Sfx.color(attempt[newestSpot()]), delayFrames = 6)
        animate(40)
        narration = narration + ("NOW PRINT IT..." to Color.LIGHT_GRAY)
        while (printedCells < GUESS_CODE.length) {
            printedCells++
            play(Effects.tick, 0.7)
            animate(5)
        }
        judged = true
        narration = listOf(narration.first(), verdictOf(found))
        play(if (found) Effects.fits else Effects.nope)
        animate(if (found) 90 else 45)
    }

    private fun verdictOf(found: Boolean) =
        if (found) "IT FITS: ${attempt.length} INSTRUCTIONS!" to OK else "DOESN'T FIT. GO ON!" to FIRE

    private suspend fun FrameScope.handUp(fromRow: Int, length: Int, frames: Int) {
        val travelling = HandUp(fromRow, length)
        handUp = travelling
        play(Effects.coin, 0.8)
        repeat(frames) {
            travelling.progress = ((it + 1) / (frames * 0.8)).coerceAtMost(1.0)
            animate(1)
        }
        handUp = null
    }

    private fun newestSpot() =
        previousAttempt.indices.firstOrNull { attempt.getOrNull(it) != previousAttempt[it] } ?: attempt.lastIndex

    private fun step(): String {
        val changed = previousAttempt.indices.firstOrNull { attempt.getOrNull(it) != previousAttempt[it] }
        val spot = changed ?: attempt.lastIndex
        val color = COLOR_NAMES.getValue(attempt[spot])
        return when {
            changed != null -> "BACK UP! SPOT ${spot + 1}: NOW $color"
            GUESS_CODE[spot] == '?' -> "SPOT ${spot + 1} IS ?: TRY $color"
            else -> "SPOT ${spot + 1} IS KNOWN: COPY $color"
        }
    }

    private suspend fun FrameScope.partOne() {
        enter(View.CONTAINERS)
        chapter("Part 1: all barcodes")
        scene("Container by container")
        music(Tunes.working)
        banner = "PART 1: ${barcodes.size} BARCODES"
        subtitle = "ONE CONTAINER AFTER THE OTHER"
        animate(30)
        var batch = 1
        while (repaired < barcodes.size) {
            val slow = repaired < 4
            if (!slow) scene("Time warp")
            repeat(batch) {
                if (repaired < barcodes.size) {
                    val cost = instructionsNeeded(barcodes[repaired])
                    total1 += cost
                    if (slow) {
                        val (x, y) = containerPosition(repaired)
                        floating += Floating(x + 24, y - 4.0, "+$cost", GOLD)
                        burst(x + 24, y + 8, 10, GOLD)
                    }
                    repaired++
                    if (slow) play(Effects.coin) else if (repaired % 7 == 0) play(Effects.coin, 0.4)
                }
            }
            animate(if (slow) 22 else 1)
            if (!slow && tick % 10 == 0 && batch < 5) batch++
        }
        animate(30)
        scene("Part 1 solved")
        subtitle = "PART 1 SOLVED!"
        play(Effects.fanfare)
        celebrate()
        animate(50)
    }

    /** All the newlines vanish, and guessing is no longer an option. */
    private suspend fun FrameScope.partTwo() {
        enter(View.GIANT)
        part = 2
        chapter("Part 2: the giant barcode")
        scene("Those are not barcodes")
        banner = "PART 2: WAIT A MINUTE..."
        music(Tunes.thinking)
        subtitle = "THOSE ARE NOT ${barcodes.size} BARCODES!"
        animate(70)

        scene("Removing the newlines")
        banner = "IT'S ONE GIANT BARCODE!"
        subtitle = "REMOVE ALL THE NEWLINES"
        repeat(40) { floating += Floating(random.nextInt(20, 280), random.nextDouble(60.0, 160.0), "\\n", Color.WHITE, random.nextInt(40, 110)) }
        ease = 0.09
        repeat(28) { play(Effects.pop, random.nextDouble(0.3, 0.9), random.nextInt(130)) }
        tiles.forEachIndexed { i, tile -> tile.moveTo(ribbonX(i), ribbonY(i), i / 20) }
        animate(150)

        scene("Try all the colors again?")
        banner = "TRY ALL THE COLORS AGAIN?"
        subtitle = "$unknowns QUESTION MARKS..."
        animate(60)
        chaos = true
        val digits = (unknowns * log10(6.0)).toInt() + 1
        subtitle = "UP TO 6^$unknowns BRANCHES"
        animate(60)
        subtitle = "A NUMBER WITH $digits DIGITS!"
        animate(70)
        subtitle = "THAT'S EXPONENTIAL GROWTH!"
        repeat(90) {
            shake = 1 + it / 30
            puffs += Puff(random.nextDouble(8.0, 312.0), random.nextDouble(40.0, 110.0), 30 + it / 5)
            if (it % 30 == 0) lightning()
            if (it % 22 == 0) play(Effects.alarm, 0.4 + it / 150.0)
            animate(1)
        }
        scene("Kaboom")
        // boom
        storm = 1.5
        play(Effects.kaboom)
        music(null)
        shake = 6
        repeat(12) { burst(random.nextInt(20, 300), random.nextInt(40, 130), 40, if (it % 2 == 0) FIRE else GOLD) }
        tiles.forEach {
            it.moveTo(it.x.roundToInt() + random.nextInt(-220, 221), it.y.roundToInt() + random.nextInt(-180, 181))
        }
        banner = "KABOOM!"
        subtitle = "THE ELVES NEED A BETTER IDEA"
        animate(50)
        chaos = false
        shake = 0
        puffs.clear()
        animate(30)
    }

    /** The moment it clicks: the instructions themselves were never asked for. */
    private suspend fun FrameScope.eureka() {
        enter(View.EUREKA)
        chapter("A new idea")
        scene("Hmm...")
        banner = null
        thought = 0
        animate(50)
        scene("Wait a minute!")
        thought = 1
        play(Effects.ding)
        burst(WIDTH / 2, 52, 40, GOLD)
        animate(90)
        scene("Nobody asked which instructions")
        thought = 2
        play(Effects.thought)
        animate(130)
        scene("Only the length is needed")
        thought = 3
        play(Effects.fanfare, 0.8)
        animate(160)
    }

    /** The new idea, on a small barcode: slices underneath each other, one color per column. */
    private suspend fun FrameScope.newIdea() {
        enter(View.DEMO)
        scene("A short barcode")
        banner = "WHICH LENGTH FITS?"
        music(Tunes.puzzle)
        ease = 0.18
        val n = DEMO_CODE.length
        panel = listOf("TAKE A SHORT" to Color.WHITE, "BARCODE..." to Color.WHITE)
        animate(90)

        for (length in 1..n) {
            scene("Length $length")
            // back into one piece
            if (length > 1) {
                demoWidth = 0
                demoChecked = 0
                demoConflict = null
                demoColors = ""
                demoTiles.forEachIndexed { i, tile -> tile.moveTo(demoX(i, n), demoY(0)) }
                panel = listOf("LENGTH $length" to Color.WHITE)
                animate(30)
            }
            // cut it ...
            demoWidth = length
            demoCut = true
            play(Effects.snip)
            panel = listOf(
                "LENGTH $length" to Color.WHITE, "" to Color.WHITE,
                "CUT INTO SLICES" to Color.LIGHT_GRAY, "OF $length" to Color.LIGHT_GRAY,
                "" to Color.WHITE, "CHUNKED($length)" to TERM,
            )
            animate(if (length == 1) 70 else 40)
            // ... and put the slices underneath each other
            demoCut = false
            val delay = if (length == 1) 6 else 12
            for (slice in 0..(n - 1) / length) play(Effects.clack, 0.8, slice * delay + 12)
            demoTiles.forEachIndexed { i, tile -> tile.moveTo(demoX(i % length, length), demoY(i / length), i / length * delay) }
            panel = listOf(
                "LENGTH $length" to Color.WHITE, "" to Color.WHITE,
                "SLICES GO" to Color.LIGHT_GRAY, "UNDERNEATH" to Color.LIGHT_GRAY, "EACH OTHER" to Color.LIGHT_GRAY,
            )
            animate((n - 1) / length * delay + 50)

            val found = findConflict(DEMO_CODE, length)
            val columns = found?.column ?: length
            for (column in 0 until columns) {
                demoChecked = column + 1
                verdict(length, column, "ONE COLOR (+ ?)", "FINE!", OK)
                play(Sfx.fine(column))
                animate(if (found == null) 65 else 45)
            }
            if (found != null) {
                demoConflict = found
                play(Sfx.clash)
                verdict(length, found.column, "MORE THAN ONE!", "NOT A CANDIDATE", FIRE)
                shake = 2
                animate(8)
                shake = 0
                animate(if (length == 1) 120 else 80)
            } else {
                scene("Length $length fits")
                demoColors = ""
                panel = listOf(
                    "LENGTH $length" to Color.WHITE, "" to Color.WHITE,
                    "EVERY COLUMN" to OK, "IS FINE!" to OK, "" to Color.WHITE,
                    "SHORTEST" to GOLD, "LENGTH: $length" to GOLD,
                    "" to Color.WHITE, "THE PERIOD!" to TERM,
                )
                play(Effects.fanfare)
                celebrate()
                animate(150)
                break
            }
        }
    }

    private fun verdict(length: Int, column: Int, first: String, second: String, color: Color) {
        demoColors = (column until DEMO_CODE.length step length).map { DEMO_CODE[it] }
            .filter { it != '?' }.distinct().joinToString("")
        panel = listOf(
            "LENGTH $length" to Color.WHITE, "" to Color.WHITE,
            "COLUMN ${column + 1} HAS:" to Color.LIGHT_GRAY, "" to Color.WHITE, "" to Color.WHITE,
            first to color, second to color,
            "" to Color.WHITE, (if (color == OK) "? = WILDCARD" else "EARLY EXIT!") to TERM,
        )
    }

    private suspend fun FrameScope.solveGiant() {
        enter(View.GIANT)
        chapter("Part 2: slice and check")
        scene("Back to the giant barcode")
        banner = "BACK TO THE GIANT BARCODE"
        subtitle = "LENGTH 1, 2, 3, ... UNTIL IT FITS"
        ease = 0.2
        tiles.forEachIndexed { i, tile -> tile.moveTo(ribbonX(i), ribbonY(i), i / 60) }
        animate(75)
        banner = "SLICE AND CHECK"
        music(Tunes.chase)

        for (k in 1..answer2) {
            val slow = k <= 4
            val suspense = k >= answer2 - 2
            scene(if (slow) "The first lengths" else if (suspense) "The last lengths" else "Time warp")
            width = k
            checked = 0
            conflict = null
            ease = if (slow) 0.22 else 0.5
            tiles.forEachIndexed { i, tile -> tile.moveTo(gridX(i % k, k), GRID_TOP + i / k * PITCH) }
            subtitle = "LENGTH $k"
            total2 = k
            play(Effects.length(k / answer2.toDouble()))
            animate(if (slow) 28 else if (suspense) 20 else 2)

            val found = findConflict(giant, k)
            if (found == null) break
            // checking stops at the very first column with more than one color
            if (slow || suspense) {
                while (checked < found.column) {
                    checked++
                    animate(2)
                }
            }
            checked = found.column
            conflict = found
            banner = if (slow) "FIRST CLASH: EARLY EXIT!" else "SLICE AND CHECK"
            if (slow || suspense) play(Sfx.clash, 0.7)
            animate(if (slow) 32 else if (suspense) 25 else 4)
        }

        scene("Every column is fine")
        banner = "LENGTH $answer2 ...?"
        while (checked < answer2) {
            checked++
            if (checked % 2 == 0) play(Effects.sweep, 0.5 + checked / (2.0 * answer2))
            animate(2)
        }
        banner = "EVERY COLUMN IS FINE!"
        music(null)
        subtitle = "SHORTEST LENGTH: $answer2"
        lightning()
        play(Effects.fanfare, delayFrames = 15)
        celebrate()
        animate(80)

        scene("The whole answer")
        banner = "THAT'S THE WHOLE ANSWER"
        subtitle = "NOBODY ASKED WHICH COLORS!"
        measured = true
        play(Effects.ding)
        burst(WIDTH / 2, 140, 60, GOLD)
        animate(180)
    }

    private suspend fun FrameScope.finale() {
        enter(View.PARABOLAS)
        chapter("The shipment")
        scene("Parabolas")
        banner = "SHIPMENT FOUND!"
        music(Tunes.shanty)
        subtitle = "PARABOLAS! LOTS OF THEM!"
        repeat(150) {
            if (it % 7 == 0) launch()
            animate(1)
        }
        scene("One idea, both parts")
        banner = "ONE IDEA, BOTH PARTS"
        subtitle = "SLICE IT. CHECK COLUMNS. DONE."
        repeat(140) {
            if (it % 12 == 0) launch()
            animate(1)
        }
        scene("See you tomorrow")
        banner = "SEE YOU TOMORROW!"
        subtitle = null

        // epilogue: the parabolas never stop
        epilogue { frame ->
            if (frame % 15 == 0) launch()
            if (random.nextInt(200) == 0) lightning()
        }
    }

    private fun launch() {
        play(Sfx.parabola, random.nextDouble(0.5, 1.0))
        val width = random.nextDouble(50.0, 150.0) * if (random.nextBoolean()) 1 else -1
        parabolas += Parabola(
            x = WIDTH / 2.0,
            width = width,
            height = random.nextDouble(50.0, 120.0),
            color = colorOf(COLORS_OF_BARCODES.random(random)),
        )
    }

    private suspend fun FrameScope.celebrate() {
        repeat(3) {
            burst(random.nextInt(40, 280), random.nextInt(50, 150), 25, GOLD)
            animate(12)
        }
    }

    private fun lightning() {
        play(Effects.thunder, 0.8)
        storm = 1.0
    }

    override fun update() {
        storm = (storm - 0.04).coerceAtLeast(0.0)
        tiles.forEach { it.move(ease) }
        demoTiles.forEach { it.move(ease) }
        if (view == View.CONTAINERS) {
            val target = ((repaired / CONTAINER_COLUMNS - 2) * CONTAINER_PITCH_Y)
                .coerceAtMost((containerRows - CONTAINER_ROWS) * CONTAINER_PITCH_Y)
                .coerceAtLeast(0)
            // smooth, but never more than a row behind: the current container must stay above the pier
            listScroll = (listScroll + (target - listScroll) * 0.15)
                .coerceAtLeast((target - CONTAINER_PITCH_Y).toDouble())
        }
        for (drop in drops) {
            drop.y += drop.speed
            drop.x -= drop.speed / 3
            if (drop.y > DECK + 10) {
                drop.y = -4.0
                drop.x = random.nextDouble(WIDTH + 60.0)
            }
        }
    }

    private val containerRows = (barcodes.size + CONTAINER_COLUMNS - 1) / CONTAINER_COLUMNS

    private fun containerPosition(index: Int) =
        (6 + index % CONTAINER_COLUMNS * CONTAINER_PITCH_X) to
                (CONTAINERS_TOP + index / CONTAINER_COLUMNS * CONTAINER_PITCH_Y - listScroll.roundToInt())

    private fun ribbonX(i: Int) = (WIDTH - RIBBON_COLUMNS * PITCH) / 2 + i % RIBBON_COLUMNS * PITCH
    private fun ribbonY(i: Int) = 56 + i / RIBBON_COLUMNS * PITCH
    private fun gridX(column: Int, width: Int) = (WIDTH - width * PITCH) / 2 + column * PITCH
    private fun demoX(column: Int, width: Int) = 92 - width * 13 / 2 + column * 13
    private fun demoY(row: Int) = 38 + row * 11

    override fun render() {
        clear(gradientColor(NIGHT, STORM, storm.coerceAtMost(1.0)))
        drawSky()
        drawBolt()
        drawSea()
        when (view) {
            View.PIER -> drawPier()
            View.PRINTER -> drawPrinter()
            View.IDEA -> drawIdea()
            View.GUESS -> drawGuess()
            View.WORKS -> drawWorks()
            View.CONTAINERS -> drawContainers()
            View.GIANT -> drawGiant()
            View.EUREKA -> drawEureka()
            View.DEMO -> drawDemo()
            View.PARABOLAS -> drawParabolas()
        }
        drawPuffs()
        drawRain()
        drawSparks()
        drawTexts()
    }

    private fun drawSky() {
        val random = Random(7)
        repeat(40) {
            val x = random.nextInt(WIDTH)
            val y = random.nextInt(DECK - 40)
            if ((tick / 10 + it) % 17 != 0) draw(x, y, STAR)
        }
    }

    private fun drawBolt() {
        if (storm < 0.6) return
        val random = Random(tick / 3)
        var x = random.nextInt(40, WIDTH - 40)
        var y = 0
        while (y < DECK - 30) {
            val nx = x + random.nextInt(-10, 11)
            val ny = y + random.nextInt(8, 16)
            drawLine(x, y, nx, ny, Color.WHITE)
            x = nx
            y = ny
        }
    }

    private fun drawSea() {
        fillRect(0, DECK, WIDTH, 4, WOOD)
        for (x in 0 until WIDTH step 12) drawLine(x, DECK, x, DECK + 3, Color.BLACK)
        for (x in 8 until WIDTH step 48) fillRect(x, DECK + 4, 4, HEIGHT - DECK - 4, POST)
        for (x in 0 until WIDTH) {
            val top = DECK + 9 + (sin(x * 0.09 + tick * 0.08) * 2 + sin(x * 0.23 - tick * 0.05)).roundToInt()
            drawLine(x, top, x, HEIGHT - 1, SEA)
            draw(x, top, FOAM)
        }
    }

    private fun drawRain() {
        for (drop in drops) {
            val x = drop.x.roundToInt()
            val y = drop.y.roundToInt()
            draw(x, y, RAIN)
            draw(x, y + 1, RAIN)
        }
    }

    private fun drawContainer(x: Int, y: Int, code: String, paint: Color, jitter: Boolean = false) {
        fillRect(x, y, 48, 20, paint)
        drawRect(x, y, 48, 20, gradientColor(paint, Color.WHITE, 0.35))
        for (rib in 4 until 48 step 6) drawLine(x + rib, y + 1, x + rib, y + 2, gradientColor(paint, Color.BLACK, 0.4))
        val left = x + 24 - code.length * 5 / 2
        fillRect(left - 2, y + 4, code.length * 5 + 3, 13, Color.BLACK)
        code.forEachIndexed { i, color ->
            if (color == '?') {
                val flicker = jitter && (tick / 5 + i * 7 + x) % 23 == 0
                fillRect(left + i * 5, y + 6, 4, 9, if (flicker) colorOf(COLORS_OF_BARCODES[(tick + i) % 6]) else UNKNOWN)
                draw(left + i * 5 + 1, y + 8, Color.WHITE)
                draw(left + i * 5 + 2, y + 9, Color.WHITE)
                draw(left + i * 5 + 1, y + 10, Color.WHITE)
                draw(left + i * 5 + 1, y + 12, Color.WHITE)
            } else fillRect(left + i * 5, y + 6, 4, 9, colorOf(color))
        }
    }

    private fun drawCrane(hookX: Int, hookY: Int) {
        drawLine(0, 28, WIDTH - 1, 28, CRANE)
        for (x in 0 until WIDTH step 8) drawLine(x, 28, x + 4, 25, CRANE)
        drawLine(0, 25, WIDTH - 1, 25, CRANE)
        fillRect(hookX - 4, 26, 9, 5, CRANE)
        drawLine(hookX, 31, hookX, hookY, Color.GRAY)
        drawLine(hookX - 3, hookY, hookX + 3, hookY, Color.LIGHT_GRAY)
    }

    /** The train slowly rolls to a stop: how far it still has to go. */
    private fun trainOffset(): Int {
        val progress = ((tick - viewStart) / 200.0).coerceAtMost(1.0)
        return ((1 - progress) * (1 - progress) * 330).roundToInt()
    }

    private fun craneSwing() = (sin(tick * 0.03) * 25).roundToInt()

    private fun pierContainers() = buildList {
        // on the train
        for (wagon in 0 until 3)
            add(Parked(150 + wagon * 56 + trainOffset(), DECK - 30, wagon + 30, PAINTS[(wagon + 2) % PAINTS.size]))
        // a stack of containers waiting on the pier
        listOf(6 to 0, 56 to 0, 6 to 1, 56 to 1, 31 to 2).forEachIndexed { i, (x, level) ->
            add(Parked(x - 2, DECK - 20 - level * 21, i + 3, PAINTS[i % PAINTS.size]))
        }
        // and one hanging from the crane
        add(Parked(196 + craneSwing(), 88, 11, PAINTS[1]))
    }

    private fun drawPier() {
        val offset = trainOffset()
        for (wagon in 0 until 3) {
            val x = 150 + wagon * 56 + offset
            fillRect(x - 2, DECK - 10, 52, 3, Color.GRAY)
            for (wheel in listOf(8, 40)) fillCircle(x + wheel, DECK - 4, 3, Color.LIGHT_GRAY)
        }
        val engine = 98 + offset
        fillRect(engine, DECK - 26, 46, 19, ENGINE)
        fillRect(engine + 28, DECK - 36, 18, 10, ENGINE)
        fillRect(engine + 32, DECK - 33, 9, 6, GOLD)
        fillRect(engine + 6, DECK - 35, 7, 9, Color.GRAY)
        for (wheel in listOf(8, 22, 38)) fillCircle(engine + wheel, DECK - 5, 4, Color.LIGHT_GRAY)
        if (tick - viewStart < 200 && (tick - viewStart) % 6 == 0) puffs += Puff(engine + 9.0, DECK - 40.0, 30)

        drawCrane(220 + craneSwing(), 86)
        // until the storm strikes, every barcode is as it was printed
        val codes = if (stormStruck) barcodes else printedBarcodes
        pierContainers().forEach { drawContainer(it.x, it.y, codes[it.barcode], it.paint, jitter = true) }

        centered(38, "PERILOUS PIER", GOLD, 2)
        centered(58, "ADVENT OF CODE 2026 - DAY 4", Color.LIGHT_GRAY)
    }

    private fun drawPrinter() {
        // the instructions inside the printer
        fillRect(20, 72, 92, 54, METAL)
        drawRect(20, 72, 92, 54, Color.LIGHT_GRAY)
        drawString(42, 76, "PRINT", Color.BLACK)
        val instructions = "gvo"
        instructions.forEachIndexed { i, c ->
            val active = printed in 1..13 && (printed - 1) % instructions.length == i
            fillRect(36 + i * 22, 90, 16, 18, colorOf(c))
            drawString(40 + i * 22, 95, "$c", Color.BLACK)
            if (active) drawRect(34 + i * 22, 88, 20, 22, Color.WHITE)
        }
        fillCircle(30, 117, 3, if (tick / 10 % 2 == 0) OK else METAL)
        fillRect(112, 118, 6, 16, Color.GRAY)

        // the barcode tape
        fillRect(118, 118, 8 + printed * 13, 26, Color.WHITE)
        repeat(printed) { i ->
            fillRect(122 + i * 13, 121, 11, 20, colorOf(instructions[i % instructions.length]))
        }
        for (x in listOf(24, 100)) fillRect(x, 126, 8, DECK - 126, Color.GRAY)
    }

    private fun drawBig(x: Int, y: Int, color: Char, w: Int, h: Int, repairedMark: Boolean = false) {
        if (color == '?') {
            fillRect(x, y, w, h, UNKNOWN)
            drawString(x + (w - 8) / 2 + 1, y + (h - 8) / 2 + 1, "?", Color.WHITE)
        } else {
            fillRect(x, y, w, h, colorOf(color))
            if (repairedMark) drawRect(x, y, w, h, Color.WHITE)
        }
    }

    private fun drawIdea() {
        if (ideaStage >= 1) {
            centered(24, "AH, HERE'S AN IDEA: LET'S", Color.WHITE)
            centered(35, "FILL EVERY ? WITH A COLOR...", Color.WHITE)
        }
        // once the idea is born, the question marks start trying on colors
        val left = (WIDTH - GUESS_CODE.length * 28) / 2 + 2
        GUESS_CODE.forEachIndexed { i, c ->
            val x = left + i * 28
            val trying = c == '?' && ideaStage >= 3
            drawBig(x, 58, if (trying) COLORS_OF_BARCODES[(tick / 9 + i * 2) % 6] else c, 24, 30)
            if (c == '?' && ideaStage >= 1 && tick / 8 % 2 == 0) drawRect(x - 2, 56, 28, 34, Color.WHITE)
        }
        if (ideaStage >= 2) {
            centered(104, "THERE ARE SIX TO CHOOSE FROM:", Color.LIGHT_GRAY)
            COLORS_OF_BARCODES.forEachIndexed { i, c -> fillRect(95 + i * 22, 118, 18, 14, colorOf(c)) }
        }
        if (ideaStage >= 3) {
            centered(146, "SO LET'S TRY THEM!", GOLD)
            centered(158, "THAT CALLS FOR RECURSION!", TERM)
        }
    }

    private fun drawWorks() {
        centered(36, "IT WORKS!", OK, 3)
        centered(66, "$checks CHECKS FOR ${GUESS_CODE.length} COLORS", Color.LIGHT_GRAY)
        if (thought >= 1) {
            centered(88, "NOW LET'S CALCULATE", Color.WHITE)
            centered(100, "THE SOLUTION...", Color.WHITE)
        }
        if (thought >= 2) {
            centered(128, "...AND HOPE IT WORKS", GOLD)
            centered(140, "FOR PART 2, TOO!", GOLD)
        }
    }

    private fun branchX(color: Int) = 76 + color * 30
    private fun branchY(level: Int) = 109 + level * 20

    private fun drawGuess() {
        val left = (WIDTH - GUESS_CODE.length * 24) / 2 + 28
        // from top to bottom: the instructions, what they print, and the barcode to compare with
        drawString(4, 29, "INSTRUCTIONS", GOLD)
        drawString(4, 47, "PRINTS", Color.LIGHT_GRAY)
        drawString(4, 65, "BARCODE", Color.LIGHT_GRAY)

        // the spot whose color has just been chosen
        val newest = newestSpot()
        GUESS_CODE.forEachIndexed { i, c ->
            val x = left + i * 24
            // only as many instructions as there are - nothing is waiting to be filled in
            if (i < attempt.length) drawBig(x, 26, attempt[i], 20, 14)
            if (attempt.isNotEmpty() && i == newest && tick / 5 % 2 == 0) drawRect(x - 2, 24, 24, 18, Color.WHITE)
            drawBig(x, 62, c, 20, 14)

            if (attempt.isEmpty() || i >= printedCells) return@forEachIndexed
            val printed = attempt[i % attempt.length]
            drawBig(x, 44, printed, 20, 14)
            if (judged && c != '?' && c != printed) {
                drawRect(x - 2, 42, 24, 36, FIRE)
                drawString(x + 6, 78, "X", FIRE)
            }
        }
        // the instructions end here, everything after is repetition
        if (attempt.isNotEmpty() && attempt.length < GUESS_CODE.length && printedCells > attempt.length) {
            val x = left + attempt.length * 24 - 3
            drawLine(x, 41, x, 59, Color.WHITE, Pattern.DOTTED)
        }
        if (tries > 0) drawString(280, 38, "CHECK", Color.GRAY)
        if (tries > 0) drawString(280, 48, "$tries", Color.GRAY)
        narration.forEachIndexed { i, (text, color) -> centered(87 + i * 10, text, color) }
        drawBranches()
    }

    /** One row per question mark: what each of its six colors has come back with, and the shortest of those. */
    private fun drawBranches() {
        branchSpots.forEachIndexed { level, spot ->
            val y = branchY(level)
            if (neverReached && level > 0) {
                drawString(8, y + 5, "SPOT ${spot + 1}", METAL)
                drawString(104, y + 5, "NEVER REACHED", if (tick / 15 % 2 == 0) GOLD else Color.LIGHT_GRAY)
                return@forEachIndexed
            }
            val active = branched[level]
            drawString(8, y + 5, "SPOT ${spot + 1}", if (active) Color.WHITE else METAL)
            val shortest = if (active) results[level].filterNotNull().minOrNull() else null
            COLORS_OF_BARCODES.forEachIndexed { i, c ->
                val x = branchX(i)
                val reached = active && i <= chosen[level]
                fillRect(x, y, 22, 8, if (reached) colorOf(c) else gradientColor(colorOf(c), NIGHT, 0.75))
                if (active && i == chosen[level] && results[level][i] == null) drawRect(x - 2, y - 2, 26, 12, Color.WHITE)
                val result = if (active) results[level][i] else null
                if (result != null) drawString(x + 7, y + 10, "$result", if (result == shortest) OK else Color.GRAY)
            }
            drawString(260, y + 5, "MIN ${shortest ?: "?"}", if (shortest != null) GOLD else METAL)
        }
        handUp?.let {
            val parent = it.fromRow - 1
            val targetX = branchX(chosen[parent].coerceAtLeast(0)) + 7
            val x = 292 + ((targetX - 292) * it.progress).roundToInt()
            val from = branchY(it.fromRow) + 5
            val y = from + ((branchY(parent) + 10 - from) * it.progress).roundToInt()
            fillRect(x - 3, y - 2, 14, 12, GOLD)
            drawString(x, y, "${it.length}", Color.BLACK)
        }
    }

    private fun drawContainers() {
        val current = repaired.coerceAtMost(barcodes.size - 1)
        for (i in barcodes.indices) {
            val (x, y) = containerPosition(i)
            if (y < CONTAINERS_TOP - 8 || y > DECK - 22) continue
            val code = barcodes[i]
            val shown = if (i < repaired) {
                val k = instructionsNeeded(code)
                code.indices.map { instructionOf(code, k, it % k).takeIf { c -> c != '?' } ?: 'r' }.joinToString("")
            } else code
            val paint = PAINTS[i % PAINTS.size]
            drawContainer(x, y, shown, if (i < repaired) gradientColor(paint, Color.BLACK, 0.5) else paint, jitter = true)
        }
        if (repaired < barcodes.size) {
            val (x, y) = containerPosition(current)
            drawRect(x - 2, y - 2, 52, 24, Color.WHITE)
            drawCrane(x + 24, (y - 3).coerceAtLeast(31))
        } else drawCrane(WIDTH / 2, 36)
    }

    private fun drawTile(i: Int, color: Color, dx: Int, dy: Int) {
        val tile = tiles[i]
        val x = tile.x.roundToInt() + dx
        val y = tile.y.roundToInt() + dy
        if (y in 24..GRID_BOTTOM) fillRect(x, y, 3, 3, color)
    }

    private fun drawGiant() {
        val dx = if (shake > 0) random.nextInt(-shake, shake + 1) else 0
        val dy = if (shake > 0) random.nextInt(-shake, shake + 1) else 0
        for (i in giant.indices) {
            val original = giant[i]
            val color = when {
                chaos && original == '?' -> colorOf(COLORS_OF_BARCODES.random(random))
                original != '?' -> colorOf(original)
                else -> UNKNOWN
            }
            drawTile(i, color, dx, dy)
        }
        if (width == 0) return
        if (measured) drawMeasure()

        // like in the small example: a green box around the columns that are fine, a red one around the clash
        val bottom = (GRID_TOP + (giant.length - 1) / width * PITCH + 3).coerceAtMost(GRID_BOTTOM + 1)
        if (checked > 0) drawRect(gridX(0, width) - 2, GRID_TOP - 2, checked * PITCH + 3, bottom - GRID_TOP + 4, OK)
        val clash = conflict
        if (clash != null) {
            val x = gridX(clash.column, width)
            drawRect(x - 1, GRID_TOP - 2, 5, bottom - GRID_TOP + 4, FIRE)
            for (i in listOf(clash.first, clash.second)) {
                val y = GRID_TOP + i / width * PITCH
                if (y <= GRID_BOTTOM) drawCircle(x + 1, y + 1, 4 + tick / 3 % 2, Color.WHITE)
            }
        }
    }

    private fun drawMeasure() {
        val left = gridX(0, answer2)
        val right = gridX(answer2 - 1, answer2) + 2
        val y = GRID_TOP + (giant.length - 1) / answer2 * PITCH + 10
        drawLine(left, y, right, y, GOLD)
        drawLine(left, y - 3, left, y + 3, GOLD)
        drawLine(right, y - 3, right, y + 3, GOLD)
        centered(y + 7, "$answer2", GOLD, 2)
    }

    private fun drawEureka() {
        // a light bulb, switched on as soon as it clicks
        val lit = thought > 0
        if (lit) for (ray in RAYS.indices) {
            val (dx, dy) = RAYS[ray]
            val r = 17 + (tick / 6 + ray) % 3
            drawLine(160 + dx * r / 10, 52 + dy * r / 10, 160 + dx * (r + 7) / 10, 52 + dy * (r + 7) / 10, GOLD)
        }
        fillCircle(160, 52, 12, if (lit) GOLD else METAL)
        fillRect(155, 63, 11, 8, Color.GRAY)
        for (y in 65..69 step 2) drawLine(155, y, 165, y, Color.DARK_GRAY)

        if (thought == 0) centered(100, "HMM...", Color.LIGHT_GRAY)
        if (thought >= 1) centered(88, "WAIT A MINUTE!", Color.WHITE, 2)
        if (thought >= 2) {
            centered(114, "NOBODY EVER ASKED", Color.LIGHT_GRAY)
            centered(126, "WHICH INSTRUCTIONS!", FIRE)
        }
        if (thought >= 3) {
            centered(146, "ALL WE NEED IS THE SHORTEST", GOLD)
            centered(158, "PATTERN LENGTH THAT FITS!", GOLD)
        }
        if (thought >= 2) centered(10, "THAT WAS A BIT RUSHED...", Color.GRAY)
    }

    private fun drawDemo() {
        val dx = if (shake > 0) random.nextInt(-shake, shake + 1) else 0
        val length = demoWidth
        val clash = demoConflict
        demoTiles.forEachIndexed { i, tile ->
            val x = tile.x.roundToInt() + dx
            val y = tile.y.roundToInt()
            drawBig(x, y, DEMO_CODE[i], 11, 10)
            if (clash != null && (i == clash.first || i == clash.second) && tick / 4 % 2 == 0)
                drawRect(x - 2, y - 2, 15, 14, Color.WHITE)
        }
        if (demoCut) {
            for (i in length until DEMO_CODE.length step length) {
                val x = demoX(i, DEMO_CODE.length) - 2
                drawLine(x, demoY(0) - 6, x, demoY(0) + 15, Color.WHITE, Pattern.DOTTED)
            }
        } else if (length > 0) {
            val bottom = demoY((DEMO_CODE.length - 1) / length) + 11
            for (column in 0 until length) {
                val color = when {
                    column < demoChecked -> OK
                    column == clash?.column -> FIRE
                    else -> continue
                }
                drawRect(demoX(column, length) - 1, demoY(0) - 2, 13, bottom - demoY(0) + 2, color)
            }
        }
        val top = 60
        panel.forEachIndexed { i, (text, color) -> drawString(184, top + i * 11, text, color) }
        demoColors.forEachIndexed { i, c -> drawBig(184 + i * 18, top + 33, c, 14, 16) }
        if (demoColors.isEmpty() && panel.getOrNull(2)?.first?.startsWith("COLUMN") == true)
            drawString(184, top + 37, "ONLY ?", Color.GRAY)
    }

    private fun drawParabolas() {
        // the opened container
        drawContainer(136, DECK - 20, "", PAINTS[0])
        fillRect(138, DECK - 20, 44, 3, Color.BLACK)
        drawLine(136, DECK - 20, 124, DECK - 32, PAINTS[0])
        drawLine(183, DECK - 20, 195, DECK - 32, PAINTS[0])
        for (parabola in parabolas) {
            parabola.progress += 0.012
            val from = (parabola.progress - 0.45).coerceAtLeast(0.0)
            var previous: Pair<Int, Int>? = null
            for (step in 0..20) {
                val s = from + (parabola.progress - from) * step / 20
                val point = (parabola.x + parabola.width * s * 1.4).roundToInt() to
                        (DECK - 22 - parabola.height * 4 * s * (1 - s)).roundToInt()
                previous?.let { if (point.second < DECK) drawLine(it, point, gradientColor(NIGHT, parabola.color, step / 20.0)) }
                previous = point
            }
            previous?.let { if (it.second < DECK) fillRect(it.first - 1, it.second - 1, 3, 3, Color.WHITE) }
        }
        parabolas.removeAll { it.progress > 1.6 }
    }

    private fun drawPuffs() {
        puffs.removeAll { it.life <= 0 }
        pixelMode = PixelMode.ALPHA
        for (puff in puffs) {
            puff.life--
            puff.y -= 0.5
            fillCircle(puff.x.roundToInt(), puff.y.roundToInt(), 2 + (40 - puff.life).coerceAtLeast(0) / 8, Color(160, 160, 170, (puff.life * 3).coerceIn(0, 110)))
        }
        pixelMode = PixelMode.NORMAL
    }

    private fun drawTexts() {
        floating.removeAll { it.life <= 0 }
        for (text in floating) {
            text.y -= 0.3
            text.life--
            boxed(text.x - text.text.length * 4, text.y.roundToInt(), text.text, text.color)
        }
        banner?.let { centered(4, it, Color.WHITE) }
        subtitle?.let {
            val y = when (view) {
                View.PIER -> 76
                View.PRINTER -> 40
                else -> 15
            }
            centered(y, it, GOLD)
        }
        if (view == View.PIER || view == View.PRINTER) return
        counter(8, "PART 1", if (total1 == 0) "???" else total1.toString(), part == 1)
        counter(176, "PART 2", total2?.toString() ?: "???", part == 2)
    }

    private fun counter(x: Int, title: String, value: String, active: Boolean) {
        drawString(x, 188, title, Color.LIGHT_GRAY)
        drawString(x + 56, 183, value, if (active) GOLD else Color.WHITE, scale = 2)
    }

    private fun colorOf(color: Char) = COLORS.getValue(color)

    private companion object {
        val COLORS = mapOf(
            'r' to Color(225, 55, 55),
            'o' to Color(255, 140, 30),
            'y' to Color(250, 220, 60),
            'g' to Color(60, 200, 90),
            'b' to Color(60, 120, 245),
            'v' to Color(170, 85, 225),
        )
        val COLOR_NAMES = mapOf(
            'r' to "RED", 'o' to "ORANGE", 'y' to "YELLOW", 'g' to "GREEN", 'b' to "BLUE", 'v' to "VIOLET",
        )
        val PAINTS = listOf(
            Color(150, 60, 45), Color(40, 100, 120), Color(120, 105, 45), Color(60, 110, 70), Color(90, 70, 130),
        )
        val NIGHT = Color(10, 12, 28)
        val STORM = Color(75, 75, 115)
        val STAR = Color(110, 110, 150)
        val SEA = Color(18, 45, 80)
        val FOAM = Color(90, 140, 180)
        val RAIN = Color(80, 105, 150)
        val WOOD = Color(130, 90, 55)
        val POST = Color(75, 52, 35)
        val CRANE = Color(200, 150, 40)
        val METAL = Color(75, 80, 95)
        val ENGINE = Color(165, 45, 45)
        val UNKNOWN = Color(85, 85, 95)
        val GOLD = Color(255, 205, 60)
        val OK = Color(80, 240, 120)
        val FIRE = Color(255, 90, 50)
        /** Technical terms always show up in this color. */
        val TERM = Color(90, 220, 255)

        /** Eight directions, scaled by ten. */
        val RAYS = listOf(0 to -10, 7 to -7, 10 to 0, 7 to 7, -7 to 7, -10 to 0, -7 to -7, 9 to -4)
    }
}

fun main(args: Array<String>) = visualize(args, "day04-visualization", sound = true) { recorder, mixer ->
    Day04Visualization(recorder = recorder, mixer = mixer)
}
