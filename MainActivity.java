package dev.glass.launcher;

import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;
import org.json.*;
import java.io.*;

public class MainActivity extends Activity {
    private WebView web;
    private ValueCallback<Uri[]> picker;
    private final android.util.LruCache<String, byte[]> icons = new android.util.LruCache<>(200);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.addJavascriptInterface(this, "Native");
        web.setWebViewClient(new WebViewClient() {
            @Override public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
                if (!"icon.local".equals(r.getUrl().getHost())) return null;
                String key = r.getUrl().getLastPathSegment();
                byte[] hit = icons.get(key);
                if (hit != null) return new WebResourceResponse("image/png", null, new ByteArrayInputStream(hit));
                try {
                    Drawable d = getPackageManager().getApplicationIcon(r.getUrl().getLastPathSegment());
                    Bitmap bm = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888);
                    d.setBounds(0, 0, 144, 144);
                    d.draw(new Canvas(bm));
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    bm.compress(Bitmap.CompressFormat.PNG, 100, out);
                    icons.put(key, out.toByteArray());
                    return new WebResourceResponse("image/png", null, new ByteArrayInputStream(out.toByteArray()));
                } catch (Exception e) { return null; }
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (picker != null) picker.onReceiveValue(null);
                picker = cb;
                startActivityForResult(p.createIntent(), 1);
                return true;
            }
        });
        registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
    }

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context c, Intent i) { web.evaluateJavascript("window.lockNow&&lockNow()", null); }
    };
    @Override protected void onDestroy() { unregisterReceiver(screenOff); super.onDestroy(); }

    @Override protected void onActivityResult(int q, int res, Intent data) {
        if (q == 1 && picker != null) {
            picker.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(res, data));
            picker = null;
        }
    }
    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); web.evaluateJavascript("home()", null); }
    @Override protected void onResume() { super.onResume(); web.evaluateJavascript("window.resume&&resume()", null); }
    @Override public void onBackPressed() { web.evaluateJavascript("home()", null); }

    @JavascriptInterface public String device() {
        android.app.ActivityManager.MemoryInfo m = new android.app.ActivityManager.MemoryInfo();
        ((android.app.ActivityManager) getSystemService(ACTIVITY_SERVICE)).getMemoryInfo(m);
        StatFs f = new StatFs(Environment.getDataDirectory().getPath());
        android.util.DisplayMetrics d = new android.util.DisplayMetrics();
        getWindowManager().getDefaultDisplay().getRealMetrics(d);
        int bat = ((BatteryManager) getSystemService(BATTERY_SERVICE)).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        String[][] rows = {
            {"Модель", Build.MODEL}, {"Производитель", Build.MANUFACTURER}, {"Процессор", Build.HARDWARE},
            {"Оперативная память", gb(m.totalMem)}, {"Память, свободно", gb(f.getAvailableBytes()) + " из " + gb(f.getTotalBytes())},
            {"Экран", d.widthPixels + " × " + d.heightPixels}, {"Батарея", bat + "%"} };
        JSONArray list = new JSONArray();
        for (String[] r : rows) list.put(new JSONArray().put(r[0]).put(r[1]));
        return list.toString();
    }
    private String gb(long b) { return String.format("%.1f ГБ", b / 1073741824.0); }

    @JavascriptInterface public String apps() {
        PackageManager pm = getPackageManager();
        JSONArray list = new JSONArray();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            if (r.activityInfo.packageName.equals(getPackageName())) continue;
            try {
                list.put(new JSONObject().put("p", r.activityInfo.packageName).put("n", r.loadLabel(pm).toString()));
            } catch (JSONException ignored) { }
        }
        return list.toString();
    }

    @JavascriptInterface public String colors() {
        JSONArray c = new JSONArray();
        if (Build.VERSION.SDK_INT >= 31) {
            int[] ids = { android.R.color.system_accent1_200, android.R.color.system_accent3_600,
                android.R.color.system_neutral1_900, android.R.color.system_accent1_50, android.R.color.system_accent1_900 };
            for (int id : ids) c.put(String.format("#%06X", 0xFFFFFF & getColor(id)));
        }
        return c.toString();
    }

    @JavascriptInterface public void open(String p, double x, double y, double w, double h) {
        Intent i = getPackageManager().getLaunchIntentForPackage(p);
        if (i == null) return;
        float k = getResources().getDisplayMetrics().density;
        runOnUiThread(() -> startActivity(i, android.app.ActivityOptions.makeClipRevealAnimation(
            web, (int)(x * k), (int)(y * k), (int)(w * k), (int)(h * k)).toBundle()));
    }
    @JavascriptInterface public void info(String p) {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + p)));
    }
    @JavascriptInterface public void remove(String p) {
        startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + p)));
    }
}
