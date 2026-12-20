package com.lebgaa.catchlog.domain.common

import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Generates the immutable display reference from the UTC departure date and
 * the first six characters of the trip UUID. It is not a security identity.
 */
fun newTripReference(departureAt: Long, id: String): String {
    val date = Instant.ofEpochMilli(departureAt)
        .atOffset(ZoneOffset.UTC)
        .toLocalDate()
        .format(DateTimeFormatter.BASIC_ISO_DATE)
    val idSuffix = id.replace("-", "").take(6).uppercase()
    return "TR-$date-$idSuffix"
}
