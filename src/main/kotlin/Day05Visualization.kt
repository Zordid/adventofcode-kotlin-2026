import de.zordid.kpge.FrameScope
import de.zordid.kpge.Sprite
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
import de.zordid.kpge.stage.approach
import de.zordid.kpge.stage.visualize
import java.awt.Color
import kotlin.math.roundToInt
import kotlin.math.sin
import visualization.DistantTrain
import visualization.drawTrain

private const val WIDTH = 320
private const val HEIGHT = 200
private const val FLOOR = 172

/** The buttons of the example everybody can read in the story - the real input is never shown. */
private val BUTTONS = listOf("9", "*9", "/2", "1->9", "oct", "bksp")

private const val PRESSES = 3
private const val LIMIT = 9999

/** The end of the video belongs to YouTube's end screen, which may cover up to its last 20 seconds. */
private const val END_SCREEN = 20 * FPS

private const val MUSIC_VOLUME = 0.4

/** The board of all displays: a hundred in each row, one row for every hundred. */
private const val BOARD_X = 8
private const val BOARD_Y = 36

/** The place for the waiting calls, right of the board. */
private const val PILE_X = 224
private const val PILE_WIDTH = 88
private const val PILE_TOP = 38
private const val PILE_BOTTOM = 136
private const val PLATE_HEIGHT = 9
private const val FITTING_PLATES = (PILE_BOTTOM - PILE_TOP) / PLATE_HEIGHT

/** How deep the plain function gets in the video before its pile reaches the top. */
private const val FULL_PILE = 400

/** How many times the deepest pile of the search would fit into the heap as drawn - in reality far more. */
private const val HEAP_HEADROOM = 6

private fun pressButton(display: Int, button: String): Int = when {
    button == "bksp" -> display.toString().dropLast(1).ifEmpty { "0" }.toInt()
    button == "oct" -> display.toString(8).toInt()
    button.startsWith('*') -> display * button.drop(1).toInt()
    button.startsWith('/') -> display / button.drop(1).toInt()
    "->" in button -> display.toString().replace(button[0], button[3]).toInt()
    else -> (display.toString() + button).toInt()
}

