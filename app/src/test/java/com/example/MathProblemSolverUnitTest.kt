package com.example

import com.example.math.MathProblemSolverEngine
import com.example.math.Rational
import com.example.math.SharedMathEngine
import com.example.math.SolverAtomicArithmeticEngine
import com.example.math.SolverMode
import com.example.math.SolverTopic
import com.example.math.floorSqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.math.BigInteger
import java.util.Locale

/**
 * Focused unit tests for Phase 4: Math Problem Solver.
 * Covers all 13 supported topics, 3 learning modes, verification, and mathematical edge cases.
 */
class MathProblemSolverUnitTest {

    // -------------------------------------------------------------
    // 1. BASIC ARITHMETIC & BODMAS
    // -------------------------------------------------------------
    @Test
    fun testArithmeticBodmasCorrectness() {
        val res = MathProblemSolverEngine.solveArithmetic("(১৫ + ৫) × ৪ ÷ ২ - ৬", SolverMode.LEARNING)
        assertTrue(res.isSuccess)
        // (15 + 5) * 4 / 2 - 6 = 20 * 4 / 2 - 6 = 80 / 2 - 6 = 40 - 6 = 34
        assertTrue(res.finalAnswerBn.contains("৩৪"))
        assertTrue(res.steps.isNotEmpty())
        assertNotNull(res.verificationBn)
    }

    @Test
    fun testArithmeticParenthesesError() {
        val unbalanced = MathProblemSolverEngine.solveArithmetic("(১৫ + ৫ × ৪", SolverMode.QUICK)
        assertFalse(unbalanced.isSuccess)
        assertTrue(unbalanced.errorMessageBn?.contains("বন্ধনীর") == true)
    }

    @Test
    fun testArithmeticDivisionByZero() {
        val divZero = MathProblemSolverEngine.solveArithmetic("২৫ ÷ (৫ - ৫)", SolverMode.LEARNING)
        assertFalse(divZero.isSuccess)
        assertTrue(divZero.errorMessageBn?.contains("শূন্য") == true || divZero.errorMessageBn?.contains("০") == true)
    }

    // -------------------------------------------------------------
    // BUG 1 REGRESSION TESTS: Locale-Sensitive Decimal Formatting
    // -------------------------------------------------------------
    @Test
    fun testDecimalExpressionEvaluation() {
        // (3.2 + 1.1) * 2 = 8.6
        val res1 = MathProblemSolverEngine.solveArithmetic("(3.2 + 1.1) * 2", SolverMode.QUICK)
        assertTrue(res1.isSuccess)
        assertEquals("৮.৬", res1.finalAnswerBn)

        // Nested expressions containing decimal values: ((1.5 + 0.5) * 2) + 0.5 = 4.5
        val res2 = MathProblemSolverEngine.solveArithmetic("((1.5 + 0.5) * 2) + 0.5", SolverMode.LEARNING)
        assertTrue(res2.isSuccess)
        assertEquals("৪.৫", res2.finalAnswerBn)

        // Decimal values below 1, such as 0.5: (0.5 + 0.25) * 2 = 1.5
        val res3 = MathProblemSolverEngine.solveArithmetic("(0.5 + 0.25) * 2", SolverMode.QUICK)
        assertTrue(res3.isSuccess)
        assertEquals("১.৫", res3.finalAnswerBn)

        // Single decimal below 1: 0.5 * 2 = 1
        val res4 = MathProblemSolverEngine.solveArithmetic("0.5 * 2", SolverMode.QUICK)
        assertTrue(res4.isSuccess)
        assertEquals("১", res4.finalAnswerBn)

        // Expression resulting in decimal below 1: 1 / 2 = 0.5
        val res5 = MathProblemSolverEngine.solveArithmetic("1 / 2", SolverMode.QUICK)
        assertTrue(res5.isSuccess)
        assertEquals("০.৫", res5.finalAnswerBn)
    }

    @Test
    fun testDecimalEvaluationUnderDifferentLocales() {
        val originalLocale = Locale.getDefault()
        try {
            // Test under Locale.FRANCE where comma is the standard decimal separator
            Locale.setDefault(Locale.FRANCE)
            val resFrance = MathProblemSolverEngine.solveArithmetic("(3.2 + 1.1) * 2", SolverMode.LEARNING)
            assertTrue(resFrance.isSuccess)
            assertEquals("৮.৬", resFrance.finalAnswerBn)

            val resFranceNested = MathProblemSolverEngine.solveArithmetic("((1.5 + 0.5) * 2) + 0.5", SolverMode.QUICK)
            assertTrue(resFranceNested.isSuccess)
            assertEquals("৪.৫", resFranceNested.finalAnswerBn)

            val resFranceSubOne = MathProblemSolverEngine.solveArithmetic("1 / 2", SolverMode.QUICK)
            assertTrue(resFranceSubOne.isSuccess)
            assertEquals("০.৫", resFranceSubOne.finalAnswerBn)

            // Test under Locale.US
            Locale.setDefault(Locale.US)
            val resUS = MathProblemSolverEngine.solveArithmetic("(3.2 + 1.1) * 2", SolverMode.LEARNING)
            assertTrue(resUS.isSuccess)
            assertEquals("৮.৬", resUS.finalAnswerBn)

            val resUSSubOne = MathProblemSolverEngine.solveArithmetic("1 / 2", SolverMode.QUICK)
            assertTrue(resUSSubOne.isSuccess)
            assertEquals("০.৫", resUSSubOne.finalAnswerBn)
        } finally {
            // Always restore the original locale
            Locale.setDefault(originalLocale)
        }
    }

    // -------------------------------------------------------------
    // BUG 2 REGRESSION TESTS: Unary Positive Operator
    // -------------------------------------------------------------
    @Test
    fun testUnaryPositiveOperator() {
        // 8 * +2 = 16
        val res1 = MathProblemSolverEngine.solveArithmetic("8 * +2", SolverMode.QUICK)
        assertTrue(res1.isSuccess)
        assertEquals("১৬", res1.finalAnswerBn)

        // 12 / +3 = 4
        val res2 = MathProblemSolverEngine.solveArithmetic("12 / +3", SolverMode.QUICK)
        assertTrue(res2.isSuccess)
        assertEquals("৪", res2.finalAnswerBn)

        // 5 + +2 = 7
        val res3 = MathProblemSolverEngine.solveArithmetic("5 + +2", SolverMode.QUICK)
        assertTrue(res3.isSuccess)
        assertEquals("৭", res3.finalAnswerBn)

        // Unary positive at the start
        val res4 = MathProblemSolverEngine.solveArithmetic("+5 + 2", SolverMode.QUICK)
        assertTrue(res4.isSuccess)
        assertEquals("৭", res4.finalAnswerBn)

        // Combined unary positive and negative: 5 + -2 = 3, 5 - +2 = 3
        val res5 = MathProblemSolverEngine.solveArithmetic("5 + -2", SolverMode.QUICK)
        assertTrue(res5.isSuccess)
        assertEquals("৩", res5.finalAnswerBn)

        val res6 = MathProblemSolverEngine.solveArithmetic("5 - +2", SolverMode.QUICK)
        assertTrue(res6.isSuccess)
        assertEquals("৩", res6.finalAnswerBn)

        // BODMAS with unary signs: 8 * +2 - 12 / +3 = 16 - 4 = 12
        val resBodmas = MathProblemSolverEngine.solveArithmetic("8 * +2 - 12 / +3", SolverMode.LEARNING)
        assertTrue(resBodmas.isSuccess)
        assertEquals("১২", resBodmas.finalAnswerBn)
    }

    @Test
    fun testInvalidArithmeticExpressionsReturnControlledError() {
        // Invalid expressions must return isSuccess = false with controlled error message, not crash
        val invalid1 = MathProblemSolverEngine.solveArithmetic("8 * +", SolverMode.QUICK)
        assertFalse(invalid1.isSuccess)
        assertNotNull(invalid1.errorMessageBn)

        val invalid2 = MathProblemSolverEngine.solveArithmetic("8 * ++2", SolverMode.QUICK)
        assertFalse(invalid2.isSuccess)
        assertNotNull(invalid2.errorMessageBn)

        val invalid3 = MathProblemSolverEngine.solveArithmetic("8 * / 2", SolverMode.QUICK)
        assertFalse(invalid3.isSuccess)
        assertNotNull(invalid3.errorMessageBn)

        val invalid4 = MathProblemSolverEngine.solveArithmetic("+", SolverMode.QUICK)
        assertFalse(invalid4.isSuccess)
        assertNotNull(invalid4.errorMessageBn)

        val invalid5 = MathProblemSolverEngine.solveArithmetic("8 *", SolverMode.QUICK)
        assertFalse(invalid5.isSuccess)
        assertNotNull(invalid5.errorMessageBn)

        val invalid6 = MathProblemSolverEngine.solveArithmetic("* 8", SolverMode.QUICK)
        assertFalse(invalid6.isSuccess)
        assertNotNull(invalid6.errorMessageBn)
    }

    // -------------------------------------------------------------
    // 2. FRACTIONS & DECIMALS
    // -------------------------------------------------------------
    @Test
    fun testFractionAdditionAndSimplification() {
        // 3/4 + 2/5 = (15 + 8)/20 = 23/20 = 1 3/20
        val res = MathProblemSolverEngine.solveFraction(3L, 4L, "+", 2L, 5L, SolverMode.LEARNING)
        assertTrue(res.isSuccess)
        assertTrue(res.finalAnswerBn.contains("২৩/২০"))
        // Check LCM step
        val lcmStep = res.steps.find { it.titleBn.contains("ল.সা.গু") }
        assertNotNull(lcmStep)
        assertTrue(lcmStep?.expressionOrMathBn?.contains("২০") == true)
    }

    @Test
    fun testFractionReductionByGcd() {
        // 3/4 - 1/4 = 2/4 = 1/2
        val res = MathProblemSolverEngine.solveFraction(3L, 4L, "-", 1L, 4L, SolverMode.QUICK)
        assertTrue(res.isSuccess)
        assertTrue(res.finalAnswerBn.contains("১/২"))
    }

    @Test
    fun testFractionMultiplicationAndDivision() {
        // 2/3 * 3/4 = 6/12 = 1/2
        val mul = MathProblemSolverEngine.solveFraction(2L, 3L, "*", 3L, 4L, SolverMode.LEARNING)
        assertTrue(mul.isSuccess)
        assertTrue(mul.finalAnswerBn.contains("১/২"))

        // 3/4 / 2/5 = 3/4 * 5/2 = 15/8
        val div = MathProblemSolverEngine.solveFraction(3L, 4L, "/", 2L, 5L, SolverMode.BCS)
        assertTrue(div.isSuccess)
        assertTrue(div.finalAnswerBn.contains("১৫/৮"))
        assertNotNull(div.bcsShortcutBn)
    }

    @Test
    fun testFractionZeroDenominator() {
        val zeroDen = MathProblemSolverEngine.solveFraction(3L, 0L, "+", 2L, 5L, SolverMode.LEARNING)
        assertFalse(zeroDen.isSuccess)
    }

    // -------------------------------------------------------------
    // 3. PERCENTAGE
    // -------------------------------------------------------------
    @Test
    fun testPercentageCalculations() {
        // 15% of 500 = 75
        val p1 = MathProblemSolverEngine.solvePercentage(
            MathProblemSolverEngine.PercentageType.OF_NUMBER,
            15.0,
            500.0,
            SolverMode.LEARNING
        )
        assertTrue(p1.isSuccess)
        assertTrue(p1.finalAnswerBn.contains("৭৫"))

        // 45 is what % of 300 = 15%
        val p2 = MathProblemSolverEngine.solvePercentage(
            MathProblemSolverEngine.PercentageType.WHAT_PERCENT_OF,
            45.0,
            300.0,
            SolverMode.QUICK
        )
        assertTrue(p2.isSuccess)
        assertTrue(p2.finalAnswerBn.contains("১৫%"))

        // 80 to 100 = 25% increase
        val p3 = MathProblemSolverEngine.solvePercentage(
            MathProblemSolverEngine.PercentageType.INCREASE_DECREASE,
            80.0,
            100.0,
            SolverMode.LEARNING
        )
        assertTrue(p3.isSuccess)
        assertTrue(p3.finalAnswerBn.contains("২৫% বৃদ্ধি"))

        // Successive: 10% and 20% -> 10 + 20 + (10*20)/100 = 32%
        val p4 = MathProblemSolverEngine.solvePercentage(
            MathProblemSolverEngine.PercentageType.SUCCESSIVE,
            10.0,
            20.0,
            SolverMode.BCS
        )
        assertTrue(p4.isSuccess)
        assertTrue(p4.finalAnswerBn.contains("৩২%"))
    }

