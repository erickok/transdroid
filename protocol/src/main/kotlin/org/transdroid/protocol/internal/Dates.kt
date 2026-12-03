/*
 * Copyright 2010-2026 Eric Kok et al.
 *
 * Transdroid is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * Transdroid is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with Transdroid. If not, see <https://www.gnu.org/licenses/>.
 */
package org.transdroid.protocol.internal

import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * An RSS/Torznab pubDate (RFC 822, as RSS 2.0 uses) in unix seconds, falling back to an ISO 8601
 * date as some feeds use; null when neither parses. Shared by RSS feeds and Torznab search.
 */
internal fun parsePubDate(text: String?): Long? {
    if (text == null) return null
    return try {
        val normalized = normalizeRfc822Zone(text.trim())
        ZonedDateTime.parse(normalized, DateTimeFormatter.RFC_1123_DATE_TIME).toEpochSecond()
    } catch (e: Exception) {
        parseIsoDate(text)
    }
}

/** An ISO 8601 date with offset (Atom's updated/published) in unix seconds, or null. */
internal fun parseIsoDate(text: String?): Long? {
    if (text == null) return null
    return try {
        OffsetDateTime.parse(text.trim()).toEpochSecond()
    } catch (e: Exception) {
        null
    }
}

/**
 * RFC 822 allows zone names - UT, UTC, EST, PDT and so on - that java.time's RFC-1123 formatter
 * rejects; real feeds use them, so map them to offsets.
 */
private fun normalizeRfc822Zone(text: String): String {
    val lastSpace = text.lastIndexOf(' ')
    if (lastSpace < 0) return text
    val offset = RFC822_ZONES[text.substring(lastSpace + 1).uppercase()] ?: return text
    return text.substring(0, lastSpace + 1) + offset
}

private val RFC822_ZONES: Map<String, String> = mapOf(
    "UT" to "+0000", "UTC" to "+0000", "Z" to "+0000",
    "EST" to "-0500", "EDT" to "-0400", "CST" to "-0600", "CDT" to "-0500",
    "MST" to "-0700", "MDT" to "-0600", "PST" to "-0800", "PDT" to "-0700",
)
