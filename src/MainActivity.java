package app.podo;
import android.app.*; import android.content.*; import android.graphics.*; import android.graphics.drawable.*;
import android.net.Uri; import android.os.*; import android.view.*; import android.widget.*;
import java.io.*; import java.util.*; import org.json.JSONObject;

public class MainActivity extends Activity {
  static final int[] COLORS = {0xFFB388FF, 0xFF39FF14, 0xFFFFFFFF};
  static final String[] PERIODS = {"Día", "Semana", "Mes", "Año"};
  SharedPreferences p; int period, accent; LinearLayout root, stats; Button start; Ring ring;
  Handler h = new Handler(Looper.getMainLooper());
  Runnable tick = new Runnable() { public void run() { refresh(); h.postDelayed(this, 1000); } };

  protected void onCreate(Bundle b) {
    super.onCreate(b);
    p = getSharedPreferences("p", 0);
    build();
    requestPermissions(new String[]{"android.permission.ACTIVITY_RECOGNITION", "android.permission.POST_NOTIFICATIONS"}, 0);
    if (!p.contains("height")) profile();
  }
  protected void onResume() { super.onResume(); h.post(tick); }
  protected void onPause() { super.onPause(); h.removeCallbacks(tick); }
  int dp(int n) { return (int)(n * getResources().getDisplayMetrics().density); }
  int num(String k, int d) { return Integer.parseInt(p.getString(k, "" + d)); }
  void set(String k, String v) { p.edit().putString(k, v).apply(); }
  GradientDrawable box() { GradientDrawable g = new GradientDrawable(); g.setColor(0xCC141414); g.setCornerRadius(dp(26)); return g; }
  LinearLayout row() { LinearLayout l = new LinearLayout(this); root.addView(l, -1, -2); return l; }
  TextView text(String s, int size, int color) {
    TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setGravity(Gravity.CENTER);
    return t;
  }
  Button button(LinearLayout l, String s, View.OnClickListener c) {
    Button x = new Button(this); x.setText(s); x.setAllCaps(false); x.setTextColor(accent); x.setBackground(box()); x.setOnClickListener(c);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(50), 1); lp.setMargins(dp(3), dp(4), dp(3), dp(4));
    l.addView(x, lp);
    return x;
  }
  void build() {
    accent = COLORS[num("color", 0)];
    ScrollView sc = new ScrollView(this);
    root = new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(14), dp(20), dp(14), dp(20));
    sc.addView(root);
    FrameLayout f = new FrameLayout(this); f.setBackgroundColor(Color.BLACK);
    if (p.contains("bg")) try {
      ImageView im = new ImageView(this); im.setScaleType(ImageView.ScaleType.CENTER_CROP);
      im.setImageBitmap(ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(), Uri.parse(p.getString("bg", ""))), (d, i, s) -> d.setTargetSampleSize(Math.max(1, i.getSize().getWidth() / 1080))));
      im.setColorFilter(0x88000000, PorterDuff.Mode.SRC_ATOP);
      f.addView(im, -1, -1);
    } catch (Exception e) {}
    f.addView(sc); setContentView(f);
    LinearLayout tabs = row();
    for (int i = 0; i < 4; i++) { int n = i; Button x = button(tabs, PERIODS[i], v -> { period = n; build(); }); if (i == period) { x.setTextColor(Color.BLACK); x.getBackground().setTint(accent); } }
    ring = new Ring(this);
    root.addView(ring, -1, dp(num("design", 0) == 0 ? 260 : num("design", 0) == 1 ? 130 : 230));
    stats = new LinearLayout(this); stats.setOrientation(1); root.addView(stats);
    start = button(row(), "", v -> {
      Intent s = new Intent(this, StepService.class);
      if (StepService.running) { stopService(s); StepService.running = false; }
      else if (checkSelfPermission("android.permission.ACTIVITY_RECOGNITION") == 0) startForegroundService(s);
      else Toast.makeText(this, "Permití Actividad física en Ajustes", 1).show();
      h.postDelayed(this::refresh, 300);
    });
    LinearLayout a = row();
    button(a, "Color", v -> { set("color", "" + (num("color", 0) + 1) % 3); build(); });
    button(a, "Diseño", v -> { set("design", "" + (num("design", 0) + 1) % 3); build(); });
    button(a, "Fondo", v -> pick(Intent.ACTION_OPEN_DOCUMENT, "image/*", 1));
    button(a, "Sin fondo", v -> { p.edit().remove("bg").apply(); build(); });
    LinearLayout c = row();
    button(c, "Mis datos", v -> profile());
    button(c, "Exportar", v -> pick(Intent.ACTION_CREATE_DOCUMENT, "application/json", 2));
    button(c, "Importar", v -> pick(Intent.ACTION_OPEN_DOCUMENT, "*/*", 3));
    refresh();
  }
  void refresh() {
    Calendar c = Calendar.getInstance();
    int days = period == 0 ? 1 : period == 1 ? (c.get(Calendar.DAY_OF_WEEK) + 5) % 7 + 1 : period == 2 ? c.get(Calendar.DAY_OF_MONTH) : c.get(Calendar.DAY_OF_YEAR);
    double[] t = new double[4];
    for (int i = 0; i < days; i++) { double[] v = StepService.read(p, StepService.key(c)); for (int j = 0; j < 4; j++) t[j] += v[j]; c.add(Calendar.DATE, -1); }
    ring.steps = (int)t[0]; ring.goal = num("goal", 8000) * days; ring.invalidate();
    long s = (long)t[3];
    String[] items = {
      String.format("%.2f km", t[1] / 1000), "Distancia",
      String.format("%.0f m", t[1]), "Metros",
      String.format("%.1f km/h", s > 0 ? t[1] / t[3] * 3.6 : 0), "Velocidad media",
      String.format("%.0f kcal", t[2]), "Calorías",
      String.format("%d h %02d min", s / 3600, s / 60 % 60), "Tiempo caminado",
      String.format("%.0f %%", t[0] * 100 / ring.goal), "De la meta"};
    stats.removeAllViews();
    int cols = num("design", 0) == 2 ? 1 : 2;
    for (int i = 0; i < 6; i += cols) {
      LinearLayout r = new LinearLayout(this); stats.addView(r);
      for (int j = i; j < i + cols; j++) {
        TextView x = text(items[j*2] + "\n" + items[j*2+1], cols == 1 ? 16 : 19, Color.WHITE);
        x.setPadding(0, dp(cols == 1 ? 3 : 14), 0, dp(cols == 1 ? 3 : 14));
        if (cols == 2) x.setBackground(box());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1); lp.setMargins(dp(3), dp(3), dp(3), dp(3)); r.addView(x, lp);
      }
    }
    start.setText(StepService.running ? "■ Detener" : "▶ Empezar");
  }
  void profile() {
    LinearLayout l = new LinearLayout(this); l.setOrientation(1);
    String[] k = {"height", "weight", "age", "goal"}, n = {"Altura (cm)", "Peso (kg)", "Edad", "Meta diaria (pasos)"}, d = {"170", "70", "30", "8000"};
    EditText[] e = new EditText[4];
    for (int i = 0; i < 4; i++) { l.addView(text(n[i], 14, Color.LTGRAY)); e[i] = new EditText(this); e[i].setInputType(2); e[i].setText(p.getString(k[i], d[i])); l.addView(e[i]); }
    new AlertDialog.Builder(this).setTitle("Mis datos").setView(l).setPositiveButton("Guardar", (a, b) -> {
      for (int i = 0; i < 4; i++) { String v = e[i].getText().toString(); if (v.matches("[1-9][0-9]{0,5}")) set(k[i], v); }
      refresh();
    }).show();
  }
  void pick(String action, String type, int code) {
    Intent i = new Intent(action).setType(type).addCategory(Intent.CATEGORY_OPENABLE);
    if (code == 2) i.putExtra(Intent.EXTRA_TITLE, "podometro-copia.json");
    startActivityForResult(i, code);
  }
  protected void onActivityResult(int code, int res, Intent data) {
    if (res != RESULT_OK || data == null) return;
    Uri u = data.getData();
    try {
      if (code == 1) { getContentResolver().takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION); set("bg", u.toString()); }
      if (code == 2) try (OutputStream o = getContentResolver().openOutputStream(u, "wt")) {
        JSONObject j = new JSONObject(p.getAll()); j.remove("bg"); o.write(j.toString().getBytes("UTF-8"));
      }
      if (code == 3) try (InputStream in = getContentResolver().openInputStream(u)) {
        JSONObject j = new JSONObject(new Scanner(in, "UTF-8").useDelimiter("\\A").next());
        SharedPreferences.Editor ed = p.edit();
        for (Iterator<String> it = j.keys(); it.hasNext();) { String k = it.next(); ed.putString(k, j.getString(k)); }
        ed.apply();
      }
      build();
      Toast.makeText(this, "Listo", 0).show();
    } catch (Exception e) { Toast.makeText(this, "No se pudo completar", 1).show(); }
  }
  class Ring extends View {
    int steps, goal = 1; Paint q = new Paint(1);
    Ring(Context c) { super(c); }
    protected void onDraw(Canvas c) {
      float x = getWidth() / 2f, y = getHeight() / 2f, r = Math.min(x, y) - dp(12);
      if (num("design", 0) == 0) {
        q.setStyle(Paint.Style.STROKE); q.setStrokeWidth(dp(14)); q.setStrokeCap(Paint.Cap.ROUND);
        q.setColor(0xFF262626); c.drawCircle(x, y, r, q);
        q.setColor(accent); c.drawArc(x - r, y - r, x + r, y + r, -90, Math.min(360, 360f * steps / goal), false, q);
      }
      q.setStyle(Paint.Style.FILL); q.setTextAlign(Paint.Align.CENTER); q.setColor(accent);
      q.setTextSize(dp(num("design", 0) == 2 ? 88 : 54)); c.drawText("" + steps, x, y + dp(12), q);
      q.setTextSize(dp(16)); c.drawText("pasos", x, y + dp(42), q);
    }
  }
}