    // -------------------------------------------------------------
    // 4. RATIO & PROPORTION
    // -------------------------------------------------------------
    @Test
    fun testRatioDivisionAndProportion() {
        // 1200 in 3:5 -> 1200 * 3/8 = 450, 1200 * 5/8 = 750
        val r1 = MathProblemSolverEngine.solveRatio(
            MathProblemSolverEngine.RatioType.DIVIDE_QUANTITY,
            1200.0,
            3.0,
            5.0,
            null,
            SolverMode.LEARNING
        )
        assertTrue(r1.isSuccess)
        assertTrue(r1.finalAnswerBn.contains("৪৫০") && r1.finalAnswerBn.contains("৭৫০"))

        // 4 : 8 = 12 : X -> X = (8 * 12) / 4 = 24
        val r2 = MathProblemSolverEngine.solveRatio(
            MathProblemSolverEngine.RatioType.FOURTH_PROPORTIONAL,
            12.0,
            4.0,
            8.0,
            null,
            SolverMode.QUICK
        )
        assertTrue(r2.isSuccess)
        assertTrue(r2.finalAnswerBn.contains("২৪"))

        // 24 : 36 -> 2 : 3
        val r3 = MathProblemSolverEngine.solveRatio(
            MathProblemSolverEngine.RatioType.SIMPLIFY,
            0.0,
            24.0,
            36.0,
            null,
            SolverMode.LEARNING
        )
        assertTrue(r3.isSuccess)
        assertTrue(r3.finalAnswerBn.contains("২ : ৩"))
    }

    // -------------------------------------------------------------
    // 5. PROFIT AND LOSS
    // -------------------------------------------------------------
    @Test
    fun testProfitAndLossCalculations() {
        // CP 500, SP 550 -> 50 profit (10%)
        val pl1 = MathProblemSolverEngine.solveProfitLoss(
            MathProblemSolverEngine.ProfitLossType.FIND_PROFIT_LOSS_PERCENT,
            500.0,
            550.0,
            null,
            null,
            SolverMode.LEARNING
        )
        assertTrue(pl1.isSuccess)
        assertTrue(pl1.finalAnswerBn.contains("৫০") && pl1.finalAnswerBn.contains("১০%"))

        // CP 500, SP 400 -> 100 loss (20%)
        val pl2 = MathProblemSolverEngine.solveProfitLoss(
            MathProblemSolverEngine.ProfitLossType.FIND_PROFIT_LOSS_PERCENT,
            500.0,
            400.0,
            null,
            null,
            SolverMode.QUICK
        )
        assertTrue(pl2.isSuccess)
        assertTrue(pl2.finalAnswerBn.contains("১০০") && pl2.finalAnswerBn.contains("২০%"))

        // Find SP: CP 800, 15% profit -> 800 * 1.15 = 920
        val pl3 = MathProblemSolverEngine.solveProfitLoss(
            MathProblemSolverEngine.ProfitLossType.FIND_SP_FROM_CP_AND_PERCENT,
            800.0,
            null,
            15.0,
            null,
            SolverMode.BCS
        )
        assertTrue(pl3.isSuccess)
        assertTrue(pl3.finalAnswerBn.contains("৯২০"))

        // Find CP: SP 550, 10% profit -> CP = 550 * 100 / 110 = 500
        val pl4 = MathProblemSolverEngine.solveProfitLoss(
            MathProblemSolverEngine.ProfitLossType.FIND_CP_FROM_SP_AND_PERCENT,
            null,
            550.0,
            10.0,
            null,
            SolverMode.LEARNING
        )
        assertTrue(pl4.isSuccess)
        assertTrue(pl4.finalAnswerBn.contains("৫০০"))

        // Marked price 1000, 15% discount -> SP = 850
        val pl5 = MathProblemSolverEngine.solveProfitLoss(
            MathProblemSolverEngine.ProfitLossType.DISCOUNT_MARKED_PRICE,
            null,
            null,
            15.0,
            1000.0,
            SolverMode.LEARNING
        )
        assertTrue(pl5.isSuccess)
        assertTrue(pl5.finalAnswerBn.contains("৮৫০"))
    }

    // -------------------------------------------------------------
    // 6. AVERAGE
    // -------------------------------------------------------------
    @Test
    fun testAverageCalculation() {
        val avg = MathProblemSolverEngine.solveAverage(listOf(10.0, 20.0, 30.0, 40.0, 50.0), SolverMode.LEARNING)
        assertTrue(avg.isSuccess)
        // Sum = 150, Count = 5, Avg = 30
        assertTrue(avg.finalAnswerBn.contains("৩০"))
        assertNotNull(avg.verificationBn)

        // Empty list
        val emptyAvg = MathProblemSolverEngine.solveAverage(emptyList(), SolverMode.QUICK)
        assertFalse(emptyAvg.isSuccess)
    }

    // -------------------------------------------------------------
    // 7. SIMPLE INTEREST
    // -------------------------------------------------------------
    @Test
    fun testSimpleInterestAllCases() {
        // P 5000, r 10%, t 3 -> I = 1500, A = 6500
        val si1 = MathProblemSolverEngine.solveSimpleInterest(5000.0, 10.0, 3.0, null, null, SolverMode.LEARNING)
        assertTrue(si1.isSuccess)
        assertTrue(si1.finalAnswerBn.contains("১৫০০") && si1.finalAnswerBn.contains("৬৫০০"))

        // Solve for P: I 1500, r 10, t 3 -> P = 5000
        val si2 = MathProblemSolverEngine.solveSimpleInterest(null, 10.0, 3.0, 1500.0, null, SolverMode.QUICK)
        assertTrue(si2.isSuccess)
        assertTrue(si2.finalAnswerBn.contains("৫০০০"))

        // Solve for r: P 5000, I 1500, t 3 -> r = 10%
        val si3 = MathProblemSolverEngine.solveSimpleInterest(5000.0, null, 3.0, 1500.0, null, SolverMode.LEARNING)
        assertTrue(si3.isSuccess)
        assertTrue(si3.finalAnswerBn.contains("১০%"))

        // Solve for t: P 5000, I 1500, r 10 -> t = 3
        val si4 = MathProblemSolverEngine.solveSimpleInterest(5000.0, 10.0, null, 1500.0, null, SolverMode.BCS)
        assertTrue(si4.isSuccess)
        assertTrue(si4.finalAnswerBn.contains("৩"))
    }

    // -------------------------------------------------------------
    // 8. TIME AND WORK
    // -------------------------------------------------------------
    @Test
    fun testTimeAndWork() {
        // A in 10, B in 15 -> (10 * 15) / (10 + 15) = 150 / 25 = 6 days
        val w1 = MathProblemSolverEngine.solveTimeAndWork(
            MathProblemSolverEngine.WorkType.TWO_PERSONS,
            10.0,
            15.0,
            null,
            SolverMode.LEARNING
        )
        assertTrue(w1.isSuccess)
        assertTrue(w1.finalAnswerBn.contains("৬"))
        assertNotNull(w1.verificationBn)

        // Three persons: A 10, B 12, C 15 -> 1 / (1/10 + 1/12 + 1/15) = 1 / (6+5+4 / 60) = 60/15 = 4 days
        val w2 = MathProblemSolverEngine.solveTimeAndWork(
            MathProblemSolverEngine.WorkType.THREE_PERSONS,
            10.0,
            12.0,
            15.0,
            SolverMode.QUICK
        )
        assertTrue(w2.isSuccess)
        assertTrue(w2.finalAnswerBn.contains("৪"))

        // Pipe Cistern: Fill in 10, Empty in 15 -> (10 * 15) / (15 - 10) = 150 / 5 = 30 hrs
        val w3 = MathProblemSolverEngine.solveTimeAndWork(
            MathProblemSolverEngine.WorkType.PIPE_CISTERN,
            10.0,
            15.0,
            null,
            SolverMode.LEARNING
        )
        assertTrue(w3.isSuccess)
        assertTrue(w3.finalAnswerBn.contains("৩০"))

        // Pipe Cistern invalid: Empty in 10, Fill in 15 -> cistern will never fill
        val w4 = MathProblemSolverEngine.solveTimeAndWork(
            MathProblemSolverEngine.WorkType.PIPE_CISTERN,
            15.0,
            10.0,
            null,
            SolverMode.LEARNING
        )
        assertFalse(w4.isSuccess)
    }

    // -------------------------------------------------------------
    // 9. SPEED, DISTANCE, AND TIME
    // -------------------------------------------------------------
    @Test
    fun testSpeedDistanceTime() {
        // Speed: D 120 km, T 2 hrs -> S = 60 km/h = 16.67 m/s
        val s1 = MathProblemSolverEngine.solveSpeedDistanceTime(null, 120.0, 2.0, SolverMode.LEARNING)
        assertTrue(s1.isSuccess)
        assertTrue(s1.finalAnswerBn.contains("৬০ km/h"))

        // Distance: S 60, T 2.5 -> D = 150 km
        val s2 = MathProblemSolverEngine.solveSpeedDistanceTime(60.0, null, 2.5, SolverMode.QUICK)
        assertTrue(s2.isSuccess)
        assertTrue(s2.finalAnswerBn.contains("১৫০ km"))

        // Time: D 150, S 50 -> T = 3 hrs
        val s3 = MathProblemSolverEngine.solveSpeedDistanceTime(50.0, 150.0, null, SolverMode.BCS)
        assertTrue(s3.isSuccess)
        assertTrue(s3.finalAnswerBn.contains("৩ ঘন্টা"))
    }

    // -------------------------------------------------------------
    // 10. NUMBER SYSTEM & DIVISIBILITY
    // -------------------------------------------------------------
    @Test
    fun testDivisibilityRules() {
        // Divisible by 3: 7521
        val d3 = MathProblemSolverEngine.solveDivisibility(7521L, 3, SolverMode.LEARNING)
        assertTrue(d3.isSuccess)
        assertTrue(d3.finalAnswerBn.contains("নিঃশেষে বিভাজ্য"))

        // Not divisible by 3: 7522
        val d3not = MathProblemSolverEngine.solveDivisibility(7522L, 3, SolverMode.LEARNING)
        assertTrue(d3not.isSuccess)
        assertTrue(d3not.finalAnswerBn.contains("বিভাজ্য নয়"))

        // Divisible by 11: 91828
        val d11 = MathProblemSolverEngine.solveDivisibility(91828L, 11, SolverMode.BCS)
        assertTrue(d11.isSuccess)
        assertTrue(d11.finalAnswerBn.contains("নিঃশেষে বিভাজ্য"))
    }

    // -------------------------------------------------------------
    // 11. HCF AND LCM
    // -------------------------------------------------------------
    @Test
    fun testHcfLcm() {
        // 24 and 36 -> HCF 12, LCM 72
        val hl = MathProblemSolverEngine.solveHcfLcm(listOf(24L, 36L), SolverMode.LEARNING)
        assertTrue(hl.isSuccess)
        assertTrue(hl.finalAnswerBn.contains("১২") && hl.finalAnswerBn.contains("৭২"))
        // Check verification invariant
        assertNotNull(hl.verificationBn)
    }

    // -------------------------------------------------------------
    // 12. SQUARES, CUBES, AND ROOTS
    // -------------------------------------------------------------
    @Test
    fun testSquareCubeRoots() {
        // Square of 12 -> 144
        val sq = MathProblemSolverEngine.solveSquareCube(12.0, MathProblemSolverEngine.SquareCubeOp.SQUARE, SolverMode.LEARNING)
        assertTrue(sq.isSuccess)
        assertTrue(sq.finalAnswerBn.contains("১৪৪"))

        // Sqrt of 144 -> 12
        val sqrt = MathProblemSolverEngine.solveSquareCube(144.0, MathProblemSolverEngine.SquareCubeOp.SQUARE_ROOT, SolverMode.LEARNING)
        assertTrue(sqrt.isSuccess)
        assertTrue(sqrt.finalAnswerBn.contains("১২"))

        // Negative sqrt error
        val negSqrt = MathProblemSolverEngine.solveSquareCube(-25.0, MathProblemSolverEngine.SquareCubeOp.SQUARE_ROOT, SolverMode.LEARNING)
        assertFalse(negSqrt.isSuccess)

        // Cube of 5 -> 125
        val cb = MathProblemSolverEngine.solveSquareCube(5.0, MathProblemSolverEngine.SquareCubeOp.CUBE, SolverMode.LEARNING)
        assertTrue(cb.isSuccess)
        assertTrue(cb.finalAnswerBn.contains("১২৫"))

        // Cube root of 125 -> 5
        val cbrt = MathProblemSolverEngine.solveSquareCube(125.0, MathProblemSolverEngine.SquareCubeOp.CUBE_ROOT, SolverMode.LEARNING)
        assertTrue(cbrt.isSuccess)
        assertTrue(cbrt.finalAnswerBn.contains("৫"))
    }

    // -------------------------------------------------------------
    // 13. LINEAR EQUATIONS
    // -------------------------------------------------------------
    @Test
    fun testLinearEquations() {
        // 3x + 12 = 45 -> 3x = 33 -> x = 11
        val eq1 = MathProblemSolverEngine.solveLinearEquation("3x + 12 = 45", SolverMode.LEARNING)
        assertTrue(eq1.isSuccess)
        assertTrue(eq1.finalAnswerBn.contains("১১"))
        assertNotNull(eq1.verificationBn)

        // 5x - 8 = 2x + 16 -> 3x = 24 -> x = 8
        val eq2 = MathProblemSolverEngine.solveLinearEquation("5x - 8 = 2x + 16", SolverMode.BCS)
        assertTrue(eq2.isSuccess)
        assertTrue(eq2.finalAnswerBn.contains("৮"))
        assertNotNull(eq2.bcsShortcutBn)

        // Invalid equation without '='
        val noEq = MathProblemSolverEngine.solveLinearEquation("3x + 12", SolverMode.QUICK)
        assertFalse(noEq.isSuccess)
    }

