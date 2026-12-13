package org.demonz.dev.dzeconomy.util;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class MoneyUtilTest {


    @Nested
    @DisplayName("Floating-point precision")
    class PrecisionTests {

        @Test
        @DisplayName("0.1 + 0.2 == 0.30 (not 0.30000000000000004)")
        void testAdditionPrecision() {
            double nativeResult = 0.1 + 0.2;
            assertThat(nativeResult).isNotEqualTo(0.3);

            double moneyResult = MoneyUtil.add(0.1, 0.2);
            assertThat(moneyResult).isEqualTo(0.30);
        }

        @Test
        @DisplayName("0.3 - 0.1 == 0.20 (not 0.19999999999999998)")
        void testSubtractionPrecision() {
            double moneyResult = MoneyUtil.subtract(0.3, 0.1);
            assertThat(moneyResult).isEqualTo(0.20);
        }

        @Test
        @DisplayName("0.1 * 3 == 0.30 (not 0.30000000000000004)")
        void testMultiplicationPrecision() {
            double nativeResult = 0.1 * 3;
            assertThat(nativeResult).isNotEqualTo(0.3);

            double moneyResult = MoneyUtil.multiply(0.1, 3.0);
            assertThat(moneyResult).isEqualTo(0.30);
        }
    }


    @Nested
    @DisplayName("Rounding")
    class RoundingTests {

        @Test
        @DisplayName("round(1.005, 2) == 1.01 (HALF_UP)")
        void testRoundingHalfUp() {
            assertThat(MoneyUtil.round(1.005, 2)).isEqualTo(1.01);
        }

        @Test
        @DisplayName("round(1.004, 2) == 1.00")
        void testRoundingDown() {
            assertThat(MoneyUtil.round(1.004, 2)).isEqualTo(1.0);
        }

        @Test
        @DisplayName("round(999.999, 2) == 1000.00")
        void testRoundingCarry() {
            assertThat(MoneyUtil.round(999.999, 2)).isEqualTo(1000.0);
        }
    }


    @Nested
    @DisplayName("Comparison")
    class ComparisonTests {

        @Test
        @DisplayName("compare(10.0, 5.0) > 0")
        void testCompareGreater() {
            assertThat(MoneyUtil.compare(10.0, 5.0)).isGreaterThan(0);
        }

        @Test
        @DisplayName("compare(5.0, 10.0) < 0")
        void testCompareLess() {
            assertThat(MoneyUtil.compare(5.0, 10.0)).isLessThan(0);
        }

        @Test
        @DisplayName("compare(5.0, 5.0) == 0")
        void testCompareEqual() {
            assertThat(MoneyUtil.compare(5.0, 5.0)).isEqualTo(0);
        }
    }


    @Nested
    @DisplayName("Utility operations")
    class UtilityTests {

        @Test
        @DisplayName("compare-based validation works")
        void testCompareUtility() {
            assertThat(MoneyUtil.compare(1.0, 1.0)).isEqualTo(0);
        }

        @Test
        @DisplayName("round with scale 0 truncates decimals")
        void testRoundWithScale0() {
            assertThat(MoneyUtil.round(5.67, 0)).isEqualTo(6.0);
            assertThat(MoneyUtil.round(5.49, 0)).isEqualTo(5.0);
        }

        @Test
        @DisplayName("round with scale 3 preserves more precision")
        void testRoundWithScale3() {
            assertThat(MoneyUtil.round(1.23456, 3)).isEqualTo(1.235);
        }

        @Test
        @DisplayName("add with scale 0 returns integer")
        void testAddWithScale0() {
            assertThat(MoneyUtil.add(1.2, 2.3, 0)).isEqualTo(4.0);
        }

        @Test
        @DisplayName("subtract with scale 0 rounds to integer")
        void testSubtractWithScale0() {
            assertThat(MoneyUtil.subtract(5.7, 2.3, 0)).isEqualTo(3.0);
        }

        @Test
        @DisplayName("multiply with scale 0 rounds to integer")
        void testMultiplyWithScale0() {
            assertThat(MoneyUtil.multiply(2.5, 1.2, 0)).isEqualTo(3.0);
        }

        @Test
        @DisplayName("formatAmount renders grouping with two decimals")
        void testFormatAmountScale2() {
            assertThat(MoneyUtil.formatAmount(1234.5, 2)).isEqualTo("1,234.50");
        }

        @Test
        @DisplayName("formatAmount renders whole numbers at scale 0")
        void testFormatAmountScale0() {
            assertThat(MoneyUtil.formatAmount(1234.56, 0)).isEqualTo("1,235");
        }

        @Test
        @DisplayName("formatAmount clamps negative scales to zero")
        void testFormatAmountNegativeScale() {
            assertThat(MoneyUtil.formatAmount(99.9, -2)).isEqualTo("100");
        }
    }
}
