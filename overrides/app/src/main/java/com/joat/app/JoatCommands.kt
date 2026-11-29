
package com.joat.app

object JoatCommands {
    const val GOS = "com.samsung.android.game.gos"

    val bloat = listOf(
        Triple("com.samsung.android.app.spage", "삼성 프리(왼쪽 화면 피드)", "끄면 홈 화면 왼쪽의 피드 화면이 사라집니다."),
        Triple("com.samsung.android.bixby.agent", "빅스비 보이스 · 주의", "끄면 빅스비 음성 명령을 사용할 수 없습니다."),
        Triple("com.samsung.android.bixby.wakeup", "빅스비 호출어(하이 빅스비)", "끄면 하이 빅스비로 호출할 수 없습니다."),
        Triple("com.samsung.android.visionintelligence", "빅스비 비전", "끄면 카메라의 빅스비 비전을 사용할 수 없습니다."),
        Triple("com.samsung.android.game.gamehome", "게임 런처", "끄면 게임 모음 화면과 게임 중 도구 모음이 사라집니다.")
    )

    val targets = listOf(
        "com.kakao.talk" to "카카오톡",
        "com.google.android.youtube" to "유튜브",
        "com.android.chrome" to "크롬",
        "com.instagram.android" to "인스타그램",
        "com.netflix.mediaclient" to "넷플릭스"
    )

    private fun q(value: String) =
        "'" + value.replace("'", "'\\''") + "'"

    fun setDensity(v: Int) = "wm density $v"

    fun gos(off: Boolean) =
        if (off) "pm disable-user --user 0 $GOS"
        else "pm enable $GOS"

    fun pkg(p: String, off: Boolean) =
        if (off) "pm disable-user --user 0 ${q(p)}"
        else "pm enable ${q(p)}"

    fun refresh(mode: String) = when (mode) {
        "120" -> "settings put system peak_refresh_rate 120.0; settings put system min_refresh_rate 120.0"
        "60" -> "settings put system peak_refresh_rate 60.0; settings put system min_refresh_rate 60.0"
        else -> "settings delete system peak_refresh_rate; settings delete system min_refresh_rate"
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

    // 게임 부스트: 지원되는 우선순위 명령만 시도
    // CPU 코어를 임의로 고정하는 taskset은 제거
    fun boost(p: String): String {
        val pkg = q(p)
        return """
            PIDS=$(pidof $pkg)
            if [ -z "$PIDS" ]; then
                echo '게임을 먼저 실행하세요.'
                exit 3
            fi
            RESULT=0
            for PID in $PIDS; do
                renice -n -10 -p $PID
                echo "renice exit=$?"
                ionice -c 1 -n 0 -p $PID
                echo "ionice exit=$?"
            done
            echo '부스트 명령 시도 완료. 각 명령의 성공 여부를 확인하세요.'
        """.trimIndent()
    }

    fun io(p: String): String {
        val pkg = q(p)
        return """
            PIDS=$(pidof $pkg)
            if [ -z "$PIDS" ]; then
                echo '게임이 실행 중이 아닙니다.'
                exit 3
            fi
            for PID in $PIDS; do
                ionice -c 1 -n 0 -p $PID
                echo "ionice exit=$?"
            done
        """.trimIndent()
    }

    // 진짜 프로세스 동결이 아니라 백그라운드 제한
    fun freeze(p: String): String {
        val pkg = q(p)
        return "am force-stop $pkg && " +
            "cmd appops set $pkg RUN_IN_BACKGROUND ignore && " +
            "am set-standby-bucket $pkg restricted"
    }

    fun unfreeze(p: String): String {
        val pkg = q(p)
        return "cmd appops set $pkg RUN_IN_BACKGROUND allow && " +
            "am set-standby-bucket $pkg active"
    }

    // 선택한 게임을 제외하고 지정된 대상 앱의 캐시 프로세스 종료 시도
    fun trim(game: String): String {
        val excluded = q(game)
        val commands = targets.joinToString("; ") { (pkg, _) ->
            "if [ ${q(pkg)} != $excluded ]; then am kill ${q(pkg)}; fi"
        }
        return "$commands; echo '대상 앱의 종료 가능한 백그라운드 프로세스 정리 시도 완료.'"
    }

    fun thermal(on: Boolean) =
        if (on) "dumpsys battery set ac 0; dumpsys battery set usb 0"
        else "dumpsys battery reset"

    // DNS 캐시 초기화만 수행. 게임 핑 감소를 보장하지 않음
    const val dnsFlush = "ndc resolver flushdefaultif"

    fun privDns(on: Boolean) =
        if (on)
            "settings put global private_dns_mode hostname; " +
            "settings put global private_dns_specifier dns.google"
        else
            "settings put global private_dns_mode opportunistic; " +
            "settings delete global private_dns_specifier"

    // Wi-Fi 저지연 모드는 일반 Shizuku 셸 명령만으로
    // 안정적으로 설정할 수 없으므로 성공한 것처럼 표시하지 않음
    fun wifi(on: Boolean) =
        "echo 'Wi-Fi 저지연 모드는 앱의 WifiLock API 구현이 필요합니다.'; exit 2"

    fun touch(on: Boolean) =
        if (on)
            "settings put system pointer_speed 7; " +
            "settings put secure long_press_timeout 250"
        else
            "settings put system pointer_speed 0; " +
            "settings put secure long_press_timeout 400"

    // 루트 권한 없이는 커널 설정을 변경하지 않음
    fun swap(v: Int) =
        "echo 'swappiness 변경에는 루트 권한이 필요합니다.'; exit 2"

    fun bbr(on: Boolean) =
        "echo 'TCP BBR 변경에는 루트 권한과 커널 지원이 필요합니다.'; exit 2"

    fun resetAll() =
        (
            listOf(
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
            ) +
            bloat.map { pkg(it.first, false) } +
            targets.map { unfreeze(it.first) }
        ).joinToString("; ")
}