    // -------------------------------------------------------------
    // BATCH 3 REGRESSION TESTS: COMPOUND LINEAR EQUATIONS
    // -------------------------------------------------------------
    @Test
    fun testCompoundLinearEquations() {
        // 2(x + 3) = 14 -> 2x + 6 = 14 -> 2x = 8 -> x = 4
        val res1 = MathProblemSolverEngine.solveLinearEquation("2(x + 3) = 14", SolverMode.LEARNING)
        assertTrue(res1.isSuccess)
        assertEquals("x = ৪", res1.finalAnswerBn)
        assertNotNull(res1.verificationBn)
        // Check expansion step exists
        val expandStep1 = res1.steps.find { it.titleBn.contains("বন্ধনীর গুণফল সম্প্রসারণ") }
        assertNotNull(expandStep1)
        assertTrue(expandStep1?.expressionOrMathBn?.contains("২x + ৬ = ১৪") == true)

        // 3(x - 2) = 12 -> 3x - 6 = 12 -> 3x = 18 -> x = 6
        val res2 = MathProblemSolverEngine.solveLinearEquation("3(x - 2) = 12", SolverMode.QUICK)
        assertTrue(res2.isSuccess)
        assertEquals("x = ৬", res2.finalAnswerBn)

        // 2(x + 3) = 2x + 6 -> 2x + 6 = 2x + 6 -> 0 = 0 (Infinitely many solutions / Identity)
        val resIdentity = MathProblemSolverEngine.solveLinearEquation("2(x + 3) = 2x + 6", SolverMode.LEARNING)
        assertTrue(resIdentity.isSuccess)
        assertTrue(resIdentity.finalAnswerBn.contains("অসংখ্য সমাধান"))
        assertTrue(resIdentity.finalAnswerBn.contains("অভেদ"))

        // Negative coefficients
        // -2(x + 3) = -14 -> -2x - 6 = -14 -> -2x = -8 -> x = 4
        val resNeg1 = MathProblemSolverEngine.solveLinearEquation("-2(x + 3) = -14", SolverMode.QUICK)
        assertTrue(resNeg1.isSuccess)
        assertEquals("x = ৪", resNeg1.finalAnswerBn)

        // -3(x - 2) = 12 -> -3x + 6 = 12 -> -3x = 6 -> x = -2
        val resNeg2 = MathProblemSolverEngine.solveLinearEquation("-3(x - 2) = 12", SolverMode.QUICK)
        assertTrue(resNeg2.isSuccess)
        assertEquals("x = -২", resNeg2.finalAnswerBn)

        // 3(2 - x) = 12 -> 6 - 3x = 12 -> -3x = 6 -> x = -2
        val resNeg3 = MathProblemSolverEngine.solveLinearEquation("3(2 - x) = 12", SolverMode.QUICK)
        assertTrue(resNeg3.isSuccess)
        assertEquals("x = -২", resNeg3.finalAnswerBn)

        // -(x + 3) = 5 -> -x - 3 = 5 -> -x = 8 -> x = -8
        val resNeg4 = MathProblemSolverEngine.solveLinearEquation("-(x + 3) = 5", SolverMode.QUICK)
        assertTrue(resNeg4.isSuccess)
        assertEquals("x = -৮", resNeg4.finalAnswerBn)

        // Expressions with spaces
        val resSpaces1 = MathProblemSolverEngine.solveLinearEquation("  2 ( x + 3 )  =  14  ", SolverMode.QUICK)
        assertTrue(resSpaces1.isSuccess)
        assertEquals("x = ৪", resSpaces1.finalAnswerBn)

        val resSpaces2 = MathProblemSolverEngine.solveLinearEquation(" 3 ( x - 2 ) = 12 ", SolverMode.QUICK)
        assertTrue(resSpaces2.isSuccess)
        assertEquals("x = ৬", resSpaces2.finalAnswerBn)

        val resSpaces3 = MathProblemSolverEngine.solveLinearEquation(" - 3 ( x - 2 ) = 12 ", SolverMode.QUICK)
        assertTrue(resSpaces3.isSuccess)
        assertEquals("x = -২", resSpaces3.finalAnswerBn)

        // Multiplication with '*'
        val resMult = MathProblemSolverEngine.solveLinearEquation("2*(x + 3) = 14", SolverMode.QUICK)
        assertTrue(resMult.isSuccess)
        assertEquals("x = ৪", resMult.finalAnswerBn)

        // Bengali numerals in equation
        val resBn = MathProblemSolverEngine.solveLinearEquation("২(x + ৩) = ১৪", SolverMode.QUICK)
        assertTrue(resBn.isSuccess)
        assertEquals("x = ৪", resBn.finalAnswerBn)
    }

    @Test
    fun testCompoundLinearEquationMalformedAndUnsupported() {
        // Malformed parentheses: missing closing
        val unclosed = MathProblemSolverEngine.solveLinearEquation("2(x + 3 = 14", SolverMode.QUICK)
        assertFalse(unclosed.isSuccess)
        assertTrue(unclosed.errorMessageBn?.contains("বন্ধনীর") == true)

        // Malformed parentheses: extra closing
        val extraClose = MathProblemSolverEngine.solveLinearEquation("2(x + 3)) = 14", SolverMode.QUICK)
        assertFalse(extraClose.isSuccess)
        assertTrue(extraClose.errorMessageBn?.contains("বন্ধনীর") == true)

        // Empty parentheses
        val emptyParen = MathProblemSolverEngine.solveLinearEquation("2() = 14", SolverMode.QUICK)
        assertFalse(emptyParen.isSuccess)
        assertTrue(emptyParen.errorMessageBn?.contains("বন্ধনীর") == true)

        // Nested parentheses
        val nested = MathProblemSolverEngine.solveLinearEquation("2((x + 3)) = 14", SolverMode.QUICK)
        assertFalse(nested.isSuccess)
        assertTrue(nested.errorMessageBn?.contains("নেস্টেড বন্ধনী") == true)

        // Non-linear expression: quadratic
        val quadratic = MathProblemSolverEngine.solveLinearEquation("x^2 + 4 = 20", SolverMode.QUICK)
        assertFalse(quadratic.isSuccess)
        assertTrue(quadratic.errorMessageBn?.contains("অরৈখিক") == true)

        // Variable multiplied by variable expression
        val nonlinearVar = MathProblemSolverEngine.solveLinearEquation("x(x + 3) = 14", SolverMode.QUICK)
        assertFalse(nonlinearVar.isSuccess)
        assertTrue(nonlinearVar.errorMessageBn?.contains("অরৈখিক") == true)

        // Multiple/other variables
        val multiVar = MathProblemSolverEngine.solveLinearEquation("2x + 3y = 12", SolverMode.QUICK)
        assertFalse(multiVar.isSuccess)
        assertTrue(multiVar.errorMessageBn?.contains("চলক") == true)

        // Impossible equation: 2(x + 3) = 2x + 10 -> 0 = 4
        val impossible = MathProblemSolverEngine.solveLinearEquation("2(x + 3) = 2x + 10", SolverMode.QUICK)
        assertFalse(impossible.isSuccess)
        assertTrue(impossible.errorMessageBn?.contains("কোনো বাস্তব সমাধান নেই") == true)
    }

    // -------------------------------------------------------------
    // BATCH 3 REGRESSION TESTS: SPEED & DISTANCE TIME RESULTS
    // -------------------------------------------------------------
    @Test
    fun testSpeedDistanceTimeDurationFormatting() {
        // 120 km at 60 km/h -> 2 hours
        val t1 = MathProblemSolverEngine.solveSpeedDistanceTime(60.0, 120.0, null, SolverMode.LEARNING)
        assertTrue(t1.isSuccess)
        assertEquals("২ ঘন্টা", t1.finalAnswerBn)

        // 90 km at 60 km/h -> 1 hour 30 minutes
        val t2 = MathProblemSolverEngine.solveSpeedDistanceTime(60.0, 90.0, null, SolverMode.LEARNING)
        assertTrue(t2.isSuccess)
        assertEquals("১.৫ ঘন্টা (১ ঘন্টা ৩০ মিনিট)", t2.finalAnswerBn)
        assertTrue(t2.finalAnswerBn.contains("১ ঘন্টা ৩০ মিনিট"))
        assertTrue(t2.finalAnswerBn.contains("১.৫ ঘন্টা"))
        val convertStep2 = t2.steps.find { it.titleBn.contains("ঘন্টাকে ঘন্টা ও মিনিটে রূপান্তর") }
        assertNotNull(convertStep2)

        // 100 km at 60 km/h -> 1 hour 40 minutes
        val t3 = MathProblemSolverEngine.solveSpeedDistanceTime(60.0, 100.0, null, SolverMode.LEARNING)
        assertTrue(t3.isSuccess)
        assertEquals("১.৬৬৬৭ ঘন্টা (১ ঘন্টা ৪০ মিনিট)", t3.finalAnswerBn)
        assertTrue(t3.finalAnswerBn.contains("১ ঘন্টা ৪০ মিনিট"))
        assertTrue(t3.finalAnswerBn.contains("১.৬৬৬৭ ঘন্টা"))

        // Case producing non-integer number of minutes with clearly defined rounding policy:
        // 50 km at 80 km/h = 0.625 hrs = 37.5 mins = 37 mins 30 secs (approx 38 mins)
        val t4 = MathProblemSolverEngine.solveSpeedDistanceTime(80.0, 50.0, null, SolverMode.LEARNING)
        assertTrue(t4.isSuccess)
        assertTrue(t4.finalAnswerBn.contains("০.৬২৫ ঘন্টা"))
        assertTrue(t4.finalAnswerBn.contains("৩৭ মিনিট ৩০ সেকেন্ড"))
        assertTrue(t4.finalAnswerBn.contains("৩৮ মিনিট"))

        // 100 km at 70 km/h = 1.42857 hrs = 1 hr 25 mins 43 secs (approx 1 hr 26 mins)
        val t5 = MathProblemSolverEngine.solveSpeedDistanceTime(70.0, 100.0, null, SolverMode.LEARNING)
        assertTrue(t5.isSuccess)
        assertTrue(t5.finalAnswerBn.contains("১.৪২৮৬ ঘন্টা"))
        assertTrue(t5.finalAnswerBn.contains("১ ঘন্টা ২৫ মিনিট ৪৩ সেকেন্ড"))
        assertTrue(t5.finalAnswerBn.contains("১ ঘন্টা ২৬ মিনিট"))

        // Under 1 hour with exact minutes: 30 km at 60 km/h = 0.5 hrs = 30 minutes
        val t6 = MathProblemSolverEngine.solveSpeedDistanceTime(60.0, 30.0, null, SolverMode.QUICK)
        assertTrue(t6.isSuccess)
        assertEquals("০.৫ ঘন্টা (৩০ মিনিট)", t6.finalAnswerBn)
    }

    // -------------------------------------------------------------
    // LEARNING MODES & SIMILAR PROBLEM GENERATOR
    // -------------------------------------------------------------
    @Test
    fun testLearningModesDifferences() {
        val learning = MathProblemSolverEngine.solvePercentage(
            MathProblemSolverEngine.PercentageType.OF_NUMBER,
            20.0,
            100.0,
            SolverMode.LEARNING
        )
        assertNotNull(learning.verificationBn)

        val bcs = MathProblemSolverEngine.solvePercentage(
            MathProblemSolverEngine.PercentageType.OF_NUMBER,
            20.0,
            100.0,
            SolverMode.BCS
        )
        assertNotNull(bcs.bcsShortcutBn)
    }

    @Test
    fun testSimilarProblemGeneratorAllTopics() {
        for (topic in SolverTopic.entries) {
            val inputs = MathProblemSolverEngine.generateSimilarInputs(topic)
            assertTrue("Topic $topic should have inputs", inputs.isNotEmpty())
        }
    }