class Day05Visualization(
    recorder: VideoRecorder? = null,
    mixer: Mixer? = null,
) : Visualization("Rhythmic Factory", recorder, mixer, recordedEpilogue = END_SCREEN) {

    private enum class View { FACTORY, MICROWAVE, TREE, BOARD, CODE }

    /** One press of the three-press search: [index] counts the nodes of its [level] from left to right. */
    private class Move(val level: Int, val index: Int, val button: Int, val from: Int, val to: Int, val isNew: Boolean)

    private enum class Outcome { NEW, SEEN, TOO_BIG }

    /** What happens in the endless search: a button is tried, or a call is finished and returns. */
    private sealed interface Event {
        class Tried(val from: Int, val button: Int, val to: Int, val outcome: Outcome) : Event
        class Returned(val display: Int) : Event
    }

    private class Falling(var x: Double, var y: Double, var dx: Double, var dy: Double, val color: Color)
    private class Smoke(var x: Double, var y: Double, var life: Int)

    private val moves: List<Move> = buildList {
        val seen = mutableSetOf(0)
        fun explore(level: Int, index: Int, display: Int) {
            if (level == PRESSES) return
            BUTTONS.forEachIndexed { b, button ->
                val next = pressButton(display, button)
                val child = index * BUTTONS.size + b
                add(Move(level + 1, child, b, display, next, seen.add(next)))
                explore(level + 1, child, next)
            }
        }
        explore(0, 0, 0)
    }

    private val events: List<Event> = buildList {
        val seen = mutableSetOf(0)
        val explore = DeepRecursiveFunction<Int, Unit> { display ->
            BUTTONS.forEachIndexed { b, button ->
                val next = pressButton(display, button)
                val outcome = when {
                    next > LIMIT -> Outcome.TOO_BIG
                    seen.add(next) -> Outcome.NEW
                    else -> Outcome.SEEN
                }
                add(Event.Tried(display, b, next, outcome))
                if (outcome == Outcome.NEW) callRecursive(next)
            }
            add(Event.Returned(display))
        }
        explore(0)
    }

    private val answer1 = (moves.map { it.to } + 0).toSet().sum()
    private val reachable = events.filterIsInstance<Event.Tried>().filter { it.outcome == Outcome.NEW }.map { it.to } + 0
    private val answer2 = reachable.sum()
    private val deepest = events.runningFold(1) { depth, event ->
        when {
            event is Event.Returned -> depth - 1
            event is Event.Tried && event.outcome == Outcome.NEW -> depth + 1
            else -> depth
        }
    }.max()

    private var view = View.FACTORY
    private var banner: String? = null
    private var subtitle: String? = null
    private var lines = listOf<Pair<String, Color>>()
    private var total1: Int? = null
    private var total2: Int? = null
    private var showCounters = false
    private var shake = 0
    private var alarm = 0.0

    // microwave
    private var display = "0"
    private var pressed = -1
    private var flash = 0.0
    private var cooking = false

    // factory
    private val smoke = mutableListOf<Smoke>()
    private var lunch = false

    // the train, in the distance: it is what this year's journey is about
    private val train = DistantTrain(stop = 112.0, rail = 99, cargo = MAGIC, start = WIDTH + 10.0)

    // three presses
    private val tree = List(PRESSES + 1) { level -> IntArray(pow(BUTTONS.size, level)) }
    private val path = IntArray(PRESSES + 1)
    private val pathButtons = IntArray(PRESSES + 1)
    private var level = 0
    private val found = mutableListOf(0)
    private var presses = 0
    private var latest = -1
    private var summed = 0

    // endless search
    private val lit = BooleanArray(LIMIT + 1)
    private val stack = mutableListOf(0)
    private var cursor = 0
    private var tries = 0
    private var news = 0
    private var again = 0
    private var tooBig = 0
    private var maxDepth = 1
    private var onHeap = false
    private var plates = true
    /** How far the view onto the plates has moved up to follow the top of the pile, in pixels. */
    private var pileScroll = 0.0
    private var toppled = false
    private val falling = mutableListOf<Falling>()
    private var sumRow = -1
    private var current = 0
    private var currentColor = Color.WHITE
    private var boardRows = 0
    private var pointed: Int? = null

    // code
    private var codeStage = 0
    private var shelf = 0.0
    /** From a schematic comparison (0) to stack and heap drawn to scale (1). */
    private var zoom = 0.0

    override val sparkStyle = SparkStyle(spread = 1.6, lift = 2.0, life = 10 until 35)

    override val musicVolume get() = MUSIC_VOLUME

    override suspend fun FrameScope.story() {
        factory()
        theButtons()
        threePresses()
        itWorks()
        allThePresses()
        plainRecursion()
        deepRecursion()
        wholeBoard()
        finale()
    }

    private fun enter(next: View) {
        view = next
        clearPopups()
        subtitle = null
        lines = emptyList()
    }

    private suspend fun FrameScope.factory() {
        enter(View.FACTORY)
        chapter("The factory")
        scene("Arriving by train")
        music(Tunes.factory)
        banner = "THE RHYTHMIC FACTORY"
        subtitle = "OUT OF THE MOUNTAIN PASS..."
        // the train slows down, and so does the chugging
        DistantTrain.arrivalChugs.forEach { play(Effects.chug, it.volume, it.delay) }
        play(Effects.whistle, 0.6, 30)
        play(Effects.hiss, 0.6, 240)
        animate(280)

        scene("Magic smoke")
        subtitle = "TANKS FULL OF MAGIC SMOKE"
        play(Effects.hiss)
        animate(130)

        scene("Lunch time")
        lunch = true
        subtitle = "BUT THE ELVES ARE HUNGRY..."
        play(Effects.thought)
        animate(60)
        popup(283, 134, "HOW LONG?", plate = true, frames = 90, rise = 0.25)
        play(Sfx.beep(1), delayFrames = 10)
        play(Sfx.beep(3), delayFrames = 25)
        animate(110)
    }

    private suspend fun FrameScope.theButtons() {
        enter(View.MICROWAVE)
        chapter("The fancy microwave")
        scene("Unusual buttons")
        banner = "A VERY FANCY MICROWAVE"
        subtitle = "THE SCREEN STARTS AT 0"
        animate(140)

        val demo = listOf(
            0 to ("[9] APPENDS A 9" to "(A LEADING 0 DISAPPEARS)"),
            1 to ("[*9] MULTIPLIES BY 9" to "9 x 9"),
            2 to ("[/2] DIVIDES BY 2" to "81 / 2, ROUNDED DOWN"),
            0 to ("[9] APPENDS A 9 AGAIN" to "40 BECOMES 409"),
            4 to ("[oct] REWRITES IT IN OCTAL" to "409 = 6x64 + 3x8 + 1"),
            3 to ("[1->9] REPLACES EVERY 1 BY 9" to "631 BECOMES 639"),
            5 to ("[bksp] REMOVES THE LAST DIGIT" to "639 BECOMES 63"),
        )
        val names = listOf("Append", "Multiply", "Divide", "Append again", "Octal", "Replace", "Backspace")
        var value = 0
        demo.forEachIndexed { i, (button, text) ->
            scene(names[i])
            subtitle = null
            lines = listOf(text.first to Color.WHITE)
            animate(45)
            value = pressButton(value, BUTTONS[button])
            pressOnMicrowave(button, value)
            lines = listOf(text.first to Color.WHITE, text.second to TERM)
            animate(100)
        }
    }

    private fun pressOnMicrowave(button: Int, value: Int) {
        pressed = button
        flash = 1.0
        display = value.toString()
        play(Sfx.beep(button))
        burst(224, 54, 8, GREEN)
    }

    private suspend fun FrameScope.threePresses() {
        enter(View.TREE)
        showCounters = true
        chapter("Part 1: three presses")
        scene("The question")
        banner = "PART 1: AT MOST 3 PRESSES"
        subtitle = "WHICH NUMBERS CAN APPEAR?"
        music(Tunes.curious)
        animate(130)
        subtitle = "TRY EVERY BUTTON, THEN EVERY BUTTON..."
        lines = listOf("EACH PRESS CALLS THE SAME FUNCTION:" to Color.WHITE, "RECURSION" to TERM)
        animate(170)
        lines = emptyList()

        scene("Down to three presses")
        subtitle = "ALL THE WAY DOWN FIRST"
        var next = 0
        repeat(3) {
            apply(moves[next++], loud = true)
            animate(55)
        }
        subtitle = "THREE PRESSES: GO BACK ONE STEP"
        lines = listOf("BACKTRACKING" to TERM)
        play(Effects.back)
        animate(70)
        lines = emptyList()

        scene("The next button")
        repeat(5) {
            apply(moves[next++], loud = true)
            if (!moves[next - 1].isNew) subtitle = "SAME NUMBER AGAIN: THE SET KEEPS ONE"
            else subtitle = "...AND TRY THE NEXT BUTTON"
            animate(55)
        }
        repeat(14) {
            apply(moves[next++], loud = true)
            subtitle = "EVERY NUMBER GOES INTO A SET"
            animate(18)
        }

        scene("Time warp")
        subtitle = "TIME WARP!"
        music(Tunes.busy)
        var batch = 1
        var frame = 0
        while (next < moves.size) {
            repeat(batch) { if (next < moves.size) apply(moves[next++], loud = false) }
            if (frame % 3 == 0) play(Effects.rising(next / moves.size.toDouble()), 0.7)
            animate(2)
            if (++frame % 12 == 0 && batch < 4) batch++
        }
        animate(40)

        scene("Add them up")
        level = 0
        subtitle = "$presses PRESSES, ${found.size} DIFFERENT NUMBERS"
        music(null)
        animate(120)
        subtitle = "NOW ADD THEM UP"
        for (i in found.indices) {
            latest = found.sorted()[i]
            summed += latest
            total1 = summed
            play(Effects.coin, 0.5)
            animate(7)
        }
        latest = -1
    }

    private fun apply(move: Move, loud: Boolean) {
        level = move.level
        path[level] = move.to
        pathButtons[level] = move.button
        tree[level][move.index] = if (move.isNew) 1 else 2
        presses++
        if (move.isNew) found += move.to
        latest = move.to
        if (loud) {
            play(Sfx.beep(move.button))
            if (move.isNew) {
                play(Effects.coin, 0.6, 8)
                burst(pathX(level), 86, 8, GOLD)
            } else {
                play(Effects.back, 0.5, 8)
            }
        }
    }

    private suspend fun FrameScope.itWorks() {
        chapter("It works!")
        scene("The example matches")
        banner = "IT WORKS!"
        subtitle = "THE SUM IS $answer1, JUST AS EXPECTED"
        play(Effects.fanfare)
        repeat(4) {
            burst(random.nextInt(50, 270), random.nextInt(40, 110), 25, GOLD)
            animate(18)
        }
        animate(90)
        subtitle = "ONLY 3 CALLS DEEP: NOTHING TO WORRY"
        animate(120)
    }

    private suspend fun FrameScope.allThePresses() {
        enter(View.MICROWAVE)
        chapter("Part 2: any number of presses")
        scene("The code is compiling")
        banner = "PART 2: THE CODE IS COMPILING..."
        subtitle = "SO PRESS AS OFTEN AS YOU LIKE!"
        music(Tunes.thinking)
        cooking = true
        display = "0"
        pressed = -1
        animate(150)

        scene("Four digits only")
        cooking = false
        banner = "PART 2: FOUR DIGITS ONLY"
        subtitle = "THE SCREEN SHOWS AT MOST 4 DIGITS"
        display = "4096"
        animate(90)
        lines = listOf("4096 [*2]" to Color.WHITE)
        display = "8192"
        play(Sfx.beep(1))
        animate(80)
        lines = listOf("8192 [*2] WOULD BE 16384" to Color.WHITE)
        animate(60)
        lines = listOf("8192 [*2] WOULD BE 16384" to Color.WHITE, "TOO BIG: THE BUTTON DOES NOTHING" to FIRE)
        play(Effects.nope)
        shake = 3
        animate(10)
        shake = 0
        animate(110)

        scene("How deep will it get?")
        display = "0"
        banner = "PART 2: NO PRESS COUNT ANYMORE"
        subtitle = "HMM... HOW DEEP WILL THAT GET?"
        lines = emptyList()
        play(Effects.thought)
        animate(150)

        scene("Running in circles")
        banner = "CHALLENGE: WHEN TO STOP?"
        subtitle = null
        repeat(3) {
            pressOnMicrowave(0, 9)
            lines = listOf("0 [9] GIVES 9" to Color.WHITE)
            animate(35)
            pressOnMicrowave(5, 0)
            lines = listOf("9 [bksp] GIVES 0" to Color.WHITE, "...AND AROUND WE GO!" to FIRE)
            animate(35)
        }
        subtitle = "THIS WOULD NEVER END"
        play(Effects.nope)
        animate(90)

        scene("Remember every display")
        banner = "ONLY GO ON FROM NEW NUMBERS"
        subtitle = "REMEMBER WHAT HAS BEEN SEEN"
        lines = listOf("AT MOST 10000 DIFFERENT DISPLAYS" to Color.WHITE, "SO THE SEARCH MUST END" to GREEN)
        play(Effects.fits)
        animate(200)
    }

    private fun resetSearch() {
        lit.fill(false)
        lit[0] = true
        stack.clear()
        stack += 0
        cursor = 0
        tries = 0
        news = 0
        again = 0
        tooBig = 0
        maxDepth = 1
        current = 0
        currentColor = Color.WHITE
        toppled = false
        falling.clear()
        plates = true
        pileScroll = 0.0
    }

    /** Takes the next step of the endless search. */
    private fun step(): Event {
        val event = events[cursor++]
        when (event) {
            is Event.Tried -> {
                tries++
                current = event.to
                when (event.outcome) {
                    Outcome.NEW -> {
                        news++
                        lit[event.to] = true
                        stack += event.to
                        maxDepth = maxOf(maxDepth, stack.size)
                        currentColor = GREEN
                    }
                    Outcome.SEEN -> {
                        again++
                        currentColor = Color.GRAY
                    }
                    Outcome.TOO_BIG -> {
                        tooBig++
                        currentColor = FIRE
                    }
                }
            }
            is Event.Returned -> stack.removeAt(stack.lastIndex)
        }
        return event
    }

    private fun describe(event: Event) = when (event) {
        is Event.Tried -> listOf(
            "EXPLORE(${event.from}): [${BUTTONS[event.button]}] -> ${event.to}" to Color.WHITE,
            when (event.outcome) {
                Outcome.NEW -> "NEW! CALL EXPLORE(${event.to})" to GREEN
                Outcome.SEEN -> "SEEN BEFORE: SKIP IT" to Color.LIGHT_GRAY
                Outcome.TOO_BIG -> "TOO BIG: THE BUTTON DOES NOTHING" to FIRE
            },
        )
        is Event.Returned -> listOf(
            "EXPLORE(${event.display}): ALL BUTTONS TRIED" to Color.WHITE,
            "RETURN TO THE WAITING CALL" to TERM,
        )
    }

    private fun sound(event: Event) {
        when (event) {
            is Event.Tried -> {
                play(Sfx.beep(event.button), 0.8)
                when (event.outcome) {
                    Outcome.NEW -> play(Effects.clack, 0.9, 10)
                    Outcome.SEEN -> play(Effects.back, 0.5, 10)
                    Outcome.TOO_BIG -> play(Effects.nope, 0.7, 10)
                }
            }
            is Event.Returned -> play(Effects.back)
        }
    }

    private suspend fun FrameScope.plainRecursion() {
        enter(View.BOARD)
        resetSearch()
        onHeap = false
        chapter("Part 2: a plain function")
        scene("The board of all displays")
        banner = "ALL POSSIBLE DISPLAYS"
        music(Tunes.curious)
        introduceBoard()

        scene("The call stack")
        banner = "THE SAME RECURSION, NO PRESS COUNT"
        subtitle = "NOW SEARCH THROUGH THEM"
        animate(80)
        lines = listOf("EVERY CALL WAITS FOR THE CALLS IT MAKES" to Color.WHITE, "THEY PILE UP ON THE CALL STACK" to TERM)
        animate(200)

        scene("One call after the other")
        subtitle = "STEP BY STEP"
        repeat(10) {
            val event = step()
            lines = describe(event)
            sound(event)
            if (event is Event.Tried && event.outcome == Outcome.NEW) burst(dotX(event.to), dotY(event.to), 6, GREEN)
            animate(if (it < 5) 75 else 50)
        }

        scene("Faster")
        subtitle = "FASTER!"
        music(Tunes.busy)
        repeat(24) {
            val event = step()
            lines = describe(event)
            if (it % 2 == 0) sound(event)
            animate(9)
        }

        scene("The pile grows")
        subtitle = "AND THE PILE KEEPS GROWING"
        lines = listOf("NEW NUMBERS LEAD TO NEW NUMBERS:" to Color.WHITE, "DEPTH FIRST, DEEPER AND DEEPER" to TERM)
        plates = false
        var batch = 1
        var frame = 0
        while (stack.size < FULL_PILE && cursor < events.size) {
            var n = 0
            while (n < batch && stack.size < FULL_PILE && cursor < events.size) {
                step()
                n++
            }
            val fill = stack.size / FULL_PILE.toDouble()
            if (frame % 4 == 0) play(Effects.rising(fill), 0.8)
            if (fill > 0.7) {
                alarm = 1.0
                shake = 1 + ((fill - 0.7) * 8).toInt()
                if (frame % 24 == 0) play(Effects.alarm, fill * 0.7)
            }
            animate(1)
            if (++frame % 25 == 0 && batch < 4) batch++
        }

        scene("Stack overflow")
        music(null)
        toppled = true
        repeat(60) {
            falling += Falling(
                random.nextDouble(PILE_X.toDouble(), PILE_X + PILE_WIDTH - 20.0),
                random.nextDouble(PILE_TOP.toDouble(), PILE_BOTTOM.toDouble()),
                random.nextDouble(-4.0, 1.5), random.nextDouble(-3.5, 0.5),
                if (it % 3 == 0) FIRE else PLATE,
            )
        }
        play(Effects.kaboom, 0.75)
        repeat(8) { burst(random.nextInt(220, 310), random.nextInt(40, 130), 30, if (it % 2 == 0) FIRE else GOLD) }
        banner = "STACK OVERFLOW!"
        subtitle = null
        lines = listOf("java.lang.StackOverflowError" to FIRE)
        shake = 6
        animate(25)
        shake = 2
        animate(25)
        shake = 0
        animate(100)
        lines = listOf(
            "java.lang.StackOverflowError" to FIRE,
            "THE CALL STACK IS TOO SMALL FOR THAT" to Color.WHITE,
        )
        animate(150)
        alarm = 0.0
    }

    /** What the big board shows: every display the microwave could ever have, a hundred in each row. */
    private suspend fun FrameScope.introduceBoard() {
        boardRows = 0
        lit[0] = false
        subtitle = "THE SCREEN CAN SHOW 0 TO $LIMIT"
        animate(60)
        while (boardRows < 100) {
            boardRows += 1
            lines = listOf("${boardRows * 100} DISPLAYS" to Color.WHITE)
            if (boardRows % 4 == 0) play(Effects.sweep, 0.3 + boardRows / 200.0)
            animate(1)
        }
        lines = listOf("ONE DOT FOR EVERY POSSIBLE DISPLAY" to Color.WHITE, "100 IN EACH ROW" to TERM)
        play(Effects.thought)
        animate(150)

        scene("Finding a display")
        for (n in listOf(0, 99, 100, 4096, LIMIT)) {
            pointed = n
            lines = listOf("THIS DOT IS THE DISPLAY $n" to Color.WHITE)
            play(Effects.tick)
            animate(if (n == 4096) 100 else 60)
        }
        pointed = 4096
        lit[4096] = true
        lines = listOf("A DOT TURNS GREEN" to GREEN, "ONCE ITS NUMBER HAS BEEN SEEN" to Color.WHITE)
        play(Effects.fits)
        burst(dotX(4096), dotY(4096), 20, GREEN)
        animate(150)
        pointed = null
        lit[4096] = false
        lit[0] = true
        lines = listOf("AT THE START, ONLY 0 HAS BEEN SEEN" to GREEN)
        burst(dotX(0), dotY(0), 12, GREEN)
        animate(110)
        lines = emptyList()
    }

    private suspend fun FrameScope.deepRecursion() {
        enter(View.CODE)
        chapter("A tool waiting in Kotlin")
        scene("The plain function")
        banner = "THE LOGIC IS FINE"
        subtitle = "ONLY THE PILE NEEDS MORE ROOM"
        codeStage = 0
        shelf = 0.0
        zoom = 0.0
        music(Tunes.thinking)
        animate(230)

        scene("DeepRecursiveFunction")
        banner = "DeepRecursiveFunction"
        subtitle = "PART OF KOTLIN'S STANDARD LIBRARY"
        codeStage = 1
        play(Effects.thought)
        play(Effects.fits, delayFrames = 20)
        animate(250)

        scene("Where the calls wait")
        banner = "SAME RECURSION, ANOTHER PLACE"
        subtitle = "WAITING CALLS MOVE TO THE HEAP"
        codeStage = 2
        repeat(5) { play(Effects.clack, 0.8, 20 + it * 14) }
        animate(120)
        lines = listOf("THE CALL STACK: SMALL AND FIXED" to FIRE, "THE HEAP: PLENTY OF ROOM" to GREEN)
        play(Effects.thought)
        animate(180)

        scene("How big is the heap?")
        banner = "HOW BIG IS THAT HEAP, REALLY?"
        subtitle = "TYPICAL JVM DEFAULTS, DRAWN TO SCALE"
        lines = emptyList()
        codeStage = 3
        repeat(8) { play(Effects.rising(it / 8.0), 0.8, it * 7) }
        animate(110)
        lines = listOf("CALL STACK: ABOUT 2 MB" to FIRE)
        play(Effects.nope)
        animate(90)
        lines = listOf("CALL STACK: ABOUT 2 MB" to FIRE, "HEAP: SEVERAL GB" to GREEN)
        play(Effects.fits)
        animate(110)
        subtitle = "THOUSANDS OF TIMES AS MUCH ROOM!"
        play(Effects.fanfare, 0.8)
        burst(190, 90, 40, GREEN)
        animate(220)
    }

    private suspend fun FrameScope.wholeBoard() {
        enter(View.BOARD)
        resetSearch()
        boardRows = 100
        onHeap = true
        chapter("Part 2: the whole board")
        scene("Once more")
        banner = "ONCE MORE, WITH THE HEAP"
        subtitle = "NOW THE CALLS MAY PILE UP"
        music(Tunes.busy)
        repeat(12) {
            val event = step()
            lines = describe(event)
            sound(event)
            animate(14)
        }

        scene("Time warp")
        subtitle = "TIME WARP!"
        lines = emptyList()
        plates = false
        val tail = 30
        var batch = 2
        var frame = 0
        var passed = false
        var bottomShown = false
        while (cursor < events.size - tail) {
            repeat(batch) {
                if (cursor < events.size - tail) {
                    step()
                    if (!bottomShown && stack.size == deepest) {
                        bottomShown = true
                        deepestPoint()
                    }
                }
            }
            if (frame % 4 == 0) play(Effects.rising(stack.size / deepest.toDouble()), 0.7)
            if (!passed && stack.size > FULL_PILE) {
                passed = true
                popup(PILE_X + PILE_WIDTH / 2, 100, "NO PROBLEM!", GREEN, frames = 100, plate = true)
                play(Effects.fits)
            }
            animate(1)
            if (++frame % 8 == 0 && batch < 120) batch += 1 + batch / 12
        }

        scene("Back to the very first call")
        subtitle = "THE LAST CALLS RETURN, ONE BY ONE"
        plates = true
        music(null)
        while (cursor < events.size) {
            val event = step()
            lines = if (stack.isEmpty()) listOf("EXPLORE(0) RETURNS: ALL DONE!" to GREEN) else describe(event)
            sound(event)
            animate(14)
        }
        animate(60)

        scene("What it took")
        banner = "EVERY REACHABLE DISPLAY FOUND"
        subtitle = "${news + 1} NUMBERS, UP TO $maxDepth CALLS DEEP"
        lines = listOf("$tries PRESSES TRIED:" to Color.WHITE, "$news NEW, $again SEEN, $tooBig TOO BIG" to TERM)
        play(Effects.fits)
        animate(250)

        scene("The sum")
        subtitle = "NOW ADD THEM ALL UP"
        lines = emptyList()
        var sum = 0
        for (row in 0..LIMIT / 100) {
            sumRow = row
            for (n in row * 100 until row * 100 + 100) if (lit[n]) sum += n
            total2 = sum
            if (row % 3 == 0) play(Effects.sweep, 0.4 + row / 200.0)
            animate(2)
        }
        sumRow = -1
        subtitle = "PART 2 SOLVED!"
        play(Effects.fanfare, delayFrames = 10)
        repeat(5) {
            burst(random.nextInt(30, 290), random.nextInt(40, 130), 30, GOLD)
            animate(18)
        }
        animate(100)
    }

    /** Holds the search where the most calls are waiting, each of them one press further from the start. */
    private suspend fun FrameScope.deepestPoint() {
        scene("The deepest point")
        clearPopups()
        subtitle = "THE DEEPEST POINT OF THE SEARCH"
        pointed = stack.last()
        lines = listOf("$deepest CALLS WAITING AT ONCE" to TERM)
        play(Effects.ding)
        animate(100)
        lines = listOf(
            "$deepest CALLS WAITING AT ONCE" to TERM,
            "${deepest - 1} PRESSES IN A ROW LED TO ${stack.last()}" to Color.WHITE,
        )
        play(Effects.thought)
        animate(170)
        subtitle = "NOT THE SHORTEST WAY TO GET THERE..."
        lines = listOf("...JUST THE PATH THE SEARCH TOOK:" to Color.WHITE, "DEPTH FIRST" to TERM)
        play(Effects.thought)
        animate(170)
        pointed = null
        lines = emptyList()
        scene("Winding back up")
        subtitle = "TIME WARP!"
    }

    private suspend fun FrameScope.finale() {
        enter(View.FACTORY)
        chapter("See you tomorrow")
        scene("Lunch is ready")
        banner = "LUNCH IS READY!"
        subtitle = "ONE SET, ONE RECURSION, TWO ANSWERS"
        display = "99"
        lunch = true
        train.takeOnCargo()
        music(Tunes.factory)
        play(Effects.ding)
        play(Effects.ding, 0.8, 30)
        play(Effects.ding, 0.6, 60)
        popup(158, 74, "LOADING THE SMOKE", MAGIC, frames = 150, plate = true, rise = 0.0)
        animate(220)
        scene("See you tomorrow")
        banner = "SEE YOU TOMORROW!"
        subtitle = null
        play(Effects.fanfare, 0.8)
        // and the journey goes on
        train.leave()
        play(Effects.whistle, 0.7, 50)
        DistantTrain.departureChugs.forEach { play(Effects.chug, it.volume, it.delay) }
        epilogue { frame ->
            if (frame % 70 == 0) burst(random.nextInt(20, 300), random.nextInt(34, 80), 25, GOLD)
        }
    }

    override fun update() {
        flash = (flash - 0.04).coerceAtLeast(0.0)
        shelf = shelf.approach(if (codeStage >= 2) 1.0 else 0.0, 0.04)
        zoom = zoom.approach(if (codeStage == 3) 1.0 else 0.0, 0.05)
        val above = (stack.size - FITTING_PLATES).coerceAtLeast(0) * PLATE_HEIGHT
        pileScroll = pileScroll.approach(if (plates) above.toDouble() else 0.0, 0.25)
        if (view == View.FACTORY && tick % 5 == 0) {
            smoke += Smoke(30.0 + random.nextInt(-4, 5), 76.0, 80)
            smoke += Smoke(74.0 + random.nextInt(-4, 5), 76.0, 70)
        }
        smoke.forEach {
            it.life--
            it.y -= 0.5
            it.x += sin(it.y * 0.09) * 0.4
        }
        smoke.removeAll { it.life <= 0 }
        if (view == View.FACTORY) train.update(tick)
        falling.forEach {
            it.x += it.dx
            it.y += it.dy
            it.dy += 0.18
            if (it.y > FLOOR - 4) {
                it.y = FLOOR - 4.0
                it.dx = 0.0
                it.dy = 0.0
            }
        }
    }

    private val backdrop get() = gradientColor(WALL, DANGER, alarm * (0.5 + 0.5 * sin(tick * 0.3)) * 0.6)

    override fun render() {
        val jolt = if (shake > 0) (if (tick % 2 == 0) shake else -shake) / 2 else 0
        clear(backdrop)
        drawFloor()
        when (view) {
            View.FACTORY -> drawFactory()
            View.MICROWAVE -> drawMicrowave(60 + jolt, 42, buttons = true)
            View.TREE -> drawTree()
            View.BOARD -> drawBoard(jolt)
            View.CODE -> drawCode()
        }
        drawSparks()
        drawPopups()
        banner?.let { centered(4, it, Color.WHITE) }
        subtitle?.let { centered(16, it, GOLD) }
        drawLines()
        if (showCounters && view != View.CODE) drawCounters()
    }

    private fun drawLines() {
        val top = when (view) {
            View.MICROWAVE -> 150
            View.TREE -> 96
            View.CODE -> 150
            else -> 151
        }
        lines.forEachIndexed { i, (text, color) ->
            if (view == View.TREE) boxed((WIDTH - text.length * 8) / 2, top + i * 11, text, color)
            else centered(top + i * 11, text, color)
        }
    }

    private fun drawFloor() {
        fillRect(0, FLOOR, WIDTH, HEIGHT - FLOOR, BELT)
        drawLine(0, FLOOR, WIDTH - 1, FLOOR, METAL)
        // the factory keeps its rhythm
        val beat = tick / 4 % 16
        for (x in -16 until WIDTH step 16) drawLine(x + beat, FLOOR + 1, x + beat - 6, FLOOR + 8, METAL)
    }

    private fun drawFactory() {
        drawDistance()
        for (x in listOf(10, 54)) {
            fillRect(x, 80, 40, 92, METAL)
            fillRect(x + 4, 76, 32, 4, METAL)
            fillRect(x + 4, 96, 32, 70, Color(60, 35, 95))
            for (y in 100 until 164 step 8) {
                val sway = (sin(tick * 0.05 + y + x) * 9).roundToInt()
                fillCircle(x + 20 + sway, y + 2, 4, MAGIC)
            }
            drawRect(x, 80, 40, 92, Color.LIGHT_GRAY)
        }
        withPixelMode(PixelMode.ALPHA) {
            for (puff in smoke) fillCircle(
                puff.x.roundToInt(), puff.y.roundToInt(), 2 + (80 - puff.life) / 14,
                Color(190, 120, 255, (puff.life * 2).coerceIn(0, 120)),
            )
        }
        // pipes
        fillRect(94, 120, 24, 4, METAL)
        fillRect(114, 120, 4, 52, METAL)
        // the microwave on its table, and the hungry crowd
        fillRect(150, 146, 108, 4, WOOD)
        fillRect(154, 150, 4, 22, WOOD)
        fillRect(250, 150, 4, 22, WOOD)
        drawSmallMicrowave(156, 108)
        listOf(128, 266, 290).forEachIndexed { i, x ->
            val hop = if (lunch && (tick / 12 + i) % 3 == 0) 2 else 0
            drawSprite(x, 148 - hop, ELF, scale = 2)
        }
    }

    /** Far behind the factory: the mountains the journey came through, and the train. */
    private fun drawDistance() {
        fillTriangle(196, 99, 246, 52, 296, 99, MOUNTAIN)
        fillTriangle(252, 99, 300, 40, 348, 99, MOUNTAIN)
        fillTriangle(236, 62, 246, 52, 256, 62, SNOW)
        fillTriangle(290, 52, 300, 40, 310, 52, SNOW)
        drawTrain(train)
    }

    private fun drawSmallMicrowave(x: Int, y: Int) {
        fillRect(x, y, 96, 38, CASE)
        drawRect(x, y, 96, 38, Color.LIGHT_GRAY)
        fillRect(x + 4, y + 4, 52, 30, Color.BLACK)
        fillRect(x + 62, y + 4, 30, 12, Color.BLACK)
        drawString(x + 90, y + 6, display, GREEN, align = RIGHT)
        for (i in 0 until 6) fillRect(x + 63 + i % 3 * 10, y + 21 + i / 3 * 7, 7, 4, METAL)
    }

    private fun drawMicrowave(x: Int, y: Int, buttons: Boolean) {
        fillRect(x, y, 200, 100, CASE)
        drawRect(x, y, 200, 100, Color.LIGHT_GRAY)
        // the window, with a plate going round while it cooks
        val inside = if (cooking) Color(90, 70, 25) else Color(20, 24, 32)
        fillRect(x + 8, y + 8, 94, 84, inside)
        drawRect(x + 8, y + 8, 94, 84, METAL)
        fillRect(x + 26, y + 70, 58, 3, Color.LIGHT_GRAY)
        val turn = if (cooking) (sin(tick * 0.08) * 16).roundToInt() else 0
        fillCircle(x + 55 + turn, y + 63, 7, Color(190, 120, 60))
        // the display
        fillRect(x + 112, y + 8, 80, 22, Color.BLACK)
        drawString(x + 188, y + 12, display, gradientColor(GREEN, Color.WHITE, flash), scale = 2, align = RIGHT)
        if (!buttons) return
        BUTTONS.forEachIndexed { i, button ->
            val bx = x + 112 + i % 2 * 42
            val by = y + 38 + i / 2 * 19
            val glow = if (i == pressed) flash else 0.0
            fillRect(bx, by, 38, 15, gradientColor(METAL, GOLD, glow))
            drawRect(bx, by, 38, 15, Color.LIGHT_GRAY)
            drawString(bx + 19, by + 4, button, Color.WHITE, align = CENTER)
        }
    }

    private fun pathX(level: Int) = 40 + level * 80

    private fun nodeX(level: Int, index: Int): Int {
        val leaves = pow(BUTTONS.size, PRESSES - level)
        return 52 + index * leaves + (leaves - 1) / 2
    }

    private fun nodeY(level: Int) = 29 + level * 11

    private fun drawTree() {
        fillRect(nodeX(0, 0) - 1, nodeY(0) - 1, 3, 3, GOLD)
        for (l in 1..PRESSES) {
            tree[l].forEachIndexed { i, state ->
                if (state == 0) return@forEachIndexed
                val color = if (state == 1) GOLD else Color(95, 100, 120)
                drawLine(nodeX(l - 1, i / BUTTONS.size), nodeY(l - 1), nodeX(l, i), nodeY(l), Color(55, 62, 85))
                if (l == PRESSES) fillRect(nodeX(l, i), nodeY(l), 1, 3, color)
                else fillRect(nodeX(l, i) - 1, nodeY(l) - 1, 3, 3, color)
            }
        }
        // the presses which led to the current number
        var index = 0
        for (l in 1..level) {
            val child = index * BUTTONS.size + pathButtons[l]
            drawLine(nodeX(l - 1, index), nodeY(l - 1), nodeX(l, child), nodeY(l), Color.WHITE)
            index = child
        }
        for (l in 0..level) {
            val x = pathX(l)
            fillRect(x - 18, 73, 36, 13, Color.BLACK)
            drawRect(x - 18, 73, 36, 13, if (l == level) Color.WHITE else METAL)
            drawString(x, 76, "${path[l]}", GREEN, align = CENTER)
            if (l > 0) {
                drawString(x - 40, 68, BUTTONS[pathButtons[l]], TERM, align = CENTER)
                drawLine(x - 60, 80, x - 21, 80, Color.LIGHT_GRAY)
                drawLine(x - 24, 77, x - 21, 80, Color.LIGHT_GRAY)
                drawLine(x - 24, 83, x - 21, 80, Color.LIGHT_GRAY)
            }
        }
        // the set of numbers found so far
        found.forEachIndexed { i, n ->
            val x = 16 + i % 8 * 36
            val y = 120 + i / 8 * 13
            val marked = n == latest
            fillRect(x, y, 34, 11, if (marked) GOLD else METAL)
            drawString(x + 17, y + 2, "$n", if (marked) Color.BLACK else Color.WHITE, align = CENTER)
        }
        if (presses > 0) {
            drawString(16, 161, "PRESSES $presses", Color.LIGHT_GRAY)
            drawString(304, 161, "IN THE SET ${found.size}", Color.LIGHT_GRAY, align = RIGHT)
        }
    }

    private fun dotX(n: Int) = BOARD_X + n % 100 * 2

    private fun dotY(n: Int) = BOARD_Y + n / 100

    private fun drawBoard(jolt: Int) {
        fillRect(BOARD_X - 2, BOARD_Y - 2, 204, 104, Color.BLACK)
        drawRect(BOARD_X - 2, BOARD_Y - 2, 204, 104, METAL)
        for (n in 0 until boardRows * 100) {
            if (!lit[n]) draw(dotX(n), dotY(n), UNSEEN)
            else {
                val color = if (n / 100 == sumRow) Color.WHITE else if (sumRow > n / 100) GOLD else GREEN
                fillRect(dotX(n), dotY(n), 2, 1, color)
            }
        }
        drawString(BOARD_X + 100, 27, "ALL ${LIMIT + 1} DISPLAYS", Color.LIGHT_GRAY, align = CENTER)
        if (sumRow >= 0) drawLine(BOARD_X, BOARD_Y + sumRow, BOARD_X + 199, BOARD_Y + sumRow, Color(255, 255, 255))
        else if (cursor > 0 && current <= LIMIT && tick / 4 % 2 == 0)
            drawCircle(dotX(current), dotY(current), 3, currentColor)
        drawPile(jolt)
        pointed?.let { drawPointer(it) }
        falling.forEach { fillRect(it.x.roundToInt(), it.y.roundToInt(), 18, 3, it.color) }
    }

    /** Picks one dot of the board and shows which display it stands for. */
    private fun drawPointer(n: Int) {
        val x = dotX(n)
        val y = dotY(n)
        val top = if (y < 86) 100 else 56
        drawLine(x, y, BOARD_X + 100, top + 11, Color.WHITE)
        drawCircle(x, y, 3 + tick / 6 % 2, Color.WHITE)
        fillRect(BOARD_X + 60, top, 80, 22, Color.BLACK)
        drawRect(BOARD_X + 60, top, 80, 22, Color.LIGHT_GRAY)
        drawString(BOARD_X + 132, top + 3, "$n", GREEN, scale = 2, align = RIGHT)
    }

    /** The calls waiting for their turn: a small shelf for the call stack, a roomy one for the heap. */
    private fun drawPile(jolt: Int) {
        val x = PILE_X + jolt
        val frame = if (onHeap) GREEN else if (alarm > 0) FIRE else Color.LIGHT_GRAY
        drawString(x + PILE_WIDTH / 2, 27, if (onHeap) "HEAP" else "CALL STACK", frame, align = CENTER)
        drawLine(x - 2, PILE_TOP, x - 2, PILE_BOTTOM + 1, frame)
        drawLine(x + PILE_WIDTH, PILE_TOP, x + PILE_WIDTH, PILE_BOTTOM + 1, frame)
        // the bottom is out of sight as long as the view follows the top of the pile
        val scroll = if (plates) pileScroll.roundToInt() else 0
        if (scroll == 0) drawLine(x - 2, PILE_BOTTOM + 1, x + PILE_WIDTH, PILE_BOTTOM + 1, frame)
        if (toppled) return
        if (plates) {
            drawPlates(x, scroll)
        } else {
            // the heap never gets anywhere near full: even the deepest point only covers its bottom
            val capacity = if (onHeap) deepest * HEAP_HEADROOM else FULL_PILE
            val height = (stack.size * (PILE_BOTTOM - PILE_TOP) / capacity).coerceAtMost(PILE_BOTTOM - PILE_TOP)
            for (y in PILE_BOTTOM downTo PILE_BOTTOM - height + 1) {
                val color = if (y % 3 == 0) METAL else if (onHeap) PLATE else gradientColor(PLATE, FIRE, alarm)
                drawLine(x + 4, y, x + PILE_WIDTH - 7, y, color)
            }
        }
        // the plain function never tells how deep it got - it just breaks
        if (onHeap) drawString(x + PILE_WIDTH / 2, PILE_BOTTOM + 4, "${stack.size} WAITING", GREEN, align = CENTER)
    }

    /** Single calls with their displays, the first one at the bottom. */
    private fun drawPlates(x: Int, scroll: Int) {
        stack.forEachIndexed { i, n ->
            val y = PILE_BOTTOM - (i + 1) * PLATE_HEIGHT + 1 + scroll
            if (y < PILE_TOP || y > PILE_BOTTOM + 1) return@forEachIndexed
            fillRect(x + 4, y, PILE_WIDTH - 10, PLATE_HEIGHT - 1, if (i == stack.lastIndex) Color.WHITE else PLATE)
            drawString(x + PILE_WIDTH / 2 - 1, y, "$n", Color.BLACK, align = CENTER)
        }
        // plates sliding out of the view disappear below its edge
        fillRect(x + 4, PILE_BOTTOM + 2, PILE_WIDTH - 10, PLATE_HEIGHT, backdrop)
    }

    private fun drawCode() {
        if (codeStage < 2) {
            val plain = codeStage == 0
            val code = listOf(
                (if (plain) "fun explore(display: Int) {" else "val explore =") to !plain,
                (if (plain) "" else " DeepRecursiveFunction<Int, Unit> {") to !plain,
                "  for (button in buttons) {" to false,
                "    val new = press(display, button)" to false,
                "    if (new <= 9999 && seen.add(new))" to false,
                (if (plain) "      explore(new)" else "      callRecursive(new)") to true,
                "  }" to false,
                "}" to false,
            )
            fillRect(8, 36, 304, 108, Color.BLACK)
            drawRect(8, 36, 304, 108, METAL)
            var y = 44
            for ((text, special) in code) {
                if (text.isEmpty()) continue
                drawString(16, y, text, if (special) TERM else Color.WHITE)
                y += 12
            }
            return
        }
        drawStackAndHeap()
    }

    /** A cramped shelf on the left and a warehouse on the right, which then take on their real proportions. */
    private fun drawStackAndHeap() {
        fun between(from: Int, to: Int) = (from + (to - from) * zoom).roundToInt()

        // the stack shrinks to 3 x 3 pixels, the heap grows to some 3000 times that area
        val stackX = between(24, 40)
        val stackY = between(92, 141)
        val stackWidth = between(56, 3)
        val stackHeight = between(50, 3)
        val heapX = between(120, 76)
        val heapY = between(46, 36)
        val heapWidth = between(190, 232)
        val heapHeight = between(96, 108)

        drawString(between(52, 38), between(34, 112), if (zoom < 0.5) "CALL STACK" else "STACK", FIRE, align = CENTER)
        if (zoom > 0.9) {
            drawLine(41, 122, 41, 137, FIRE)
            drawLine(38, 134, 41, 137, FIRE)
            drawLine(44, 134, 41, 137, FIRE)
        }
        if (stackWidth > 20) {
            drawRect(stackX, stackY, stackWidth, stackHeight, FIRE)
            val slot = (stackHeight - 14) / 4
            for (i in 0 until 4) {
                val color = if (i < ((1 - shelf) * 4).roundToInt()) PLATE else Color.BLACK
                fillRect(stackX + 4, stackY + stackHeight - 10 - i * (slot), stackWidth - 8, (slot - 2).coerceAtLeast(1), color)
            }
        } else fillRect(stackX, stackY, stackWidth, stackHeight, FIRE)

        drawString(heapX + heapWidth / 2, between(34, 27), "HEAP", GREEN, align = CENTER)
        if (zoom > 0) fillRect(heapX, heapY, heapWidth, heapHeight, gradientColor(backdrop, Color(20, 70, 45), zoom))
        drawRect(heapX, heapY, heapWidth, heapHeight, GREEN)
        // the moved pile shrinks away: at true scale there is nothing to measure it by
        val size = 1 - zoom
        val bottom = heapY + heapHeight
        if (size > 0.1) for (i in 0 until (shelf * 90).roundToInt()) {
            fillRect(
                heapX + 6 + (i / 10 * 20 * size).roundToInt(), bottom - ((i % 10 * 9 + 8) * size).roundToInt() - 1,
                (17 * size).roundToInt().coerceAtLeast(1), (7 * size).roundToInt().coerceAtLeast(1), PLATE,
            )
        }
    }

    private fun drawCounters() {
        drawString(6, 185, "PART 1", Color.LIGHT_GRAY)
        drawString(58, 182, total1?.toString() ?: "????", if (total2 == null) GOLD else Color.WHITE, scale = 2)
        drawString(132, 185, "PART 2", Color.LIGHT_GRAY)
        drawString(184, 182, total2?.toString() ?: "????", if (total2 != null) GOLD else Color.WHITE, scale = 2)
    }

    /** The sound effects only this day needs, see [Effects] for the common ones. */
    private object Sfx {
        /** Every button beeps in its own note. */
        private val beeps = listOf(12, 15, 17, 19, 22, 10).map {
            tone(note(it), 0.09, wave = Wave.PULSE, volume = 0.13).with(noise(0.02, 0.08, 0.8))
        }

        fun beep(button: Int) = beeps[button]
    }

    /** Original little tunes, to stay in the background. */
    private object Tunes {
        /** Machines keeping the beat. */
        val factory = voice("E2 . x . E2 E2 x . | G2 . x . D2 D2 x x ", 0.14, Wave.TRIANGLE, 0.22)
            .with(voice("E4 . . G4 . . B4 . | A4 . . G4 . . D4 . ", 0.14, Wave.PULSE, 0.05))

        /** Light and curious. */
        val curious = voice("C4 . E4 . G4 . E4 . | D4 . F4 . A4 . F4 . ", 0.16, Wave.TRIANGLE, 0.13)
            .with(voice("C3 - - - G2 - - - | D3 - - - A2 - - - ", 0.16, Wave.SINE, 0.15, 0.5))

        /** Waiting for the compiler. */
        val thinking = voice("A2 . . . E3 . . . | A2 . . . F3 . . . | G2 . . . D3 . . . | G2 . . . D#3 . . . ", 0.2, volume = 0.2)

        /** Press after press. */
        val busy = voice("E3 E3 . E3 G3 . E3 . | D3 D3 . D3 F#3 . D3 . ", 0.12, Wave.TRIANGLE, 0.2)
            .with(voice("x . x . x . x x ".repeat(2), 0.12, volume = 0.05))
    }

    private companion object {
        fun pow(base: Int, exponent: Int) = (0 until exponent).fold(1) { result, _ -> result * base }

        val WALL = Color(16, 20, 34)
        val DANGER = Color(110, 20, 25)
        val BELT = Color(30, 32, 44)
        val METAL = Color(75, 82, 105)
        val CASE = Color(140, 148, 165)
        val WOOD = Color(130, 90, 55)
        val MAGIC = Color(170, 100, 240)
        val PLATE = Color(150, 185, 215)
        val MOUNTAIN = Color(30, 38, 62)
        val SNOW = Color(90, 102, 135)
        val UNSEEN = Color(48, 58, 84)
        val GREEN = Color(80, 240, 120)
        val GOLD = Color(255, 205, 60)
        val FIRE = Color(255, 90, 50)

        /** Technical terms always show up in this color. */
        val TERM = Color(90, 220, 255)

        val ELF = Sprite.of(
            "....r.....",
            "...rr.....",
            "..rrrr....",
            ".rrrrrr...",
            "..ssss....",
            "..skks....",
            "..ssss....",
            ".gggggg...",
            "s.gggg.s..",
            "..gggg....",
            "..g..g....",
            ".bb..bb...",
            colors = mapOf(
                'r' to Color(220, 60, 60), 's' to Color(245, 200, 160), 'k' to Color(60, 40, 30),
                'g' to Color(60, 160, 80), 'b' to Color(110, 75, 45),
            ),
        )
    }

}

fun main(args: Array<String>) = visualize(args, "day05-visualization", sound = true) { recorder, mixer ->
    Day05Visualization(recorder, mixer)
}
