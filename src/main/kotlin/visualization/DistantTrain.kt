package visualization

import de.zordid.kpge.KPixelGameEngine
import java.awt.Color
import kotlin.math.roundToInt

/**
 * This year's journey is made by train. This is the small one far in the background of a day's scenery: it can roll in
 * from the right, wait, take on cargo and move on to the left.
 *
 * Call [update] once per frame while it is in the picture, and draw it with [drawTrain].
 *
 * @param stop where the locomotive comes to a halt
 * @param rail the height of the track
 * @param wagons how many tank wagons it pulls
 * @param cargo the color of what is loaded into them
 */
class DistantTrain(
    private val stop: Double,
    val rail: Int,
    val wagons: Int = 4,
    val cargo: Color,
    start: Double = 330.0,
) {

    private enum class State { ARRIVING, WAITING, LEAVING }

    class Puff(var x: Double, var y: Double, var life: Int)

    private var state = State.ARRIVING
    private var speed = 0.0
    private var loading = false

    /** The left end of the locomotive. */
    var x = start
        private set

    /** How full the wagons are, from 0 to 1. */
    var load = 0.0
        private set

    val steam = mutableListOf<Puff>()

    /** Stands at the stop again, with empty wagons which start to fill. */
    fun takeOnCargo() {
        state = State.WAITING
        x = stop
        speed = 0.0
        load = 0.0
        loading = true
    }

    /** Sets off, ever faster. */
    fun leave() {
        state = State.LEAVING
    }

    /** Moves the train and its steam; [tick] counts the frames of the story. */
    fun update(tick: Int) {
        when (state) {
            State.ARRIVING -> {
                x = (x - ((x - stop) * 0.02).coerceIn(0.15, 1.6)).coerceAtLeast(stop)
                if (x == stop) state = State.WAITING
            }
            State.WAITING -> {}
            State.LEAVING -> {
                speed += 0.005
                x -= speed
            }
        }
        if (loading) load = (load + 0.006).coerceAtMost(1.0)
        if (tick % (if (state == State.WAITING) 22 else 7) == 0) steam += Puff(x + 5, rail - 15.0, 50)
        steam.forEach {
            it.life--
            it.y -= 0.25
            it.x += 0.15
        }
        steam.removeAll { it.life <= 0 }
    }

    /** A frame in which to play a chug, and how loud. */
    class Chug(val delay: Int, val volume: Double)

    companion {
        /** The chugging of a train slowing down. */
        val arrivalChugs = buildList {
            var at = 0
            var gap = 9
            while (at < 220) {
                add(Chug(at, 0.6 - at / 600.0))
                at += gap
                gap += 2
            }
        }

        /** The chugging of a train setting off. */
        val departureChugs = buildList {
            var at = 80
            var gap = 30
            while (at < 340) {
                add(Chug(at, 0.6 - at / 800.0))
                at += gap
                gap = (gap - 2).coerceAtLeast(9)
            }
        }

        internal val TRACK = Color(75, 82, 105)
        internal val WAGON = TRACK
        internal val LOCOMOTIVE = Color(140, 65, 65)
        internal val WINDOW = Color(255, 205, 60)
    }

}

/** Draws the track across the screen, the [train] on it and its steam. */
fun KPixelGameEngine.drawTrain(train: DistantTrain) {
    val rail = train.rail
    drawLine(0, rail, screenWidth - 1, rail, DistantTrain.TRACK)
    for (x in 2 until screenWidth step 5) draw(x, rail + 1, DistantTrain.TRACK)

    val x = train.x.roundToInt()
    // the locomotive, heading left
    fillRect(x + 2, rail - 8, 12, 6, DistantTrain.LOCOMOTIVE)
    fillRect(x + 12, rail - 12, 8, 10, DistantTrain.LOCOMOTIVE)
    fillRect(x + 4, rail - 12, 3, 4, DistantTrain.LOCOMOTIVE)
    fillRect(x + 14, rail - 10, 4, 3, DistantTrain.WINDOW)
    fillRect(x, rail - 4, 2, 2, Color.LIGHT_GRAY)
    // tank wagons, filling one after the other
    repeat(train.wagons) { wagon ->
        val left = x + 23 + wagon * 18
        drawLine(left - 3, rail - 3, left, rail - 3, Color.GRAY)
        fillRect(left, rail - 3, 15, 1, Color.GRAY)
        fillRect(left + 1, rail - 10, 13, 7, DistantTrain.WAGON)
        val full = ((train.load * train.wagons - wagon).coerceIn(0.0, 1.0) * 5).roundToInt()
        fillRect(left + 2, rail - 4 - full, 11, full, train.cargo)
        drawRect(left + 1, rail - 10, 13, 7, Color.GRAY)
    }
    for (wheel in listOf(4, 10, 17) + (0 until train.wagons).flatMap { listOf(25 + it * 18, 35 + it * 18) }) {
        fillRect(x + wheel, rail - 2, 2, 2, Color.LIGHT_GRAY)
    }
    withPixelMode(KPixelGameEngine.PixelMode.ALPHA) {
        for (puff in train.steam) fillCircle(
            puff.x.roundToInt(), puff.y.roundToInt(), 1 + (50 - puff.life) / 14,
            Color(200, 205, 215, (puff.life * 2).coerceIn(0, 90)),
        )
    }
}
