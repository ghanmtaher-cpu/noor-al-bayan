# تطبيق أندرويد — نور البيان

غلاف بسيط (WebView) بيحمّل نسخة الموقع اللي في جذر المستودع من جوّه الـAPK، من غير أي طلب شبكة.

- `app/src/main/java/eg/nooralbayan/app/MainActivity.java` — الـActivity الوحيدة: بتحمّل `index.html` من أصل خاص (`appassets.androidplatform.net`) بيتجاوب من `assets/` جوّه الـAPK، وبتدعم Range للصوت، وزر الرجوع بيرجع خطوة جوّه الكتاب.
- `app/src/main/AndroidManifest.xml` — من غير إذن إنترنت خالص، اتجاه طولي، شاشة صاحية.
- `build.sh` — بيبني الـAPK من `index.html` + `assets/` اللي في الجذر بـ aapt2/javac/d8/apksigner (مفيش Gradle ولا Capacitor).
- `debug.keystore` — مفتاح توقيع ثابت (debug) عشان كل بناء يتثبت فوق اللي قبله من غير مسح التطبيق.

البناء التلقائي: `.github/workflows/android.yml` بيبني على كل push على `main`، بيرفع `app-debug.apk` كـartifact، وبيستبدل الأصل على release اسمه `latest` بعد ما يتأكد إن اللينك بيخدم نفس الملف المبني.

اللينك الثابت:
https://github.com/ghanmtaher-cpu/noor-al-bayan/releases/download/latest/app-debug.apk

بناء محلي:

```bash
export ANDROID_HOME=/path/to/android-sdk   # فيه build-tools و platforms
VERSION_CODE=1 VERSION_NAME=1.0.1 bash android/build.sh
```

## الأصوات في النسخة المضغوطة (ديسمبر ٢٦)

التطبيق بيستخدم ٤ باكّات صوت (`assets/audio/packs/gp1..gp4.mp3`) بيتقطّع منها ٣٥٨ مقطع، بالإضافة لـ٤٦٥ ملف mp3 منفصل لـ٢٤٢٧ مقطع. كلهم لازم يكونوا جوّه `assets/` وقت البناء، وإلا الخانة تبقى صامتة.
