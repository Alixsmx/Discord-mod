package app.fhhiver

import android.content.*
import android.util.Log
import java.io.File

/** Test silnika na urządzeniu: adb shell am broadcast -n app.fhhiver/.Proba ; adb logcat -s Proba */
class Proba : BroadcastReceiver() {
  private fun task() = Task("proba", Ic.TEST) {}
  private fun tree(d: File) = d.walkTopDown().filter { it.isFile }.map { it.relativeTo(d).path to it.readBytes().contentHashCode() }.toMap()
  private var bad = 0
  private fun step(n: String, f: () -> Unit) = try { f(); Log.i("Proba", "OK   $n") } catch (e: Throwable) { bad++; Log.i("Proba", "BLAD $n: $e ${e.stackTrace.take(4)}") }
  override fun onReceive(c: Context, i: Intent) { val quick = i.getBooleanExtra("krotko", false); Thread {
    val r = File(Files.main, "Proba").apply { deleteRecursively(); mkdirs() }; val src = File(r, "źródło").apply { mkdirs() }
    File(src, "a b/ł").mkdirs(); File(src, "a b/ł/ż'\$ó.txt").writeText("hej"); File(src, "a b/[x] @1.bin").writeBytes(ByteArray(3_000_000) { (it * 31 xor it / 7).toByte() }); File(src, "pusty.txt").createNewFile(); File(src, "-m.txt").writeText("x".repeat(5000)); val want = tree(src); val one = File(src, "-m.txt")
    fun pack(f: String, pass: String = "", vol: String = "", m: String = "", l: List<File> = src.listFiles()!!.toList()) = File(r, "arch-$f$pass$vol$m.$f").also { Zip7.pack(task(), Pack(it, f, 3, m, "", "", true, pass, true, vol), l) }
    fun check(f: File, pass: String = "") { val a = Zip7.open(f, pass); val d = File(r, "out").apply { deleteRecursively() }; Zip7.extract(task(), a, null, "", d, 1); check(tree(d) == want) { tree(d).keys }; Zip7.test(task(), a) }
    if (quick) { step("7z") { check(pack("7z")) }; step("tar.gz") { check(pack("tar.gz")) } } else {
    Zip7.formats.filter { !Zip7.one(it) }.forEach { f -> step(f) { check(pack(f)) } }
    listOf("LZMA", "ZSTD", "FLZMA2", "PPMd", "BZip2", "Brotli", "LZ4", "Deflate").forEach { m -> step("7z $m") { check(pack("7z", m = m)) } }; listOf("Deflate64", "LZMA", "BZip2", "ZSTD", "PPMd").forEach { m -> step("zip $m") { check(pack("zip", m = m)) } }
    Zip7.formats.filter(Zip7::one).forEach { f -> step(f) { val a = Zip7.open(pack(f, l = listOf(one))); val d = File(r, "out1").apply { deleteRecursively() }; Zip7.extract(task(), a, null, "", d, 1); check(d.listFiles()!!.single().readText() == one.readText()) } }
    }
    for (f in listOf("7z", "zip")) { step("$f hasło") { val p = if (f == "zip") "tajne 1" else "tajne ż"; val x = pack(f, p); check(x, p); try { val a = Zip7.open(x, "zle"); check(!Zip7.passwordOk(a)) { "przyjęto złe hasło" } } catch (e: PasswordError) {} }; step("$f części") { pack(f, vol = "1m"); check(File(r, "arch-${f}1m.$f.001")) }
      step("$f edycja") { val x = pack(f, m = if (f == "7z") "LZMA2" else "Deflate"); var a = Zip7.open(x); check(a.editable); Zip7.remove(task(), a, a.list("").filter { it.name == "a b" }); a = Zip7.open(x); check(!a.has("a b")); Zip7.add(task(), a, "nowy/pod", listOf(one)); a = Zip7.open(x); check(a.list("nowy/pod").single().name == "-m.txt"); Zip7.rename(task(), a, a.list("").first { it.name == "pusty.txt" }, "ż.txt"); a = Zip7.open(x); check(a.list("").any { it.name == "ż.txt" }) { a.list("").map { it.name } }
        val d = File(r, "sel").apply { deleteRecursively() }; Zip7.extract(task(), a, a.pick(a.list("nowy/pod")), "nowy/pod", d, 1); check(d.list()!!.single() == "-m.txt") } }
    step("wybór z tar.gz") { val a = Zip7.open(File(r, "arch-tar.gz.tar.gz")); val d = File(r, "sel").apply { deleteRecursively() }; Zip7.extract(task(), a, a.pick(a.list("a b").filter { it.dir }), "a b", d, 1); check(d.list()!!.single() == "ł") }
    step("uszkodzone") { val x = File(r, "arch-7z.7z"); val y = File(r, "ucięte.7z"); y.writeBytes(x.readBytes().copyOf((x.length() * 2 / 3).toInt())); try { Zip7.open(y); error("otwarte") } catch (e: java.io.IOException) { Log.i("Proba", e.message!!) } }
    step("kopiowanie") { val d = File(r, "kopia").apply { mkdirs() }; Files.transfer(task(), src.listFiles()!!.toList(), d, false, 1); check(tree(d) == want); Files.transfer(task(), src.listFiles()!!.toList(), d, false, 3); check(tree(d).size == want.size * 2) { tree(d).keys }; val e = File(r, "przen").apply { mkdirs() }; Files.transfer(task(), d.listFiles()!!.toList(), e, true, 1); check(d.list()!!.isEmpty() && tree(e).size == want.size * 2) }
    step("kosz") { val x = File(r, "kopia"); Trash.put(listOf(x)); check(!x.exists()); val e = Trash.list().first { it.from == x.path }; Trash.restore(e); check(x.exists()); Trash.put(listOf(x)); Trash.drop(Trash.list().first { it.from == x.path }); check(Trash.list().none { it.from == x.path }) }
    step("sumy") { check(Zip7.hash(task(), one).any { it.second == java.security.MessageDigest.getInstance("SHA-256").digest(one.readBytes()).joinToString("") { b -> "%02x".format(b) } }) { Zip7.hash(task(), one) } }
    step("hasła") { val old = Vault.all(); Vault.add("próba", "ąę1"); check(Vault.all().values.contains("ąę1")); Vault.save(old) }
    if (!quick) step("test szybkości") { val b = Zip7.bench(task(), 1); check(b != null && b.first > 0) { "$b" }; Log.i("Proba", "$b") }
    step("ustawienia") { S.gBlur.v = 13; val s = S.export(); S.gBlur.v = 1; S.import(s); check(S.gBlur.v == 13); S.gBlur.v = 8 }
    step("nazwy") { check(listOf("plik 10", "Plik 2", "ąb", "az", "B").sortedWith(Files::compareNames) == listOf("az", "ąb", "B", "Plik 2", "plik 10")) { listOf("plik 10", "Plik 2", "ąb", "az", "B").sortedWith(Files::compareNames) }; check(Files.tail("a.tar.gz") == ".tar.gz" && Files.tail("x.part1.rar") == ".part1.rar" && Files.tail(".env") == "") }
    r.deleteRecursively(); Log.i("Proba", "KONIEC, błędów: $bad") }.start() }
}
