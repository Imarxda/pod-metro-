package app.podo;
import android.app.*; import android.content.*; import android.hardware.*; import android.os.*;
import java.text.SimpleDateFormat; import java.util.*;

public class StepService extends Service implements SensorEventListener {
  static boolean running;
  SensorManager sm; PowerManager.WakeLock wl; long last; double gravity = 9.8; boolean high;
  static String key(Calendar c) { return "d_" + new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime()); }
  static double[] read(SharedPreferences p, String k) {
    String[] s = p.getString(k, "0,0,0,0").split(",");
    double[] v = new double[4];
    for (int i = 0; i < 4; i++) v[i] = Double.parseDouble(s[i]);
    return v;
  }
  public IBinder onBind(Intent i) { return null; }
  public int onStartCommand(Intent i, int f, int id) {
    if (running) return START_STICKY;
    NotificationManager nm = getSystemService(NotificationManager.class);
    nm.createNotificationChannel(new NotificationChannel("p", "Pasos", NotificationManager.IMPORTANCE_LOW));
    startForeground(1, new Notification.Builder(this, "p").setSmallIcon(android.R.drawable.ic_menu_directions)
      .setContentTitle("Contando pasos")
      .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)).build());
    sm = getSystemService(SensorManager.class);
    Sensor s = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR, true);
    if (s == null) s = sm.getDefaultSensor(Sensor.TYPE_STEP_DETECTOR);
    if (s == null) s = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    sm.registerListener(this, s, 20000);
    wl = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "podo:steps");
    wl.acquire();
    running = true;
    return START_STICKY;
  }
  public void onSensorChanged(SensorEvent e) {
    long t = e.timestamp / 1000000;
    if (e.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
      double m = Math.sqrt(e.values[0]*e.values[0] + e.values[1]*e.values[1] + e.values[2]*e.values[2]);
      gravity = .98 * gravity + .02 * m;
      if (m - gravity < .3) high = false;
      if (high || m - gravity < 1.3 || t - last < 300) return;
      high = true;
    }
    SharedPreferences p = getSharedPreferences("p", 0);
    String k = key(Calendar.getInstance());
    double[] v = read(p, k);
    double meters = Double.parseDouble(p.getString("height", "170")) * .415 / 100;
    double gap = (t - last) / 1000.0;
    v[0]++; v[1] += meters;
    v[2] += Double.parseDouble(p.getString("weight", "70")) * meters / 1000 * .75;
    v[3] += last > 0 && gap < 2 ? gap : .5;
    last = t;
    p.edit().putString(k, v[0] + "," + v[1] + "," + v[2] + "," + v[3]).apply();
  }
  public void onAccuracyChanged(Sensor s, int a) {}
  public void onDestroy() { if (sm != null) sm.unregisterListener(this); if (wl != null) wl.release(); running = false; }
}
