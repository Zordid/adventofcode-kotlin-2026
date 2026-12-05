import org.junit.jupiter.api.TestFactory

class DaysTest {

    @TestFactory
    fun `AoC 2026`() = aocTests {
        test<Day01>(689672100, 157068288)
        test<Day02>(3856, 6415)
        test<Day03>(306, 1254)
        test<Day04>(7995, 1813)
        test<Day05>(25282, 43083850)
    }

}