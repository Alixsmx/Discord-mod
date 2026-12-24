package app.fhhiver

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.IBinder
import android.os.PowerManager
import android.os.Process
import java.io.File
import java.util.concurrent.CancellationException

/** Operacja w tle: postęp, pauza, anulowanie. */
class Task(val title: String, val icon: String, val where: File? = null, private val then: () -> Unit = {}, private val work: (Task) -> Unit) {
  enum class State { WAIT, RUN, PAUSE, DONE, FAIL, STOP }
  @Volatile var state = State.WAIT; @Volatile var done = 0L; @Volatile var total = 0L; @Volatile var name = ""; @Volatile var error = ""; @Volatile var speed = 0L
  val speeds = ArrayDeque<Long>(); var began = 0L; var ended = 0L; private var lastDone = 0L; private var lastTime = 0L
  @Volatile private var pids = emptyList<Int>(); @Volatile private var kill: (() -> Unit)? = null
  val live get() = state == State.RUN || state == State.WAIT || state == State.PAUSE
  val part get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
  val left get() = if (speed > 0 && total > done) (total - done) / speed else -1
  fun attach(p: List<Int>, k: () -> Unit) { pids = p; kill = k; if (state == State.STOP) k() }
  fun detach() { pids = emptyList(); kill = null }
  /** Wołane w pętlach: czeka w pauzie i przerywa po anulowaniu. */
  fun check() { while (state == State.PAUSE) Thread.sleep(80); if (state == State.STOP) throw CancellationException() }
  fun pause() { if (state == State.RUN) { state = State.PAUSE; pids.forEach { Process.sendSignal(it, 19) } } else if (state == State.PAUSE) { state = State.RUN; pids.forEach { Process.sendSignal(it, 18) } }; Tasks.changed() }
  fun stop() { if (!live) return; val p = state == State.PAUSE; state = State.STOP; if (p) pids.forEach { Process.sendSignal(it, 18) }; kill?.invoke(); Tasks.changed() }
  fun tick(now: Long) { if (state != State.RUN) return; if (lastTime > 0 && now > lastTime) { val v = ((done - lastDone).coerceAtLeast(0)) * 1000 / (now - lastTime); speed = if (speed == 0L) v else (speed * 2 + v) / 3; speeds.addLast(speed); if (speeds.size > 60) speeds.removeFirst() }; lastDone = done; lastTime = now }
  fun run() {
    if (state == State.STOP) return Tasks.finished(this); state = State.RUN; began = System.currentTimeMillis()
    try { work(this); check(); state = State.DONE } catch (e: CancellationException) { state = State.STOP } catch (e: Throwable) { if (state != State.STOP) { state = State.FAIL; error = e.message ?: e.toString() } }
    ended = System.currentTimeMillis(); if (state == State.DONE) S.total.v += maxOf(done, total); ui.post(then); Tasks.finished(this)
  }
}

object Tasks {
  val list = ArrayList<Task>(); private val watch = ArrayList<() -> Unit>(); private var running = 0; private var ticking = false
  fun watch(f: () -> Unit) { watch += f }
  fun unwatch(f: () -> Unit) { watch -= f }
  fun changed() { ui.post { watch.toList().forEach { it() } } }
  val live get() = list.filter { it.live }
  fun add(t: Task) { ui.post { list.add(0, t); next(); tick(); changed(); runCatching { app.startForegroundService(Intent(app, Work::class.java)) } } }
  private fun next() { while (running < S.parallel.v) { val t = list.lastOrNull { it.state == Task.State.WAIT && it.began == 0L } ?: return; t.began = 1; running++; Thread({ t.run() }, "zadanie").start() } }
  fun finished(t: Task) { ui.post {
    running--; next(); changed(); if (t.state == Task.State.FAIL) toast(t.error) else if (t.state == Task.State.DONE && t.ended - t.began > 1500) toast(t.title + " · " + t("gotowe", "done"), t.where?.let { t("Pokaż", "Show") }) { act.show(t.where!!) }
    if (S.buzzDone.v && t.ended - t.began > 4000) app.getSystemService(android.os.Vibrator::class.java)?.vibrate(android.os.VibrationEffect.createOneShot(60, 120)); Work.done(t) } }
  private fun tick() { if (ticking) return; ticking = true; ui.post(object : Runnable { override fun run() { val now = android.os.SystemClock.uptimeMillis(); val l = live; l.forEach { it.tick(now) }; watch.toList().forEach { it() }; Work.show(); if (l.isEmpty()) ticking = false else ui.postDelayed(this, 400) } }) }
}

/** Usługa, dzięki której operacje kończą się także po wyjściu z aplikacji. */
class Work : Service() {
  private var wake: PowerManager.WakeLock? = null
  override fun onBind(i: Intent?): IBinder? = null
  override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
    self = this; if (android.os.Build.VERSION.SDK_INT >= 34) startForeground(1, note(), 1 shl 30) else startForeground(1, note())
    if (S.awake.v && wake == null) wake = getSystemService(PowerManager::class.java).newWakeLock(1, "fhhiver:praca").apply { acquire(6 * 3_600_000L) }
    show(); return START_NOT_STICKY
  }
  override fun onDestroy() { wake?.let { if (it.isHeld) it.release() }; self = null; super.onDestroy() }
  class Stop : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) { Tasks.live.forEach { it.stop() } } }
  companion object {
    private var self: Work? = null; private val nm get() = app.getSystemService(NotificationManager::class.java)
    private fun open() = PendingIntent.getActivity(app, 1, Intent(app, Main::class.java).setAction("zadania").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE)
    private fun note(): Notification {
      nm.createNotificationChannel(NotificationChannel("praca", t("Operacje w toku", "Running tasks"), NotificationManager.IMPORTANCE_LOW)); val l = Tasks.live; val x = l.firstOrNull { it.state == Task.State.RUN } ?: l.firstOrNull()
      return Notification.Builder(app, "praca").setSmallIcon(R.drawable.znak).setOngoing(true).setOnlyAlertOnce(true).setContentTitle((x?.title ?: "FHhiver") + if (l.size > 1) " +${l.size - 1}" else "").setContentText(x?.name ?: "").setContentIntent(open())
        .setProgress(1000, ((x?.part ?: 0f) * 1000).toInt(), x == null || x.total == 0L).addAction(Notification.Action.Builder(null, t("Anuluj", "Cancel"), PendingIntent.getBroadcast(app, 2, Intent(app, Stop::class.java), PendingIntent.FLAG_IMMUTABLE)).build()).build()
    }
    fun show() { val s = self ?: return; if (Tasks.live.isEmpty()) { s.stopForeground(STOP_FOREGROUND_REMOVE); s.stopSelf(); self = null } else nm.notify(1, note()) }
    fun done(x: Task) {
      if (!S.notifyDone.v || x.state == Task.State.STOP || runCatching { act.front }.getOrDefault(false)) return
      nm.createNotificationChannel(NotificationChannel("gotowe", t("Zakończone operacje", "Finished tasks"), NotificationManager.IMPORTANCE_DEFAULT))
      nm.notify(x.hashCode(), Notification.Builder(app, "gotowe").setSmallIcon(R.drawable.znak).setAutoCancel(true).setContentTitle(x.title).setContentText(if (x.state == Task.State.DONE) t("Gotowe", "Done") else x.error).setContentIntent(open()).build())
    }
  }
}
