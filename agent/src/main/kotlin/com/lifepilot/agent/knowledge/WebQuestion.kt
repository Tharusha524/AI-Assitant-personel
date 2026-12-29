package com.lifepilot.agent.knowledge

/**
 * A question about the world that an encyclopedia can answer, and the words to search for.
 * [definition]: "what is X", which the start of the article answers directly.
 */
data class WebQuestion(
    val query: String,
    val definition: Boolean,
    val health: Boolean,
    val sinhala: Boolean,
    /** The user asked to look it up ("search Wikipedia for…"), so a refusal must be explained. */
    val explicit: Boolean = false,
) {
    companion object {
        private val ic = setOf(RegexOption.IGNORE_CASE)

        /**
         * Null for everything that is not clearly a knowledge question. When in doubt nothing is
         * sent: anything about the user, another person in their life, their plans or the
         * assistant itself stays on the phone.
         */
        fun of(message: String): WebQuestion? {
            val text = message.trim().replace('’', '\'').replace(ZERO_WIDTH, "").replace(Regex("\\s+"), " ")
            if (text.length !in 4..MAX_LENGTH || '\n' in message.trim()) return null
            // Phone numbers, card numbers, addresses and links are never searched for.
            if (Regex("\\d(?:[ -]?\\d){5,}|@|https?:").containsMatchIn(text)) return null
            val clean = text.replace(POLITE, "").replace(Regex("[?.!,\\s]+$"), "")

            EXPLICIT.firstNotNullOfOrNull { it.find(clean) }?.let { m ->
                val query = tidy(m.groupValues[1])
                return if (query.isEmpty()) null else build(query, definition = true, explicit = true)
            }
            return if (clean.any { it in SINHALA }) sinhala(clean) else singlish(clean) ?: english(clean)
        }

        private fun english(text: String): WebQuestion? {
            val m = ENGLISH.find(text) ?: return null
            val words = words(text.substring(m.range.last + 1))
            if (words.isEmpty() || words.any { it in PERSONAL || it in OPINION || it in ABOUT_NOW || it in POINTING }) return null
            // "how to cook rice" is advice, which the model does better; "how to treat a fever" is looked up.
            val lead = m.value.trim().lowercase()
            val query = tidy(text.substring(m.range.last + 1).replace(Regex("\\s+(?:means?|stands?\\s+for)$", ic), ""))
            if (lead.startsWith("how to") && !isHealth(query)) return null
            if (query.none { it.isLetter() } || Regex("\\d\\s*[+*/x×÷-]\\s*\\d", ic).containsMatchIn(query)) return null
            val asksWhatItIs = Regex("^(?:what(?:'s| is| are| was| were| does)|who(?:'s| is| was| are| were)|define|explain|describe|tell|give|meaning)", ic).containsMatchIn(lead)
            val count = words(query).size
            return build(query, definition = asksWhatItIs && count <= 4 && " of " !in " $query ")
        }

        private fun singlish(text: String): WebQuestion? {
            val m = SINGLISH.find(text) ?: return null
            val query = tidy(m.groupValues[1])
            val words = words(query)
            if (words.isEmpty() || words.size > 6 || words.any { it in PERSONAL || it in ABOUT_NOW || it in POINTING }) return null
            return build(query, definition = true)
        }

        private fun sinhala(text: String): WebQuestion? {
            val m = SINHALA_ASK.firstNotNullOfOrNull { it.find(text) } ?: return null
            val query = tidy(m.groupValues[1])
            val words = words(query)
            if (words.isEmpty() || words.size > 8) return null
            if (words.any { w -> w in ABOUT_NOW || w in POINTING || PERSONAL_SINHALA.any(w::startsWith) }) return null
            return build(query, definition = words.size <= 2)
        }

        private fun build(query: String, definition: Boolean, explicit: Boolean = false): WebQuestion {
            val health = isHealth(query)
            // "kidney problems" is called "kidney disease" in an encyclopedia.
            val search = if (health) query.replace(Regex("\\b(?:problems?|issues?|troubles?)\\b", ic), "disease") else query
            return WebQuestion(search, definition, health, sinhala = query.any { it in SINHALA }, explicit = explicit)
        }

        /** Without "the" at the start, quotes and end marks. */
        private fun tidy(text: String) = text.trim(' ', '"', '\'', '.', ',', '?', '!', ':')
            .replace(Regex("^(?:the|an?)\\s+", ic), "").trim()

        fun isHealth(text: String): Boolean = HEALTH.containsMatchIn(text)

        internal fun words(text: String): List<String> =
            text.lowercase().split(Regex("[^\\p{L}\\p{M}\\p{N}\\u200D]+")).filter { it.isNotEmpty() }

        private const val MAX_LENGTH = 160
        private const val ZERO_WIDTH = "\u200C"
        private val SINHALA = '\u0D80'..'\u0DFF'

        private val POLITE = Regex(
            "^(?:(?:hey|hi|hello|ok|okay|so|and|bro|robo|please|pls)\\b[, ]*)*" +
                "(?:(?:(?:can|could|will|would)\\s+you|do\\s+you\\s+know|i\\s+(?:want|need|would\\s+like)\\s+to\\s+know)\\s+)?(?:please\\s+)?(?:(?:tell|show)\\s+me\\s+(?=what|who|why|how|when|where|which))?",
            ic,
        )
        private val EXPLICIT = listOf(
            Regex("^(?:search|check|look\\s+(?:in|on))\\s+(?:(?:on|in)\\s+)?(?:wikipedia|online|the\\s+(?:web|internet))\\s+(?:for\\s+|about\\s+)?(.+)$", ic),
            Regex("^(?:search|look\\s+up|find|check)\\s+(?:for\\s+)?(.+?)\\s+(?:online|(?:on|in)\\s+(?:wikipedia|the\\s+(?:web|internet)))$", ic),
        )
        private val ENGLISH = Regex(
            "^(?:how\\s+(?:many|much|tall|high|far|long|old|big|large|deep|fast|hot|cold|heavy|to|can)\\s+(?:(?:is|are|was|were|does|do|did)\\s+)?" +
                "|(?:what|who|when|where|why|how|which)(?:'s|\\s+(?:is|are|was|were|does|do|did|causes?|happens\\s+(?:if|when)))?\\s+" +
                "|(?:define|explain|describe)\\s+" +
                "|tell\\s+me\\s+(?:something\\s+|more\\s+)?about\\s+" +
                "|give\\s+(?:me\\s+)?(?:some\\s+)?(?:information|info|details)\\s+(?:about|on)\\s+" +
                "|(?:the\\s+)?meaning\\s+of\\s+)(?=\\S)",
            ic,
        )
        private val SINGLISH = Regex(
            "^(?:mata\\s+)?(.+?)\\s+(?:(?:kiyanne|kiynne|kiyala\\s+kiyanne)\\s+(?:mokakda|mokadda|monawada|kawda|kauda|mokak\\s+da)|(?:gana|gena)\\s+(?:kiyanna|kiyannako|wistara\\s+karanna))$", ic,
        )
        private val SINHALA_ASK = listOf(
            Regex("^(?:මට\\s+)?(.+?)\\s+(?:ගැන|පිළිබඳව?)\\s+(?:මට\\s+)?(?:කියන්න|විස්තර\\s*කරන්න|පැහැදිලි\\s*කරන්න|කියලා\\s*දෙන්න)$"),
            Regex("^(.+?)(?:\\s+(?:යනු|කියන්නේ|කියන්නෙ))?\\s+(?:කුමක්ද|මොකක්ද|මොකද්ද|මොනවාද|මොනවද|කවුද|කවුරුද|කොහෙද|කොහේද|කවදාද|කීයද)$"),
        )

        private val PERSONAL = setOf(
            "i", "i'm", "me", "my", "mine", "myself", "we", "our", "ours", "us", "you", "your", "yours", "yourself", "u", "ur",
            "am", "m", "robo", "lifepilot", "friend", "friends", "wife", "husband", "girlfriend", "boyfriend", "mom", "dad", "amma", "thaththa",
            "mage", "mama", "mata", "oya", "oyage", "oyata", "ape", "api",
            "task", "tasks", "reminder", "reminders", "note", "notes", "habit", "habits", "todo", "agenda", "due",
        )
        private val PERSONAL_SINHALA = setOf("මම", "මගේ", "මට", "මාව", "අපි", "අපේ", "අපට", "ඔයා", "ඔබ", "උඹ", "රොබෝ", "අම්මා", "තාත්තා")
        /** Words for things the article cannot know: the encyclopedia is not live. */
        private val ABOUT_NOW = setOf(
            "today", "tomorrow", "yesterday", "tonight", "now", "time", "date", "day", "weather", "news", "price", "score", "next",
            "ada", "heta", "dan", "welawa", "අද", "හෙට", "ඊයේ", "දැන්", "වෙලාව", "දිනය", "කාලගුණය", "වැඩ", "සතිය",
        )
        private val OPINION = setOf(
            "best", "worst", "better", "beautiful", "favourite", "favorite", "nicest", "coolest", "good", "should", "recommend", "funny", "joke", "love",
        )
        /** "what is that": only the conversation knows. */
        private val POINTING = setOf("it", "its", "this", "that", "these", "those", "he", "she", "his", "her", "him", "they", "them", "their", "up", "wrong", "going", "matter", "eka", "oka", "meka", "ඒක", "මේක", "ඕක", "ඒ", "මේ")

        private val HEALTH = Regex(
            "\\b(?:disease|illness|sick(?:ness)?|symptoms?|syndrome|disorder|infections?|virus|cancer|tumou?rs?|diabetes|diabetic|fever|dengue|malaria|flu|covid|" +
                "headaches?|migraines?|pains?|aches?|cough|vomit(?:ing)?|diarrh?oea|rash|allerg(?:y|ies|ic)|asthma|stroke|heart|kidneys?|liver|lungs?|stomach|blood|" +
                "cholesterol|pregnan(?:t|cy)|depression|anxiety|medicines?|medications?|drugs?|tablets?|antibiotics?|paracetamol|vaccines?|injur(?:y|ies)|wounds?|poison(?:ing)?|" +
                "cures?|treat(?:ments?)?|medical|wakugadu|una|leda|rogaya)\\b|රෝග|ලෙඩ|උණ|වකුගඩු|හෘද|අක්මා|පිළිකා|දියවැඩියා|වේදනා|බෙහෙත්|කැස්ස|ඩෙංගු|ආසාදන",
            ic,
        )
    }
}
