package com.saras.robot;

import android.Manifest;
import android.app.SearchManager;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.AlarmClock;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.view.KeyEvent;

import com.getcapacitor.JSObject;
import com.getcapacitor.PermissionState;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.annotation.Permission;
import com.getcapacitor.annotation.PermissionCallback;

import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@CapacitorPlugin(
    name = "PhoneControl",
    permissions = {
        @Permission(strings = {Manifest.permission.READ_CONTACTS}, alias = "contacts"),
        @Permission(strings = {Manifest.permission.READ_MEDIA_AUDIO}, alias = "audio13"),
        @Permission(strings = {Manifest.permission.READ_EXTERNAL_STORAGE}, alias = "audioOld")
    }
)
public class PhoneControlPlugin extends Plugin {

    private static final Map<String, String> ALIASES = new HashMap<>();

    static {
        String[][] a = {
            {"يوتيوب", "youtube"}, {"واتساب", "whatsapp"}, {"واتس", "whatsapp"}, {"فيسبوك", "facebook"}, {"فيس", "facebook"},
            {"انستجرام", "instagram"}, {"انستا", "instagram"}, {"تيك توك", "tiktok"}, {"تليجرام", "telegram"},
            {"ماسنجر", "messenger"}, {"كروم", "chrome"}, {"جيميل", "gmail"}, {"خرائط", "maps"}, {"ماب", "maps"},
            {"كاميرا", "camera"}, {"اعدادات", "settings"}, {"ساعه", "clock"}, {"حاسبه", "calculator"},
            {"تقويم", "calendar"}, {"معرض", "gallery"}, {"صور", "photos"}, {"ملفات", "files"},
            {"سبوتيفاي", "spotify"}, {"نتفليكس", "netflix"}, {"اوبر", "uber"}, {"تويتر", "twitter"},
            {"سناب", "snapchat"}, {"ديسكورد", "discord"}, {"زوم", "zoom"}, {"بلاي ستور", "play store"},
            {"متجر", "play store"}, {"رسائل", "messages"}, {"هاتف", "phone"}, {"اتصال", "phone"},
            {"كلود", "claude"}, {"جيميني", "gemini"}, {"موسيقي", "music"}
        };
        for (String[] p : a) ALIASES.put(p[0], p[1]);
    }

    // ---------- أدوات مساعدة ----------
    private void done(PluginCall call, boolean ok, String msg) {
        JSObject o = new JSObject();
        o.put("ok", ok);
        if (ok) o.put("msg", msg);
        else o.put("error", msg);
        call.resolve(o);
    }

