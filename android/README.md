# رادار خبر برای اندروید

- شناسه بسته: `ir.radarkhabar.app`
- وب‌سایت: https://mo30manam-bit.github.io/radar-khabar-2026/
- ساخت APK آزمایشی: از GitHub Actions، گردش‌کار **Build Radar Khabar Android APK** را اجرا کنید.

## اعلان خبر فوری (Firebase Cloud Messaging)

اپ برای عضویت در موضوع `breaking-news` آماده است. برای فعال شدن دریافت اعلان‌ها:

1. در Firebase Console پروژه `radar-khabar` یک Android app با package name دقیق `ir.radarkhabar.app` ثبت کنید.
2. فایل `google-services.json` همان اپ را دریافت کنید.
3. محتوای فایل را به Base64 تبدیل کنید و در GitHub repository secrets با نام `FIREBASE_ANDROID_GOOGLE_SERVICES_JSON_BASE64` ذخیره کنید.
4. گردش‌کار APK را دوباره اجرا کنید.

نکته: این کار دریافت اعلان را در اپ آماده می‌کند. برای ارسال خودکار خبرهای فوری از سمت سرور نیز باید اعتبارنامه امن FCM در سرویس سمت سرور تنظیم و منطق تشخیص خبر فوری به آن متصل شود؛ هیچ کلید خصوصی نباید در مخزن عمومی قرار گیرد.
