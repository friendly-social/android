package friendly.android

import kotlinx.datetime.LocalDate
import kotlinx.datetime.format.char

val LocalDateFormat = LocalDate.Format {
    year()
    char('-')
    monthNumber()
    char('-')
    day()
}