    private boolean tryStart(Intent i) {
        try {
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            getContext().startActivity(i);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private void start(PluginCall call, Intent i, String okMsg) {
        if (tryStart(i)) done(call, true, okMsg);
        else done(call, false, "معرفتش أفتحها");
    }

    private static String enc(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (Exception e) {
            return s;
        }
    }

    private static String norm(String s) {
        if (s == null) return "";
        String t = s.toLowerCase().trim()
            .replace('أ', 'ا').replace('إ', 'ا').replace('آ', 'ا').replace('ة', 'ه').replace('ى', 'ي');
        return t.replaceAll("[\\u064B-\\u0652\\u0640]", "");
    }

    private static String stripAl(String s) {
        return (s.startsWith("ال") && s.length() > 3) ? s.substring(2) : s;
    }

    private boolean needAsk(String alias) {
        PermissionState st = getPermissionState(alias);
        return st == PermissionState.PROMPT || st == PermissionState.PROMPT_WITH_RATIONALE;
    }

    private void openWeb(PluginCall call, String url, String okMsg) {
        start(call, new Intent(Intent.ACTION_VIEW, Uri.parse(url)), okMsg);
    }

    // ---------- فتح التطبيقات والروابط ----------
    private ResolveInfo findApp(String query) {
        PackageManager pm = getContext().getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(main, 0);
        String q = stripAl(norm(query));
        if (q.isEmpty()) return null;
        String alias = ALIASES.get(q);
        ResolveInfo best = null;
        int bestScore = 0;
        for (ResolveInfo ri : apps) {
            String label = norm(String.valueOf(ri.loadLabel(pm)));
            String pkg = ri.activityInfo.packageName.toLowerCase();
            int score = 0;
            if (label.equals(q) || (alias != null && label.equals(alias))) score = 100;
            else if (label.startsWith(q) || (alias != null && label.startsWith(alias))) score = 80;
            else if (label.contains(q) || (alias != null && (label.contains(alias) || pkg.contains(alias.replace(" ", "."))))) score = 60;
            else if (pkg.contains(q)) score = 40;
            if (score > bestScore) {
                best = ri;
                bestScore = score;
            }
        }
        return best;
    }

    @PluginMethod
    public void openApp(PluginCall call) {
        String name = call.getString("name", "");
        if (name == null || name.trim().isEmpty()) {
            done(call, false, "مفيش اسم تطبيق");
            return;
        }
        ResolveInfo ri = findApp(name);
        if (ri == null) {
            done(call, false, "مش لاقي تطبيق اسمه " + name);
            return;
        }
        PackageManager pm = getContext().getPackageManager();
        Intent i = pm.getLaunchIntentForPackage(ri.activityInfo.packageName);
        if (i == null) {
            done(call, false, "معرفتش أفتحه");
            return;
        }
        start(call, i, "فتحت " + String.valueOf(ri.loadLabel(pm)));
    }

    @PluginMethod
    public void openUrl(PluginCall call) {
        String u = call.getString("url", "");
        if (u == null || !u.matches("(?i)^(https?://|geo:|spotify:|market://|google\\.navigation:|mailto:).*")) {
            done(call, false, "رابط غير مدعوم");
            return;
        }
        openWeb(call, u, "فتحت الرابط");
    }

    @PluginMethod
    public void youtubeSearch(PluginCall call) {
        String q = call.getString("query", "");
        q = q == null ? "" : q.trim();
        if (q.isEmpty()) {
            done(call, false, "مفيش كلمة بحث");
            return;
        }
        Intent i = new Intent(Intent.ACTION_SEARCH);
        i.setPackage("com.google.android.youtube");
        i.putExtra("query", q);
        if (tryStart(i)) {
            done(call, true, "بدور في يوتيوب على " + q);
            return;
        }
        openWeb(call, "https://www.youtube.com/results?search_query=" + enc(q), "بدور في يوتيوب على " + q);
    }

    // ---------- تشغيل الموسيقى ----------
    private String audioAlias() {
        return Build.VERSION.SDK_INT >= 33 ? "audio13" : "audioOld";
    }

    @PluginMethod
    public void playMusic(PluginCall call) {
        String q = call.getString("query", "");
        if (q == null || q.trim().isEmpty()) {
            done(call, false, "مفيش اسم أغنية");
            return;
        }
        if (needAsk(audioAlias())) {
            requestPermissionForAlias(audioAlias(), call, "playMusicAfterPerm");
            return;
        }
        doPlayMusic(call);
    }

    @PermissionCallback
    private void playMusicAfterPerm(PluginCall call) {
        doPlayMusic(call);
    }

    private void doPlayMusic(PluginCall call) {
        String q = call.getString("query", "").trim();
        String pref = call.getString("app", "");
        boolean ret = Boolean.TRUE.equals(call.getBoolean("returnToSaras", true));

        if (getPermissionState(audioAlias()) == PermissionState.GRANTED && q.length() >= 3) {
            Uri u = findLocalTrack(q);
            if (u != null) {
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(u, "audio/*");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                if (tryStart(i)) {
                    if (ret) bringBack();
                    done(call, true, "شغلتها من الجهاز");
                    return;
                }
            }
        }

        List<String> pkgs = new ArrayList<>();
        if (pref != null && !pref.trim().isEmpty()) pkgs.add(pref.trim());
        pkgs.add("com.google.android.apps.youtube.music");
        pkgs.add("com.spotify.music");
        pkgs.add("com.anghami");
        pkgs.add(null);
        for (String p : pkgs) {
            Intent i = new Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH);
            i.putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*");
            i.putExtra(SearchManager.QUERY, q);
            if (p != null) i.setPackage(p);
            if (tryStart(i)) {
                if (ret) bringBack();
                done(call, true, "بشغّل " + q);
                return;
            }
        }

        Intent yt = new Intent(Intent.ACTION_SEARCH);
        yt.setPackage("com.google.android.youtube");
        yt.putExtra("query", q);
        boolean ok = tryStart(yt);
        if (!ok) ok = tryStart(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + enc(q))));
        JSObject o = new JSObject();
        o.put("ok", ok);
        if (ok) {
            o.put("msg", "فتحت نتايج البحث، دوس على أول فيديو");
            o.put("opened_search_only", true);
        } else {
            o.put("error", "مفيش تطبيق موسيقى ولا يوتيوب أشغّل بيه");
        }
        call.resolve(o);
    }

    private Uri findLocalTrack(String q) {
        try {
            String like = "%" + q.replace("%", "") + "%";
            String sel = MediaStore.Audio.Media.IS_MUSIC + "!=0 AND (" + MediaStore.Audio.Media.TITLE + " LIKE ? OR " + MediaStore.Audio.Media.ARTIST + " LIKE ?)";
            Cursor c = getContext().getContentResolver().query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                new String[]{MediaStore.Audio.Media._ID},
                sel, new String[]{like, like}, MediaStore.Audio.Media.TITLE);
            if (c != null) {
                try {
                    if (c.moveToFirst()) return ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0));
                } finally {
                    c.close();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    // رجوع ساراس للشاشة بعد ما الموسيقى تشتغل (الموسيقى بتكمل في الخلفية)
    private void bringBack() {
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                try {
                    Intent i = new Intent(getContext(), MainActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                    SarasAccessibilityService s = SarasAccessibilityService.get();
                    if (s != null) s.startActivity(i);
                    else getContext().startActivity(i);
                } catch (Exception ignored) {
                }
            }
        }, 2800);
    }

    // ---------- الميديا والصوت والفلاش ----------
    @PluginMethod
    public void media(PluginCall call) {
        String a = call.getString("action", "play_pause");
        int code = KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE;
        if ("next".equals(a)) code = KeyEvent.KEYCODE_MEDIA_NEXT;
        else if ("prev".equals(a)) code = KeyEvent.KEYCODE_MEDIA_PREVIOUS;
        else if ("stop".equals(a)) code = KeyEvent.KEYCODE_MEDIA_STOP;
        AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, code));
        am.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, code));
        done(call, true, "تمام");
    }

    @PluginMethod
    public void volume(PluginCall call) {
        String a = call.getString("action", "up");
        int amount = call.getInt("amount", 10);
        AudioManager am = (AudioManager) getContext().getSystemService(Context.AUDIO_SERVICE);
        if ("mute".equals(a)) {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_TOGGLE_MUTE, AudioManager.FLAG_SHOW_UI);
        } else {
            int dir = "down".equals(a) ? AudioManager.ADJUST_LOWER : AudioManager.ADJUST_RAISE;
            int n = Math.max(1, Math.min(8, amount / 10));
            for (int k = 0; k < n; k++) {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, dir, k == n - 1 ? AudioManager.FLAG_SHOW_UI : 0);
            }
        }
        done(call, true, "تمام");
    }

    @PluginMethod
    public void flashlight(PluginCall call) {
        boolean on = Boolean.TRUE.equals(call.getBoolean("on", true));
        try {
            CameraManager cm = (CameraManager) getContext().getSystemService(Context.CAMERA_SERVICE);
            for (String id : cm.getCameraIdList()) {
                Boolean has = cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                if (Boolean.TRUE.equals(has)) {
                    cm.setTorchMode(id, on);
                    done(call, true, on ? "نورت الفلاش" : "طفيت الفلاش");
                    return;
                }
            }
            done(call, false, "مفيش فلاش في الجهاز");
        } catch (Exception e) {
            done(call, false, "معرفتش أشغل الفلاش");
        }
    }

    // ---------- اتصال ورسائل ومنبه وخرائط وإعدادات ----------
    private String findContactNumber(String name) {
        if (getPermissionState("contacts") != PermissionState.GRANTED) return null;
        try {
            Cursor c = getContext().getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                new String[]{ContactsContract.CommonDataKinds.Phone.NUMBER},
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " LIKE ?",
                new String[]{"%" + name + "%"}, null);
            if (c != null) {
                try {
                    if (c.moveToFirst()) return c.getString(0);
                } finally {
                    c.close();
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    @PluginMethod
    public void dial(PluginCall call) {
        String number = call.getString("number", "");
        String contact = call.getString("contact", "");
        if ((number == null || number.isEmpty()) && contact != null && !contact.isEmpty()) {
            if (needAsk("contacts")) {
                requestPermissionForAlias("contacts", call, "dialAfterPerm");
                return;
            }
            number = findContactNumber(contact);
            if (number == null) {
                done(call, false, "مش لاقي " + contact + " في جهات الاتصال");
                return;
            }
        }
        if (number == null || number.isEmpty()) {
            done(call, false, "مفيش رقم");
            return;
        }
        start(call, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))), "فتحت الاتصال، دوس اتصال");
    }

    @PermissionCallback
    private void dialAfterPerm(PluginCall call) {
        dial(call);
    }

    @PluginMethod
    public void sms(PluginCall call) {
        String number = call.getString("number", "");
        String text = call.getString("text", "");
        Intent i = new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number == null ? "" : number)));
        i.putExtra("sms_body", text == null ? "" : text);
        start(call, i, "جهزت الرسالة، دوس إرسال");
    }

    @PluginMethod
    public void alarm(PluginCall call) {
        int h = call.getInt("hour", 7);
        int m = call.getInt("minute", 0);
        Intent i = new Intent(AlarmClock.ACTION_SET_ALARM);
        i.putExtra(AlarmClock.EXTRA_HOUR, h);
        i.putExtra(AlarmClock.EXTRA_MINUTES, m);
        i.putExtra(AlarmClock.EXTRA_MESSAGE, call.getString("label", "ساراس"));
        i.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        start(call, i, "ظبطت المنبه على " + h + ":" + (m < 10 ? "0" + m : String.valueOf(m)));
    }

    @PluginMethod
    public void timer(PluginCall call) {
        int sec = call.getInt("seconds", 60);
        Intent i = new Intent(AlarmClock.ACTION_SET_TIMER);
        i.putExtra(AlarmClock.EXTRA_LENGTH, sec);
        i.putExtra(AlarmClock.EXTRA_MESSAGE, call.getString("label", "ساراس"));
        i.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        start(call, i, "شغلت المؤقت " + sec + " ثانية");
    }

    @PluginMethod
    public void navigate(PluginCall call) {
        String q = call.getString("query", "");
        if (q == null || q.trim().isEmpty()) {
            done(call, false, "مفيش وجهة");
            return;
        }
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=" + enc(q)));
        i.setPackage("com.google.android.apps.maps");
        if (tryStart(i)) {
            done(call, true, "بوديك على " + q);
            return;
        }
        openWeb(call, "https://www.google.com/maps/search/?api=1&query=" + enc(q), "فتحت الخريطة على " + q);
    }

    @PluginMethod
    public void settings(PluginCall call) {
        String p = call.getString("panel", "");
        String action = Settings.ACTION_SETTINGS;
        if ("wifi".equals(p)) action = Settings.ACTION_WIFI_SETTINGS;
        else if ("bluetooth".equals(p)) action = Settings.ACTION_BLUETOOTH_SETTINGS;
        else if ("display".equals(p)) action = Settings.ACTION_DISPLAY_SETTINGS;
        else if ("sound".equals(p)) action = Settings.ACTION_SOUND_SETTINGS;
        else if ("battery".equals(p)) action = Settings.ACTION_BATTERY_SAVER_SETTINGS;
        else if ("airplane".equals(p)) action = Settings.ACTION_AIRPLANE_MODE_SETTINGS;
        else if ("location".equals(p)) action = Settings.ACTION_LOCATION_SOURCE_SETTINGS;
        else if ("apps".equals(p)) action = Settings.ACTION_APPLICATION_SETTINGS;
        else if ("storage".equals(p)) action = Settings.ACTION_INTERNAL_STORAGE_SETTINGS;
        start(call, new Intent(action), "فتحت الإعدادات");
    }

    // ---------- التحكم العام (إمكانية الوصول) ----------
    private SarasAccessibilityService svc(PluginCall call) {
        SarasAccessibilityService s = SarasAccessibilityService.get();
        if (s == null) {
            tryStart(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
            done(call, false, "محتاج تفعّل خدمة Saras من إعدادات إمكانية الوصول (فتحتلك الصفحة)");
        }
        return s;
    }

    @PluginMethod
    public void system(PluginCall call) {
        String a = call.getString("action", "");
        if ("home".equals(a)) {
            Intent i = new Intent(Intent.ACTION_MAIN);
            i.addCategory(Intent.CATEGORY_HOME);
            start(call, i, "رجعت للشاشة الرئيسية");
            return;
        }
        SarasAccessibilityService s = svc(call);
        if (s == null) return;
        boolean ok = s.global(a);
        done(call, ok, ok ? "تمام" : "الأمر ده مش مدعوم على نسخة أندرويد بتاعتك");
    }

    @PluginMethod
    public void clickText(PluginCall call) {
        SarasAccessibilityService s = svc(call);
        if (s == null) return;
        String t = call.getString("text", "");
        boolean ok = s.clickByText(t);
        done(call, ok, ok ? "ضغطت على " + t : "مش لاقي \"" + t + "\" على الشاشة");
    }

    @PluginMethod
    public void typeText(PluginCall call) {
        SarasAccessibilityService s = svc(call);
        if (s == null) return;
        boolean ok = s.typeText(call.getString("text", ""));
        done(call, ok, ok ? "كتبت" : "مفيش خانة كتابة على الشاشة");
    }

    @PluginMethod
    public void scroll(PluginCall call) {
        SarasAccessibilityService s = svc(call);
        if (s == null) return;
        boolean ok = s.scroll(!"up".equals(call.getString("direction", "down")));
        done(call, ok, ok ? "تمام" : "مفيش حاجة تتسكرول");
    }

    @PluginMethod
    public void readScreen(PluginCall call) {
        SarasAccessibilityService s = svc(call);
        if (s == null) return;
        JSObject o = new JSObject();
        o.put("ok", true);
        o.put("text", s.dump());
        call.resolve(o);
    }

    @PluginMethod
    public void accessibilitySettings(PluginCall call) {
        start(call, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS), "فتحت إعدادات إمكانية الوصول");
    }

    @PluginMethod
    public void status(PluginCall call) {
        JSObject o = new JSObject();
        o.put("ok", true);
        o.put("accessibility", SarasAccessibilityService.get() != null);
        call.resolve(o);
    }
}
