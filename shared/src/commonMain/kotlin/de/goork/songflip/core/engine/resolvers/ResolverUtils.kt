package de.goork.songflip.core.engine.resolvers

object ResolverUtils {
    private val STOP_WORDS = setOf("the", "a", "an", "and", "und", "feat", "ft", "featuring", "with")
    private val WHITESPACE_SPLIT_REGEX = Regex("\\s+")
    private val ROMAN_NUMERAL_TOKENS = setOf(
        "i", "ii", "iii", "iv", "v", "vi", "vii", "viii", "ix", "x",
        "xi", "xii", "xiii", "xiv", "xv", "xvi", "xvii", "xviii", "xix", "xx",
        "xxi", "xxii", "xxiii", "xxiv", "xxv", "xxvi", "xxvii", "xxviii", "xxix", "xxx"
    )

    /**
     * Retains only Unicode letters and digits without relying on Unicode property regex classes
     * (Kotlin/Native 2.1.0 throws `PatternSyntaxException` on numeric property escapes).
     */
    fun keepUnicodeAlphanumeric(text: String): String = buildString(text.length) {
        for (c in text) {
            if (c.isLetterOrDigit()) append(c)
        }
    }

    /**
     * Replaces any non-alphanumeric, non-whitespace character with a space using native `Char` checks.
     */
    fun replaceNonAlphanumericKeepSpaces(text: String): String = buildString(text.length) {
        for (c in text) {
            if (c.isLetterOrDigit() || c.isWhitespace()) append(c) else append(' ')
        }
    }

    /**
     * Folds Latin diacritics and special characters (Western, Central/Eastern European, Turkish,
     * Nordic) to ASCII equivalents for cross-catalog matching.
     */
    fun foldDiacritics(text: String): String = buildString(text.length) {
        for (c in text.lowercase()) {
            when (c) {
                'ä', 'æ' -> append("ae")
                'ö', 'ø' -> append("oe")
                'ü' -> append("ue")
                'ß' -> append("ss")
                'á', 'à', 'â', 'ã', 'å', 'ă', 'ą' -> append('a')
                'é', 'è', 'ê', 'ë', 'ě', 'ę' -> append('e')
                'í', 'ì', 'î', 'ï', 'ı' -> append('i')
                'ó', 'ò', 'ô', 'õ', 'ő' -> append('o')
                'ú', 'ù', 'û', 'ű', 'ů' -> append('u')
                'ñ', 'ń' -> append('n')
                'ç', 'ć', 'č' -> append('c')
                'ł' -> append('l')
                'ś', 'š', 'ş' -> append('s')
                'ź', 'ż', 'ž' -> append('z')
                'ř' -> append('r')
                'ğ' -> append('g')
                'đ' -> append('d')
                'ý', 'ÿ' -> append('y')
                else -> append(c)
            }
        }
    }

    fun normalizeTokens(text: String): List<String> {
        val cleaned = foldDiacritics(text)
            .replace("p!nk", "pink").replace("ke\$ha", "kesha")
            .let { replaceNonAlphanumericKeepSpaces(it) }
        return cleaned.split(WHITESPACE_SPLIT_REGEX)
            .map { it.trim() }
            .filter { (it.length > 1 || it.any { c -> c.code > 127 }) && it !in STOP_WORDS }
    }

    private val EDITION_PAREN_REGEX = Regex(
        """\s*[\(\[]\s*(?:super\s+deluxe|deluxe|bonus\s+tracks?|expanded|special|collector'?s|standard|explicit|clean|digital|international|tour|anniversary|\d+(?:st|nd|rd|th)\s+anniversary)(?:\s+(?:edition|version|release|remaster(?:ed)?|album|ver\.?))?\s*[\)\]]""",
        RegexOption.IGNORE_CASE
    )
    private val EDITION_DASH_REGEX = Regex(
        """\s*[-–—]\s*(?:super\s+deluxe|deluxe|bonus\s+tracks?|expanded|special|collector'?s|anniversary|\d+(?:st|nd|rd|th)\s+anniversary)(?:\s+(?:edition|version|release))?$""",
        RegexOption.IGNORE_CASE
    )

    /**
     * Strips album/track edition suffixes (e.g. "(Deluxe)", "(Bonus Track Version)", "(Expanded Edition)")
     * for cross-catalog fallback matching when streaming services use differing edition labels.
     */
    fun stripEditionSuffix(text: String): String {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return trimmed
        val stripped = trimmed
            .replace(EDITION_PAREN_REGEX, "")
            .replace(EDITION_DASH_REGEX, "")
            .replace(Regex("\\s{2,}"), " ")
            .trim()
        return stripped.ifEmpty { trimmed }
    }

