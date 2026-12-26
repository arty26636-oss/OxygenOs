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
                try {
                    Drawable d = getPackageManager().getApplicationIcon(r.getUrl().getLastPathSegment());
                    Bitmap bm = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888);
                    d.setBounds(0, 0, 144, 144);
                    d.draw(new Canvas(bm));
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    bm.compress(Bitmap.CompressFormat.PNG, 100, out);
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
    @Override protected void onResume() { super.onResume(); web.evaluateJavascript("window.refresh&&(theme(),refresh())", null); }
    @Override public void onBackPressed() { web.evaluateJavascript("home()", null); }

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

    @JavascriptInterface public void open(String p) {
        Intent i = getPackageManager().getLaunchIntentForPackage(p);
        if (i != null) startActivity(i);
    }
    @JavascriptInterface public void info(String p) {
        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + p)));
    }
    @JavascriptInterface public void remove(String p) {
        startActivity(new Intent(Intent.ACTION_DELETE, Uri.parse("package:" + p)));
    }
}
