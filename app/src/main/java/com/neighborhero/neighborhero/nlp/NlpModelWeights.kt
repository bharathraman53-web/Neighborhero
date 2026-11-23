package com.neighborhero.neighborhero.nlp

import com.google.gson.annotations.SerializedName

/**
 * Raw deserialization schema matching ai_training/artifacts/model_weights.json.
 */
data class NlpModelWeights(
    @SerializedName("version") val version: String = "1.1",
    @SerializedName("classes") val classes: List<String> = emptyList(),
    @SerializedName("vocabulary") val vocabulary: Map<String, Int> = emptyMap(),
    @SerializedName("idf") val idf: List<Double> = emptyList(),
    @SerializedName("token_pattern") val tokenPattern: String = "(?u)\\b\\w\\w+\\b",
    @SerializedName("lowercase") val lowercase: Boolean = true,
    @SerializedName("ngram_range") val ngramRange: List<Int> = listOf(1, 2),
    @SerializedName("stop_words") val stopWords: List<String> = emptyList(),
    @SerializedName("norm") val norm: String = "l2",
    @SerializedName("use_idf") val useIdf: Boolean = true,
    @SerializedName("smooth_idf") val smoothIdf: Boolean = true,
    @SerializedName("sublinear_tf") val sublinearTf: Boolean = false,
    @SerializedName("coefficients") val coefficients: List<List<Double>> = emptyList(),
    @SerializedName("intercept") val intercept: List<Double> = emptyList()
) {
    fun compile(): CompiledNlpModel {
        val minN = ngramRange.getOrNull(0) ?: 1
        val maxN = ngramRange.getOrNull(1) ?: minN
        // Scikit-learn token_pattern (?u)\b\w\w+\b matches 2 or more word characters at word boundaries
        val regex = Regex("\\b\\w\\w+\\b")
        return CompiledNlpModel(
            version = version,
            classes = classes.toTypedArray(),
            vocabulary = vocabulary,
            idf = idf.toDoubleArray(),
            coefficients = coefficients.map { it.toDoubleArray() }.toTypedArray(),
            intercept = intercept.toDoubleArray(),
            stopWords = stopWords.toHashSet(),
            ngramMin = minN,
            ngramMax = maxN,
            lowercase = lowercase,
            tokenRegex = regex
        )
    }
}

/**
 * Memory-efficient, primitive-backed model representation for fast offline inference.
 */
class CompiledNlpModel(
    val version: String,
    val classes: Array<String>,
    val vocabulary: Map<String, Int>,
    val idf: DoubleArray,
    val coefficients: Array<DoubleArray>,
    val intercept: DoubleArray,
    val stopWords: Set<String>,
    val ngramMin: Int,
    val ngramMax: Int,
    val lowercase: Boolean,
    val tokenRegex: Regex
)

/**
 * Result returned by the machine learning inference engine.
 */
data class NlpPrediction(
    val category: String,
    val confidence: Float,
    val scores: Map<String, Float>,
    val probabilities: Map<String, Float>,
    val activeFeaturesCount: Int,
    val hasFeatureMatch: Boolean
)
