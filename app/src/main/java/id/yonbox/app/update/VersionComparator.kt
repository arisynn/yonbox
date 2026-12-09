package id.yonbox.app.update

/**
 * SemVer 2.0 comparator supporting optional leading 'v' and prerelease tags.
 * Examples:
 *   0.1.0-beta.1 < 0.1.0-beta.2 < 0.1.0-rc.1 < 0.1.0 < 0.1.1 < 0.2.0 < 1.0.0
 */
object VersionComparator {

    data class ParsedVersion(
        val major: Int,
        val minor: Int,
        val patch: Int,
        val prerelease: List<String>
    ) : Comparable<ParsedVersion> {
        override fun compareTo(other: ParsedVersion): Int {
            if (major != other.major) return major.compareTo(other.major)
            if (minor != other.minor) return minor.compareTo(other.minor)
            if (patch != other.patch) return patch.compareTo(other.patch)

            val thisPre = prerelease.isNotEmpty()
            val otherPre = other.prerelease.isNotEmpty()
            if (!thisPre && !otherPre) return 0
            if (!thisPre && otherPre) return 1   // stable > prerelease
            if (thisPre && !otherPre) return -1  // prerelease < stable

            val maxLen = maxOf(prerelease.size, other.prerelease.size)
            for (i in 0 until maxLen) {
                if (i >= prerelease.size) return -1
                if (i >= other.prerelease.size) return 1
                val a = prerelease[i]
                val b = other.prerelease[i]
                if (a == b) continue
                val aNum = a.toIntOrNull()
                val bNum = b.toIntOrNull()
                return when {
                    aNum != null && bNum != null -> aNum.compareTo(bNum)
                    aNum != null -> -1 // numeric identifiers have lower precedence than non-numeric
                    bNum != null -> 1
                    else -> a.compareTo(b)
                }
            }
            return 0
        }
    }

    fun parse(raw: String): ParsedVersion? {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V").substringBefore('+')
        if (cleaned.isEmpty()) return null
        val dashIdx = cleaned.indexOf('-')
        val corePart = if (dashIdx >= 0) cleaned.substring(0, dashIdx) else cleaned
        val prePart = if (dashIdx >= 0) cleaned.substring(dashIdx + 1) else ""

        val nums = corePart.split('.')
        if (nums.isEmpty() || nums.size > 3) return null
        val major = nums.getOrNull(0)?.toIntOrNull() ?: return null
        val minor = nums.getOrNull(1)?.toIntOrNull() ?: 0
        val patch = nums.getOrNull(2)?.toIntOrNull() ?: 0
        if (major < 0 || minor < 0 || patch < 0) return null

        val pre = if (prePart.isBlank()) {
            emptyList()
        } else {
            prePart.split('.').filter { it.isNotBlank() }
        }
        return ParsedVersion(major, minor, patch, pre)
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remote = parse(remoteVersion) ?: return false
        val current = parse(currentVersion) ?: return false
        return remote > current
    }
}