    // -------------------------------------------------------------
    // BUG 5 REGRESSION TESTS: Bengali Decimal Input with Comma Separator
    // -------------------------------------------------------------
    @Test
    fun testBengaliDecimalInputParsing() {
        // Bengali digits with comma separator: ২,৫ parses as 2.5
        val v1 = com.example.ui.screens.parseBnToDouble("২,৫")
        assertNotNull(v1)
        assertEquals(2.5, v1!!, 0.0001)

        // Bengali digits with dot separator: ২.৫ parses as 2.5
        val v2 = com.example.ui.screens.parseBnToDouble("২.৫")
        assertNotNull(v2)
        assertEquals(2.5, v2!!, 0.0001)

        // ASCII 2.5 parses correctly
        val v3 = com.example.ui.screens.parseBnToDouble("2.5")
        assertNotNull(v3)
        assertEquals(2.5, v3!!, 0.0001)

        // ASCII 2,5 parses correctly
        val v3Comma = com.example.ui.screens.parseBnToDouble("2,5")
        assertNotNull(v3Comma)
        assertEquals(2.5, v3Comma!!, 0.0001)

        // Bengali integer ২৫ parses correctly as 25.0
        val v4 = com.example.ui.screens.parseBnToDouble("২৫")
        assertNotNull(v4)
        assertEquals(25.0, v4!!, 0.0001)

        // Negative decimal inputs
        val neg1 = com.example.ui.screens.parseBnToDouble("-২,৫")
        assertNotNull(neg1)
        assertEquals(-2.5, neg1!!, 0.0001)

        val neg2 = com.example.ui.screens.parseBnToDouble("-২.৫")
        assertNotNull(neg2)
        assertEquals(-2.5, neg2!!, 0.0001)

        val neg3 = com.example.ui.screens.parseBnToDouble("-২৫")
        assertNotNull(neg3)
        assertEquals(-25.0, neg3!!, 0.0001)

        // Sub-1 decimal inputs
        val subZero1 = com.example.ui.screens.parseBnToDouble("০,৫")
        assertNotNull(subZero1)
        assertEquals(0.5, subZero1!!, 0.0001)

        val subZero2 = com.example.ui.screens.parseBnToDouble(",৫")
        assertNotNull(subZero2)
        assertEquals(0.5, subZero2!!, 0.0001)

        // Multi-decimal place unambiguous commas
        val multi1 = com.example.ui.screens.parseBnToDouble("২,২৫")
        assertNotNull(multi1)
        assertEquals(2.25, multi1!!, 0.0001)

        // Ambiguous thousands separator rejection (e.g. 1,234 or ১,২৩৪ or multiple commas)
        org.junit.Assert.assertNull(com.example.ui.screens.parseBnToDouble("1,234"))
        org.junit.Assert.assertNull(com.example.ui.screens.parseBnToDouble("১,২৩৪"))
        org.junit.Assert.assertNull(com.example.ui.screens.parseBnToDouble("25,000"))
        org.junit.Assert.assertNull(com.example.ui.screens.parseBnToDouble("1,234,567"))
        org.junit.Assert.assertNull(com.example.ui.screens.parseBnToDouble("1,00,000"))

        // Standard thousands grouping with dot decimal
        val withThousands = com.example.ui.screens.parseBnToDouble("1,234.56")
        assertNotNull(withThousands)
        assertEquals(1234.56, withThousands!!, 0.0001)

        // Invalid inputs
        org.junit.Assert.assertNull(com.example.ui.screens.parseBnToDouble("abc"))
        org.junit.Assert.assertNull(com.example.ui.screens.parseBnToDouble(""))
        org.junit.Assert.assertNull(com.example.ui.screens.parseBnToDouble(null))
        org.junit.Assert.assertNull(com.example.ui.screens.parseBnToDouble("2,"))

        // Confirm existing Problem Solver functionality with parsed decimal input
        val solverRes = MathProblemSolverEngine.solvePercentage(
            MathProblemSolverEngine.PercentageType.OF_NUMBER,
            v1, // 2.5%
            200.0,
            SolverMode.QUICK
        )
        assertTrue(solverRes.isSuccess)
        assertEquals("৫", solverRes.finalAnswerBn) // 2.5% of 200 = 5
    }

    // -------------------------------------------------------------
    // BATCH 4 REGRESSION TESTS: Numeric Overflow, Sign Normalization, Boundary Safety
    // -------------------------------------------------------------
    @Test
    fun testFractionNegativeDenominatorNormalizationAndSigns() {
        // 1 / -2 + 1 / 2 = 0
        val resAdd = MathProblemSolverEngine.solveFraction(1L, -2L, "+", 1L, 2L, SolverMode.QUICK)
        assertTrue(resAdd.isSuccess)
        assertEquals("০", resAdd.finalAnswerBn)

        // 3 / -4 - 1 / 4 = -4 / 4 = -1
        val resSub = MathProblemSolverEngine.solveFraction(3L, -4L, "-", 1L, 4L, SolverMode.QUICK)
        assertTrue(resSub.isSuccess)
        assertEquals("-১", resSub.finalAnswerBn)

        // 1 / 2 / (-1 / 4) = 1/2 * -4/1 = -2
        val resDiv = MathProblemSolverEngine.solveFraction(1L, 2L, "/", -1L, 4L, SolverMode.QUICK)
        assertTrue(resDiv.isSuccess)
        assertEquals("-২", resDiv.finalAnswerBn)

        // -2 / 3 * -3 / 2 = 1
        val resMul = MathProblemSolverEngine.solveFraction(-2L, 3L, "*", -3L, 2L, SolverMode.QUICK)
        assertTrue(resMul.isSuccess)
        assertEquals("১", resMul.finalAnswerBn)
    }

    @Test
    fun testFractionDivisionByZeroNumeratorDivisor() {
        // 1/2 / 0/3 => division by 0 fraction
        val res = MathProblemSolverEngine.solveFraction(1L, 2L, "/", 0L, 3L, SolverMode.QUICK)
        assertFalse(res.isSuccess)
        assertNotNull(res.errorMessageBn)
        assertTrue(res.errorMessageBn?.contains("শূন্য") == true || res.errorMessageBn?.contains("০") == true)
    }

    @Test
    fun testFractionOverflowReturnsControlledError() {
        // Very large numerators that would overflow Long in multiplication
        val res = MathProblemSolverEngine.solveFraction(3_000_000_000L, 1L, "*", 4_000_000_000L, 1L, SolverMode.QUICK)
        assertFalse(res.isSuccess)
        assertNotNull(res.errorMessageBn)
        assertTrue(res.errorMessageBn?.contains("সীমার বাইরে") == true || res.errorMessageBn?.contains("ওভারফ্লো") == true)

        // Long.MIN_VALUE input
        val resMin = MathProblemSolverEngine.solveFraction(Long.MIN_VALUE, 1L, "+", 1L, 1L, SolverMode.QUICK)
        assertFalse(resMin.isSuccess)
        assertNotNull(resMin.errorMessageBn)
    }

    @Test
    fun testGcdLcmBoundariesAndOverflow() {
        // GCD with zero
        assertEquals(5L, com.example.math.NumberSystemProvider.gcd(5L, 0L))
        assertEquals(5L, com.example.math.NumberSystemProvider.gcd(0L, 5L))

        // GCD with negative numbers
        assertEquals(6L, com.example.math.NumberSystemProvider.gcd(-12L, 18L))
        assertEquals(6L, com.example.math.NumberSystemProvider.gcd(-12L, -18L))

        // GCD with Long.MIN_VALUE must calculate exact mathematical GCD
        assertEquals(2L, com.example.math.NumberSystemProvider.gcd(Long.MIN_VALUE, 2L))
        assertEquals(4L, com.example.math.NumberSystemProvider.gcd(Long.MIN_VALUE, 4L))
        assertEquals(16L, com.example.math.NumberSystemProvider.gcd(Long.MIN_VALUE, 16L))
        assertEquals(1L, com.example.math.NumberSystemProvider.gcd(Long.MIN_VALUE, 3L))
        assertEquals(Long.MAX_VALUE, com.example.math.NumberSystemProvider.gcd(Long.MIN_VALUE, Long.MIN_VALUE))

        // LCM overflow check returns -1
        val lcmOverflow = com.example.math.NumberSystemProvider.lcm(5_000_000_000L, 5_000_000_001L)
        assertEquals(-1L, lcmOverflow)

        // HCF/LCM solver with overflow values returns controlled error
        val resHcfLcm = MathProblemSolverEngine.solveHcfLcm(listOf(5_000_000_000L, 5_000_000_001L), SolverMode.QUICK)
        assertFalse(resHcfLcm.isSuccess)
        assertNotNull(resHcfLcm.errorMessageBn)
    }

    @Test
    fun testPrimeFactorizationBoundaries() {
        // 0 and 1 have no prime factors
        assertTrue(com.example.math.NumberSystemProvider.getPrimeFactors(0L).isEmpty())
        assertTrue(com.example.math.NumberSystemProvider.getPrimeFactors(1L).isEmpty())
        assertTrue(com.example.math.NumberSystemProvider.getPrimeFactors(-10L).isEmpty())

        // 2 has prime factor [2]
        assertEquals(listOf(2L), com.example.math.NumberSystemProvider.getPrimeFactors(2L))

        // Factors of 1 is [1]
        assertEquals(listOf(1L), com.example.math.NumberSystemProvider.getFactors(1L))
        assertTrue(com.example.math.NumberSystemProvider.getFactors(0L).isEmpty())
        assertTrue(com.example.math.NumberSystemProvider.getFactors(-5L).isEmpty())

        // Prime check for large prime does not overflow loop
        assertTrue(com.example.math.PrimeNumberProvider.isPrime(104729))
        assertFalse(com.example.math.PrimeNumberProvider.isPrime(1))
        assertFalse(com.example.math.PrimeNumberProvider.isPrime(0))
        assertFalse(com.example.math.PrimeNumberProvider.isPrime(-7))
    }

    @Test
    fun testRatioSimplifyValidation() {
        // Non-positive terms rejected
        val resZero = MathProblemSolverEngine.solveRatio(
            MathProblemSolverEngine.RatioType.SIMPLIFY,
            0.0,
            0.0,
            5.0,
            null,
            SolverMode.QUICK
        )
        assertFalse(resZero.isSuccess)
        assertNotNull(resZero.errorMessageBn)

        val resNeg = MathProblemSolverEngine.solveRatio(
            MathProblemSolverEngine.RatioType.SIMPLIFY,
            0.0,
            -4.0,
            8.0,
            null,
            SolverMode.QUICK
        )
        assertFalse(resNeg.isSuccess)
        assertNotNull(resNeg.errorMessageBn)
    }

    @Test
    fun testSquareCubeBoundaryAndOverflow() {
        // NaN input
        val nanRes = MathProblemSolverEngine.solveSquareCube(Double.NaN, MathProblemSolverEngine.SquareCubeOp.SQUARE, SolverMode.QUICK)
        assertFalse(nanRes.isSuccess)

        // Infinity input
        val infRes = MathProblemSolverEngine.solveSquareCube(Double.POSITIVE_INFINITY, MathProblemSolverEngine.SquareCubeOp.SQUARE, SolverMode.QUICK)
        assertFalse(infRes.isSuccess)

        // Overflow in square
        val overflowSq = MathProblemSolverEngine.solveSquareCube(1e200, MathProblemSolverEngine.SquareCubeOp.SQUARE, SolverMode.QUICK)
        assertFalse(overflowSq.isSuccess)
        assertNotNull(overflowSq.errorMessageBn)

        // Overflow in cube
        val overflowCb = MathProblemSolverEngine.solveSquareCube(1e150, MathProblemSolverEngine.SquareCubeOp.CUBE, SolverMode.QUICK)
        assertFalse(overflowCb.isSuccess)
        assertNotNull(overflowCb.errorMessageBn)
    }

    @Test
    fun testFinalReleaseGateVerification() {
        // 1. GCD Long.MIN_VALUE powers of 2
        assertEquals(2L, com.example.math.NumberSystemProvider.gcd(Long.MIN_VALUE, 2L))
        assertEquals(64L, com.example.math.NumberSystemProvider.gcd(Long.MIN_VALUE, 64L))
        assertEquals(1024L, com.example.math.NumberSystemProvider.gcd(Long.MIN_VALUE, 1024L))

        // 2. LCM overflow sentinel consistency in calculateGcdLcm
        val resOverflow = com.example.math.NumberSystemProvider.calculateGcdLcm(5_000_000_000L, 5_000_000_001L)
        assertEquals(-1L, resOverflow.lcm)
        assertTrue(resOverflow.formulaCheckBn.contains("অতিরিক্ত") || resOverflow.formulaCheckBn.contains("ওভারফ্লো"))
        assertFalse(resOverflow.formulaCheckBn.contains("উভয় পক্ষ সমান"))
        assertTrue(resOverflow.lcmSteps.any { it.detailBn.contains("সীমার বাইরে") || it.detailBn.contains("ওভারফ্লো") })

        // 3. Fraction normalization and checked arithmetic for extreme values
        val minFracRes = MathProblemSolverEngine.solveFraction(Long.MIN_VALUE, 1L, "+", 0L, 1L, SolverMode.QUICK)
        assertFalse(minFracRes.isSuccess)

        val negDenFrac = com.example.math.VisualMathEngine.analyzeFraction(1, -2)
        assertEquals(-1, negDenFrac.simplifiedNumerator)
        assertEquals(2, negDenFrac.simplifiedDenominator)
        assertEquals(2, negDenFrac.denominator)

        // 4. Prime/composite classification on extreme and large values
        val classEven = com.example.math.NumberSystemProvider.classifyNumber(1_000_000_000_000L)
        assertTrue(classEven.contains("যৌগিক"))
        val classPrime = com.example.math.NumberSystemProvider.classifyNumber(104729L)
        assertTrue(classPrime.contains("মৌলিক"))

        // 5. Triangle perimeter with negative side
        val negSideTri = com.example.math.VisualMathEngine.calculateTriangle(6.0, 4.0, sideA = -1.0, sideC = 5.0)
        assertFalse(negSideTri.isValid)
        assertNotNull(negSideTri.errorMessageBn)
    }

