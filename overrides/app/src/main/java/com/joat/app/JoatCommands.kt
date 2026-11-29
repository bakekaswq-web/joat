
fun boost(p: String): String {
    val pkg = q(p)
    return listOf(
        "PIDS=\\$(pidof $pkg)",
        "if [ -z \"\\$PIDS\" ]; then echo '게임을 먼저 실행하세요.'; exit 3; fi",
        "RESULT=0",
        "for PID in \\$PIDS; do",
        "renice -n -10 -p \\$PID",
        "R=\\$?",
        "echo renice_exit=\\$R",
        "if [ \\$R -ne 0 ]; then RESULT=1; fi",
        "ionice -c 1 -n 0 -p \\$PID",
        "R=\\$?",
        "echo ionice_exit=\\$R",
        "if [ \\$R -ne 0 ]; then RESULT=1; fi",
        "done",
        "exit \\$RESULT"
    ).joinToString("; ")
}

fun io(p: String): String {
    val pkg = q(p)
    return listOf(
        "PIDS=\\$(pidof $pkg)",
        "if [ -z \"\\$PIDS\" ]; then echo '앱이 실행 중이 아닙니다.'; exit 3; fi",
        "RESULT=0",
        "for PID in \\$PIDS; do",
        "ionice -c 1 -n 0 -p \\$PID",
        "R=\\$?",
        "echo ionice_exit=\\$R",
        "if [ \\$R -ne 0 ]; then RESULT=1; fi",
        "done",
        "exit \\$RESULT"
    ).joinToString("; ")
}
