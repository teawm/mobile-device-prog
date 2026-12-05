package com.example.insects.domain

object DailyChallengeGenerator {

    fun getChallengeForDate(dateString: String): ChallengeType {
        val hash = Math.abs(dateString.hashCode())
        val index = hash % ChallengeType.values().size
        return ChallengeType.values()[index]
    }

    fun getTodayChallenge(): ChallengeType {
        val today = getCurrentDateString()
        return getChallengeForDate(today)
    }

    fun getDescription(type: ChallengeType): String {
        return when (type) {
            ChallengeType.KILL_150_PER_DAY ->
                "Убейте 150 жуков за день"
            ChallengeType.KILL_6_IN_2500_MS ->
                "Убейте 6 жуков за 2.5 секунды"
            ChallengeType.NO_BUG_LIVES_OVER_4_SEC ->
                "Ни один жук не должен жить дольше 4 секунд"
            ChallengeType.ACCURACY_MAX_2_MISSES ->
                "Пройдите раунд с не более чем 2 промахами"
        }
    }

    fun getReward(type: ChallengeType): Int {
        return when (type) {
            ChallengeType.KILL_150_PER_DAY -> 500
            ChallengeType.KILL_6_IN_2500_MS -> 300
            ChallengeType.NO_BUG_LIVES_OVER_4_SEC -> 400
            ChallengeType.ACCURACY_MAX_2_MISSES -> 350
        }
    }

    private fun getCurrentDateString(): String {
        val calendar = java.util.Calendar.getInstance()
        val year = calendar.get(java.util.Calendar.YEAR)
        val month = calendar.get(java.util.Calendar.MONTH) + 1
        val day = calendar.get(java.util.Calendar.DAY_OF_MONTH)
        return String.format("%04d-%02d-%02d", year, month, day)
    }
}