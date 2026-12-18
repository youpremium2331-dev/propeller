package com.hayeon.wakemission.alarm

/**
 * 지금 울리고 있는 알람 소리를 미션 화면에서 잠깐 줄이기(ducking) 위한 연결점.
 * 알람 서비스가 [AlarmAudio] 를 붙이고 떼며, 음성 미션 화면은 이 객체만 본다.
 * 알람이 울리지 않을 때(테스트 미리보기 등)는 아무 일도 하지 않는다.
 */
object AlarmAudioHolder {

    @Volatile
    private var audio: AlarmAudio? = null

    fun attach(value: AlarmAudio?) {
        audio = value
    }

    /** 문제를 읽거나 음성을 들을 때 알람음을 줄인다. */
    fun duck() {
        try {
            audio?.duck()
        } catch (_: Exception) {
        }
    }

    /** 오답·시간 초과·인식 실패 시 즉시 원래 크기로 되돌린다. */
    fun unduck() {
        try {
            audio?.unduck()
        } catch (_: Exception) {
        }
    }

    fun isRinging(): Boolean = audio != null
}
