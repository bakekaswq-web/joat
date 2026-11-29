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

    // 게임 PID를 찾아 우선순위 적용을 시도한다.
    // Android 권한에 의해 거부될 경우 성공으로 처리하지 않는다.
    fun boost(p: String): String {
        val pkg = q(p)

        return "pids=\$(pidof $pkg); " +
            "if [ -z \"\$pids\" ]; then " +
            "echo '게임이 실행 중이 아닙니다.'; exit 3; fi; " +
            "failed=0; " +
            "for pid in \$pids; do " +
            "renice -n -5 -p \"\$pid\" || failed=1; " +
            "ionice -c 2 -n 0 -p \"\$pid\" || failed=1; " +
            "done; " +
            "if [ \"\$failed\" -eq 0 ]; then " +
            "echo '게임 부스트 명령 적용 완료'; " +
            "else echo '일부 우선순위 변경이 거부되었습니다.'; exit 1; fi"
    }

    fun io(p: String): String {
        val pkg = q(p)

        return "pids=\$(pidof $pkg); " +
            "if [ -z \"\$pids\" ]; then " +
            "echo '게임이 실행 중이 아닙니다.'; exit 3; fi; " +
            "failed=0; " +
            "for pid in \$pids; do " +
            "ionice -c 2 -n 0 -p \"\$pid\" || failed=1; " +
            "done; " +
            "if [ \"\$failed\" -eq 0 ]; then " +
            "echo 'I/O 우선순위 적용 완료'; " +
            "else echo 'I/O 우선순위 변경이 거부되었습니다.'; exit 1; fi"
    }

    // Android GameManager 성능 모드 요청.
    // 기기와 게임이 지원하지 않으면 명령이 실패할 수 있다.
    fun gamePerformance(p: String, enabled: Boolean): String {
        if (!p.matches(Regex("[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+"))) {
            return "echo '잘못된 게임 패키지명'; exit 2"
        }

        val mode = if (enabled) "performance" else "standard"
        return "cmd game mode $mode ${q(p)}"
    }

    fun freeze(p: String) =
        "am force-stop ${q(p)}; " +
        "cmd appops set ${q(p)} RUN_IN_BACKGROUND ignore; " +
        "am set-standby-bucket ${q(p)} restricted"

    fun unfreeze(p: String) =
        "cmd appops set ${q(p)} RUN_IN_BACKGROUND allow; " +
        "am set-standby-bucket ${q(p)} active"

    // 선택한 게임은 정리 대상에서 제외한다.
    // am kill은 Android가 종료해도 안전하다고 판단하는
    // 백그라운드 프로세스에 대해서만 동작한다.
    fun trim(game: String): String {
        val commands = targets
            .filter { it.first != game }
            .joinToString("; ") {
                "am kill --user 0 ${q(it.first)}"
            }

        return if (commands.isEmpty()) {
            "echo '정리할 앱이 없습니다.'"
        } else {
            "$commands; echo '백그라운드 앱 정리 명령 실행 완료'"
        }
    }

    // 실제 발열 제어는 지원하지 않는다.
    fun thermal(on: Boolean) =
        if (on) {
            "echo '실제 발열 제어는 지원되지 않습니다.'; exit 2"
        } else {
            "dumpsys battery reset"
        }

    const val dnsFlush = "ndc resolver flushdefaultif"

    fun privDns(on: Boolean) =
        if (on) {
            "settings put global private_dns_mode hostname; " +
            "settings put global private_dns_specifier dns.google"
        } else {
            "settings put global private_dns_mode opportunistic; " +
            "settings delete global private_dns_specifier"
        }

    // Manifest 권한을 확인하기 전에는 실행하지 않는다.
    fun wifi(on: Boolean) =
        "echo 'Wi-Fi 저지연 기능은 현재 비활성화되어 있습니다.'; exit 2"

    // 길게 누르기/다중 누르기 판정 시간만 변경한다.
    // 터치 샘플링 속도나 실제 터치 응답 지연은 바꾸지 않는다.
    fun touch(on: Boolean) =
        if (on) {
            "settings put secure long_press_timeout 250; " +
            "settings put secure multi_press_timeout 250"
        } else {
            "settings put secure long_press_timeout 400; " +
            "settings put secure multi_press_timeout 300"
        }

    // Root 없이 실행하지 않는다.
    fun swap(v: Int) =
        "echo 'SWAP 변경은 Root 권한이 필요하므로 비활성화되어 있습니다.'; exit 2"

    fun bbr(on: Boolean) =
        "echo 'BBR 변경은 Root 권한이 필요하므로 비활성화되어 있습니다.'; exit 2"

    fun resetAll(game: String = ""): String {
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

        if (game.isNotEmpty()) {
            commands += gamePerformance(game, false)
        }

        commands += bloat.map { pkg(it.first, false) }
        commands += targets.map { unfreeze(it.first) }

        // SWAP, BBR, Wi-Fi는 실행하지 않는다.
        return commands.joinToString("; ")
    }
}
