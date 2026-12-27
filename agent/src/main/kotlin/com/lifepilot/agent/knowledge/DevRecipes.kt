package com.lifepilot.agent.knowledge

/**
 * A small, checked cheat sheet for common Git and SQL questions and errors. The phone model is
 * small and often gets these wrong (it once suggested "git reset --hard" to *keep* changes), so
 * when a question matches, the right recipe goes into the prompt for the model to explain.
 */
object DevRecipes {
    /** A recipe matches when the question has a word from every group. */
    data class Recipe(val groups: List<Set<String>>, val text: String)

    private fun r(vararg groups: String, text: String) =
        Recipe(groups.map { it.split(' ').toSet() }, text.trimIndent())

    val ALL: List<Recipe> = listOf(
        r(
            "undo revert remove cancel uncommit reset", "commit",
            text = """
                Undo the last commit but keep its changes:
                git reset --soft HEAD~1
                --soft keeps the changes staged; "git reset HEAD~1" keeps them but unstaged.
                If the commit was already pushed and others use the branch, use "git revert HEAD" instead: it adds a new commit that undoes it.
            """,
        ),
        r(
            "change edit fix rename amend wrong", "commit", "message",
            text = """
                Change the message of the last commit (only if it is not pushed yet):
                git commit --amend -m "New message"
            """,
        ),
        r(
            "unstage undo remove", "add staged stage staging",
            text = """
                Unstage a file but keep its changes: git restore --staged <file>
                Unstage everything: git restore --staged .
                (Older Git: git reset HEAD <file>)
            """,
        ),
        r(
            "discard undo revert throw", "change edit modification", "file uncommitted local unsaved",
            text = """
                Throw away uncommitted changes in one file: git restore <file>
                Warning: those changes are lost for good. To keep them for later instead, use git stash.
            """,
        ),
        r(
            "create new make start", "branch",
            text = """
                Create a branch and switch to it: git switch -c <name>
                (Older Git: git checkout -b <name>)
                Push it the first time: git push -u origin <name>
            """,
        ),
        r(
            "switch change checkout go move", "branch",
            text = """
                Switch to another branch: git switch <name>
                (Older Git: git checkout <name>). Commit or stash your changes first.
            """,
        ),
        r(
            "delete remove", "branch",
            text = """
                Delete a local branch that is merged: git branch -d <name>
                Delete it on GitHub too: git push origin --delete <name>
            """,
        ),
        r(
            "rename", "branch",
            text = """
                Rename the current branch: git branch -m <new-name>
            """,
        ),
        r(
            "conflict conflicts",
            text = """
                Fix a merge conflict:
                1. git status shows the files in conflict.
                2. In each file, keep the right lines between <<<<<<<, ======= and >>>>>>> and delete those markers.
                3. git add <file> for each fixed file.
                4. git commit (or git rebase --continue during a rebase). To give up: git merge --abort.
            """,
        ),
        r(
            "stash",
            text = """
                Put changes aside without committing: git stash
                Bring them back: git stash pop
                See what is stashed: git stash list
            """,
        ),
        r(
            "rejected fast-forward non-fast-forward",
            text = """
                "rejected (non-fast-forward)" or "fetch first" means the remote has commits you don't have.
                Get them, then push:
                git pull --rebase
                git push
            """,
        ),
        r(
            "detached",
            text = """
                "detached HEAD" means you checked out a commit, not a branch.
                Keep work done here: git switch -c <new-branch>
                Otherwise go back: git switch <branch>
            """,
        ),
        r(
            "publickey",
            text = """
                "Permission denied (publickey)" means GitHub doesn't know your SSH key.
                Make one: ssh-keygen -t ed25519 -C "you@example.com"
                Add the .pub file's text in GitHub, Settings, SSH keys. Test: ssh -T git@github.com
            """,
        ),
        r(
            "untrack stop", "track tracking cached gitignore",
            text = """
                Stop tracking a file but keep it on disk:
                git rm --cached <file>
                then add it to .gitignore and commit.
            """,
        ),
        r(
            "history log", "commit git",
            text = """
                Short history: git log --oneline -10
                History of one file: git log --oneline -- <file>
            """,
        ),
        r(
            "pull", "fetch",
            text = """
                git fetch downloads new commits but doesn't change your files.
                git pull = git fetch + merge them into your current branch.
            """,
        ),
        r(
            "join joins",
            text = """
                SQL joins:
                INNER JOIN: only rows that match in both tables.
                LEFT JOIN: all rows from the left table, NULLs where the right has no match.
                RIGHT JOIN: the opposite. FULL OUTER JOIN: all rows from both.
                SELECT o.id, c.name FROM orders o LEFT JOIN customers c ON c.id = o.customer_id;
            """,
        ),
        r(
            "duplicate duplicates",
            text = """
                Find duplicate values:
                SELECT email, COUNT(*) FROM users GROUP BY email HAVING COUNT(*) > 1;
            """,
        ),
        r(
            "delete remove", "row rows record records",
            text = """
                Delete rows, always with WHERE (without it every row is deleted):
                SELECT * FROM users WHERE id = 5;  -- check first
                DELETE FROM users WHERE id = 5;
            """,
        ),
        r(
            "update change", "row rows column value record",
            text = """
                Change values, always with WHERE (without it every row changes):
                UPDATE users SET name = 'Nimal' WHERE id = 5;
            """,
        ),
        r(
            "add", "column",
            text = """
                Add a column: ALTER TABLE users ADD COLUMN phone TEXT;
            """,
        ),
        r(
            "having",
            text = """
                WHERE filters rows before grouping; HAVING filters groups after GROUP BY.
                SELECT city, COUNT(*) FROM users WHERE active = 1 GROUP BY city HAVING COUNT(*) > 10;
            """,
        ),
        r(
            "null",
            text = """
                Compare with NULL using IS NULL or IS NOT NULL; "= NULL" is never true.
                SELECT * FROM users WHERE phone IS NULL;
            """,
        ),
        r(
            "top highest largest biggest", "row rows salary value values record",
            text = """
                The 5 largest values: SELECT * FROM employees ORDER BY salary DESC LIMIT 5;
                The second highest: SELECT DISTINCT salary FROM employees ORDER BY salary DESC LIMIT 1 OFFSET 1;
            """,
        ),
        r(
            "index",
            text = """
                Make lookups on a column faster: CREATE INDEX idx_users_email ON users(email);
                Indexes speed up reads but slow down writes a little.
            """,
        ),
        r(
            "lateinit",
            text = """
                "lateinit property has not been initialized" (Kotlin): the property was read before it was set.
                Set it first (for example in onCreate), check with ::name.isInitialized, or make it nullable or "by lazy".
            """,
        ),
        r(
            "nullpointerexception npe",
            text = """
                NullPointerException: something was null when it was used. The first line of the stack trace
                that is in your code shows where. Check that the value is set, or handle null (Kotlin: ?. and ?:).
            """,
        ),
    )

    private val ENDINGS = setOf("s", "es", "d", "ed", "ing")

    /** The recipe that fits [question] best, or null; the one matching the most groups wins. */
    fun match(question: String): Recipe? {
        val words = Regex("[a-z]+(?:-[a-z]+)*").findAll(question.lowercase()).map { it.value }.toList()
        if (words.isEmpty()) return null
        // Long keywords match word starts ("commit" -> "committed"); short ones only with an ending ("log" is not "login").
        fun has(keyword: String) = words.any { word ->
            word == keyword || word.startsWith(keyword) && (keyword.length >= 5 || word.removePrefix(keyword) in ENDINGS)
        }
        return ALL.filter { recipe -> recipe.groups.all { group -> group.any(::has) } }.maxByOrNull { it.groups.size }
    }
}