    // -------------------------------------------------------------
    // 14. QUADRATIC EQUATIONS, FACTORIZATION & SIMPLIFICATION
    // -------------------------------------------------------------
    @Test
    fun testQuadraticEquationsRealEqualAndComplex() {
        // x^2 - 5x + 6 = 0 -> roots 3 and 2
        val qReal = MathProblemSolverEngine.solveQuadraticEquation(1.0, -5.0, 6.0, SolverMode.LEARNING)
        assertTrue(qReal.isSuccess)
        assertTrue(qReal.isExactResult)
        assertTrue(qReal.finalAnswerBn.contains("৩") && qReal.finalAnswerBn.contains("২"))

        // x^2 - 4x + 4 = 0 -> equal root 2
        val qEqual = MathProblemSolverEngine.solveQuadraticEquation(1.0, -4.0, 4.0, SolverMode.QUICK)
        assertTrue(qEqual.isSuccess)
        assertTrue(qEqual.finalAnswerBn.contains("২"))

        // x^2 + x + 1 = 0 -> discriminant -3 < 0 (complex conjugate roots)
        val qComplex = MathProblemSolverEngine.solveQuadraticEquation(1.0, 1.0, 1.0, SolverMode.BCS)
        assertTrue(qComplex.isSuccess)
        assertTrue(qComplex.finalAnswerBn.contains("i"))

        // a = 0 invalid quadratic
        val qZeroA = MathProblemSolverEngine.solveQuadraticEquation(0.0, 2.0, -4.0, SolverMode.QUICK)
        assertFalse(qZeroA.isSuccess)
    }

    @Test
    fun testFactorizationAndSimplification() {
        // Integer prime factorization: 360 = 2^3 * 3^2 * 5
        val fInt = MathProblemSolverEngine.solveFactorization("360", SolverMode.LEARNING)
        assertTrue(fInt.isSuccess)
        assertTrue(fInt.finalAnswerBn.contains("২") && fInt.finalAnswerBn.contains("৩") && fInt.finalAnswerBn.contains("৫"))

        // Algebraic trinomial: x^2 + 5x + 6 = (x + 2)(x + 3)
        val fAlg = MathProblemSolverEngine.solveFactorization("x^2 + 5x + 6", SolverMode.LEARNING)
        assertTrue(fAlg.isSuccess)
        assertTrue(fAlg.finalAnswerBn.contains("x + ২") || fAlg.finalAnswerBn.contains("x + ৩"))

        // Radical simplification: √72 = 6√2
        val sRad = MathProblemSolverEngine.solveSimplification("√72", SolverMode.LEARNING)
        assertTrue(sRad.isSuccess)
        assertFalse(sRad.isExactResult)
        assertTrue(sRad.finalAnswerBn.contains("৬√২"))
        assertNotNull(sRad.approximateResultBn)

        // Fraction simplification: 48/72 = 2/3
        val sFrac = MathProblemSolverEngine.solveSimplification("48/72", SolverMode.QUICK)
        assertTrue(sFrac.isSuccess)
        assertTrue(sFrac.isExactResult)
        assertTrue(sFrac.finalAnswerBn.contains("২/৩"))
    }

    @Test
    fun testSharedMathEngineRationalAndAnswerEquivalence() {
        val r1 = com.example.math.Rational.of(2, 4)
        val r2 = com.example.math.Rational.of(1, 2)
        assertEquals(r1, r2)
        assertEquals(com.example.math.Rational.of(5, 6), r1 + com.example.math.Rational.of(1, 3))

        assertTrue(com.example.math.SharedMathEngine.isAnswerCorrect("২/৪", "1/2"))
        assertTrue(com.example.math.SharedMathEngine.isAnswerCorrect("0.5", "১/২"))
        assertTrue(com.example.math.SharedMathEngine.isAnswerCorrect("সত্য", "True"))
    }

    @Test
    fun testEuclideanDivisionNegativeOperandsAndBoundaryOverflow() {
        // -17 = 5 * (-4) + 3 (remainder must be non-negative: 0 <= r < |5|)
        val divNegDividend = com.example.math.SharedMathEngine.integerDivision(-17L, 5L)
        assertEquals(-4L, divNegDividend.quotient)
        assertEquals(3L, divNegDividend.remainder)
        assertEquals(-17L, 5L * divNegDividend.quotient + divNegDividend.remainder)

        // 17 = (-5) * (-3) + 2
        val divNegDivisor = com.example.math.SharedMathEngine.integerDivision(17L, -5L)
        assertEquals(-3L, divNegDivisor.quotient)
        assertEquals(2L, divNegDivisor.remainder)
        assertEquals(17L, -5L * divNegDivisor.quotient + divNegDivisor.remainder)

        // -17 = (-5) * 4 + 3
        val divBothNeg = com.example.math.SharedMathEngine.integerDivision(-17L, -5L)
        assertEquals(4L, divBothNeg.quotient)
        assertEquals(3L, divBothNeg.remainder)
        assertEquals(-17L, -5L * divBothNeg.quotient + divBothNeg.remainder)

        // Division by zero and Long.MIN_VALUE / -1L overflow protection must throw controlled ArithmeticException
        var caughtZero = false
        try {
            com.example.math.SharedMathEngine.integerDivision(10L, 0L)
        } catch (_: ArithmeticException) {
            caughtZero = true
        }
        assertTrue(caughtZero)

        var caughtOverflow1 = false
        try {
            com.example.math.SharedMathEngine.integerDivision(Long.MIN_VALUE, -1L)
        } catch (_: ArithmeticException) {
            caughtOverflow1 = true
        }
        assertTrue("Long.MIN_VALUE / -1L must throw ArithmeticException due to 64-bit signed overflow", caughtOverflow1)

        // Divisor == Long.MIN_VALUE where quotient and remainder fit in Long
        val divSameMin = com.example.math.SharedMathEngine.integerDivision(Long.MIN_VALUE, Long.MIN_VALUE)
        assertEquals(1L, divSameMin.quotient)
        assertEquals(0L, divSameMin.remainder)

        val divPosByMin = com.example.math.SharedMathEngine.integerDivision(10L, Long.MIN_VALUE)
        assertEquals(0L, divPosByMin.quotient)
        assertEquals(10L, divPosByMin.remainder)

        val divNegByMin = com.example.math.SharedMathEngine.integerDivision(-10L, Long.MIN_VALUE)
        assertEquals(1L, divNegByMin.quotient)
        assertEquals(Long.MAX_VALUE - 9L, divNegByMin.remainder)
    }

    @Test
    fun testBigIntegerFractionSimplificationAndFractionalQuadraticClassification() {
        // Arbitrary-precision fraction exceeding Long.MAX_VALUE
        val hugeFrac = com.example.math.SharedMathEngine.simplify("100000000000000000000/200000000000000000000")
        assertTrue(hugeFrac.isSuccess)
        assertTrue(hugeFrac.isExact)
        assertTrue(hugeFrac.simplifiedFormBn.contains("১/২"))

        // Very large BigInteger Rational arithmetic & sign normalization
        val bigN1 = java.math.BigInteger("999999999999999999999999999999")
        val bigD1 = java.math.BigInteger("-333333333333333333333333333333")
        val rHuge = com.example.math.Rational(bigN1, bigD1)
        assertEquals(java.math.BigInteger.valueOf(-3L), rHuge.simplifiedNumerator)
        assertEquals(java.math.BigInteger.ONE, rHuge.simplifiedDenominator)
        assertEquals("-3", rHuge.toPlainString())

        val rNegNeg = com.example.math.Rational(java.math.BigInteger.valueOf(-15L), java.math.BigInteger.valueOf(-25L))
        assertEquals(java.math.BigInteger.valueOf(3L), rNegNeg.simplifiedNumerator)
        assertEquals(java.math.BigInteger.valueOf(5L), rNegNeg.simplifiedDenominator)

        // Fractional quadratic: 0.5x^2 - 2.5x + 3 = 0 -> discriminant = 6.25 - 6 = 0.25 = (1/2)^2
        // Roots are rational: x = 3 and x = 2
        val quadFrac = com.example.math.SharedMathEngine.solveQuadratic(0.5, -2.5, 3.0)
        assertTrue(quadFrac.isValidQuadratic)
        assertTrue(quadFrac.natureOfRootsBn.contains("মূলদ"))
        assertTrue(quadFrac.natureOfRootsBn.contains("Rational"))
        assertEquals("৩", quadFrac.root1TextBn)
        assertEquals("২", quadFrac.root2TextBn)

        // Large coefficient quadratic factorization without Long overflow
        val largeFactor = com.example.math.SharedMathEngine.factorize("x^2 + 2000000000x + 1000000000000000000")
        assertTrue(largeFactor.isSuccess)
    }

    @Test
    fun testBug79NormalizeAnswerTokenStripsBengaliAndEnglishUnitSuffixes() {
        assertEquals("24", com.example.math.SharedMathEngine.normalizeAnswerToken("২৪ সেমি"))
        assertEquals("24", com.example.math.SharedMathEngine.normalizeAnswerToken("24.0 সেমি"))
        assertEquals("24", com.example.math.SharedMathEngine.normalizeAnswerToken("24 cm"))
        assertEquals("24", com.example.math.SharedMathEngine.normalizeAnswerToken("24.0 sq cm"))
        assertEquals("45", com.example.math.SharedMathEngine.normalizeAnswerToken("৪৫ ডিগ্রি"))
        assertEquals("45", com.example.math.SharedMathEngine.normalizeAnswerToken("45 deg"))
        assertEquals("3/2", com.example.math.SharedMathEngine.normalizeAnswerToken("১ ১/২ সেমি"))
        assertEquals("3/2", com.example.math.SharedMathEngine.normalizeAnswerToken("1 1/2 cm"))

        assertTrue(com.example.math.SharedMathEngine.isAnswerCorrect("24.0 সেমি", "24"))
        assertTrue(com.example.math.SharedMathEngine.isAnswerCorrect("২৪.০ বর্গ সেমি", "24"))
        assertTrue(com.example.math.SharedMathEngine.isAnswerCorrect("24 cm", "২৪ সেমি"))
        assertTrue(com.example.math.SharedMathEngine.isAnswerCorrect("15 m", "15"))
        assertTrue(com.example.math.SharedMathEngine.isAnswerCorrect("১ ২/৪ সেমি", "1.5"))

        // Preserve single-letter algebraic monomials without space
        assertEquals("3m", com.example.math.SharedMathEngine.normalizeAnswerToken("3m"))
        assertEquals("2x+3m", com.example.math.SharedMathEngine.normalizeAnswerToken("2x + 3m"))
    }

    // -------------------------------------------------------------
    // 15. ATOMIC BODMAS, LEVEL 2A/2B/2C/2D, AND 'এর' (OF) GOLDEN TESTS
    // -------------------------------------------------------------
    @Test
    fun testAtomicBodmasScreenshotRegressionAndTypography() {
        // Screenshot regression: (২৫ + ১৫) × ২ - ৩০ ÷ ৩ = ৭০ with 4 atomic steps and no raw * or /
        val res = MathProblemSolverEngine.solveArithmetic("(২৫ + ১৫) × ২ - ৩০ ÷ ৩", SolverMode.LEARNING)
        assertTrue(res.isSuccess)
        assertEquals("৭০", res.finalAnswerBn)
        assertEquals(4, res.steps.size)
        res.steps.forEach { step ->
            assertFalse("Step math must not contain raw '*': ${step.expressionOrMathBn}", step.expressionOrMathBn.contains("*"))
            assertFalse("Step math must not contain raw '/': ${step.expressionOrMathBn}", step.expressionOrMathBn.contains("/"))
            assertTrue(step.expressionBeforeBn?.isNotBlank() == true)
            assertTrue(step.expressionAfterBn?.isNotBlank() == true)
        }
    }

