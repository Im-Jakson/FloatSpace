package com.floatspace.app.data

import android.util.Base64

/**
 * Penjaga kecil yang berjalan di luar proses FloatSpace (lewat Shizuku, sebagai skrip shell).
 * Kalau FloatSpace dimatikan paksa (misalnya digeser dari recents di realme/Oppo), penjaga menyalakan lagi
 * layanan sidebar dan aksesibilitas dalam beberapa detik. Berhenti sendiri kalau sidebar dimatikan.
 */
object Watchdog {
    private const val DIR = "/data/local/tmp"
    private const val SCRIPT = "$DIR/fs_wd.sh"
    private const val FLAG = "$DIR/fs_wd.on"
    private const val LOG = "$DIR/fs_wd.log"
    private var installed = false

    private val body = """
        PKG=com.floatspace.app
        LOCK=$DIR/fs_wd.pid
        LOG=$LOG
        FLAG=$FLAG
        CMP=${'$'}PKG/${'$'}PKG.overlay.FloatAccessibilityService
        if [ -f ${'$'}LOCK ] && kill -0 ${'$'}(cat ${'$'}LOCK) 2>/dev/null; then exit 0; fi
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
            out=${'$'}(am start-foreground-service -n ${'$'}PKG/.overlay.FloatService 2>&1)
            burst=${'$'}((burst+1)); calm=0
            echo "${'$'}(date +%H:%M:%S) hidupkan lagi (${'$'}burst): ${'$'}out" >> ${'$'}LOG
            case "${'$'}out" in
              *"not found"*|*Error*) fails=${'$'}((fails+1)) ;;
              *) fails=0 ;;
            esac
            if [ ${'$'}fails -ge 5 ]; then rm -f ${'$'}LOCK; exit 0; fi
            if [ ${'$'}burst -ge 3 ]; then sleep 40; else sleep 4; fi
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
        if (!installed) {
            val b64 = Base64.encodeToString(body.toByteArray(), Base64.NO_WRAP)
            Shizu.exec("echo $b64 | base64 -d > $SCRIPT && touch $FLAG", log = false)
            installed = true
            FloatLog.add("Penjaga dipasang")
        } else {
            Shizu.exec("touch $FLAG", log = false)
        }
        Shizu.exec("( nohup setsid sh $SCRIPT >/dev/null 2>&1 & )", log = false)
    }

    /** Hentikan penjaga (sidebar dimatikan). */
    fun stop() {
        if (!Shizu.granted()) return
        Shizu.exec("rm -f $FLAG", log = false)
    }

    /** Salin catatan penjaga ke log aplikasi. */
    fun readLog() {
        if (!Shizu.granted()) return
        val out = Shizu.exec("tail -n 4 $LOG 2>/dev/null", log = false).out.trim()
        if (out.isNotEmpty()) FloatLog.add("Penjaga: " + out.replace("\n", " | "))
    }
}