    /**
     * Guarded phonetic transliteration matcher for single normalized lowercase ASCII tokens
     * (e.g. "gabhru" <-> "gabru", "mehbooba" <-> "mahbooba", "kesariya" <-> "kesaria").
     * Strictly rejects digits, Roman numerals, differing initial letters, and English word collisions.
     */
    fun isTransliterationTokenMatch(a: String, b: String): Boolean {
        if (a == b) return false
        val minLen = minOf(a.length, b.length)
        val maxLen = maxOf(a.length, b.length)
        if (minLen < 5 || maxLen - minLen > 1) return false
        if (!a.all { it in 'a'..'z' } || !b.all { it in 'a'..'z' }) return false
        if (a in ROMAN_NUMERAL_TOKENS || b in ROMAN_NUMERAL_TOKENS) return false
        if (a[0] != b[0]) return false

        fun isVowelOrGlide(c: Char): Boolean = c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u' || c == 'y'

        if (a.length == b.length) {
            if (a.length < 6) return false
            var diffIdx = -1
            for (i in a.indices) {
                if (a[i] != b[i]) {
                    if (diffIdx != -1) return false
                    diffIdx = i
                }
            }
            return diffIdx >= 1 && isVowelOrGlide(a[diffIdx]) && isVowelOrGlide(b[diffIdx])
        }

        val shorter = if (a.length < b.length) a else b
        val longer = if (a.length < b.length) b else a
        var i = 0
        while (i < shorter.length && shorter[i] == longer[i]) {
            i++
        }
        if (longer.substring(i + 1) != shorter.substring(i)) return false
        val ch = longer[i]
        if (ch == 'h' || ch == 'y' || ch == 'w') return true
        val isGemination = (i > 0 && ch == longer[i - 1]) || (i + 1 < longer.length && ch == longer[i + 1])
        if (isGemination) return true
        val isInternalVowel = (ch == 'a' || ch == 'e' || ch == 'i' || ch == 'o' || ch == 'u') && i < longer.length - 1
        return isInternalVowel
    }

    private fun extractDigitTokens(text: String): Set<String> =
        replaceNonAlphanumericKeepSpaces(foldDiacritics(text))
            .split(WHITESPACE_SPLIT_REGEX)
            .map { it.trim() }
            .filter { tok -> tok.isNotEmpty() && tok.any { it.isDigit() } }
            .toSet()

    private fun extractRomanTokens(text: String): Set<String> =
        replaceNonAlphanumericKeepSpaces(foldDiacritics(text))
            .split(WHITESPACE_SPLIT_REGEX)
            .map { it.trim() }
            .filter { it in ROMAN_NUMERAL_TOKENS }
            .toSet()

