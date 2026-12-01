package utils

import io.kotest.assertions.throwables.shouldNotThrow
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.core.spec.style.FunSpec
import io.kotest.inspectors.forAll
import io.kotest.matchers.ints.shouldBeExactly
import io.kotest.matchers.longs.shouldBeExactly
import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldNotContain
import java.lang.StrictMath.pow

class MathTest : FunSpec({

    context("Int.pow(Int): Long") {

        test("should return correct results for small powers") {
            (2 pow 0) shouldBeExactly 1L
            (2 pow 1) shouldBeExactly 2L
            (2 pow 2) shouldBeExactly 4L
            (2 pow 3) shouldBeExactly 8L
            (2 pow 10) shouldBeExactly 1024L
            (3 pow 3) shouldBeExactly 27L
            (5 pow 3) shouldBeExactly 125L
        }

        test("should handle 0 and 1 bases correctly") {
            (0 pow 1) shouldBeExactly 0L
            (0 pow 5) shouldBeExactly 0L
            (1 pow 0) shouldBeExactly 1L
            (1 pow 100) shouldBeExactly 1L
            // 0^0 is conventionally 1 in this implementation
            (0 pow 0) shouldBeExactly 1L
        }

        test("should calculate large powers within Long range correctly") {
            // 2^62 is the largest power of 2 that fits in a positive Long
            (2 pow 62) shouldBeExactly 4611686018427387904L

            // 3^39 fits in Long
            (3 pow 39) shouldBeExactly 4052555153018976267L

            // Powers of 10
            (10 pow 18) shouldBeExactly 1_000_000_000_000_000_000L
        }

        test("should throw exception on overflow") {
            shouldThrow<ArithmeticException> {
                2 pow 63 // Overflows positive Long
            }

            shouldThrow<ArithmeticException> {
                10 pow 19 // Overflows Long
            }

            shouldNotThrow<IllegalArgumentException> {
                // Overflows Long (2147483647^2)
                (Int.MAX_VALUE pow 2) shouldBe Math.multiplyFull(Int.MAX_VALUE, Int.MAX_VALUE)
            }
        }

        test("should throw exception for negative power") {
            shouldThrow<IllegalArgumentException> {
                2 pow -1
            }.message shouldBe "Power must be non-negative"
        }

        test("should return correct results for powers of 10") {
            var expected = 1L
            (0..18).toList().forAll {
                10 pow it shouldBeExactly expected
                expected *= 10
            }
        }
    }

    test("powerOf10") {

        for (n in 0..9) {
            powerOf10(n) shouldBeExactly pow(10.0, n.toDouble()).toInt()
        }

        for (n in 0..18) {
            powerOf10L(n) shouldBeExactly pow(10.0, n.toDouble()).toLong()
        }

    }
    context("safeTimes") {
        test("returns exact products for all overloads") {
            (6 safeTimes 7) shouldBeExactly 42
            (6L safeTimes 7L) shouldBeExactly 42L
            (6L safeTimes 7) shouldBeExactly 42L
            (6 safeTimes 7L) shouldBeExactly 42L
            (Int.MIN_VALUE safeTimes 1) shouldBeExactly Int.MIN_VALUE
            (Long.MIN_VALUE safeTimes 1L) shouldBeExactly Long.MIN_VALUE
        }

        test("throws ArithmeticException on overflow for all overloads") {
            shouldThrow<ArithmeticException> { Int.MAX_VALUE safeTimes 2 }
            shouldThrow<ArithmeticException> { Int.MIN_VALUE safeTimes -1 }
            shouldThrow<ArithmeticException> { Long.MAX_VALUE safeTimes 2L }
            shouldThrow<ArithmeticException> { Long.MIN_VALUE safeTimes -1L }
            shouldThrow<ArithmeticException> { Long.MAX_VALUE safeTimes 2 }
            shouldThrow<ArithmeticException> { Long.MIN_VALUE safeTimes -1 }
            shouldThrow<ArithmeticException> { 2 safeTimes Long.MAX_VALUE }
            shouldThrow<ArithmeticException> { -1 safeTimes Long.MIN_VALUE }
        }
    }

    context("pow edge cases") {
        test("negative bases") {
            ((-2) pow 3) shouldBeExactly -8L
            ((-2) pow 4) shouldBeExactly 16L
            ((-2) pow 63) shouldBeExactly Long.MIN_VALUE // fits exactly, must not overflow while squaring
            (Int.MIN_VALUE pow 2) shouldBeExactly (1L shl 62)
        }
    }

    context("powerOf10 argument validation") {
        test("negative exponent is rejected as such") {
            shouldThrow<IllegalArgumentException> { powerOf10(-1) }.message!! shouldNotContain "overflow"
            shouldThrow<IllegalArgumentException> { powerOf10L(-1) }.message!! shouldNotContain "overflow"
        }

        test("too large exponent throws ArithmeticException") {
            shouldThrow<ArithmeticException> { powerOf10(10) }
            shouldThrow<ArithmeticException> { powerOf10L(19) }
        }
    }

    context("gcd") {
        test("Int") {
            gcd(12, 18) shouldBeExactly 6
            gcd(-12, 18) shouldBeExactly 6
            gcd(12, -18) shouldBeExactly 6
            gcd(0, 7) shouldBeExactly 7
            gcd(7, 0) shouldBeExactly 7
            gcd(0, 0) shouldBeExactly 0
            gcd(12, 18, 27) shouldBeExactly 3
            listOf(12, 18, 27).gcd() shouldBeExactly 3
        }

        test("Long") {
            gcd(12L, 18L) shouldBeExactly 6L
            gcd(-12L, 18L) shouldBeExactly 6L
            gcd(0L, 7L) shouldBeExactly 7L
            gcd(1L shl 40, 1L shl 35) shouldBeExactly (1L shl 35)
            gcd(12L, 18L, 27L) shouldBeExactly 3L
            listOf(12L, 18L, 27L).gcd() shouldBeExactly 3L
        }

        test("MIN_VALUE is rejected as its gcd is not representable") {
            shouldThrow<ArithmeticException> { gcd(Int.MIN_VALUE, 0) }
            shouldThrow<ArithmeticException> { gcd(Long.MIN_VALUE, 0L) }
        }

        test("gcd of nothing is 0") {
            emptyList<Int>().gcd() shouldBeExactly 0
            emptyList<Long>().gcd() shouldBeExactly 0L
        }
    }

    context("lcm") {
        test("Int") {
            lcm(4, 6) shouldBeExactly 12L
            lcm(0, 5) shouldBeExactly 0L
            lcm(4, 6, 10) shouldBeExactly 60L
            listOf(4, 6, 10).lcm() shouldBeExactly 60L
        }

        test("Long") {
            lcm(4L, 6L) shouldBeExactly 12L
            lcm(0L, 5L) shouldBeExactly 0L
            lcm(4L, 6L, 10L) shouldBeExactly 60L
            listOf(4L, 6L, 10L).lcm() shouldBeExactly 60L
        }

        test("result fits although the product does not") {
            lcm(100_000, 100_000) shouldBeExactly 100_000L
            lcm(1L shl 40, 1L shl 40) shouldBeExactly (1L shl 40)
            lcm(3_000_000_000L, 6_000_000_000L) shouldBeExactly 6_000_000_000L
        }

        test("real overflow still throws") {
            shouldThrow<ArithmeticException> { lcm(Long.MAX_VALUE, Long.MAX_VALUE - 1) }
        }

        test("result is never negative") {
            lcm(-4, 6) shouldBeExactly 12L
            lcm(4, -6) shouldBeExactly 12L
            lcm(-4L, 6L) shouldBeExactly 12L
        }

        test("lcm(0, 0) is 0") {
            lcm(0, 0) shouldBeExactly 0L
            lcm(0L, 0L) shouldBeExactly 0L
        }

        test("lcm of nothing is 1") {
            emptyList<Int>().lcm() shouldBeExactly 1L
            emptyList<Long>().lcm() shouldBeExactly 1L
        }
    }

    context("primes") {
        test("Int") {
            12.primes().toList() shouldBe listOf(2, 2, 3)
            97.primes().toList() shouldBe listOf(97)
            2.primes().toList() shouldBe listOf(2)
            1.primes().toList() shouldBe emptyList()
            0.primes().toList() shouldBe emptyList()
            1024.primes().toList() shouldBe List(10) { 2 }
            (46337 * 46337).primes().toList() shouldBe listOf(46337, 46337) // 46337^2 < Int.MAX_VALUE
        }

        test("Int.MAX_VALUE (prime) survives j * j overflow") {
            // works only by accident of wrap-around and needs ~2^31 iterations; take() guards against runaway
            Int.MAX_VALUE.primes().take(3).toList() shouldBe listOf(Int.MAX_VALUE)
        }

        test("Long") {
            600851475143L.primes().toList() shouldBe listOf(71L, 839L, 1471L, 6857L)
            97L.primes().toList() shouldBe listOf(97L)
            1L.primes().toList() shouldBe emptyList()
            // 7^2 * 73 * 127 * 337 * 92737 * 649657
            Long.MAX_VALUE.primes().toList() shouldBe listOf(7L, 7L, 73L, 127L, 337L, 92737L, 649657L)
        }
    }

    context("product") {
        test("Iterable and Sequence of Int / Long") {
            listOf(2, 3, 4).product() shouldBeExactly 24L
            listOf(2L, 3L, 4L).product() shouldBeExactly 24L
            sequenceOf(2, 3, 4).product() shouldBeExactly 24L
            sequenceOf(2L, 3L, 4L).product() shouldBeExactly 24L
        }

        test("Int elements are multiplied as Long") {
            listOf(Int.MAX_VALUE, 2).product() shouldBeExactly Int.MAX_VALUE * 2L
            sequenceOf(Int.MAX_VALUE, 2).product() shouldBeExactly Int.MAX_VALUE * 2L
        }

        test("empty is the neutral element") {
            emptyList<Int>().product() shouldBeExactly 1L
            emptyList<Long>().product() shouldBeExactly 1L
            emptySequence<Int>().product() shouldBeExactly 1L
            emptySequence<Long>().product() shouldBeExactly 1L
        }

        test("overflow throws") {
            shouldThrow<ArithmeticException> { listOf(Long.MAX_VALUE, 2L).product() }
            shouldThrow<ArithmeticException> { sequenceOf(Long.MAX_VALUE, 2L).product() }
            shouldThrow<ArithmeticException> { listOf(Long.MAX_VALUE, 2).product() }
        }

        test("productOf picks overload by lambda return type") {
            listOf("a", "bb", "ccc").productOf { it.length } shouldBeExactly 6L
            listOf("a", "bb", "ccc").productOf { it.length.toLong() } shouldBeExactly 6L
            listOf(Int.MAX_VALUE, 2).productOf { it } shouldBeExactly Int.MAX_VALUE * 2L
            emptyList<String>().productOf { it.length } shouldBeExactly 1L
            shouldThrow<ArithmeticException> { listOf(Long.MAX_VALUE, 2L).productOf { it } }
        }
    }
})
