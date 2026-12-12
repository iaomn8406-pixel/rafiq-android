# التوقيع (Signing)

الـAPK بيتوقّع بمفتاح الإصدار **من أسرار الريبو** — مفيش أي مفتاح ولا كلمة سر في الكود ولا في الريبو.

## الأسرار المطلوبة
في GitHub: **Settings ← Secrets and variables ← Actions ← Repository secrets**

| الاسم | إيه هو |
|---|---|
| `KEYSTORE_BASE64` | ملف الـkeystore (JKS) مشفّر بـbase64 في سطر واحد |
| `KEYSTORE_PASSWORD` | كلمة سر الـkeystore |
| `KEY_ALIAS` | اسم المفتاح جوه الـkeystore (عندنا `rafiq`) |
| `KEY_PASSWORD` | كلمة سر المفتاح (لو مختلفة عن كلمة سر الـkeystore) |

## الـworkflow بيعمل إيه
`.github/workflows/build-apk.yml`:
1. بيفكّ `KEYSTORE_BASE64` لملف مؤقت على الـrunner (`$RUNNER_TEMP/signing/rafiq.jks`).
2. بيبني بـ`build-apk.sh` وهو بيوقّع بـ`apksigner` بالمفتاح ده.
3. بيتأكد إن بصمة SHA-256 للشهادة مطابقة لمفتاح الإصدار:
   `6dae15d2fb128e3a92c58dbb0b4d0f45039d4571277d8363dd21b19f844e9a7e`
   ولو مش مطابقة الـrun بيفشل.
4. بيرفع الـAPK الموقّع كـartifact اسمه `rafiq-apk`.

## لو المفتاح اتغيّر
أي مفتاح جديد لازم يتحط في الأسرار الأربعة، وتتحدّث البصمة المتوقعة في الـworkflow — وإلا التحديثات القديمة مش هتتثبت فوق بعضها.

## ملاحظات
- المفتاح والكلمات السر مش موجودين في أي ملف في الريبو، ولا في أي commit.
- الـworkflow بيفشل لو الأسرار ناقصة (مش بيطلع APK غير موقّع بالغلط).
