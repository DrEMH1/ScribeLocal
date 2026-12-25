package com.scribelocal.data.db

import androidx.room.TypeConverter
import com.scribelocal.domain.model.ProcessingStatus

class Converters {
    @TypeConverter
    fun statusToString(status: ProcessingStatus): String = status.name

    @TypeConverter
    fun stringToStatus(value: String): ProcessingStatus = ProcessingStatus.valueOf(value)
}
