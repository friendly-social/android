package friendly.android

@JvmInline
value class BuildNumber private constructor(val int: Int) {
    companion object {
        fun orThrow(int: Int): BuildNumber {
            require(int >= 0) {
                "Build number should be greater or equal to zero"
            }
            return BuildNumber(int)
        }
    }
}