    /**
     * Validates whether candidate metadata matches the search query to prevent blind redirects
     * to completely unrelated tracks or albums when the streaming catalog lacks the item (#194).
     */
    fun isMatch(query: String, candidateArtist: String?, candidateTitle: String?): Boolean {
        val queryTokens = normalizeTokens(query)
        if (queryTokens.isEmpty()) return true

        val candidateArtistTokens = candidateArtist?.let { normalizeTokens(it) } ?: emptyList()
        val candidateTitleTokens = candidateTitle?.let { normalizeTokens(it) } ?: emptyList()
        val candidateTokens = (candidateArtistTokens + candidateTitleTokens).toSet()

        // If candidate lacks descriptive metadata (e.g. minimal mock or id-only payload), cannot disqualify
        if (candidateTokens.isEmpty()) {
            return true
        }

        val allowShortPrefix = queryTokens.size > 1
        fun tokenMatches(qTok: String, cTok: String): Boolean {
            if (cTok == qTok) return true
            if (queryTokens.size == 1 && candidateTitleTokens.size == 1 && kotlin.math.abs(cTok.length - qTok.length) <= 1) {
                return false
            }
            val minPrefixLen = if (allowShortPrefix) 4 else 6
            return qTok.length >= minPrefixLen && (cTok.startsWith(qTok) || qTok.startsWith(cTok))
        }

        // 1. If candidate has a title, require at least one token match with the query
        // to prevent matching an unrelated track from the same artist (#194)
        if (candidateTitleTokens.isNotEmpty()) {
            // Numeric & Roman-numeral tokens in query & candidate title must not contradict each other
            val queryNumbers = extractDigitTokens(query)
            val candNumbers = candidateTitle?.let { extractDigitTokens(it) } ?: emptySet()
            if (queryNumbers.isNotEmpty() && candNumbers.isNotEmpty() && queryNumbers != candNumbers) {
                return false
            }
            val queryRomans = extractRomanTokens(query)
            val candRomans = candidateTitle?.let { extractRomanTokens(it) } ?: emptySet()
            if (queryRomans.isNotEmpty() && candRomans.isNotEmpty() && queryRomans != candRomans) {
                return false
            }

            val hasExactTitleMatch = candidateTitleTokens.any { cTok ->
                queryTokens.any { qTok -> tokenMatches(qTok, cTok) }
            }
            if (!hasExactTitleMatch) {
                val hasTranslitTitleMatch = candidateTitleTokens.any { cTok ->
                    queryTokens.any { qTok -> isTransliterationTokenMatch(qTok, cTok) }
                }
                if (!hasTranslitTitleMatch) return false

                // If query includes words beyond the title and candidate specifies an artist, require artist overlap
                val hasExtraQueryTokens = queryTokens.any { q ->
                    candidateTitleTokens.none { c -> tokenMatches(q, c) || isTransliterationTokenMatch(q, c) }
                }
                if (hasExtraQueryTokens && candidateArtistTokens.isNotEmpty()) {
                    val hasArtistMatch = candidateArtistTokens.any { aTok ->
                        queryTokens.any { qTok -> tokenMatches(qTok, aTok) || isTransliterationTokenMatch(qTok, aTok) }
                    }
                    if (!hasArtistMatch) return false
                }
                return true
            }
        }

        // 2. Token overlap: Ensure at least one query token matches candidate tokens
        return queryTokens.any { qTok ->
            candidateTokens.any { cTok -> tokenMatches(qTok, cTok) }
        }
    }

    val VARIANT_INDICATORS = listOf(
        "remix", "rework", "bootleg", "sped up", "slowed", "instrumental",
        "acapella", "drumless", "club mix", "extended mix", "vip mix", "dub mix", "dance mix", "flip",
        "cover", "tribute", "lofi", "lo-fi", "reverb"
    )

