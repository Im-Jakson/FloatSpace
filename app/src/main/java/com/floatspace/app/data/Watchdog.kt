package com.floatspace.app.data

import android.util.Base64

/**
 * Penjaga kecil yang berjalan di luar proses FloatSpace (lewat Shizuku, sebagai skrip shell).
 * Kalau FloatSpace dimatikan paksa (misalnya digeser dari recents di realme/Oppo), penjaga menyalakan lagi
 * layanan sidebar dan aksesibilitas dalam beberapa detik. Berhenti sendiri kalau sidebar dimatikan.
 */
object Watchdog {
    private const val DIR = "/data/local/tmp"
    private const val SCRIPT = "$DIR/fs_wd4.sh"
    private const val FLAG = "$DIR/fs_wd4.on"
    private const val LOG = "$DIR/fs_wd4.log"
    private var installed = false

    private val body = """
        PKG=com.floatspace.app
        LOCK=$DIR/fs_wd4.pid
        LOG=$LOG
        FLAG=$FLAG
        CMP=${'$'}PKG/${'$'}PKG.overlay.FloatAccessibilityService
        GAVEUP=$DIR/fs_wd4.gaveup
        if [ -f ${'$'}LOCK ] && kill -0 ${'$'}(cat ${'$'}LOCK) 2>/dev/null; then exit 0; fi
        if [ -f ${'$'}GAVEUP ]; then
          last=${'$'}(cat ${'$'}GAVEUP); now=${'$'}(date +%s)
          if [ ${'$'}((now-last)) -lt 600 ]; then exit 0; fi
          rm -f ${'$'}GAVEUP
        fi
        echo ${'$'}${'$'} > ${'$'}LOCK
        fails=0
        burst=0
        calm=0
        while true; do
          if [ ! -f ${'$'}FLAG ]; then rm -f ${'$'}LOCK; exit 0; fi
          if [ -z "${'$'}(pidof ${'$'}PKG)" ]; then
            cur=${'$'}(settings get secure enabled_accessibility_services)
            case "${'$'}cur" in
              *${'$'}PKG/*) ;;
              *) if [ -z "${'$'}cur" ] || [ "${'$'}cur" = null ]; then n=${'$'}CMP; else n="${'$'}cur:${'$'}CMP"; fi
                 settings put secure enabled_accessibility_services "${'$'}n"
                 settings put secure accessibility_enabled 1 ;;
            esac
            if [ ${'$'}burst -eq 0 ]; then
              sleep 25
              if [ -n "${'$'}(pidof ${'$'}PKG)" ]; then continue; fi
            fi
            if [ ${'$'}((burst%2)) -eq 0 ]; then
              m=boot; out=${'$'}(am broadcast -n ${'$'}PKG/.overlay.RestartReceiver -a android.intent.action.BOOT_COMPLETED 2>&1)
            else
              m=layanan; out=${'$'}(am start-foreground-service -n ${'$'}PKG/.overlay.FloatService 2>&1)
            fi
            burst=${'$'}((burst+1)); calm=0
            echo "${'$'}(date +%H:%M:%S) hidupkan lagi (${'$'}burst, ${'$'}m): ${'$'}out" >> ${'$'}LOG
            case "${'$'}out" in
              *"not found"*|*Error*) fails=${'$'}((fails+1)) ;;
              *) fails=0 ;;
            esac
            if [ ${'$'}fails -ge 5 ]; then echo "${'$'}(date +%H:%M:%S) berhenti: perintah gagal terus" >> ${'$'}LOG; rm -f ${'$'}LOCK; exit 0; fi
            if [ ${'$'}burst -ge 2 ]; then
              echo "${'$'}(date +%H:%M:%S) berhenti: sistem mematikan aplikasi berulang, istirahat 10 menit" >> ${'$'}LOG
              date +%s > ${'$'}GAVEUP; rm -f ${'$'}LOCK; exit 0
            fi
            sleep 4
          else
            calm=${'$'}((calm+1))
            if [ ${'$'}calm -ge 12 ]; then burst=0; fi
          fi
          sleep 5
        done
    """.trimIndent()

    /** Pasang (kalau perlu) dan jalankan penjaga. Jangan dipanggil dari thread utama. */
    @Synchronized
    fun ensure() {
        if (!Shizu.granted()) return
        if (!installed || !has(SCRIPT)) {
            val b64 = Base64.encodeToString(body.toByteArray(), Base64.NO_WRAP)
            val r = Shizu.exec("echo $b64 | base64 -d > $SCRIPT && chmod 755 $SCRIPT", log = false)
            if (r.code != 0 || !has(SCRIPT)) {
                installed = false
                FloatLog.add("Penjaga gagal dipasang (kode ${r.code}) ${r.out.trim().take(80)}")
                return
            }
            installed = true
            Shizu.exec("rm -f $DIR/fs_wd.on", log = false) // hentikan penjaga versi lama kalau masih ada
            FloatLog.add("Penjaga dipasang")
        }
        Shizu.exec("touch $FLAG", log = false)
        if (running()) return
        Shizu.exec("( nohup setsid sh $SCRIPT >/dev/null 2>&1 & )", log = false)
        Thread.sleep(600)
        FloatLog.add(if (running()) "Penjaga berjalan" else "Penjaga tidak berjalan (mungkin istirahat setelah dimatikan sistem berulang)")
    }

    private fun has(path: String) = Shizu.exec("[ -s $path ] && echo ok", log = false).out.contains("ok")

    /** True kalau proses penjaga hidup. */
    fun running(): Boolean =
        Shizu.exec("[ -f $DIR/fs_wd4.pid ] && kill -0 \$(cat $DIR/fs_wd4.pid) 2>/dev/null && echo ok", log = false).out.contains("ok")

    /** Hentikan penjaga (sidebar dimatikan). */
    fun stop() {
        if (!Shizu.granted()) return
        Shizu.exec("rm -f $FLAG $DIR/fs_wd4.gaveup", log = false)
        FloatLog.add("Penjaga dihentikan")
    }

    /** Salin catatan penjaga ke log aplikasi. */
    fun readLog() {
        if (!Shizu.granted()) return
        val out = Shizu.exec("tail -n 6 $LOG 2>/dev/null", log = false).out.trim()
        if (out.isNotEmpty()) FloatLog.add("Penjaga: " + out.replace("\n", " | "))
    }
}
