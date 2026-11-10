package com.banshee.android

import com.banshee.android.core.triage.TriageEngine
import com.banshee.android.core.triage.TriagePriority
import com.banshee.android.core.triage.TriageQuestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D3 (decisión de Aaron): en Q1 (consciente) 1 o 2 golpes = SÍ; 3+ repite.
 * El resto de preguntas: 1 = SÍ, 2 = NO. Ya no existe Q1 NO -> BLACK.
 */
class TriageDecisionTest {

    @Test
    fun firstQuestionOneOrTwoTapsIsYes() {
        assertEquals(true, TriageEngine.decideAnswer(TriageQuestion.CONSCIOUS, 1))
        assertEquals(true, TriageEngine.decideAnswer(TriageQuestion.CONSCIOUS, 2))
    }

    @Test
    fun firstQuestionZeroOrThreePlusRepeats() {
        for (count in listOf(0, 3, 4, 10)) {
            assertNull("$count golpes", TriageEngine.decideAnswer(TriageQuestion.CONSCIOUS, count))
        }
    }

    @Test
    fun otherQuestionsOneIsYesTwoIsNo() {
        for (q in TriageQuestion.entries.filter { it != TriageQuestion.CONSCIOUS }) {
            assertEquals("$q 1", true, TriageEngine.decideAnswer(q, 1))
            assertEquals("$q 2", false, TriageEngine.decideAnswer(q, 2))
            assertNull("$q 0", TriageEngine.decideAnswer(q, 0))
            assertNull("$q 3", TriageEngine.decideAnswer(q, 3))
        }
    }

    /** Las cinco preguntas se hacen siempre, en orden. */
    @Test
    fun allFiveQuestionsAreAskedInOrder() {
        val visited = generateSequence(TriageQuestion.CONSCIOUS) { TriageEngine.nextQuestion(it) }.toList()
        assertEquals(
            listOf(TriageQuestion.CONSCIOUS, TriageQuestion.BREATHING, TriageQuestion.CHEST_PAIN,
                   TriageQuestion.CAN_MOVE, TriageQuestion.OTHERS_NEARBY),
            visited
        )
    }

    /** Con Q1 = SÍ (lo único posible), ninguna combinación da BLACK. */
    @Test
    fun priorityNeverBlackAndFollowsRules() {
        for (bits in 0 until 16) {
            val breathing = bits and 1 != 0
            val chestPain = bits and 2 != 0
            val canMove = bits and 4 != 0
            val others = bits and 8 != 0
            val answers = mapOf(
                TriageQuestion.CONSCIOUS to true,
                TriageQuestion.BREATHING to breathing,
                TriageQuestion.CHEST_PAIN to chestPain,
                TriageQuestion.CAN_MOVE to canMove,
                TriageQuestion.OTHERS_NEARBY to others
            )
            val r = TriageEngine.buildTriageResult(answers, 1_700_000_000_000L)
            val expected = when {
                !breathing -> TriagePriority.RED
                chestPain -> TriagePriority.RED
                !canMove -> TriagePriority.YELLOW
                else -> TriagePriority.GREEN
            }
            assertNotEquals(TriagePriority.BLACK, r.priority)
            assertEquals("bits=$bits", expected, r.priority)
            assertTrue(r.conscious)
            assertEquals(breathing, r.breathing)
            assertEquals(chestPain, r.chestPain)
            assertEquals(canMove, r.canMove)
            assertEquals(others, r.othersNearby)
        }
    }

    /** Una respuesta que falta no se rellena con false. */
    @Test(expected = IllegalArgumentException::class)
    fun missingAnswerIsNotInvented() {
        TriageEngine.buildTriageResult(mapOf(TriageQuestion.CONSCIOUS to true), 0L)
    }
}