    @Test
    fun testAtomicBodmasExpectedIntermediateStepValuesAndSelfCheckValidation() {
        // 1. (১২ + ৮) × ৩ -> Step 1 evaluates (১২ + ৮) = ২০, while expressionAfterBn stays "২০ × ৩"
        val res = MathProblemSolverEngine.solveArithmetic("(১২ + ৮) × ৩", SolverMode.LEARNING)
        assertTrue(res.isSuccess)
        assertEquals("৬০", res.finalAnswerBn)
        assertEquals(2, res.steps.size)

        val step1 = res.steps[0]
        assertEquals("(১২ + ৮) × ৩", step1.expressionBeforeBn)
        assertEquals("২০ × ৩", step1.expressionAfterBn)
        assertEquals("২০", step1.expectedStepValueBn)
        assertTrue(com.example.ui.screens.isSolverStepAttemptCorrect("২০", step1.expectedStepValueBn!!))
        assertTrue(com.example.ui.screens.isSolverStepAttemptCorrect("20", step1.expectedStepValueBn!!))
        // Incorrect partial/unrelated answers remain strictly rejected
        assertFalse(com.example.ui.screens.isSolverStepAttemptCorrect("২", step1.expectedStepValueBn!!))
        assertFalse(com.example.ui.screens.isSolverStepAttemptCorrect("১২", step1.expectedStepValueBn!!))
        assertFalse(com.example.ui.screens.isSolverStepAttemptCorrect("৮", step1.expectedStepValueBn!!))
        assertFalse(com.example.ui.screens.isSolverStepAttemptCorrect("২০ × ৩", step1.expectedStepValueBn!!))

        val step2 = res.steps[1]
        assertEquals("২০ × ৩", step2.expressionBeforeBn)
        assertEquals("৬০", step2.expressionAfterBn)
        assertEquals("৬০", step2.expectedStepValueBn)
        assertTrue(com.example.ui.screens.isSolverStepAttemptCorrect("৬০", step2.expectedStepValueBn!!))
        assertFalse(com.example.ui.screens.isSolverStepAttemptCorrect("৬", step2.expectedStepValueBn!!))

        // 2. Other atomic operation kinds keep distinct expectedStepValueBn vs expressionAfterBn
        val pctRes = MathProblemSolverEngine.solveArithmetic("৫০% + ১০", SolverMode.LEARNING)
        assertTrue(pctRes.isSuccess)
        assertEquals("০.৫ + ১০", pctRes.steps[0].expressionAfterBn)
        assertEquals("০.৫", pctRes.steps[0].expectedStepValueBn)
        assertTrue(com.example.ui.screens.isSolverStepAttemptCorrect("0.5", pctRes.steps[0].expectedStepValueBn!!))
        assertFalse(com.example.ui.screens.isSolverStepAttemptCorrect("৫", pctRes.steps[0].expectedStepValueBn!!))

        val powRes = MathProblemSolverEngine.solveArithmetic("২³ × ৫", SolverMode.LEARNING)
        assertTrue(powRes.isSuccess)
        assertEquals("৮ × ৫", powRes.steps[0].expressionAfterBn)
        assertEquals("৮", powRes.steps[0].expectedStepValueBn)
        assertTrue(com.example.ui.screens.isSolverStepAttemptCorrect("8", powRes.steps[0].expectedStepValueBn!!))

        val sqrtRes = MathProblemSolverEngine.solveArithmetic("√১৬ + ৫", SolverMode.LEARNING)
        assertTrue(sqrtRes.isSuccess)
        assertEquals("৪ + ৫", sqrtRes.steps[0].expressionAfterBn)
        assertEquals("৪", sqrtRes.steps[0].expectedStepValueBn)
        assertTrue(com.example.ui.screens.isSolverStepAttemptCorrect("৪", sqrtRes.steps[0].expectedStepValueBn!!))

        val ofRes = MathProblemSolverEngine.solveArithmetic("১৬ ÷ ২ এর ৪", SolverMode.LEARNING)
        assertTrue(ofRes.isSuccess)
        assertEquals("১৬ ÷ ৮", ofRes.steps[0].expressionAfterBn)
        assertEquals("৮", ofRes.steps[0].expectedStepValueBn)
        assertTrue(com.example.ui.screens.isSolverStepAttemptCorrect("৮", ofRes.steps[0].expectedStepValueBn!!))

        val divMulRes = MathProblemSolverEngine.solveArithmetic("১২ ÷ ৩ × ২", SolverMode.LEARNING)
        assertTrue(divMulRes.isSuccess)
        assertEquals("৪ × ২", divMulRes.steps[0].expressionAfterBn)
        assertEquals("৪", divMulRes.steps[0].expectedStepValueBn)
        assertTrue(com.example.ui.screens.isSolverStepAttemptCorrect("4", divMulRes.steps[0].expectedStepValueBn!!))

        val subAddRes = MathProblemSolverEngine.solveArithmetic("২০ - ৫ + ২", SolverMode.LEARNING)
        assertTrue(subAddRes.isSuccess)
        assertEquals("১৫ + ২", subAddRes.steps[0].expressionAfterBn)
        assertEquals("১৫", subAddRes.steps[0].expectedStepValueBn)
        assertTrue(com.example.ui.screens.isSolverStepAttemptCorrect("১৫", subAddRes.steps[0].expectedStepValueBn!!))
        assertFalse(com.example.ui.screens.isSolverStepAttemptCorrect("১", subAddRes.steps[0].expectedStepValueBn!!))
    }

    @Test
    fun testBodmasOfOperatorAndFractionLiterals() {
        // ১৬ ÷ ২ এর ৪ -> ২ এর ৪ = ৮ first, then ১৬ ÷ ৮ = ২
        val r1 = MathProblemSolverEngine.solveArithmetic("১৬ ÷ ২ এর ৪", SolverMode.LEARNING)
        assertTrue(r1.isSuccess)
        assertEquals("২", r1.finalAnswerBn)

        // ১/২ এর ৮ -> ৪
        val r2 = MathProblemSolverEngine.solveArithmetic("১/২ এর ৮", SolverMode.LEARNING)
        assertTrue(r2.isSuccess)
        assertEquals("৪", r2.finalAnswerBn)

        // (১ ÷ ২) এর ৮ -> ৪
        val r3 = MathProblemSolverEngine.solveArithmetic("(১ ÷ ২) এর ৮", SolverMode.LEARNING)
        assertTrue(r3.isSuccess)
        assertEquals("৪", r3.finalAnswerBn)

        // Spaced slash with এর is rejected with Bengali disambiguation prompt
        val rAmbig1 = MathProblemSolverEngine.solveArithmetic("১ / ২ এর ৮", SolverMode.LEARNING)
        assertFalse(rAmbig1.isSuccess)
        assertNotNull(rAmbig1.errorMessageBn)

        // Chained slash with এর is rejected
        val rAmbig2 = MathProblemSolverEngine.solveArithmetic("১/২/৩ এর ৬", SolverMode.LEARNING)
        assertFalse(rAmbig2.isSuccess)
        assertNotNull(rAmbig2.errorMessageBn)

        // Equal-precedence left-to-right division & multiplication: ১২ ÷ ৩ × ২ = ৮
        val r4 = MathProblemSolverEngine.solveArithmetic("১২ ÷ ৩ × ২", SolverMode.LEARNING)
        assertTrue(r4.isSuccess)
        assertEquals("৮", r4.finalAnswerBn)

        // Equal-precedence left-to-right subtraction & addition: ২০ - ৫ + ২ = ১৭
        val r5 = MathProblemSolverEngine.solveArithmetic("২০ - ৫ + ২", SolverMode.LEARNING)
        assertTrue(r5.isSuccess)
        assertEquals("১৭", r5.finalAnswerBn)
    }

    @Test
    fun testLevel2ExponentRootAndUnaryPrecedenceContract() {
        // Level 2A: Contiguous Unicode superscript integer exponent 2³² = 2^32 = 4,294,967,296
        val sup32 = MathProblemSolverEngine.solveArithmetic("2³²", SolverMode.LEARNING)
        assertTrue(sup32.isSuccess)
        assertEquals("৪২৯৪৯৬৭২৯৬", sup32.finalAnswerBn)

        // Level 2B: Right-associative caret exponentiation 2^3^2 = 2^(3^2) = 512, (2^3)^2 = 64
        val caretRight = MathProblemSolverEngine.solveArithmetic("2^3^2", SolverMode.LEARNING)
        assertTrue(caretRight.isSuccess)
        assertEquals("৫১২", caretRight.finalAnswerBn)

        val caretParen = MathProblemSolverEngine.solveArithmetic("(2^3)^2", SolverMode.LEARNING)
        assertTrue(caretParen.isSuccess)
        assertEquals("৬৪", caretParen.finalAnswerBn)

        // Level 2C & 2D: Unary minus binds looser than exponentiation and square root
        val unaryExp1 = MathProblemSolverEngine.solveArithmetic("-3²", SolverMode.LEARNING)
        assertTrue(unaryExp1.isSuccess)
        assertEquals("-৯", unaryExp1.finalAnswerBn)

        val unaryExp2 = MathProblemSolverEngine.solveArithmetic("-3^2", SolverMode.LEARNING)
        assertTrue(unaryExp2.isSuccess)
        assertEquals("-৯", unaryExp2.finalAnswerBn)

        val parenNegExp = MathProblemSolverEngine.solveArithmetic("(-3)²", SolverMode.LEARNING)
        assertTrue(parenNegExp.isSuccess)
        assertEquals("৯", parenNegExp.finalAnswerBn)

        val unarySqrt = MathProblemSolverEngine.solveArithmetic("-√9", SolverMode.LEARNING)
        assertTrue(unarySqrt.isSuccess)
        assertEquals("-৩", unarySqrt.finalAnswerBn)

        // Real-domain square root policy: √(-9) rejected in BASIC_ARITHMETIC and SQUARES_CUBES_ROOTS
        val negSqrtArith = MathProblemSolverEngine.solveArithmetic("√(-9)", SolverMode.LEARNING)
        assertFalse(negSqrtArith.isSuccess)
        assertTrue(negSqrtArith.errorMessageBn?.contains("বাস্তব") == true)

        val negSqrtTopic = MathProblemSolverEngine.solveSquareCube(
            -9.0,
            MathProblemSolverEngine.SquareCubeOp.SQUARE_ROOT,
            SolverMode.LEARNING
        )
        assertFalse(negSqrtTopic.isSuccess)
        assertTrue(negSqrtTopic.errorMessageBn?.contains("বাস্তব") == true)

        // Ambiguity guard: unparenthesized √9² or √9^2 rejected
        val ambigRootPow1 = MathProblemSolverEngine.solveArithmetic("√9²", SolverMode.LEARNING)
        assertFalse(ambigRootPow1.isSuccess)
        assertNotNull(ambigRootPow1.errorMessageBn)

        val ambigRootPow2 = MathProblemSolverEngine.solveArithmetic("√9^2", SolverMode.LEARNING)
        assertFalse(ambigRootPow2.isSuccess)
        assertNotNull(ambigRootPow2.errorMessageBn)
    }

    // -------------------------------------------------------------
    // 16. DEGENERATE & RANK-BASED 2x2 AND 3x3 LINEAR SYSTEMS
    // -------------------------------------------------------------
    @Test
    fun testSimultaneousLinear2x2RankClassificationAllCases() {
        // Case A: 0x + 0y = 0, 0x + 0y = 0 -> rank(A)=0, rank([A|b])=0 < 2 -> infinitely many solutions
        val caseA = com.example.math.SharedMathEngine.solveSimultaneousLinear(0.0, 0.0, 0.0, 0.0, 0.0, 0.0)
        assertFalse(caseA.isUniqueSolution)
        assertTrue(caseA.isInfiniteSolutions)
        assertFalse(caseA.isNoSolution)
        assertEquals(0, caseA.rankA)
        assertEquals(0, caseA.rankAugmented)

        // Case B: 0x + 0y = 1, 0x + 0y = 2 -> rank(A)=0 < rank([A|b])=1 -> no solution
        val caseB = com.example.math.SharedMathEngine.solveSimultaneousLinear(0.0, 0.0, 1.0, 0.0, 0.0, 2.0)
        assertFalse(caseB.isUniqueSolution)
        assertFalse(caseB.isInfiniteSolutions)
        assertTrue(caseB.isNoSolution)
        assertEquals(0, caseB.rankA)
        assertEquals(1, caseB.rankAugmented)

        // Case C: x + y = 5, 2x + 2y = 10 -> rank(A)=1, rank([A|b])=1 < 2 -> infinitely many solutions
        val caseC = com.example.math.SharedMathEngine.solveSimultaneousLinear(1.0, 1.0, 5.0, 2.0, 2.0, 10.0)
        assertFalse(caseC.isUniqueSolution)
        assertTrue(caseC.isInfiniteSolutions)
        assertFalse(caseC.isNoSolution)
        assertEquals(1, caseC.rankA)
        assertEquals(1, caseC.rankAugmented)

        // Case D: x + y = 5, 2x + 2y = 11 -> rank(A)=1 < rank([A|b])=2 -> no solution
        val caseD = com.example.math.SharedMathEngine.solveSimultaneousLinear(1.0, 1.0, 5.0, 2.0, 2.0, 11.0)
        assertFalse(caseD.isUniqueSolution)
        assertFalse(caseD.isInfiniteSolutions)
        assertTrue(caseD.isNoSolution)
        assertEquals(1, caseD.rankA)
        assertEquals(2, caseD.rankAugmented)

        // Unique solution with Elimination & Substitution steps
        val unique = com.example.math.SharedMathEngine.solveSimultaneousLinear(2.0, 3.0, 13.0, 5.0, -2.0, 4.0)
        assertTrue(unique.isUniqueSolution)
        assertEquals("২", unique.xExactBn)
        assertEquals("৩", unique.yExactBn)
        assertTrue(unique.eliminationStepsBn.isNotEmpty())
        assertTrue(unique.substitutionStepsBn.isNotEmpty())
    }

