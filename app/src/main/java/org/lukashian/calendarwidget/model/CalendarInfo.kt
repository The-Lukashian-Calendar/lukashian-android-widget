package org.lukashian.calendarwidget.model

import com.google.gson.annotations.SerializedName
import org.lukashian.calendarwidget.Logger

const val NUMBER_OF_OFFSETS = 30

private val logger = Logger(CalendarInfo::class)

data class CalendarInfo(
    @SerializedName("localEpoch") val localEpoch: Int,
    @SerializedName("firstDayNumber") val firstDayNumber: Int,
    @SerializedName("firstYearOfDayNumber") val firstYearOfDayNumber: Int,
    @SerializedName("nextYearStartIndex") val nextYearStartIndex: Int,
    @SerializedName("offsets") val offsets: IntArray
) {
    fun endOfPreviousDay(index: Int): Int {
        return if (index == 0) {
            localEpoch - 1
        } else {
            localEpoch + offsets[index-1]
        }
    }

    fun endOfDay(index: Int): Int {
        return localEpoch + offsets[index]
    }

    fun startOfDay(index: Int): Int {
        return endOfPreviousDay(index) + 1
    }

    fun now(): DateTime? {
        val currentTime = System.currentTimeMillis() / 1000

        logger.trace("localEpoch: $localEpoch")
        logger.trace("firstDayNumber: $firstDayNumber")
        logger.trace("firstYearOfDayNumber: $firstYearOfDayNumber")
        logger.trace("nextYearStartIndex: $nextYearStartIndex")
        logger.trace("offsets: ${offsets.contentToString()}")
        logger.trace("currentTime: $currentTime")

        var index = -1
        var endOfPreviousDay = 0
        var startOfDay = 0
        var endOfDay = 0

        for (i in offsets.indices) {
            if (currentTime <= localEpoch + offsets[i]) { //Offset itself marks end of day, and is still included in day itself
                index = i

                endOfPreviousDay = endOfPreviousDay(i)
                startOfDay = startOfDay(i)
                endOfDay = endOfDay(i)

                break
            }
        }
        if (index == -1) {
            return null
        }
        logger.trace("index: $index")
        logger.trace("endOfPreviousDay: $endOfPreviousDay")
        logger.trace("startOfDay: $startOfDay")
        logger.trace("endOfDay: $endOfDay")

        val totalSecondsOfDay = endOfDay - endOfPreviousDay
        val passedSecondsOfDay = currentTime - startOfDay //Use startOfDay, in order not to count current second itself as having passed, thereby achieving [0000-9999]
        logger.trace("totalSecondsOfDay: $totalSecondsOfDay")
        logger.trace("passedSecondsOfDay: $passedSecondsOfDay")

        val proportionPassed = ((passedSecondsOfDay.toDouble() / totalSecondsOfDay.toDouble()) * 10000.toDouble())
        logger.trace("proportionPassed: $proportionPassed")

        val year = if (index < nextYearStartIndex) firstYearOfDayNumber else (firstYearOfDayNumber + 1)
        val day = if (index < nextYearStartIndex) (firstDayNumber + index) else (index - nextYearStartIndex + 1)
        val beeps = proportionPassed.toInt()
        logger.trace("year: $year")
        logger.trace("day: $day")
        logger.trace("beeps: $beeps")

        return DateTime(year, day, beeps, index)
    }
}

data class DateTime(
    val year: Int,
    val day: Int,
    val beeps: Int,
    val dayIndex: Int
)
