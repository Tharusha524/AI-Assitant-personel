package com.lifepilot.agent.knowledge

/**
 * Commands that can destroy work. A small model sometimes suggests one for the wrong question
 * ("git reset --hard" to *keep* changes), so code answers that contain one get a warning.
 */
object DangerCheck {
    private val RULES = listOf(
        "git reset --hard" to Regex("""git\s+reset\s+(\S+\s+)*--hard"""),
        "git push --force" to Regex("""git\s+push\s+(\S+\s+)*(--force\b|-f\b)"""),
        "git clean" to Regex("""git\s+clean\s+(\S+\s+)*-\w*f"""),
        "git checkout -- ." to Regex("""git\s+(checkout|restore)\s+(--\s+)?\.(\s|$|`)"""),
        "git branch -D" to Regex("""git\s+branch\s+-D\b"""),
        "rm -rf" to Regex("""\brm\s+-\w*r\w*f|\brm\s+-\w*f\w*r"""),
        "DROP" to Regex("""(?i)\bdrop\s+(table|database|schema)\b"""),
        "TRUNCATE" to Regex("""(?i)\btruncate\s+(table\s+)?\w+"""),
        "DELETE without WHERE" to Regex("""(?im)\bdelete\s+from\s+[\w."`]+\s*(;|$|`)"""),
        "UPDATE without WHERE" to Regex("""(?i)\bupdate\s+[\w."`]+\s+set\b"""),
        "format" to Regex("""(?i)\b(mkfs\.\w+|format\s+[a-z]:)"""),
    )

    /** The names of the dangerous commands in [text], in order, without repeats. */
    fun find(text: String): List<String> = RULES.filter { (_, rule) -> rule.containsMatchIn(text) }.map { it.first }.let { found ->
        // "UPDATE ... SET ... WHERE" is fine: only flag updates whose statement has no WHERE.
        if ("UPDATE without WHERE" in found && updatesHaveWhere(text)) found - "UPDATE without WHERE" else found
    }

    private fun updatesHaveWhere(text: String): Boolean =
        Regex("""(?i)\bupdate\s+[\w."`]+\s+set\s+[^;`]*""").findAll(text).all { Regex("(?i)\\bwhere\\b").containsMatchIn(it.value) }
}