    @Test
    fun testSimultaneousLinear3x3RankClassification() {
        // 1. Unique (rank(A) = rank([A|b]) = 3): x + y + z = 6, x + 2y + 3z = 14, x - y + 2z = 5 -> x=1, y=2, z=3
        val unique3 = com.example.math.SharedMathEngine.solveSimultaneousLinear3x3(
            1.0, 1.0, 1.0, 6.0,
            1.0, 2.0, 3.0, 14.0,
            1.0, -1.0, 2.0, 5.0
        )
        assertTrue(unique3.isUniqueSolution)
        assertEquals("১", unique3.xExactBn)
        assertEquals("২", unique3.yExactBn)
        assertEquals("৩", unique3.zExactBn)

        // 2. Infinite (rank(A) = rank([A|b]) = 1 < 3): 2nd row is 2 * 1st row, 3rd row is 3 * 1st row
        val inf3 = com.example.math.SharedMathEngine.solveSimultaneousLinear3x3(
            1.0, 1.0, 1.0, 6.0,
            2.0, 2.0, 2.0, 12.0,
            3.0, 3.0, 3.0, 18.0
        )
        assertTrue(inf3.isInfiniteSolutions)
        assertFalse(inf3.isNoSolution)

        // 3. Infinite Rank-0 (rank(A) = rank([A|b]) = 0 < 3): 0x + 0y + 0z = 0 (all 3 equations)
        val infRank0 = com.example.math.SharedMathEngine.solveSimultaneousLinear3x3(
            0.0, 0.0, 0.0, 0.0,
            0.0, 0.0, 0.0, 0.0,
            0.0, 0.0, 0.0, 0.0
        )
        assertTrue(infRank0.isInfiniteSolutions)
        assertFalse(infRank0.isNoSolution)

        // 4. No Solution Rank-0 vs Augmented Rank-1 (rank(A) = 0 < rank([A|b]) = 1): 0x + 0y + 0z = 5
        val noSolRank0 = com.example.math.SharedMathEngine.solveSimultaneousLinear3x3(
            0.0, 0.0, 0.0, 5.0,
            0.0, 0.0, 0.0, 0.0,
            0.0, 0.0, 0.0, 0.0
        )
        assertTrue(noSolRank0.isNoSolution)
        assertFalse(noSolRank0.isInfiniteSolutions)

        // 5. Infinite Rank-2 (rank(A) = rank([A|b]) = 2 < 3): row3 = row1 + row2
        val infRank2 = com.example.math.SharedMathEngine.solveSimultaneousLinear3x3(
            1.0, 1.0, 1.0, 6.0,
            1.0, 2.0, 3.0, 14.0,
            2.0, 3.0, 4.0, 20.0
        )
        assertTrue(infRank2.isInfiniteSolutions)
        assertFalse(infRank2.isUniqueSolution)

        // 6. Inconsistent (rank(A) = 2 < rank([A|b]) = 3): x + y + z = 6, 2x + 2y + 2z = 15, x - y + z = 2
        val noSol3 = com.example.math.SharedMathEngine.solveSimultaneousLinear3x3(
            1.0, 1.0, 1.0, 6.0,
            2.0, 2.0, 2.0, 15.0,
            1.0, -1.0, 1.0, 2.0
        )
        assertTrue(noSol3.isNoSolution)
        assertFalse(noSol3.isUniqueSolution)
    }

    // -------------------------------------------------------------
    // 17. LINEAR & ABSOLUTE-VALUE INEQUALITIES (ALL 24 + 8 CASES)
    // -------------------------------------------------------------
    @Test
    fun testLinearInequalityAndAbsoluteValueAllSignCombinations() {
        // Negative coefficient division reverses inequality: -2x + 3 < 7 -> -2x < 4 -> x > -2
        val negDiv = MathProblemSolverEngine.solveLinearEquation("-2x + 3 < 7", SolverMode.LEARNING)
        assertTrue(negDiv.isSuccess)
        assertTrue(negDiv.finalAnswerBn.contains("(-২, ∞)") || negDiv.finalAnswerBn.contains("x > -২"))

        // All 24 non-degenerate |ax + b| ⋈ c combinations: 4 ops (<, ≤, >, ≥) x 3 signs of c (4, 0, -4) x 2 signs of a (2, -2)
        val ops = listOf("<", "≤", ">", "≥")
        val cValues = listOf("4", "0", "-4")
        val aValues = listOf("2", "-2")

        for (op in ops) {
            for (cStr in cValues) {
                for (aStr in aValues) {
                    val expr = "|${aStr}x - 2| $op $cStr"
                    val res = MathProblemSolverEngine.solveLinearEquation(expr, SolverMode.LEARNING)
                    assertTrue("Failed on $expr", res.isSuccess)
                    when {
                        cStr == "-4" && (op == "<" || op == "≤") -> assertTrue("$expr should be empty set", res.finalAnswerBn.contains("∅"))
                        cStr == "-4" && (op == ">" || op == "≥") -> assertTrue("$expr should be all reals", res.finalAnswerBn.contains("ℝ"))
                        cStr == "0" && op == "<" -> assertTrue("$expr should be empty set", res.finalAnswerBn.contains("∅"))
                        cStr == "0" && op == "≤" -> {
                            val expectedPt = if (aStr == "2") "১" else "-১"
                            assertTrue("$expr should be single point $expectedPt", res.finalAnswerBn.contains(expectedPt))
                        }
                        cStr == "0" && op == ">" -> assertTrue("$expr should exclude single point", res.finalAnswerBn.contains("≠"))
                        cStr == "0" && op == "≥" -> assertTrue("$expr should be all reals", res.finalAnswerBn.contains("ℝ"))
                        cStr == "4" && (op == "<" || op == "≤") -> {
                            if (aStr == "2") {
                                assertTrue("$expr should be bounded interval (-1, 3)", res.finalAnswerBn.contains("-১") && res.finalAnswerBn.contains("৩"))
                            } else {
                                assertTrue("$expr should be bounded interval (-3, 1)", res.finalAnswerBn.contains("-৩") && res.finalAnswerBn.contains("১"))
                            }
                        }
                        cStr == "4" && (op == ">" || op == "≥") -> assertTrue("$expr should be union of rays", res.finalAnswerBn.contains("∪") || res.finalAnswerBn.contains("অথবা"))
                    }
                }
            }
        }

        // Constant a = 0 degenerate cases (|0x + 3| < 5 -> ℝ, |0x + 5| < 2 -> ∅)
        val constTrue = MathProblemSolverEngine.solveLinearEquation("|0x + 3| < 5", SolverMode.LEARNING)
        assertTrue(constTrue.isSuccess)
        assertTrue(constTrue.finalAnswerBn.contains("ℝ"))

        val constFalse = MathProblemSolverEngine.solveLinearEquation("|0x + 5| < 2", SolverMode.LEARNING)
        assertTrue(constFalse.isSuccess)
        assertTrue(constFalse.finalAnswerBn.contains("∅"))
    }

    // -------------------------------------------------------------
    // 18. QUADRATIC INEQUALITIES (24 CASES) & NEGATIVE-A COMPLEX ROOTS
    // -------------------------------------------------------------
    @Test
    fun testQuadraticNegativeAComplexRootNormalizationAndAll24Inequalities() {
        // -x^2 + 2x - 5 = 0 -> Δ = 4 - 20 = -16 < 0 -> roots must be 1 + 2i and 1 − 2i (positive imaginary part)
        val negAComplex = com.example.math.SharedMathEngine.solveQuadratic(-1.0, 2.0, -5.0)
        assertTrue(negAComplex.isValidQuadratic)
        assertEquals("১ + ২i", negAComplex.root1TextBn)
        assertEquals("১ − ২i", negAComplex.root2TextBn)

        // Pure imaginary with b = 0 and a < 0: -x^2 - 4 = 0 -> 0 + 2i, 0 − 2i (no "-0")
        val pureImag = com.example.math.SharedMathEngine.solveQuadratic(-1.0, 0.0, -4.0)
        assertFalse(pureImag.root1TextBn.contains("-০"))
        assertEquals("০ + ২i", pureImag.root1TextBn)
        assertEquals("০ − ২i", pureImag.root2TextBn)

        // All 24 quadratic inequality cases with exact mathematical interval/set assertions:
        // 1..4: a > 0, Δ > 0: x^2 - 5x + 6 ⋈ 0 (roots 2, 3)
        val q1Lt = MathProblemSolverEngine.solveQuadraticInequality(1.0, -5.0, 6.0, "<", SolverMode.LEARNING)
        assertTrue(q1Lt.isSuccess && q1Lt.finalAnswerBn.contains("(২, ৩)"))
        val q1Le = MathProblemSolverEngine.solveQuadraticInequality(1.0, -5.0, 6.0, "≤", SolverMode.LEARNING)
        assertTrue(q1Le.isSuccess && q1Le.finalAnswerBn.contains("[২, ৩]"))
        val q1Gt = MathProblemSolverEngine.solveQuadraticInequality(1.0, -5.0, 6.0, ">", SolverMode.LEARNING)
        assertTrue(q1Gt.isSuccess && q1Gt.finalAnswerBn.contains("(-∞, ২) ∪ (৩, ∞)"))
        val q1Ge = MathProblemSolverEngine.solveQuadraticInequality(1.0, -5.0, 6.0, "≥", SolverMode.LEARNING)
        assertTrue(q1Ge.isSuccess && q1Ge.finalAnswerBn.contains("(-∞, ২] ∪ [৩, ∞)"))

        // 5..8: a < 0, Δ > 0: -x^2 + 5x - 6 ⋈ 0 (roots 2, 3)
        val q2Lt = MathProblemSolverEngine.solveQuadraticInequality(-1.0, 5.0, -6.0, "<", SolverMode.LEARNING)
        assertTrue(q2Lt.isSuccess && q2Lt.finalAnswerBn.contains("(-∞, ২) ∪ (৩, ∞)"))
        val q2Le = MathProblemSolverEngine.solveQuadraticInequality(-1.0, 5.0, -6.0, "≤", SolverMode.LEARNING)
        assertTrue(q2Le.isSuccess && q2Le.finalAnswerBn.contains("(-∞, ২] ∪ [৩, ∞)"))
        val q2Gt = MathProblemSolverEngine.solveQuadraticInequality(-1.0, 5.0, -6.0, ">", SolverMode.LEARNING)
        assertTrue(q2Gt.isSuccess && q2Gt.finalAnswerBn.contains("(২, ৩)"))
        val q2Ge = MathProblemSolverEngine.solveQuadraticInequality(-1.0, 5.0, -6.0, "≥", SolverMode.LEARNING)
        assertTrue(q2Ge.isSuccess && q2Ge.finalAnswerBn.contains("[২, ৩]"))

        // 9..12: a > 0, Δ = 0: x^2 - 4x + 4 ⋈ 0 (double root 2)
        val q3Lt = MathProblemSolverEngine.solveQuadraticInequality(1.0, -4.0, 4.0, "<", SolverMode.LEARNING)
        assertTrue(q3Lt.isSuccess && q3Lt.finalAnswerBn.contains("∅"))
        val q3Le = MathProblemSolverEngine.solveQuadraticInequality(1.0, -4.0, 4.0, "≤", SolverMode.LEARNING)
        assertTrue(q3Le.isSuccess && q3Le.finalAnswerBn.contains("x = ২"))
        val q3Gt = MathProblemSolverEngine.solveQuadraticInequality(1.0, -4.0, 4.0, ">", SolverMode.LEARNING)
        assertTrue(q3Gt.isSuccess && q3Gt.finalAnswerBn.contains("x ≠ ২"))
        val q3Ge = MathProblemSolverEngine.solveQuadraticInequality(1.0, -4.0, 4.0, "≥", SolverMode.LEARNING)
        assertTrue(q3Ge.isSuccess && q3Ge.finalAnswerBn.contains("ℝ"))

        // 13..16: a < 0, Δ = 0: -x^2 + 4x - 4 ⋈ 0 (double root 2)
        val q4Lt = MathProblemSolverEngine.solveQuadraticInequality(-1.0, 4.0, -4.0, "<", SolverMode.LEARNING)
        assertTrue(q4Lt.isSuccess && q4Lt.finalAnswerBn.contains("x ≠ ২"))
        val q4Le = MathProblemSolverEngine.solveQuadraticInequality(-1.0, 4.0, -4.0, "≤", SolverMode.LEARNING)
        assertTrue(q4Le.isSuccess && q4Le.finalAnswerBn.contains("ℝ"))
        val q4Gt = MathProblemSolverEngine.solveQuadraticInequality(-1.0, 4.0, -4.0, ">", SolverMode.LEARNING)
        assertTrue(q4Gt.isSuccess && q4Gt.finalAnswerBn.contains("∅"))
        val q4Ge = MathProblemSolverEngine.solveQuadraticInequality(-1.0, 4.0, -4.0, "≥", SolverMode.LEARNING)
        assertTrue(q4Ge.isSuccess && q4Ge.finalAnswerBn.contains("x = ২"))

        // 17..20: a > 0, Δ < 0: x^2 + x + 1 ⋈ 0
        val q5Lt = MathProblemSolverEngine.solveQuadraticInequality(1.0, 1.0, 1.0, "<", SolverMode.LEARNING)
        assertTrue(q5Lt.isSuccess && q5Lt.finalAnswerBn.contains("∅"))
        val q5Le = MathProblemSolverEngine.solveQuadraticInequality(1.0, 1.0, 1.0, "≤", SolverMode.LEARNING)
        assertTrue(q5Le.isSuccess && q5Le.finalAnswerBn.contains("∅"))
        val q5Gt = MathProblemSolverEngine.solveQuadraticInequality(1.0, 1.0, 1.0, ">", SolverMode.LEARNING)
        assertTrue(q5Gt.isSuccess && q5Gt.finalAnswerBn.contains("ℝ"))
        val q5Ge = MathProblemSolverEngine.solveQuadraticInequality(1.0, 1.0, 1.0, "≥", SolverMode.LEARNING)
        assertTrue(q5Ge.isSuccess && q5Ge.finalAnswerBn.contains("ℝ"))

        // 21..24: a < 0, Δ < 0: -x^2 - x - 1 ⋈ 0
        val q6Lt = MathProblemSolverEngine.solveQuadraticInequality(-1.0, -1.0, -1.0, "<", SolverMode.LEARNING)
        assertTrue(q6Lt.isSuccess && q6Lt.finalAnswerBn.contains("ℝ"))
        val q6Le = MathProblemSolverEngine.solveQuadraticInequality(-1.0, -1.0, -1.0, "≤", SolverMode.LEARNING)
        assertTrue(q6Le.isSuccess && q6Le.finalAnswerBn.contains("ℝ"))
        val q6Gt = MathProblemSolverEngine.solveQuadraticInequality(-1.0, -1.0, -1.0, ">", SolverMode.LEARNING)
        assertTrue(q6Gt.isSuccess && q6Gt.finalAnswerBn.contains("∅"))
        val q6Ge = MathProblemSolverEngine.solveQuadraticInequality(-1.0, -1.0, -1.0, "≥", SolverMode.LEARNING)
        assertTrue(q6Ge.isSuccess && q6Ge.finalAnswerBn.contains("∅"))
    }

