# ملفات الراوتر لتطبيق Match Hotspot

ضع الملفين التاليين في **مجلد HTML الخاص بهوتسبوت MikroTik** (نفس مكان `login.html`):

## 1) `api.json` — حالة الجلسة (إجباري عملياً)

موجود في المستودع: [`hotspotyy/api.json`](../hotspotyy/api.json)

MikroTik يستبدل القوالب تلقائياً. التطبيق يقرأ:

- `"captive": true` → يحتاج تسجيل دخول (عرض شاشة الدخول)
- `"captive": false` → مسجّل دخول (عرض الرئيسية)
- `username` / `ip` / `mac` / `uptime` / `session-time-left` / `bytes-out-nice` / `remain-bytes-total` → جدول الحالة

ارفع النسخة المحدّثة من `api.json` و`status.html` بعد كل تغيير.

المسار على الراوتر: `http://<gateway>/api.json`

## 2) `match-config.json` — هوية شبكة Match + عنوان الـ API (موصى به)

موجود في المستودع: [`hotspotyy/match-config.json`](../hotspotyy/match-config.json)

عدّل `apiBase` و`hotspotHost` (دومين الهوتسبوت، وليس IP الـ Gateway):

```json
{
  "service": "match",
  "v": 1,
  "name": "Match",
  "apiBase": "http://172.18.1.2:3001",
  "adminBase": "http://172.18.1.2:4010",
  "hotspotHost": "hotspot.local",
  "l2tpHost": "l2tp.local",
  "l2tpPort": 1701
}
```

`hotspotHost` هو الاسم الذي يعرّفه DNS الراوتر إلى صفحة الهوتسبوت (IP → DNS Static: `hotspot.local` → IP الراوتر).
التطبيق يطلب `http://hotspot.local/match-config.json` و`/api.json` عبر الواي فاي **دون استخدام IP الـ Gateway**.

في MikroTik: IP → DNS → Static أضف `hotspot.local` = IP الراوتر، وWalled Garden يسمح بهذا الاسم قبل الدخول.

المسار: `http://<gateway>/match-config.json`  
(بديل مدعوم: `http://<gateway>/.well-known/match.json`)

بدون هذا الملف قد يعتبر التطبيق الشبكة «غير Match» إن فشل أيضاً جلب `api.json`.

## رفع سريع على MikroTik

1. Files → مجلد hotspot html النشط.
2. ارفع `api.json` و`match-config.json` بجانب `login.html`.
3. من هاتف على نفس الشبكة افتح في المتصفح:
   - `http://<IP-الراوتر>/api.json`
   - `http://<IP-الراوتر>/match-config.json`
4. تأكد أن JSON يظهر بشكل صحيح قبل اختبار التطبيق.

## 3) فحص إنترنت أندرويد (مهم لعلامة التعجب)

أندرويد يختبر الشبكة عبر عناوين مثل `connectivitycheck.gstatic.com/generate_204`.
إن حجبها الهوتسبوت يبقى إشعار «يلزم تسجيل الدخول» وعلامة التعجب حتى بعد دخول التطبيق.

في MikroTik IP → Hotspot → Walled Garden أضف:

- `connectivitycheck.gstatic.com`
- `www.google.com`
- `connectivitycheck.android.com`
- `clients3.google.com`

التطبيق بعد الدخول يخبر النظام أن الشبكة صالحة ويستقبل إشعار بوابة أندرويد (`CAPTIVE_PORTAL`).

## 4) اتصال آمن L2TP (اختياري — دومين مستقل)

خيار «اتصال آمن» في التطبيق يتصل بخادم L2TP على **دومين غير hotspotHost**، بنفس يوزر/باسورد الكرت أو المشترك (PPP + RADIUS).

على MikroTik:

```
/ip dns static add name=l2tp.local address=<IP-خادم-L2TP>
/interface l2tp-server server set enabled=yes use-ipsec=no
/ppp aaa set use-radius=yes
/ip hotspot walled-garden ip add action=accept dst-host=l2tp.local protocol=udp dst-port=1701
```

إن ظهرت رسالة «لم يكتمل تفاوض PPP/IP» فالنفق التحكم وصل؛ السبب ليس غياب IPsec.  
مفتاح IPsec الداخلي في التطبيق هو `zerolink` ولا يُعرض في الواجهة. إن فعّلت IPsec على الراوتر استخدم نفس السر.  
الحسابات نفسها تعمل للهوتسبوت وPPP عبر RADIUS.

## ماذا يفعل التطبيق بعدها

1. يقرأ Gateway الشبكة النشطة.
2. يجلب `match-config.json` لمعرفة أنها شبكة Match و`apiBase`.
3. يجلب `api.json` لمعرفة الدخول من عدمه.
4. يراقب تغيّر الشبكة ويعيد الفحص تلقائياً.
