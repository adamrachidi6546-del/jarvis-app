package ma.jarvis;

import android.Manifest;
import android.app.Activity;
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
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {

    private TextToSpeech tts;
    private SpeechRecognizer recognizer;
    private FaceView face;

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
                @Override public void onDone(String id) { face.setTalking(false); }
                @Override public void onError(String id) { face.setTalking(false); }
            });
        });

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
        }
    }

    private void listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            say("خدمة التعرف على الصوت غير متوفرة");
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
                    face.setStatus(r.get(0));
                    handle(r.get(0));
                }
            }
            @Override public void onError(int e) { face.setStatus("ما سمعتكش (" + e + ")، برك وعاود"); }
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

    private void say(String text) {
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "jarvis");
    }

    private static String clean(String s) {
        return s.toLowerCase(Locale.ROOT)
                .replaceAll("[أإآ]", "ا").replace("ة", "ه")
                .replaceAll("[\\s\\-_.]", "");
    }

    private void handle(String heard) {
        String c = clean(heard);

        if (c.contains("الساعه")) {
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
            int at = heard.indexOf(v);
            if (at >= 0) {
                String name = heard.substring(at + v.length()).replace("ليا", "").trim();
                if (!name.isEmpty()) {
                    openApp(name);
                    return;
                }
            }
        }

        if (c.contains("السلام") || c.contains("سلام")) say("وعليكم السلام، أنا في خدمتك");
        else say("لم أفهم الأمر بعد");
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

    /* Short tap: listen. Long press: mark where the mouth is. */
    private class FaceView extends View {
        private Bitmap image;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final SharedPreferences prefs;
        private float mouthX, mouthY;
        private volatile boolean talking;
        private boolean settingMouth;
        private long downAt;
        private String status = "برك على الوجه وهدر. طول الضغطة باش تحدد الفم";
        private final RectF box = new RectF();

        FaceView(Context context) {
            super(context);
            prefs = context.getSharedPreferences("face", MODE_PRIVATE);
            mouthX = prefs.getFloat("x", 0.5f);
            mouthY = prefs.getFloat("y", 0.68f);
            try (InputStream in = context.getAssets().open("face.jpg")) {
                image = BitmapFactory.decodeStream(in);
            } catch (Exception e) {
                status = "التصويرة ما تلقاتش";
            }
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
                    settingMouth = true;
                    setStatus("برك دابا وسط الفم");
                } else {
                    listen();
                }
            }
            return true;
        }
    }
}
