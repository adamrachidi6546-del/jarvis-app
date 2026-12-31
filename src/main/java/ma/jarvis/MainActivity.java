package ma.jarvis;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.os.Handler;
import android.os.Looper;
import android.widget.EditText;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import org.json.JSONArray;
import org.json.JSONObject;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.*;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {

    private TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private FaceView face;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable again = this::listen;
    private boolean visible, micOn = true, busy, typing;
    private long awakeUntil;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        face = new FaceView(this);
        setContentView(face);

        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS) return;
            tts.setLanguage(new Locale("ar"));
            tts.setPitch(0.75f);
            tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                @Override public void onStart(String id) { face.setTalking(true); }
                @Override public void onDone(String id) { finished(); }
                @Override public void onError(String id) { finished(); }
            });
        });

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }
    }

    private void finished() {
        face.setTalking(false);
        main.post(() -> { busy = false; later(); });
    }

    private void later() {
        main.removeCallbacks(again);
        if (visible && micOn && !busy && !typing) main.postDelayed(again, 700);
    }

    private void stopMic() {
        main.removeCallbacks(again);
        if (recognizer != null) { recognizer.destroy(); recognizer = null; }
    }

    @Override protected void onResume() { super.onResume(); visible = true; busy = false; later(); }
    @Override protected void onPause() { visible = false; stopMic(); super.onPause(); }

    private void listen() {
        if (!visible) return;
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            face.setStatus("خدمة التعرف على الصوت غير متوفرة");
            return;
        }
        tts.stop();
        face.setTalking(false);
        if (recognizer != null) recognizer.destroy();
        recognizer = SpeechRecognizer.createSpeechRecognizer(this);
        recognizer.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { face.setStatus("كنسمعك..."); }
            @Override public void onResults(Bundle b) {
                ArrayList<String> r = b.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                if (r != null && !r.isEmpty()) {
                    wake(r);
                }
                later();
            }
            @Override public void onError(int e) { later(); }
            @Override public void onBeginningOfSpeech() {}
            @Override public void onRmsChanged(float v) {}
            @Override public void onBufferReceived(byte[] b) {}
            @Override public void onEndOfSpeech() {}
            @Override public void onPartialResults(Bundle b) {}
            @Override public void onEvent(int t, Bundle b) {}
        });
        Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-MA");
        recognizer.startListening(i);
    }

    /* Answers only when called by name, or just after being called. */
    private void wake(ArrayList<String> heard) {
        String name = "(?i)(يا )?(د?جارفيس|جارفس|جرفيس|جارڤيس|شارفيس|jarvis)";
        java.util.regex.Pattern p = java.util.regex.Pattern.compile(name);
        for (String s : heard) {
            java.util.regex.Matcher m = p.matcher(s);
            if (m.find()) {
                face.setStatus(s);
                String rest = m.replaceAll(" ").trim();
                if (rest.isEmpty()) {
                    awakeUntil = System.currentTimeMillis() + 15000;
                    say("نعم، أنا معك");
                } else {
                    awakeUntil = 0;
                    handle(rest);
                }
                return;
            }
        }
        if (System.currentTimeMillis() < awakeUntil) {
            awakeUntil = 0;
            face.setStatus(heard.get(0));
            handle(heard.get(0));
        }
    }

    private void say(String text) {
        busy = true;
        stopMic();
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
    }

    private static String clean(String s) {
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[أإآ]", "ا").replace("ة", "ه")
                .replaceAll("[\\s\\-_.]", "");
    }

    private void handle(String heard) {
        String c = clean(heard);

        if (c.contains("شحالفالساعه") || c.contains("كمالساعه")) {
            say("الساعة الآن " + new SimpleDateFormat("HH:mm", Locale.US).format(new Date()));
            return;
        }

        String[] searchWords = {"قلب على", "قلب ليا على", "ابحث عن", "بحث على"};
        for (String w : searchWords) {
            int at = heard.indexOf(w);
            if (at >= 0) {
                String query = heard.substring(at + w.length()).trim();
                if (!query.isEmpty()) {
                    say("أبحث في يوتيوب");
                    startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(
                            "https://www.youtube.com/results?search_query=" + Uri.encode(query))));
                    return;
                }
            }
        }

        String[] verbs = {"حل ", "افتح ", "خدم ", "شغل "};
        for (String v : verbs) {
            String h = heard.replace("جارفيس", "").trim();
            if (h.startsWith(v)) {
                String name = h.substring(v.length()).replace("ليا", "").trim();
                if (!name.isEmpty()) {
                    openApp(name);
                    return;
                }
            }
        }

        ask(heard);
    }

    private void ask(String question) {
        String key = getSharedPreferences("face", MODE_PRIVATE).getString("key", "");
        if (key.isEmpty()) {
            say("زيد المفتاح ديال الذكاء الاصطناعي. طول الضغطة على الوجه");
            return;
        }
        busy = true;
        stopMic();
        face.setStatus("كنفكر...");
        new Thread(() -> {
            String answer;
            try {
                answer = gemini("gemini-3.8-flash", key, question);
            } catch (Exception first) {
                try {
                    answer = gemini("gemini-3.5-flash-lite", key, question);
                } catch (Exception e) {
                    answer = "وقع مشكل " + e.getMessage();
                }
            }
            String text = answer.replace("*", "").replace("#", "");
            main.post(() -> { face.setStatus(text); say(text); });
        }).start();
    }

    private String gemini(String model, String key, String question) throws Exception {
        JSONObject body = new JSONObject()
            .put("system_instruction", new JSONObject().put("parts", new JSONArray().put(new JSONObject()
                .put("text", "أنت جارفيس، مساعد صوتي. جاوب بالدارجة المغربية بحروف عربية، فجملة أو جوج، بلا رموز."))))
            .put("contents", new JSONArray().put(new JSONObject()
                .put("parts", new JSONArray().put(new JSONObject().put("text", question)))));
        HttpURLConnection h = (HttpURLConnection) new URL(
            "https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent").openConnection();
        h.setRequestMethod("POST");
        h.setConnectTimeout(15000);
        h.setReadTimeout(30000);
        h.setDoOutput(true);
        h.setRequestProperty("Content-Type", "application/json");
        h.setRequestProperty("x-goog-api-key", key);
        try (OutputStream o = h.getOutputStream()) { o.write(body.toString().getBytes("UTF-8")); }
        if (h.getResponseCode() != 200) throw new IOException("" + h.getResponseCode());
        StringBuilder b = new StringBuilder();
        try (BufferedReader r = new BufferedReader(new InputStreamReader(h.getInputStream(), "UTF-8"))) {
            String line;
            while ((line = r.readLine()) != null) b.append(line);
        }
        return new JSONObject(b.toString()).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text");
    }

    private void menu() {
        stopMic();
        busy = true;
        String[] items = {"اختار تصويرة الوجه", "حدد الفم", "دخل مفتاح Gemini", micOn ? "طفي الميكرو" : "شعل الميكرو"};
        AlertDialog d = new AlertDialog.Builder(this).setItems(items, (dialog, which) -> {
            if (which == 0) {
                startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), 2);
            } else if (which == 1) {
                face.settingMouth = true;
                face.setStatus("برك دابا وسط الفم");
            } else if (which == 2) {
                askKey();
            } else {
                micOn = !micOn;
            }
        }).create();
        d.setOnDismissListener(x -> { busy = false; later(); });
        d.show();
    }

    private void askKey() {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        typing = true;
        stopMic();
        new AlertDialog.Builder(this).setTitle("لصق المفتاح").setView(input)
            .setPositiveButton("حفظ", (d, w) -> getSharedPreferences("face", MODE_PRIVATE)
                .edit().putString("key", input.getText().toString().trim()).apply())
            .setOnDismissListener(d -> { typing = false; later(); })
            .show();
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != 2 || result != RESULT_OK || data == null) return;
        try (InputStream in = getContentResolver().openInputStream(data.getData());
             OutputStream out = openFileOutput("face", MODE_PRIVATE)) {
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        } catch (Exception e) {
            face.setStatus("ما قدرتش نحل التصويرة");
            return;
        }
        face.load();
    }

    private void openApp(String spoken) {
        String[][] aliases = {
            {"يوتيوب", "youtube"}, {"واتساب", "whatsapp"}, {"واتس", "whatsapp"},
            {"فريفاير", "freefire"}, {"فيسبوك", "facebook"}, {"انستغرام", "instagram"},
            {"انستقرام", "instagram"}, {"تيكتوك", "tiktok"}, {"كروم", "chrome"},
            {"الكاميرا", "camera"}, {"كاميرا", "camera"},
            {"الاعدادات", "settings"}, {"اعدادات", "settings"}
        };
        String wanted = clean(spoken);
        String latin = wanted;
        for (String[] a : aliases) {
            if (wanted.contains(clean(a[0]))) { latin = a[1]; break; }
        }

        PackageManager pm = getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo info : pm.queryIntentActivities(main, 0)) {
            String label = clean(info.loadLabel(pm).toString());
            String pkg = info.activityInfo.packageName.toLowerCase(Locale.ROOT);
            if (label.contains(wanted) || label.contains(latin) || pkg.contains(latin)) {
                Intent open = pm.getLaunchIntentForPackage(info.activityInfo.packageName);
                if (open != null) {
                    say("حاضر");
                    startActivity(open);
                    return;
                }
            }
        }
        say("لم أجد هذا التطبيق");
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }

    /* Short tap: listen now. Long press: menu. */
    private class FaceView extends View {
        private Bitmap image;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final SharedPreferences prefs;
        private float mouthX, mouthY;
        private volatile boolean talking;
        private boolean settingMouth;
        private long downAt;
        private String status = "قول: جارفيس. طول الضغطة للإعدادات";
        private final RectF box = new RectF();

        FaceView(Context context) {
            super(context);
            prefs = context.getSharedPreferences("face", MODE_PRIVATE);
            mouthX = prefs.getFloat("x", 0.5f);
            mouthY = prefs.getFloat("y", 0.68f);
            load();
        }

        void load() {
            File own = getFileStreamPath("face");
            try (InputStream in = own.exists() ? new FileInputStream(own) : getAssets().open("face.jpg")) {
                BitmapFactory.Options o = new BitmapFactory.Options();
                o.inSampleSize = own.length() > 3000000 ? 2 : 1;
                image = BitmapFactory.decodeStream(in, null, o);
            } catch (Exception e) {
                status = "التصويرة ما تلقاتش";
            }
            invalidate();
        }

        void setTalking(boolean t) { talking = t; postInvalidate(); }
        void setStatus(String s) { status = s; postInvalidate(); }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.BLACK);
            if (image != null) {
                float scale = Math.min((float) getWidth() / image.getWidth(),
                                       (float) getHeight() / image.getHeight());
                float w = image.getWidth() * scale, h = image.getHeight() * scale;
                float left = (getWidth() - w) / 2, top = (getHeight() - h) / 2;
                box.set(left, top, left + w, top + h);
                canvas.drawBitmap(image, null, box, paint);

                if (talking) {
                    float open = (float) Math.abs(Math.sin(System.currentTimeMillis() / 90.0)) * w * 0.028f;
                    int iw = image.getWidth(), ih = image.getHeight();
                    int mx = (int) (mouthX * iw), my = (int) (mouthY * ih);
                    Rect jaw = new Rect(mx - (int) (iw * 0.11f), my,
                                        mx + (int) (iw * 0.11f), my + (int) (ih * 0.07f));
                    RectF moved = new RectF(left + jaw.left * scale, top + jaw.top * scale + open,
                                            left + jaw.right * scale, top + jaw.bottom * scale + open);
                    canvas.drawBitmap(image, jaw, moved, paint);
                    float cx = left + mx * scale, cy = top + my * scale;
                    paint.setColor(Color.rgb(20, 8, 8));
                    canvas.drawOval(cx - w * 0.08f, cy - open * 0.15f, cx + w * 0.08f, cy + open, paint);
                    paint.setColor(Color.WHITE);
                    postInvalidateDelayed(30);
                }
            }
            paint.setColor(Color.CYAN);
            paint.setTextSize(42);
            paint.setTextAlign(Paint.Align.CENTER);
            canvas.drawText(status, getWidth() / 2f, getHeight() - 80, paint);
            paint.setColor(Color.WHITE);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                downAt = e.getEventTime();
            } else if (e.getAction() == MotionEvent.ACTION_UP) {
                if (settingMouth && box.contains(e.getX(), e.getY())) {
                    mouthX = (e.getX() - box.left) / box.width();
                    mouthY = (e.getY() - box.top) / box.height();
                    prefs.edit().putFloat("x", mouthX).putFloat("y", mouthY).apply();
                    settingMouth = false;
                    setStatus("تحدد الفم");
                    say("تم");
                } else if (e.getEventTime() - downAt > 700) {
                    menu();
                } else {
                    busy = false;
                    tts.stop();
                    setTalking(false);
                    awakeUntil = System.currentTimeMillis() + 15000;
                    listen();
                }
            }
            return true;
        }
    }
}
