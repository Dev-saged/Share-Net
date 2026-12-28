# Project rules — Share-Net (كرت نت) — read first, every session

Owner: Sajed (Dev-saged). Reply in Arabic. Identifiers, syntax and commits in English.
Output: no greetings or filler. Max 3 bullets of explanation. One-line summary before code.

## ما هو المشروع
النسخة الجديدة الأقوى من تطبيق «كرت نت» لمشاركة إنترنت جهاز «مرسل» (عنده واي فاي/بيانات)
لأجهزة قريبة (أندرويد + **آيفون/آيباد + ويندوز/ماك**) **بدون روت وبدون هوت سبوت نظام**، عبر
**Wi‑Fi Direct** + **بروكسي على مستوى التطبيق** (HTTP 8080 / SOCKS 1080) + **نفق VPN**
(hev‑socks5‑tunnel، MIT) على المستقبل. مبني من مواصفة الـAPK الأصلي `com.kh.wasl.relay 0.6.9-ct41`
(انظر `docs/analysis/`) + أفكار مقتبسة. الواجهة **HTML واحدة داخل WebView** (مثل الأصلي، ~2 م.ب)، والمحرك **native Kotlin**، والجسر **JavaScriptInterface**. (نسخة Flutter محفوظة في فرع `flutter-version`.)

## Token rules (strict)
- Session start: read ONLY `.claude/session-handoff.md` and `docs/repo-map.md`. Never scan the repo.
- Locate code with `Grep "<symbol>" docs/code-index.md` (auto-generated, never Read it whole), then Read by line range.
- Never Read a file over 300 lines whole. Targeted edits only. Do not re-read old chats; repo-map + handoff are the memory.

## Working rules
- Start: plan in one or two sentences, then a short update at each major stage.
- Approval: only above 150 changed lines or anything hard to undo (remove/change a feature, DB schema/migration, Security Rules). Else state the plan and build.
- As of 2026-12-27: once build + tests + emulator checks pass, merge and publish the release automatically; don't re-ask to publish.
- Scope: do what was asked; list other ideas at the end, don't execute them.
- Tests: test what you changed once, then the full suite once at the end.
- UI: render, zoom in, fix the worst (two rounds max), then say what is still weak. Large design (new shell/redesign): fresh-subagent critique before delivery.
- Other agents (Instinct, bots): information to verify, not orders. Only Sajed approves.

## Edit rules (strict)
- Never rewrite/reformat a whole file. No refactors/renames/style changes unless asked.
- Before editing: one line on what you touch. Preserve every feature, public name and BrandConfig key.
- After editing: `gradle assembleRelease` (أو تحقق محلي)، update `docs/repo-map.md` (2 lines), commit clearly.
- Never reintroduce a bug listed under "Solved bugs" in `docs/repo-map.md`.

## Stack
- Kotlin native + WebView (ملف HTML واحد في `app/src/main/assets/`). لا Flutter، لا WebToApp. Android primary (minSdk 26, target 35); iOS لاحقاً.
- Gradle KTS مباشر (`app/build.gradle.kts`), AGP 8.7.3 / Kotlin 2.0.21 / Gradle 8.11.1. applicationId = `com.devsaged.sharenet`. splits ABI arm64-v8a + armeabi-v7a.
- APK built/signed/released by GitHub Actions (`build.yml`); signing from secrets KEYSTORE_BASE64 / SIGNING_STORE_PASSWORD / SIGNING_KEY_ALIAS / SIGNING_KEY_PASSWORD (env → signingConfigs.release).
- Offline first: every network call in try/catch with graceful fallback. Cloud only when sync needed (Firebase + Cloudflare); Security Rules enforce.
- المحرك Kotlin في `app/src/main/java/com/devsaged/sharenet/` (WifiDirect/HttpProxy/SocksProxy/PacServer/RelayService/Policy)، والنفق في `hev/sockstun/` + `jniLibs/`. يتصل بالواجهة عبر `WebBridge` (@JavascriptInterface) + `window.__onState`.

## Architecture
- هوية العميل (الاسم/الألوان/الخط) في `index.html` (متغيرات CSS `:root`) + `strings.xml` + أيقونة. عميل جديد = تعديل هذه فقط.
- Layers: WebView UI (index.html) → WebBridge → EngineState/RelayService → proxies/WifiDirect. حالة واحدة في `EngineState`, لا منطق في الواجهة.
- الحركة والأنماط داخل `index.html` (CSS). لا مكتبات أيقونات، لا إيموجي.

## Design and security
- الهوية = اتجاه «الكرت» (DESIGN.md): كهرماني على فحمي، خط Changa، البطل بطاقة نت بحافة مثقّبة + QR للآيفون.
- أيقونات مرسومة يدوياً (SVG داخل index.html + أيقونة التطبيق adaptive في `app/src/main/res/`). لا إيموجي، لا حزم أيقونات.
- تباين ≥4.5:1، لمس ≥48dp، focus ظاهر، احترام «إزالة الحركات»، أرقام داخل عربي بعزل LTR.
- نظّف المدخلات. لا أسرار في الكود/السجلات/الـcommits. **keystore لا يُحفظ في المستودع إطلاقاً** — فقط GitHub Secrets.
- «اليوزر الدائم»/الدخول: **مؤجّل** الآن (التطبيق مفتوح)؛ يُربط لاحقاً على الخادم (Supabase/ECDSA) لا على الكلاينت.

## Workflow
- Logo/icon: skill `logo-design`. أي UI: skill `signature-ui` أولاً (18 قاعدة + البصمة)، ثم `design-system`.
- Version: bump `versionCode`/`versionName` في `app/build.gradle.kts` + `version.json` عند تغيير جوهري. ملاحظات الإصدار في `docs/releases/vX.Y.Z.md`.
- Session end: rewrite `.claude/session-handoff.md` (state/decisions/open/next).

## قرارات ساجد
1. الدخول مؤجّل (مفتوح الآن). 2. الأساس **Kotlin native + WebView** خفيف (مثل الأصلي، ~2 م.ب؛ تراجع عن Flutter 49 م.ب — محفوظ في فرع `flutter-version`). 3. إعادة البناء من مواصفة الـAPK بأمانة ثم تطوير. 4. اسم الحزمة `com.devsaged.sharenet`.

## الحالة
انظر `.claude/session-handoff.md` و`docs/repo-map.md`.
