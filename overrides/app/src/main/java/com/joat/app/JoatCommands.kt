
package com.joat.app

object JoatCommands {

    const val GOS = "com.samsung.android.game.gos"

    private fun q(value: String): String =
        "'" + value.replace("'", "'\\''") + "'"

    val bloat = listOf(
        Triple("com.samsung.android.app.spage", "삼성 프리", "왼쪽 화면 피드"),
        Triple("com.samsung.android.bixby.agent", "빅스비 보이스", "빅스비 기능"),
        Triple("com.samsung.android.bixby.wakeup", "빅스비 호출어", "음성 호출"),
        Triple("com.samsung.android.visionintelligence", "빅스비 비전", "카메라 인식"),
        Triple("com.samsung.android.game.gamehome", "게임 런처", "삼성 게임 런처")
    )

    val targets = listOf(
        "com.kakao.talk" to "카카오톡",
        "com.google.android.youtube" to "유튜브",
        "com.android.chrome" to "크롬",
        "com.instagram.android" to "인스타그램",
        "com.netflix.mediaclient" to "넷플릭스"
    )

    fun setDensity(v: Int) = "wm density $v"

    fun gos(off: Boolean) =
        if (off) "pm disable-user --user 0 $GOS"
        else "pm enable $GOS"

    fun pkg(p: String, off: Boolean) =
        if (off) "pm disable-user --user 0 ${q(p)}"
        else "pm enable ${q(p)}"

    fun refresh(mode: String) = when (mode) {
        "120" ->
            "settings put system peak_refresh_rate 120.0; " +
            "settings put system min_refresh_rate 120.0; " +
            "settings put system refresh_rate_mode 2; " +
            "settings put secure refresh_rate_mode 2"

        "60" ->
            "settings put system peak_refresh_rate 60.0; " +
            "settings put system min_refresh_rate 60.0; " +
            "settings put system refresh_rate_mode 0; " +
            "settings put secure refresh_rate_mode 0"

        else ->
            "settings delete system peak_refresh_rate; " +
            "settings delete system min_refresh_rate; " +
            "settings put system refresh_rate_mode 1; " +
            "settings put secure refresh_rate_mode 1"
    }

    fun anim(x: Float) =
        "settings put global window_animation_scale $x; " +
        "settings put global transition_animation_scale $x; " +
        "settings put global animator_duration_scale $x"

    fun shutter(off: Boolean) =
        "settings put system csc_pref_camera_forced_shuttersound_key ${if (off) 0 else 1}"

    fun doze(off: Boolean) =
        if (off) "dumpsys deviceidle disable"
        else "dumpsys deviceidle enable"

    fun boost(p: String): String {
        val pkg = q(p)
        return """
            PIDS=\$(pidof $pkg)
            if [ -z "\$PIDS" ]; then
                echo '게임을 먼저 실행하세요.'
                exit 3
            fi

            RESULT=0
            for PID in \$PIDS; do
                renice -n -10 -p \$PID
                R=\$?
                echo "renice exit=\$R"
                if [ \$R -ne 0 ]; then RESULT=1; fi

                ionice -c 1 -n 0 -p \$PID
                R=\$?
                echo "ionice exit=\$R"
                if [ \$R -ne 0 ]; then RESULT=1; fi
            done
            exit \$RESULT
        """.trimIndent()
    }

    fun io(p: String): String {
        val pkg = q(p)
        return """
            PIDS=\$(pidof $pkg)
            if [ -z "\$PIDS" ]; then
                echo '앱이 실행 중이 아닙니다.'
                exit 3
            fi

            RESULT=0
            for PID in \$PIDS; do
                ionice -c 1 -n 0 -p \$PID
                R=\$?
                echo "ionice exit=\$R"
                if [ \$R -ne 0 ]; then RESULT=1; fi
            done
            exit \$RESULT
        """.trimIndent()
    }

    fun freeze(p: String) =
        "am force-stop ${q(p)}; " +
        "cmd appops set ${q(p)} RUN_IN_BACKGROUND ignore; " +
        "am set-standby-bucket ${q(p)} restricted"

    fun unfreeze(p: String) =
        "cmd appops set ${q(p)} RUN_IN_BACKGROUND allow; " +
        "am set-standby-bucket ${q(p)} active"

    fun trim(game: String): String {
        val commands = targets
            .filter { it.first != game }
            .joinToString("; ") {
                "am kill --user 0 ${q(it.first)}"
            }

        return if (commands.isEmpty()) {
            "echo '정리할 앱이 없습니다.'"
        } else {
            "$commands; echo '메모리 정리 명령 실행 완료'"
        }
    }

    // 배터리 상태 표시만 변경하며 실제 발열 제어 기능은 아님
    fun thermal(on: Boolean) =
        if (on) "echo '실제 발열 제어는 지원되지 않습니다.'; exit 2"
        else "dumpsys battery reset"

    const val dnsFlush =
        "ndc resolver flushdefaultif"

    fun privDns(on: Boolean) =
        if (on) {
            "settings put global private_dns_mode hostname; " +
            "settings put global private_dns_specifier dns.google"
        } else {
            "settings put global private_dns_mode opportunistic; " +
            "settings delete global private_dns_specifier"
        }

    // Wi-Fi 저지연 모드는 Android WifiLock API로 구현해야 함
    fun wifi(on: Boolean) =
        "echo 'Wi-Fi 저지연 모드는 앱 내부 WifiLock API 구현이 필요합니다.'; exit 2"

    fun touch(on: Boolean) =
        if (on) {
            "settings put system pointer_speed 7; " +
            "settings put secure long_press_timeout 250; " +
            "settings put secure multi_press_timeout 250"
        } else {
            "settings put system pointer_speed 0; " +
            "settings put secure long_press_timeout 400; " +
            "settings put secure multi_press_timeout 300"
        }

    // 아래 두 기능은 일반 Shizuku 권한으로 변경할 수 없음
    fun swap(v: Int) =
        "echo 'swappiness 변경은 root 권한이 필요합니다.'; exit 2"

    fun bbr(on: Boolean) =
        "echo 'TCP BBR 변경은 root 권한이 필요합니다.'; exit 2"

    fun resetAll(): String {
        val commands = mutableListOf(
            "wm density reset",
            "wm size reset",
            gos(false),
            refresh("default"),
            anim(1f),
            shutter(false),
            doze(false),
            thermal(false),
            privDns(false),
            touch(false)
        )

        commands += bloat.map { pkg(it.first, false) }
        commands += targets.map { unfreeze(it.first) }

        return commands.joinToString("; ")
    }
}
