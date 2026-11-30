# Match Hotspot (Android)

تطبيق أندرويد أصلي لدخول هوتسبوت MikroTik عبر **بوابة الشبكة (Gateway)**، مع محتوى صفحة الدخول من Match API، وخدمة اتصال SIP/WebRTC متاحة **بعد** نجاح جلسة الهوتسبوت.

## المتطلبات

- Android Studio Hedgehog+ أو سطر أوامر Gradle
- جهاز/محاكي **minSdk 24** (Android 7+)
- اتصال بشبكة الهوتسبوت (نفس LAN مع الراوتر)
- خادم Match على الشبكة لمحتوى الصفحة (إعلانات/باقات/…) وخدمة الاتصال

## البناء

```bash
# من جذر المستودع — ينسخ APK إلى downloads/match-call-test.apk
bash infra/scripts/build-android-call-test.sh
```

متطلبات السكربت: JDK 17 و Android SDK تحت `/opt/android-sdk` (platforms;android-34).

## ملفات على الراوتر (مطلوبة)

انظر [`docs/ANDROID_HOTSPOT_ROUTER.md`](../../docs/ANDROID_HOTSPOT_ROUTER.md):

- `api.json` — حالة الجلسة (`captive`)
- `match-config.json` — هوية Match + `apiBase`

ارفعهما إلى مجلد HTML للهوتسبوت بجانب `login.html`.

## الاستخدام

1. افتح التطبيق وهو متصل بشبكة الراوتر.
2. يُراقب الاتصال حيّاً؛ يُقرأ Gateway ثم `match-config.json` و`api.json`.
3. إن `captive: true` تُعرض شاشة الدخول؛ إن `false` تُعرض الرئيسية.
4. محتوى الصفحة من Match API عبر `apiBase` من `match-config.json` (أو اكتشاف LAN).
5. **خدمة الاتصال** من الرئيسية بعد نجاح الجلسة فقط.

## الهيكل

```
…/calltest/
  hotspot/     Gateway + جلسة MikroTik + CHAP + HotBlocker
  content/     عميل APIs العامة + اكتشاف apiBase
  ui/login/    شاشة دخول الهوتسبوت
  ui/status/   الرئيسية بعد الدخول
  ui/call/     تدفق الاتصال SIP (خلف بوابة الجلسة)
  sip/ webrtc/ discovery/  كما هي
```

## ملاحظات

- الإشارة الصوتية: `ws://HOST:8088/ws` (Asterisk) بعد تسجيل SIP
- الصوت: WebRTC (DTLS-SRTP)
- هذا تطبيق داخلي للتوزيع عبر لوحة الاتصال وليس للمتجر