    /**
     * Selects the best candidate from a list, context-sensitively protecting original tracks
     * from unrequested remixes/variants (#208) while ensuring that explicit remix/live queries
     * still prefer their corresponding version.
     */
    fun <T> findBestCandidate(
        candidates: List<T>,
        query: String,
        isAlbum: Boolean = false,
        getArtist: (T) -> String?,
        getTitle: (T) -> String?,
        getVersion: ((T) -> String?)? = null,
        getAlbumTitle: ((T) -> String?)? = null
    ): T? {
        if (candidates.isEmpty()) return null

        val validMatches = candidates.filter { item ->
            val title = getTitle(item)
            val artist = getArtist(item)
            val version = getVersion?.invoke(item)
            val fullTitle = if (version.isNullOrBlank()) title else "$title ($version)"
            isMatch(query, artist, title) || (fullTitle != title && isMatch(query, artist, fullTitle))
        }

        if (validMatches.isEmpty()) return null
        if (validMatches.size == 1) return validMatches.first()

        val lowerQuery = query.lowercase()
        val wantsRemix = Regex("""\b(?:remix|mix|rework|bootleg|flip)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
        val wantsLive = Regex("""\b(?:live|concert|tour)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
        val wantsAcoustic = Regex("""\b(?:acoustic|unplugged)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
        val wantsInstrumental = Regex("""\b(?:instrumental|karaoke)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
        val wantsSpedUpOrSlowed = Regex("""\b(?:sped up|slowed|reverb)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
        val wantsCoverOrTribute = Regex("""\b(?:cover|tribute)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)
        val wantsLofi = Regex("""\b(?:lofi|lo-fi)\b""", RegexOption.IGNORE_CASE).containsMatchIn(lowerQuery)

        return validMatches.maxByOrNull { item ->
            var s = 0
            val title = getTitle(item) ?: ""
            val version = getVersion?.invoke(item) ?: ""
            val combined = "$title $version".lowercase()

            val isCandRemix = Regex("""\b(?:remix|mix|rework|bootleg|flip)\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined)
            val isCandLive = Regex("""\b(?:live)\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined)
            val isCandAcoustic = Regex("""\b(?:acoustic|unplugged)\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined)
            val isCandInstrumental = Regex("""\b(?:instrumental|karaoke)\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined)
            val isCandSpedUpOrSlowed = Regex("""\b(?:sped up|slowed|reverb)\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined)
            val isCandCoverOrTribute = Regex("""\b(?:cover|tribute)\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined)
            val isCandLofi = Regex("""\b(?:lofi|lo-fi)\b""", RegexOption.IGNORE_CASE).containsMatchIn(combined)

            if (!wantsRemix && isCandRemix) s -= 120
            if (wantsRemix && !isCandRemix) s -= 80

            if (!wantsLive && isCandLive) s -= 100
            if (wantsLive && !isCandLive) s -= 60

            if (!wantsAcoustic && isCandAcoustic) s -= 80
            if (wantsAcoustic && !isCandAcoustic) s -= 50

            if (!wantsInstrumental && isCandInstrumental) s -= 100
            if (wantsInstrumental && !isCandInstrumental) s -= 60

            if (!wantsSpedUpOrSlowed && isCandSpedUpOrSlowed) s -= 120

            if (!wantsCoverOrTribute && isCandCoverOrTribute) s -= 120
            if (wantsCoverOrTribute && !isCandCoverOrTribute) s -= 80

            if (!wantsLofi && isCandLofi) s -= 100
            if (wantsLofi && !isCandLofi) s -= 60

            // Reward exact title matches (+40); guarded transliteration matches get a smaller bonus (+15)
            val candTitleTokens = normalizeTokens(title)
            val queryNormTokens = normalizeTokens(query)
            val normTitle = candTitleTokens.joinToString(" ")
            val normQuery = queryNormTokens.joinToString(" ")
            if (normQuery.contains(normTitle) || normTitle == normQuery) {
                s += 40
            } else if (candTitleTokens.isNotEmpty() && candTitleTokens.all { cTok ->
                    queryNormTokens.any { qTok -> qTok == cTok || isTransliterationTokenMatch(qTok, cTok) }
                }
            ) {
                s += 15
            }

            // Prefer original studio releases over "Best of" / compilation albums when not explicitly requested
            val albumTitle = getAlbumTitle?.invoke(item)?.lowercase().orEmpty()
            if (!isAlbum && albumTitle.isNotEmpty()) {
                val compilationIndicators = listOf(
                    "best of", "greatest hits", "anthology", "essential",
                    "complete collection", "ultimate collection", "very best",
                    "hits collection", "gold collection"
                )
                if (compilationIndicators.any { albumTitle.contains(it) && !lowerQuery.contains(it) }) {
                    s -= 45
                }
            }

            s
        }
    }

    /**
     * Scores a catalog candidate for Audiophile Quality Prioritization (#85).
     * Rewards studio masters, Hi-Res/24-bit/Atmos flags, and exact artist/title alignment,
     * while penalizing unrequested Radio Edits, Various Artists compilations, remixes, and tribute/cover versions.
     */
    fun scoreAudiophileCandidate(
        query: String,
        candidateArtist: String?,
        candidateTitle: String?,
        candidateVersion: String? = null,
        albumTitle: String? = null,
        albumArtist: String? = null,
        isHiRes: Boolean = false,
        isLossless: Boolean = false,
        isSpatialOrAtmos: Boolean = false,
        bitDepth: Int? = null,
        samplingRate: Double? = null,
        albumTrackCount: Int? = null,
        expectedDurationMs: Long? = null,
        candidateDurationMs: Long? = null
    ): Int {
        if (!isMatch(query, candidateArtist, candidateTitle)) return Int.MIN_VALUE

        var score = 100
        val lowerQuery = query.lowercase()
        val lowerTitle = (candidateTitle ?: "").lowercase()
        val lowerVersion = (candidateVersion ?: "").lowercase()
        val lowerAlbum = (albumTitle ?: "").lowercase()
        val lowerArtist = (candidateArtist ?: "").lowercase()
        val lowerAlbumArtist = (albumArtist ?: "").lowercase()
        val combinedMeta = "$lowerTitle $lowerVersion $lowerAlbum"

        // 1. Token overlap base quality
        val queryTokens = normalizeTokens(query)
        val artistTokens = candidateArtist?.let { normalizeTokens(it) } ?: emptyList()
        val titleTokens = candidateTitle?.let { normalizeTokens(it) } ?: emptyList()
        val matchedTitleTokens = queryTokens.count { q -> titleTokens.any { it == q } }
        val matchedArtistTokens = queryTokens.count { q -> artistTokens.any { it == q } }
        score += (matchedTitleTokens * 12) + (matchedArtistTokens * 15)

        // Penalize candidates where artist has zero overlap with query tokens (likely wrong artist or cover band)
        if (artistTokens.isNotEmpty() && matchedArtistTokens == 0) {
            score -= 60
        }

        // 2. Penalize tribute / cover / karaoke traps unless explicitly requested
        val coverIndicators = listOf(
            "originally performed by", "tribute", "karaoke", "in the style of",
            "8-bit", "chiptune", "lullaby", "made famous by"
        )
        for (indicator in coverIndicators) {
            if ((combinedMeta.contains(indicator) || lowerArtist.contains(indicator)) && !lowerQuery.contains(indicator)) {
                score -= 120
            }
        }

        // 3. Penalize Radio Edits & Short Edits unless requested in query
        val radioIndicators = listOf("radio edit", "short edit", "single edit", "clean edit", "video edit")
        for (indicator in radioIndicators) {
            if (combinedMeta.contains(indicator) && !lowerQuery.contains("radio") && !lowerQuery.contains("edit")) {
                score -= 40
            }
        }

        // 4. Penalize unrequested remixes / live / instrumental / sped up versions per indicator
        for (indicator in VARIANT_INDICATORS) {
            if (combinedMeta.contains(indicator) && !lowerQuery.contains(indicator)) {
                score -= 100
            }
        }
        if ((lowerTitle.contains(" live") || lowerVersion.contains("live")) && !lowerQuery.contains("live")) {
            score -= 50
        }

        // 5. Penalize "Various Artists" & Compilation albums vs. Original Studio Albums
        val compilationIndicators = listOf(
            "various artists", "greatest hits", "best of", "top 100", "bravo hits",
            "now that's what i call", "mega hits", "summer hits", "party hits", "workout"
        )
        val isVariousAlbum = lowerAlbumArtist.contains("various")
        val isCompilationAlbum = compilationIndicators.any { lowerAlbum.contains(it) && !lowerQuery.contains(it) }
        if (isVariousAlbum || isCompilationAlbum) {
            score -= 55
        } else if (albumTrackCount != null) {
            if (albumTrackCount >= 4) {
                // Full studio album (most likely to carry the canonical Hi-Res / Atmos master)
                score += 25
            } else if (albumTrackCount == 1 && lowerAlbum == lowerTitle) {
                // Standalone 1-track single
                score -= 5
            }
        }

        // 6. Reward verified Audiophile Audio Quality metadata
        if (isHiRes) score += 45
        if (isSpatialOrAtmos) score += 35
        if (isLossless) score += 20
        if (bitDepth != null && bitDepth >= 24) score += 25
        if (samplingRate != null) {
            when {
                samplingRate >= 96.0 -> score += 25
                samplingRate >= 88.2 -> score += 20
                samplingRate > 44.1 -> score += 10
            }
        }

        score += computeDurationScoreDelta(expectedDurationMs, candidateDurationMs)

        return score
    }

    fun computeDurationScoreDelta(expectedDurationMs: Long?, candidateDurationMs: Long?): Int {
        if (expectedDurationMs == null || expectedDurationMs <= 0L) return 0
        if (candidateDurationMs == null || candidateDurationMs <= 0L) return 0
        val diff = kotlin.math.abs(expectedDurationMs - candidateDurationMs)
        return when {
            diff <= 2_000L -> 25
            diff <= 5_000L -> 10
            diff > 30_000L -> -90
            else -> 0
        }
    }

    fun isArtistNameMatch(candidate: String?, target: String?): Boolean {
        fun normalize(str: String): String {
            val s = foldDiacritics(str.trim())
            val stripped = keepUnicodeAlphanumeric(s)
            return stripped.ifEmpty { s }
        }
        val normCand = normalize(candidate ?: return false)
        val normTarget = normalize(target ?: return false)
        if (normCand.isEmpty() || normTarget.isEmpty()) return false
        if (normCand == normTarget) return true
        if (normCand == normTarget + "thema" || normCand == normTarget + "topic") return true
        if (normTarget == normCand + "thema" || normTarget == normCand + "topic") return true

        // Multi-artist / collaboration match (e.g. "Gang Starr" vs "Gang Starr, Big Shug, Freddie Foxxx")
        val splitRegex = Regex("""[,/&]|\s+(?:feat\.?|ft\.?|with)\s+""", RegexOption.IGNORE_CASE)
        val candParts = candidate.split(splitRegex).map { normalize(it) }.filter { it.length >= 3 }
        val targetParts = target.split(splitRegex).map { normalize(it) }.filter { it.length >= 3 }
        if (candParts.any { c -> targetParts.any { t -> c == t || (c.length >= 5 && (t.startsWith(c) || c.startsWith(t))) } }) {
            return true
        }

        return false
    }
}
