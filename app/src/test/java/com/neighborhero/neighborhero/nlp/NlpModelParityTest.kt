package com.neighborhero.neighborhero.nlp

import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import kotlin.math.abs

/**
 * Rigorous Unit & Numerical Parity Test Suite for the NeighborHero NLP Inference Engine.
 * Verifies 100% equivalence between Python scikit-learn / test_export.py and Kotlin NlpClassifier.
 */
class NlpModelParityTest {

    private lateinit var classifier: NlpClassifier

    @Before
    fun setUp() {
        NlpClassifier.resetCache()
        classifier = NlpClassifier()
    }

    @Test
    fun testModelWeights_actuallyLoadedFromAssetAndCompiled() {
        assertTrue("Model should be available offline", classifier.isOfflineModelAvailable())
        assertTrue("Machine learning model should be active", classifier.isMachineLearningActive())

        val result = classifier.predictWithMlModel("Need to pick up groceries and milk")
        assertNotNull("Prediction should not be null", result)
        assertTrue("Should have active features", result!!.hasFeatureMatch)
        assertEquals(6, result.scores.size)
        assertEquals(6, result.probabilities.size)
        assertEquals(listOf("Books", "Groceries", "Other", "Pet Help", "Repairs", "Transport"), result.scores.keys.sorted())
    }

    @Test
    fun testNumericalScoreParity_matchesScikitLearnDecisionFunction() {
        // Exact expected scores from scikit-learn decision_function
        data class NumericalCase(val text: String, val expectedClass: String, val expectedScores: Map<String, Double>)

        val testCases = listOf(
            NumericalCase(
                text = "Need help picking up milk and eggs from the grocery store",
                expectedClass = "Groceries",
                expectedScores = mapOf(
                    "Books" to -0.497343,
                    "Groceries" to 1.746889,
                    "Other" to -0.119515,
                    "Pet Help" to -0.478002,
                    "Repairs" to -0.533095,
                    "Transport" to -0.118933
                )
            ),
            NumericalCase(
                text = "Calculus 101 textbook needed for engineering college course",
                expectedClass = "Books",
                expectedScores = mapOf(
                    "Books" to 1.806086,
                    "Groceries" to -0.341267,
                    "Other" to -0.350007,
                    "Pet Help" to -0.319551,
                    "Repairs" to -0.419638,
                    "Transport" to -0.375624
                )
            ),
            NumericalCase(
                text = "Fix leaking kitchen faucet dripping constantly",
                expectedClass = "Repairs",
                expectedScores = mapOf(
                    "Books" to -0.399032,
                    "Groceries" to -0.346977,
                    "Other" to -0.299484,
                    "Pet Help" to -0.381130,
                    "Repairs" to 1.850471,
                    "Transport" to -0.423848
                )
            ),
            NumericalCase(
                text = "Need ride to hospital medical appointment on Thursday",
                expectedClass = "Transport",
                expectedScores = mapOf(
                    "Books" to -0.469855,
                    "Groceries" to -0.013305,
                    "Other" to -0.683428,
                    "Pet Help" to -0.549637,
                    "Repairs" to -0.567048,
                    "Transport" to 2.283272
                )
            ),
            NumericalCase(
                text = "Dog walking assistance needed for Golden Retriever this weekend",
                expectedClass = "Pet Help",
                expectedScores = mapOf(
                    "Books" to -0.373242,
                    "Groceries" to -0.252012,
                    "Other" to -0.258465,
                    "Pet Help" to 2.012919,
                    "Repairs" to -0.578710,
                    "Transport" to -0.550490
                )
            ),
            NumericalCase(
                text = "General yard cleanup and gathering fallen leaves",
                expectedClass = "Other",
                expectedScores = mapOf(
                    "Books" to -0.302455,
                    "Groceries" to -0.296161,
                    "Other" to 1.474322,
                    "Pet Help" to -0.282753,
                    "Repairs" to -0.212690,
                    "Transport" to -0.380264
                )
            )
        )

        val TOLERANCE = 1e-4

        for (tc in testCases) {
            val pred = classifier.predictWithMlModel(tc.text)
            assertNotNull("Prediction should not be null for: ${tc.text}", pred)
            assertEquals("Predicted class mismatch for: ${tc.text}", tc.expectedClass, pred!!.category)

            for ((clsName, expScore) in tc.expectedScores) {
                val actualScore = pred.scores[clsName]?.toDouble() ?: 0.0
                val diff = abs(actualScore - expScore)
                assertTrue(
                    "Numerical discrepancy for $clsName in '${tc.text}': expected $expScore, actual $actualScore, diff $diff",
                    diff < TOLERANCE
                )
            }
        }
    }

