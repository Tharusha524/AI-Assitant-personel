package com.lifepilot.agent.knowledge

import com.lifepilot.domain.web.WebArticle

/**
 * Turns Wikipedia articles into a short answer. Whole sentences are taken from the article
 * unchanged, so nothing can be invented; the language model is only used to pick an answer out
 * of [excerpts] when the question asks for more than what something is.
 */
internal object WebAnswer {
    data class Quote(val article: WebArticle, val text: String)

    /** The start of the article that is about [question], or null when none clearly is. */
    fun definition(question: WebQuestion, articles: List<WebArticle>): Quote? {
        val wanted = content(question.query)
        if (wanted.isEmpty()) return null
        val article = articles.firstOrNull { title(it) == wanted } ?: articles.firstOrNull { covers(it.title + " " + it.text.take(LEAD_AREA), wanted) } ?: return null
        val text = take(sentences(article.text), QUOTE)
        return if (text.isEmpty()) null else Quote(article, text)
    }

    /**
     * For "who is the president of Sri Lanka": the sentence that names the person who has the
     * post now. Articles about a post begin by describing it, and a small model repeats that.
     */
    fun holder(question: WebQuestion, message: String, articles: List<WebArticle>): Quote? {
        if (question.definition || !WHO.containsMatchIn(message)) return null
        val wanted = content(question.query)
        val post = articles.firstOrNull { title(it) == wanted } ?: articles.firstOrNull { named(it, wanted) && covers(it.title, wanted) } ?: return null
        val known = content(post.title)
        val sentence = sentences(post.text).firstOrNull { s ->
            NOW.containsMatchIn(s) && score(s, wanted) > 0 &&
                (question.sinhala || NAME.findAll(s).any { n -> content(n.value).none { w -> known.any { same(it, w) } } })
        } ?: return null
        return Quote(post, take(listOf(sentence), QUOTE))
    }

    /** The one or two sentences that best match the question, when they mention nearly all of it. */
    fun bestSentences(question: WebQuestion, message: String, articles: List<WebArticle>): Quote? {
        val wanted = content(question.query)
        if (wanted.isEmpty()) return null
        val number = wantsNumber(message)
        val found = articles.flatMap { a -> sentences(a.text).map { a to it } }
            .filter { (a, s) -> covers(a.title + " " + s, wanted) && (!number || s.any(Char::isDigit)) }
            .maxByOrNull { (a, s) -> score(s, wanted) + score(a.title, wanted) + if (named(a, wanted)) 3 else 0 } ?: return null
        val text = take(listOf(found.second), QUOTE)
        return if (text.isEmpty()) null else Quote(found.first, text)
    }

    /** The parts worth reading for the model, about [budget] characters in all, best articles first. */
    fun excerpts(question: WebQuestion, message: String, articles: List<WebArticle>, budget: Int): List<Quote> {
        val wanted = content(question.query)
        val number = wantsNumber(message)
        val ordered = articles.sortedByDescending { named(it, wanted) }.take(MAX_ARTICLES)
        val share = budget / ordered.size.coerceAtLeast(1)
        return ordered.mapNotNull { article ->
            val all = sentences(article.text)
            val lead = all.take(1)
            val best = all.drop(1).withIndex()
                .sortedByDescending { (_, s) -> score(s, wanted) + if (number && s.any(Char::isDigit)) 1 else 0 }
            val kept = mutableListOf<IndexedValue<String>>()
            var left = share - lead.sumOf { it.length }
            for (s in best) if (s.value.length < left) { kept += s; left -= s.value.length + 1 }
            val text = take(lead + kept.sortedBy { it.index }.map { it.value }, share)
            if (text.isEmpty()) null else Quote(article, text)
        }
    }

    /** The article a written [answer] was most likely taken from; the first one when they are equal. */
    fun origin(answer: String, parts: List<Quote>): WebArticle {
        val said = content(answer)
        return parts.maxBy { score(it.text, said) }.article
    }

    private fun wantsNumber(message: String) = Regex("\\b(?:how (?:many|much|tall|high|far|long|old|big|large|deep|fast|hot|cold|heavy)|when)\\b|කවදාද|කීයද", RegexOption.IGNORE_CASE).containsMatchIn(message)

    /** Whole sentences up to [max] characters; a first sentence that is longer is cut at a word. */
    private fun take(sentences: List<String>, max: Int): String {
        val out = StringBuilder()
        for (s in sentences) {
            if (out.isNotEmpty() && out.length + s.length + 1 > max) break
            if (out.isNotEmpty()) out.append(' ')
            out.append(if (s.length > max) SourcePicker.cut(s, max) else s)
        }
        return out.toString()
    }

    internal fun sentences(text: String): List<String> = text
        // Left empty where the article has sound buttons and foreign spellings: "( ; )", "(listen)".
        .replace(Regex("\\((?:[\\s;,:/]|listen|ⓘ|IPA)*\\)"), "")
        .replace(Regex("[ \\t]+"), " ").replace(Regex(" ([.,;])"), "$1")
        .split(Regex("\\n+|(?<=[\\p{L}\\p{M}\\p{N})\"”%][.!?])(?<!\\b(?:Mr|Dr|St|vs|no|ca|\\p{L})\\.)(?:\\[\\d+])?\\s+(?=[\"“(]?[\\p{Lu}\\p{Lo}\\p{N}])", RegexOption.IGNORE_CASE))
        .map { it.trim() }.filter { it.length > 3 }

    /** For "how tall is Mount Everest" the article "Mount Everest", not "1996 Mount Everest disaster". */
    private fun named(article: WebArticle, wanted: Set<String>) = title(article).let { t -> t.isNotEmpty() && t.all { w -> wanted.any { same(w, it) } } }

    private fun title(article: WebArticle) = content(article.title.replace(Regex("\\s*\\(.*\\)$"), ""))

    private fun content(text: String): Set<String> = WebQuestion.words(text).filter { it !in SMALL_WORDS }.map(::stem).toSet()

    /** Three quarters of the wanted words are there. */
    private fun covers(text: String, wanted: Set<String>) = score(text, wanted) * 4 >= wanted.size * 3

    private fun score(text: String, wanted: Set<String>): Int {
        val there = content(text)
        return wanted.count { w -> there.any { same(it, w) } }
    }

    /** "invented" and "invention", "වකුගඩු" and "වකුගඩුව" count as the same word. */
    private fun same(a: String, b: String): Boolean {
        val common = a.commonPrefixWith(b).length
        return a == b || common >= 4 && common * 10 >= maxOf(a.length, b.length) * 6
    }

    private fun stem(word: String) = if (word.length > 3 && word.endsWith("s") && !word.endsWith("ss") && !word.endsWith("is") && !word.endsWith("us")) word.dropLast(1) else word

    private val SMALL_WORDS = setOf("the", "a", "an", "of", "in", "on", "at", "to", "for", "is", "are", "was", "were", "and", "or", "by", "with", "from", "do", "does", "did", "there")
    private val WHO = Regex("\\bwho(?:'s|’s| is| are)\\b|කවුද|කවුරුද", RegexOption.IGNORE_CASE)
    private val NOW = Regex("\\b(?:current|currently|incumbent)\\b|වත්මන්|වර්තමාන", RegexOption.IGNORE_CASE)
    private val NAME = Regex("\\p{Lu}[\\p{L}'.-]+(?: \\p{Lu}[\\p{L}'.-]+)+")
    private const val QUOTE = 380
    private const val LEAD_AREA = 500
    private const val MAX_ARTICLES = 3
}
