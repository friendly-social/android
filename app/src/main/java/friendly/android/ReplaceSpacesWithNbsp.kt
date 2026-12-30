package friendly.android

fun String.replaceSpacesWithNbsp(): String = this.replace(" ", "\u00A0")
