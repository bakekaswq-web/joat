package com.joat.app

object JoatCommands {
    const val GOS = "com.samsung.android.game.gos"
    val bloat = listOf(
        Triple("com.samsung.android.app.spage", "삼성 프리(왼쪽 화면 피드)", "끄면 홈 화면 왼쪽의 피드 화면이 사라집니다."),
        Triple("com.samsung.android.bixby.agent", "빅스비 보이스 · 주의", "끄면 빅스비 음성 명령을 사용할 수 없습니다."),
        Triple("com.samsung.android.bixby.wakeup", "빅스비 호출어(하이 빅스비)", "끄면 '하이 빅스비'로 호출할 수 없습니다."),
        Triple("com.samsung.android.visionintelligence", "빅스비 비전", "끄면 카메라의 빅스비 비전을 사용할 수 없습니다."),
        Triple("com.samsung.android.game.gamehome", "게임 런처", "끄면 게임 모음 화면과 게임 중 도구 모음이 사라집니다.")
    )
    val targets = listOf("com.kakao.talk" to "카카오톡", "com.google.android.youtube" to "유튜브",
        "com.android.chrome" to "크롬", "com.instagram.android" to "인스타그램", "com.netflix.mediaclient" to "넷플릭스")

    fun setDensity(v: Int) = "wm density $v"
    fun gos(off: Boolean) = if (off) "pm disable-user --user 0 $GOS" else "pm enable $GOS"
    fun pkg(p: String, off: Boolean) = if (off) "pm disable-user --user 0 $p" else "pm enable $p"
    fun refresh(mode: String) = when (mode) {
        "120" -> "settings put system peak_refresh_rate 120.0; settings put system min_refresh_rate 120.0; settings put system refresh_rate_mode 2; settings put secure refresh_rate_mode 2"
        "60" -> "settings put system peak_refresh_rate 60.0; settings put system min_refresh_rate 60.0; settings put system refresh_rate_mode 0; settings put secure refresh_rate_mode 0"
        else -> "settings delete system peak_refresh_rate; settings delete system min_refresh_rate; settings put system refresh_rate_mode 1; settings put secure refresh_rate_mode 1"
    }
    fun anim(x: Float) = "settings put global window_animation_scale $x; settings put global transition_animation_scale $x; settings put global animator_duration_scale $x"
    fun shutter(off: Boolean) = "settings put system csc_pref_camera_forced_shuttersound_key ${if (off) 0 else 1}"
    fun doze(off: Boolean) = if (off) "dumpsys deviceidle disable all" else "dumpsys deviceidle enable all"

    // 게임 최적화
    fun boost(p: String) = "PIDS=\$(pidof $p); if [ -z \"\$PIDS\" ]; then echo '게임이 실행 중이 아닙니다. 게임을 먼저 실행하세요.'; exit 3; fi; " +
        "for x in \$PIDS; do renice -n -10 -p \$x; echo renice=\$?; taskset -ap 3f0 \$x; echo taskset=\$?; ionice -c 1 -n 0 -p \$x; echo ionice=\$?; done"
    fun io(p: String) = "for x in \$(pidof $p); do ionice -c 1 -n 0 -p \$x; echo ionice=\$?; done"
    fun freeze(p: String) = "am force-stop $p; cmd appops set $p RUN_IN_BACKGROUND ignore; am set-standby-bucket $p restricted"
    fun unfreeze(p: String) = "cmd appops set $p RUN_IN_BACKGROUND allow; am set-standby-bucket $p active"
    fun trim(game: String) = "for p in \$(pm list packages -3 | cut -d: -f2); do [ \"\$p\" = \"$game\" ] || am send-trim-memory --user 0 \$p RUNNING_CRITICAL >/dev/null 2>&1; done; am kill-all; echo 정리 완료"
    fun thermal(on: Boolean) = if (on) "dumpsys battery set ac 0; dumpsys battery set usb 0" else "dumpsys battery reset"

    // 네트워크·커널
    const val dnsFlush = "ndc resolver flushdefaultif; settings put global tcp_fast_open 1; settings get global tcp_fast_open"
    fun privDns(on: Boolean) = if (on) "settings put global private_dns_mode hostname; settings put global private_dns_specifier dns.google" else "settings put global private_dns_mode opportunistic"
    fun wifi(on: Boolean) = if (on) "cmd wifi set-power-save off; cmd wifi force-low-latency-mode enabled; cmd wifi force-hi-perf-mode enabled"
        else "cmd wifi set-power-save on; cmd wifi force-low-latency-mode disabled; cmd wifi force-hi-perf-mode disabled"
    fun touch(on: Boolean) = if (on) "settings put system pointer_speed 7; settings put secure long_press_timeout 250; settings put secure multi_press_timeout 250; settings put secure touch_blocking_period 0; settings put secure scroll_friction 0.0001"
        else "settings put system pointer_speed 0; settings put secure long_press_timeout 400; settings put secure multi_press_timeout 300; settings delete secure touch_blocking_period; settings delete secure scroll_friction"
    fun swap(v: Int) = "echo $v > /proc/sys/vm/swappiness; cat /proc/sys/vm/swappiness"
    fun bbr(on: Boolean) = "sysctl -w net.ipv4.tcp_congestion_control=${if (on) "bbr" else "cubic"}"

    fun resetAll() = (listOf("wm density reset", "wm size reset", gos(false), refresh("default"), anim(1f), shutter(false), doze(false),
        thermal(false), privDns(false), wifi(false), touch(false), swap(60), bbr(false)) +
        bloat.map { pkg(it.first, false) } + targets.map { unfreeze(it.first) }).joinToString("; ")
}
