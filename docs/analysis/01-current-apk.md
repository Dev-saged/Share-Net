# تحليل الـAPK الحالي — كرت نت 0.6.9-ct41

**الملف:** `كرت_نت_0.6.9-ct41.apk` (716KB) — `com.kh.wasl.relay` — الاسم «كرت نت» (Wasl Relay).
minSdk 24 · target 36 · نسخة 0.6.9-ct41 (كود 9163) · تجريبي.

## الفكرة
جهاز «مرسل» عنده واي فاي يشارك إنترنته لجهاز ثانٍ عبر **Wi‑Fi Direct** (شبكة `DIRECT-wl`)
— بدون هوت سبوت نظام وبدون استهلاك بيانات الموبايل (يشارك اتصال الواي فاي نفسه).

## المعمارية الحالية
- **الواجهة:** WebView تعرض `assets/index.html` (ملف واحد 128KB، HTML/CSS/JS عربي RTL).
  كل الشاشات فيه: مرسل / مستقبل / إعدادات / سجلات. الجسر `MainActivity$Bridge` بين JS والـnative.
- **الخدمات الأصلية (Kotlin/Java):**
  - `RelayService` — يدير Wi‑Fi Direct (مالك المجموعة) + يشغّل:
    - `HttpProxy` على المنفذ **8080** (للأجهزة بلا تطبيق — آيفون/كمبيوتر).
    - `SocksProxy` على المنفذ **1080** (لجهاز المستقبل الأندرويد عبر VPN).
  - `TProxyService` = مكتبة `hev-socks5-tunnel` (MIT، arm64 + armv7) — نفق VPN على المستقبل
    يوجّه كل تطبيقاته عبر SOCKS 1080 → كل التطبيقات تمر (رسائل/تصفح).
  - `BubbleService` — فقاعة عائمة (SYSTEM_ALERT_WINDOW).
  - `WifiOpen`, `Nets`, `Ctl`/`ReceiverCtl` — ضبط الواي فاي وقائمة الأجهزة والتحكم.
  - `Guard`, `Keep`/`KeepActivity`, `Edge`, `NotifWatch` — إبقاء الخدمة حية + مراقبة.
- **`recv.apk`** (400KB مدمج داخل assets) — نسخة «مستقبل» مخفّفة (`0.6.9-ct41-r`) تُرسَل مباشرة
  لجهاز أندرويد بلا إنترنت عبر `GET /wasl.apk` (زر «إرسال التطبيق لجهاز بلا إنترنت»).

## مسارات المشاركة (3 حالات)
1. **مستقبل أندرويد + التطبيق** → VPN عبر SOCKS 1080 → كل التطبيقات تعمل.
2. **أندرويد بلا تطبيق** → بروكسي HTTP يدوي على المنفذ 8080.
3. **آيفون/آيباد/كمبيوتر** → يتصل بشبكة `DIRECT-wl` ثم **بروكسي HTTP يدوي `192.168.49.1:8080`**.
   ← دعم الآيفون موجود جزئياً الآن، لكنه **يدوي** وبدون QR وبدون PAC.

## نظام الترخيص/الدخول (مبني بالكامل)
- `SplashActivity` → فحص **Trial + License** عبر خادم **Supabase**:
  - `…supabase.co/functions/v1/trial` و `…/functions/v1/lic`.
  - توقيع **ECDSA (SHA256withECDSA)**: الخادم يوقّع الرد، التطبيق يتحقق بمفتاح عام (`AuthCore$Signer`).
  - مربوط بالجهاز: `deviceUniqueId` + حد أجهزة (`device-limit`) + قائمة `devices`.
  - الفشل/الانتهاء → `BlockedActivity`. `LoginActivity` للدخول. `SecretStore` لتخزين الحساس.
- **خلاصة مهمة:** بما إن التحقق موقّع من الخادم، «اليوزر الدائم» الصحيح = سجل على الخادم
  (حساب باشتراك بلا انتهاء / حد أجهزة عالٍ)، **لا** بتعديل الـAPK (يكسر التوقيع ويضعف الأمان).

## الأذونات
POST_NOTIFICATIONS, INTERNET, FOREGROUND_SERVICE(_CONNECTED_DEVICE/_SPECIAL_USE), WAKE_LOCK,
ACCESS_FINE_LOCATION, NEARBY_WIFI_DEVICES, CHANGE/ACCESS_WIFI_STATE, ACCESS_NETWORK_STATE,
SYSTEM_ALERT_WINDOW, REQUEST_IGNORE_BATTERY_OPTIMIZATIONS.

## الأيقونة
adaptive icon (خلفية + `ic_launcher_fg.xml` vector) + أيقونة إشعار `ic_stat.xml`. مطلوب
إعادة تصميم احترافية (مهارة logo-design) + حالات 16px/أحادية/معكوسة RTL.

## نقاط ضعف/فرص (مقابل المشاريع المشابهة)
- لا QR للانضمام، لا PAC (الإعداد اليدوي صعب على مستخدم الآيفون).
- واجهة WebView (ليست native Material 3).
- لا «غرفة انتظار»/صلاحيات ضيوف زمنية، لا «طبيب شبكة»، لا رسوم استهلاك.
- ABI واحد غالباً، بلا SHA256SUMS ظاهر. التميّز الحالي: منظومة اشتراك Supabase (تجارية).
