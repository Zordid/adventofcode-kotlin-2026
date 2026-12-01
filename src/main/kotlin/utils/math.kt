@file:Suppress("unused")

package utils

import kotlin.experimental.ExperimentalTypeInference
import kotlin.math.absoluteValue

/**
 * Euclid's algorithm for finding the greatest common divisor of a and b.
 */
fun gcd(a: Int, b: Int): Int = when {
    b != 0 -> gcd(b, a % b)
    a == Int.MIN_VALUE -> throw ArithmeticException("gcd of Int.MIN_VALUE is not representable as Int")
    else -> a.absoluteValue
}

fun gcd(f: Int, vararg n: Int): Int = n.fold(f, ::gcd)

/** The gcd of an empty collection is 0, the neutral element of gcd. */
fun Iterable<Int>.gcd(): Int = fold(0, ::gcd)

/**
 * Euclid's algorithm for finding the greatest common divisor of a and b.
 */
fun gcd(a: Long, b: Long): Long = when {
    b != 0L -> gcd(b, a % b)
    a == Long.MIN_VALUE -> throw ArithmeticException("gcd of Long.MIN_VALUE is not representable as Long")
    else -> a.absoluteValue
}

fun gcd(f: Long, vararg n: Long): Long = n.fold(f, ::gcd)

/** The gcd of an empty collection is 0, the neutral element of gcd. */
fun Iterable<Long>.gcd(): Long = fold(0L, ::gcd)

/**
 * Find the least common multiple of a and b using the gcd of a and b.
 */
fun lcm(a: Int, b: Int): Long = lcm(a.toLong(), b.toLong())
fun lcm(f: Int, vararg n: Int): Long = n.map { it.toLong() }.fold(f.toLong(), ::lcm)

@JvmName("lcmForInt")
fun Iterable<Int>.lcm(): Long = fold(1L) { acc, n -> lcm(acc, n.toLong()) }

/**
 * Find the least common multiple of a and b using the gcd of a and b.
 */
fun lcm(a: Long, b: Long): Long =
    if (a == 0L || b == 0L) 0L else (a / gcd(a, b)).absExact() safeTimes b.absExact()

fun lcm(f: Long, vararg n: Long): Long = n.fold(f, ::lcm)
/** The lcm of an empty collection is 1, the neutral element of lcm. */
fun Iterable<Long>.lcm(): Long = fold(1L, ::lcm)

/**
 * Simple algorithm to find the primes of the given Int.
 */
fun Int.primes(): Sequence<Int> = sequence {
    var n = this@primes
    var j = 2
    while (j * j <= n) {
        while (n % j == 0) {
            yield(j)
            n /= j
        }
        j++
    }
    if (n > 1)
        yield(n)
}

/**
 * Simple algorithm to find the primes of the given Long.
 */
fun Long.primes(): Sequence<Long> = sequence {
    var n = this@primes
    var j = 2L
    while (j * j <= n) {
        while (n % j == 0L) {
            yield(j)
            n /= j
        }
        j++
    }
    if (n > 1)
        yield(n)
}

infix fun Int.pow(power: Int): Long {
    require(power >= 0) { "Power must be non-negative" }
    if (power == 0) return 1L
    if (this == 10) return powerOf10L(power)

    var p = power
    var b = this.toLong()
    var res = 1L
    while (p > 0) {
        if (p % 2 == 1) res = res safeTimes b
        p /= 2
        if (p > 0) b = b safeTimes b
    }
    return res
}

fun powerOf10(n: Int): Int = powersOf10.getOrElse(n) {
    require(n >= 0) { "Power must be non-negative" }
    throw ArithmeticException("Integer overflow for 10^$n")
}

fun powerOf10L(n: Int): Long = powersOf10L.getOrElse(n) {
    require(n >= 0) { "Power must be non-negative" }
    throw ArithmeticException("Long overflow for 10^$n")
}

@JvmName("intProduct")
fun Iterable<Int>.product(): Long = fold(1L) { p, n -> Math.multiplyExact(p, n) }

@JvmName("longProduct")
fun Iterable<Long>.product(): Long = fold(1L) { p, n -> Math.multiplyExact(p, n) }

@JvmName("intProduct")
fun Sequence<Int>.product(): Long = fold(1L) { p, n -> Math.multiplyExact(p, n) }

@JvmName("longProduct")
fun Sequence<Long>.product(): Long = fold(1L) { p, n -> Math.multiplyExact(p, n) }

@OptIn(ExperimentalTypeInference::class)
@OverloadResolutionByLambdaReturnType
@JvmName("longProductOf")
inline fun <T> Iterable<T>.productOf(selector: (T) -> Long): Long =
    fold(1L) { p, n -> Math.multiplyExact(p, selector(n)) }

@OptIn(ExperimentalTypeInference::class)
@OverloadResolutionByLambdaReturnType
@JvmName("intProductOf")
inline fun <T> Iterable<T>.productOf(selector: (T) -> Int): Long =
    fold(1L) { p, n -> Math.multiplyExact(p, selector(n)) }

infix fun Int.safeTimes(other: Int) = Math.multiplyExact(this, other)

infix fun Long.safeTimes(other: Long) = Math.multiplyExact(this, other)

infix fun Long.safeTimes(other: Int) = Math.multiplyExact(this, other)

infix fun Int.safeTimes(other: Long) = Math.multiplyExact(other, this)

private fun Long.absExact(): Long = if (this < 0) Math.negateExact(this) else this

private val powersOf10 =
    intArrayOf(1, 10, 100, 1_000, 10_000, 100_000, 1_000_000, 10_000_000, 100_000_000, 1_000_000_000)

private val powersOf10L =
    longArrayOf(
        1,
        10,
        100,
        1_000,
        10_000,
        100_000,
        1_000_000,
        10_000_000,
        100_000_000,
        1_000_000_000,
        10_000_000_000,
        100_000_000_000,
        1_000_000_000_000,
        10_000_000_000_000,
        100_000_000_000_000,
        1_000_000_000_000_000,
        10_000_000_000_000_000,
        100_000_000_000_000_000,
        1_000_000_000_000_000_000,
    )