    @Test
    fun testAllSixCategories_multipleRealisticSentences() {
        val realisticCases = listOf(
            // 1. Groceries
            "Need someone to pick up fresh bread, butter, and bananas from supermarket" to "Groceries",
            "Can someone grab two cartons of almond milk and cereal for me?" to "Groceries",
            "Need a grocery run for weekly essentials like pasta, tomatoes, and garlic" to "Groceries",
            "Please buy cheddar cheese, apples, and sandwich rolls at the store" to "Groceries",
            "Looking for assistance getting groceries from the local farmers market" to "Groceries",

            // 2. Books
            "Looking to borrow Campbell Biology 11th edition for my pre-med class" to "Books",
            "Need a calculus problem-solving workbook for my upcoming semester" to "Books",
            "Does anyone have a copy of To Kill a Mockingbird to lend for book club?" to "Books",
            "Looking for organic chemistry reference manual and solutions manual" to "Books",
            "Seeking MCAT prep study guide book to borrow for 2 weeks" to "Books",

            // 3. Repairs
            "My bathroom sink drain is leaking water under the cabinet" to "Repairs",
            "The wooden fence gate latch is broken and will not lock" to "Repairs",
            "Kitchen drawer handle screws are stripped and fell off" to "Repairs",
            "Ceiling fan makes a loud clicking sound when running on high" to "Repairs",

            // 4. Transport
            "Need a ride to the dentist office tomorrow morning at 9am" to "Transport",
            "Can someone give me a lift to the subway station with two suitcases?" to "Transport",
            "Looking for a driver to take an elderly relative to the clinic" to "Transport",
            "Need transport assistance to get my bicycle to the repair shop" to "Transport",
            "Morning commute lift to the tech park downtown" to "Transport",

            // 5. Pet Help
            "Need a responsible neighbor to walk my golden retriever for 45 minutes" to "Pet Help",
            "Going away for the weekend, need someone to feed my two cats and clean litter" to "Pet Help",
            "Looking for dog sitting while at work from 10am to 4pm" to "Pet Help",
            "Puppy needs a quick potty break and walk around the neighborhood" to "Pet Help",

            // 6. Other
            "Need help raking dry leaves and bagging garden trimmings in front yard" to "Other",
            "Assistance moving five heavy plastic storage containers into the attic" to "Other",
            "Help clearing clutter and sorting recyclable cardboard in the garage" to "Other",
            "Looking for someone to help shovel accumulated snow off the front walkway" to "Other"
        )

        var correctCount = 0
        for ((text, expectedCategory) in realisticCases) {
            val pred = classifier.predictWithMlModel(text)
            assertNotNull("Inference returned null for realistic sentence: $text", pred)
            if (pred!!.category == expectedCategory) {
                correctCount++
            }
            assertEquals("Category prediction mismatch for: $text", expectedCategory, pred.category)
        }

        assertEquals(realisticCases.size, correctCount)
    }

    @Test
    fun testEdgeCases_emptyWhitespaceUnknownWordsAndMultipleKeywords() {
        // 1. Blank & Whitespace
        assertNull(classifier.classifyRequestCategory(""))
        assertNull(classifier.classifyRequestCategory("   "))
        assertNull(classifier.predictWithMlModel(""))
        assertNull(classifier.predictWithMlModel("   "))

        // 2. Unknown Words
        val unknownText = "xyzabc qwerty uiopasdf"
        assertNull("classifyRequestCategory should return null for purely unknown words", classifier.classifyRequestCategory(unknownText))

        val mlUnknown = classifier.predictWithMlModel(unknownText)
        assertNotNull(mlUnknown)
        assertFalse("hasFeatureMatch should be false for unknown words", mlUnknown!!.hasFeatureMatch)
        assertEquals("For 0 features, prediction matches max intercept class (Other)", "Other", mlUnknown.category)

        // 3. Sentence Containing Multiple Category Keywords
        val multiKeywordText = "I need groceries and also a ride to repair my book for my pet"
        val multiPred = classifier.predictWithMlModel(multiKeywordText)
        assertNotNull(multiPred)
        // Matches Python model prediction (Transport has strongest cumulative feature activation)
        assertEquals("Transport", multiPred!!.category)
        assertEquals("Transport", classifier.classifyRequestCategory(multiKeywordText))
    }

    @Test
    fun testAll60HeldOutSamples_matchesScikitLearnExactly() {
        val jsonFile = java.io.File("ai_training/artifacts/held_out_test_cases.json")
            .takeIf { it.exists() }
            ?: java.io.File("../ai_training/artifacts/held_out_test_cases.json")
        assertTrue("held_out_test_cases.json should exist", jsonFile.exists())

        val type = object : com.google.gson.reflect.TypeToken<List<Map<String, Any>>>() {}.type
        val testCases: List<Map<String, Any>> = com.google.gson.Gson().fromJson(jsonFile.readText(), type)
        assertEquals(60, testCases.size)

        var correctCount = 0
        var parityCount = 0

        for (tc in testCases) {
            val text = tc["text"] as String
            val trueCat = tc["true_category"] as String
            val expPred = tc["expected_prediction"] as String

            val pred = classifier.predictWithMlModel(text)
            assertNotNull(pred)

            if (pred!!.category == expPred) {
                parityCount++
            }
            if (pred.category == trueCat) {
                correctCount++
            }
        }

        assertEquals("Should have 100% prediction parity with Python scikit-learn on all 60 samples", 60, parityCount)
        assertEquals("Accuracy should be exactly 95.00% (57/60)", 57, correctCount)
    }

    @Test
    fun testInferenceLatency_executesInSubMillisecondOffline() {
        val testText = "Need someone to pick up fresh bread and milk from the grocery store"

        // Warmup
        repeat(10) { classifier.predictWithMlModel(testText) }

        val start = System.nanoTime()
        val iterations = 100
        repeat(iterations) {
            classifier.predictWithMlModel(testText)
        }
        val elapsedMs = (System.nanoTime() - start) / 1_000_000.0
        val avgLatencyMs = elapsedMs / iterations

        println("Offline Inference Performance: ${iterations} runs in ${elapsedMs} ms (Avg: ${avgLatencyMs} ms / inference)")
        assertTrue("Inference should be under 1ms on local CPU", avgLatencyMs < 1.0)
    }
}
