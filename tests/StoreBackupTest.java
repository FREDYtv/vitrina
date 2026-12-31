package app.vitrina;
import android.content.SharedPreferences;
import java.util.*;

public class StoreBackupTest {
  static int fails = 0;
  static void ok(String n, boolean c) { System.out.println((c ? "ok   " : "FAIL ") + n); if (!c) fails++; }

  static class Fake implements SharedPreferences {
    final Map<String,Object> m = new HashMap<>();
    public Map<String,?> getAll() { return m; }
    public String getString(String k, String d) { Object o = m.get(k); return o == null ? d : (String) o; }
    public Set<String> getStringSet(String k, Set<String> d) { return d; }
    public int getInt(String k, int d) { Object o = m.get(k); return o == null ? d : (Integer) o; }
    public long getLong(String k, long d) { return d; }
    public float getFloat(String k, float d) { return d; }
    public boolean getBoolean(String k, boolean d) { Object o = m.get(k); return o == null ? d : (Boolean) o; }
    public boolean contains(String k) { return m.containsKey(k); }
    public Editor edit() { return new Ed(); }
    public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
    public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l) { }
    class Ed implements Editor {
      final Map<String,Object> pending = new HashMap<>(); final Set<String> rm = new HashSet<>();
      public Editor putString(String k, String v) { pending.put(k, v); return this; }
      public Editor putStringSet(String k, Set<String> v) { return this; }
      public Editor putInt(String k, int v) { pending.put(k, v); return this; }
      public Editor putLong(String k, long v) { return this; }
      public Editor putFloat(String k, float v) { return this; }
      public Editor putBoolean(String k, boolean v) { pending.put(k, v); return this; }
      public Editor remove(String k) { rm.add(k); return this; }
      public Editor clear() { return this; }
      public boolean commit() { apply(); return true; }
      public void apply() { for (String k : rm) m.remove(k); m.putAll(pending); }
    }
  }

  static Models.Brief b(String pkg) { Models.Brief x = new Models.Brief(); x.pkg = pkg; x.name = "App " + pkg; x.icon = "http://i/" + pkg; x.rating = 4.5; return x; }

  public static void main(String[] a) throws Exception {
    Fake fake = new Fake(); Prefs.sp = fake;

    // --- избранное ---
    ok("fav: пусто", Favs.list().isEmpty() && !Favs.has("a.b"));
    ok("fav: добавили", Favs.toggle(b("a.b")) && Favs.has("a.b"));
    ok("fav: второе приложение сверху", Favs.toggle(b("c.d")) && Favs.list().get(0).pkg.equals("c.d"));
    ok("fav: убрали", !Favs.toggle(b("a.b")) && !Favs.has("a.b") && Favs.list().size() == 1);
    ok("fav: поля сохранены", Favs.list().get(0).name.equals("App c.d") && Favs.list().get(0).rating == 4.5);

    // --- недавние ---
    for (int i = 0; i < 15; i++) Recent.push(b("p.n" + i));
    ok("recent: максимум 12", Recent.list().size() == 12);
    ok("recent: последний первым", Recent.list().get(0).pkg.equals("p.n14"));
    Recent.push(b("p.n10"));
    ok("recent: без дублей, поднимается наверх", Recent.list().get(0).pkg.equals("p.n10") && Recent.list().size() == 12);
    Recent.clear();
    ok("recent: очистка", Recent.list().isEmpty());

    // --- резервная копия ---
    Prefs.setTheme(2); Prefs.setAccent(3); Prefs.setAmoled(true); Prefs.setWifiOnly(true); Prefs.setBgHours(6); Prefs.setImgCacheMb(100);
    Prefs.sp.edit().putString("device_id", "SECRET-ID").putString("sig", "SECRET-SIG").putString("ignored", "x.y:5").apply();
    Recent.push(b("r.s"));
    String exp = Backup.export();
    ok("export: есть настройки", exp.contains("\"theme\": 2") && exp.contains("\"amoled\": true") && exp.contains("\"img_mb\": 100"));
    ok("export: есть избранное и недавние", exp.contains("favs") && exp.contains("recent"));
    ok("export: БЕЗ deviceId и подписи", !exp.contains("SECRET-ID") && !exp.contains("SECRET-SIG") && !exp.contains("device_id") && !exp.contains("\"sig\""));

    Fake fresh = new Fake(); Prefs.sp = fresh;
    int n = Backup.restore(exp);
    ok("restore: восстановлено пунктов > 0 (" + n + ")", n >= 8);
    ok("restore: тема/акцент", Prefs.theme() == 2 && Prefs.accent() == 3 && Prefs.amoled() && Prefs.wifiOnly() && Prefs.bgHours() == 6 && Prefs.imgCacheMb() == 100);
    ok("restore: избранное и недавние", Favs.has("c.d") && Recent.list().get(0).pkg.equals("r.s"));
    ok("restore: пропущенные версии", "x.y:5".equals(fresh.getString("ignored", "")));
    ok("restore: чужие ключи не появились", !fresh.contains("device_id") && !fresh.contains("sig"));

    // --- некорректные копии не должны ничего менять ---
    Fake safe = new Fake(); Prefs.sp = safe; Prefs.setTheme(1); Prefs.setAccent(4);
    String[] bad = {
      "это просто текст",
      "{\"app\":\"other\",\"theme\":2}",
      "{\"app\":\"vitrina\",\"theme\":\"abc\"}",
      "{\"app\":\"vitrina\",\"accent\":3,\"favs\":\"не json\"}",
      "{\"app\":\"vitrina\",\"accent\":3,\"amoled\":\"yes\"}",
      "", null
    };
    int rejected = 0;
    for (String t : bad) { try { Backup.restore(t); } catch (Exception e) { rejected++; } }
    ok("restore: отклонено " + rejected + " из " + bad.length + " некорректных", rejected == bad.length);
    ok("restore: текущие настройки не тронуты после отказов", Prefs.theme() == 1 && Prefs.accent() == 4 && safe.m.size() == 2);
    StringBuilder big = new StringBuilder("{\"app\":\"vitrina\",\"hist\":\"[");
    for (int i = 0; i < 120000; i++) big.append("\"abcdef\","); big.append("\\\"z\\\"]\"}");
    try { Backup.restore(big.toString()); ok("restore: слишком большой текст отклонён", false); } catch (Exception e) { ok("restore: слишком большой текст отклонён", true); }

    System.out.println(fails == 0 ? "ALL PASSED" : "FAILURES: " + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
}