    // -------------------------------------------------------------
    // 19. COMPOUND INTEREST EXACTNESS & PEDAGOGY ENRICHMENT
    // -------------------------------------------------------------
    @Test
    fun testCompoundInterestExactnessAndPedagogyAcross16Topics() {
        // Annual compounding: P = 1000, r = 10%, t = 2, m = 1 -> CI = 210, A = 1210 (Exact)
        val ci1 = MathProblemSolverEngine.solveCompoundInterest(1000.0, 10.0, 2.0, 1, SolverMode.LEARNING)
        assertTrue(ci1.isSuccess)
        assertTrue(ci1.isExactResult)
        assertEquals(com.example.math.CalculationExactness.EXACT, ci1.exactness)
        assertTrue(ci1.finalAnswerBn.contains("২১০") && ci1.finalAnswerBn.contains("১২১০"))

        // Semi-annual compounding: P = 10000, r = 10%, t = 1, m = 2 -> CI = 1025, A = 11025 (Exact)
        val ci2 = MathProblemSolverEngine.solveCompoundInterest(10000.0, 10.0, 1.0, 2, SolverMode.BCS)
        assertTrue(ci2.isSuccess)
        assertTrue(ci2.isExactResult)
        assertEquals(com.example.math.CalculationExactness.EXACT, ci2.exactness)
        assertTrue(ci2.finalAnswerBn.contains("১০২৫") && ci2.finalAnswerBn.contains("১১০২৫"))

        // Verify extended step serialization & legacy 4-field backward compatibility
        val serialized = com.example.math.SimilarProblemGenerator.serializeSteps(ci1.steps)
        val deserialized = com.example.math.SimilarProblemGenerator.deserializeSteps(serialized)
        assertEquals(ci1.steps.size, deserialized.size)
        assertEquals(ci1.steps[0].simpleExplanationBn, deserialized[0].simpleExplanationBn)

        val legacy4Field = "1\u001Fধাপ ১\u001F২ + ৩ = ৫\u001Fযোগ করা হলো"
        val legacyRestored = com.example.math.SimilarProblemGenerator.deserializeSteps(legacy4Field)
        assertEquals(1, legacyRestored.size)
        assertEquals("ধাপ ১", legacyRestored[0].titleBn)
    }

    // -------------------------------------------------------------
    // 20. API 24-COMPATIBLE BIGINTEGER FLOOR SQUARE ROOT REGRESSIONS
    // -------------------------------------------------------------
    @Test
    fun testFloorSqrtContractBoundariesAndNegativeInput() {
        assertEquals(BigInteger.ZERO, floorSqrt(BigInteger.ZERO))
        assertEquals(BigInteger.ONE, floorSqrt(BigInteger.ONE))

        val expectedSmall = mapOf(
            2L to 1L,
            3L to 1L,
            4L to 2L,
            5L to 2L,
            6L to 2L,
            7L to 2L,
            8L to 2L,
            9L to 3L,
            10L to 3L
        )
        for ((input, expected) in expectedSmall) {
            assertEquals(
                "floorSqrt($input) mismatch",
                BigInteger.valueOf(expected),
                floorSqrt(BigInteger.valueOf(input))
            )
        }

        val negativeInputs = listOf(
            BigInteger.valueOf(-1L),
            BigInteger.valueOf(-16L),
            BigInteger("-10000000000000000000000000000000000000000")
        )
        for (neg in negativeInputs) {
            try {
                floorSqrt(neg)
                fail("Expected ArithmeticException for negative input $neg")
            } catch (_: ArithmeticException) {
                // Expected contract matching BigInteger.sqrt()
            }
        }
    }

    @Test
    fun testFloorSqrtArbitraryPrecisionBeyondDoubleAndLong() {
        val k = BigInteger.TEN.pow(25).add(BigInteger.valueOf(7L))
        val kSquared = k.multiply(k)
        val kMinusOne = k.subtract(BigInteger.ONE)

        assertEquals(k, floorSqrt(kSquared))
        assertEquals(kMinusOne, floorSqrt(kSquared.subtract(BigInteger.ONE)))
        assertEquals(k, floorSqrt(kSquared.add(BigInteger.ONE)))

        // Pure BigInteger verification of floor-sqrt invariant without floating point
        assertTrue(k.multiply(k) == kSquared)
        assertTrue(kMinusOne.multiply(kMinusOne) < kSquared.subtract(BigInteger.ONE))
        assertTrue(k.add(BigInteger.ONE).multiply(k.add(BigInteger.ONE)) > kSquared.add(BigInteger.ONE))
    }

    @Test
    fun testSharedMathEngineQuadraticClassificationAndFactorizationPrecision() {
        // Standard rational vs irrational discriminant classification
        val rationalQuad = SharedMathEngine.solveQuadratic(1.0, -5.0, 6.0) // Δ = 1
        assertTrue(rationalQuad.isValidQuadratic)
        assertTrue(rationalQuad.natureOfRootsBn.contains("মূলদ"))
        assertTrue(rationalQuad.natureOfRootsBn.contains("Rational"))

        val irrationalQuad = SharedMathEngine.solveQuadratic(1.0, -5.0, 5.0) // Δ = 5
        assertTrue(irrationalQuad.isValidQuadratic)
        assertTrue(irrationalQuad.natureOfRootsBn.contains("অমূলদ"))
        assertTrue(irrationalQuad.natureOfRootsBn.contains("Irrational"))

        // Beyond 53-bit Double precision: exact IEEE 754 Double inputs b = 2^28 + 1 (268435457.0)
        // Exact Δ = (2^28 + 1)^2 - 4*(2^27 + 0.25) = 2^56 = (2^28)^2 -> rational even though b^2 is 57 bits.
        val largeExactQuad = SharedMathEngine.solveQuadratic(1.0, 268435457.0, 134217728.25)
        assertTrue(largeExactQuad.isValidQuadratic)
        assertTrue(largeExactQuad.natureOfRootsBn.contains("মূলদ"))
        assertTrue(largeExactQuad.natureOfRootsBn.contains("Rational"))

        // Exact Δ = (2^28 + 1)^2 - 4*(2^27) = 2^56 + 1 (non-square; Double b*b - 4ac rounds to 2^56)
        val largeIrrationalQuad = SharedMathEngine.solveQuadratic(1.0, 268435457.0, 134217728.0)
        assertTrue(largeIrrationalQuad.isValidQuadratic)
        assertTrue(largeIrrationalQuad.natureOfRootsBn.contains("অমূলদ"))
        assertTrue(largeIrrationalQuad.natureOfRootsBn.contains("Irrational"))

        // Quadratic factorization: Δ = 0, Δ = 1, Δ < 0, non-square Δ > 0, and large Δ > Long.MAX_VALUE
        val factZeroDisc = SharedMathEngine.factorize("x^2 + 6x + 9") // Δ = 0
        assertTrue(factZeroDisc.isSuccess)
        assertTrue(factZeroDisc.factoredFormBn.contains("x + ৩"))

        val factOneDisc = SharedMathEngine.factorize("x^2 + 5x + 6") // Δ = 1
        assertTrue(factOneDisc.isSuccess)
        assertTrue(factOneDisc.factoredFormBn.contains("x + ২"))
        assertTrue(factOneDisc.factoredFormBn.contains("x + ৩"))

        val factNegDisc = SharedMathEngine.factorize("x^2 + 2x + 5") // Δ = -16 < 0
        assertFalse(factNegDisc.isSuccess)
        assertTrue(factNegDisc.errorMessageBn?.contains("< ০") == true)

        val factNonSquareDisc = SharedMathEngine.factorize("x^2 + 3x + 1") // Δ = 5 (non-square)
        assertFalse(factNonSquareDisc.isSuccess)
        assertTrue(factNonSquareDisc.errorMessageBn?.contains("পূর্ণবর্গ") == true)

        // (x - 10^9)(x + 3*10^9) = x^2 + 2000000000x - 3000000000000000000 -> bigDisc = 1.6e19 > Long.MAX_VALUE
        val factHugeDisc = SharedMathEngine.factorize("x^2 + 2000000000x - 3000000000000000000")
        assertTrue(factHugeDisc.isSuccess)
        assertTrue(factHugeDisc.factoredFormBn.contains("১০০০০০০০০০"))
        assertTrue(factHugeDisc.factoredFormBn.contains("৩০০০০০০০০০"))
    }

    @Test
    fun testSolverAtomicArithmeticEngineExactAndIrrationalSqrt() {
        val zeroTrace = SolverAtomicArithmeticEngine.evaluate("√0")
        assertTrue(zeroTrace.isExact)
        assertEquals(Rational.ZERO, zeroTrace.finalNum.rational)

        val oneTrace = SolverAtomicArithmeticEngine.evaluate("√1")
        assertTrue(oneTrace.isExact)
        assertEquals(Rational.ONE, oneTrace.finalNum.rational)

        val intTrace = SolverAtomicArithmeticEngine.evaluate("√144")
        assertTrue(intTrace.isExact)
        assertEquals(Rational.of(12), intTrace.finalNum.rational)

        val fracTrace = SolverAtomicArithmeticEngine.evaluate("√(9/16)")
        assertTrue(fracTrace.isExact)
        assertEquals(Rational.of(3, 4), fracTrace.finalNum.rational)

        // Large exact rational: ((10^12 + 7)^2) / ((10^12 + 3)^2)
        // Numerator and denominator are coprime 25-digit integers far beyond Long.MAX_VALUE and Double precision.
        val largeNumSquare = BigInteger("1000000000007").pow(2)
        val largeDenSquare = BigInteger("1000000000003").pow(2)
        val largeFracTrace = SolverAtomicArithmeticEngine.evaluate("√($largeNumSquare/$largeDenSquare)")
        assertTrue(largeFracTrace.isExact)
        assertEquals(
            Rational(BigInteger("1000000000007"), BigInteger("1000000000003")),
            largeFracTrace.finalNum.rational
        )

        // Non-square numerator or denominator falls back to approximate irrational path
        val nonSquareNum = SolverAtomicArithmeticEngine.evaluate("√(2/9)")
        assertFalse(nonSquareNum.isExact)
        assertNull(nonSquareNum.finalNum.rational)
        assertEquals(kotlin.math.sqrt(2.0 / 9.0), nonSquareNum.finalNum.doubleVal, 1e-9)

        val nonSquareDen = SolverAtomicArithmeticEngine.evaluate("√(4/3)")
        assertFalse(nonSquareDen.isExact)
        assertNull(nonSquareDen.finalNum.rational)
        assertEquals(kotlin.math.sqrt(4.0 / 3.0), nonSquareDen.finalNum.doubleVal, 1e-9)

        // Negative operands preserve DomainValidationException
        for (expr in listOf("√(-9)", "√(-9/16)")) {
            try {
                SolverAtomicArithmeticEngine.evaluate(expr)
                fail("Expected DomainValidationException for $expr")
            } catch (_: SolverAtomicArithmeticEngine.DomainValidationException) {
                // Expected real-domain validation rejection
            }
        }
    }
}


