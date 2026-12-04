<div align="center">

<img src="docs/icon.png" width="112" alt="تهيئة USB">

# تهيئة USB · USB Format

تطبيق أندرويد لتهيئة فلاشات USB (OTG) من غير روت. بيكتب بنية FAT16 وFAT32 وexFAT على القطاعات مباشرة عبر أوامر SCSI، بجدول MBR أو GPT، وكمان مسح آمن واختبار سرعة.

*An Android app that formats USB flash drives over OTG without root. It writes FAT16, FAT32 and exFAT structures straight to the sectors over SCSI commands, with an MBR or GPT, plus a secure wipe and a speed test.*

![release](https://img.shields.io/github/v/release/Abdelrahman1144/usb-format?style=for-the-badge&labelColor=4C1D95&color=7C3AED)
![downloads](https://img.shields.io/endpoint?url=https://raw.githubusercontent.com/Abdelrahman1144/usb-format/main/docs/downloads.json&style=for-the-badge&labelColor=4C1D95&color=7C3AED)
![platform Android](https://img.shields.io/badge/platform-Android-7C3AED?style=for-the-badge&labelColor=4C1D95&color=7C3AED&logo=android&logoColor=white)
![min Android 6.0+](https://img.shields.io/badge/min%20Android-6.0%2B-6D28D9?style=for-the-badge&labelColor=4C1D95&color=6D28D9)
![no permissions](https://img.shields.io/badge/no%20permissions-8B5CF6?style=for-the-badge&labelColor=4C1D95&color=8B5CF6)
![license All Rights Reserved](https://img.shields.io/badge/license-All%20Rights%20Reserved-6D28D9?style=for-the-badge&labelColor=4C1D95&color=6D28D9)

[🎯 إيه هو البرنامج؟](#s1) · [✨ أهم المزايا](#s2) · [🗂️ الصيغ المدعومة](#s3) · [📥 التركيب من ملف APK](#s4) · [🔄 التحديث](#s5) · [🕘 سجل الإصدارات](#s6) · [📸 لقطات الشاشة](#s7) · [📥 التحميل](#s8) · [🧩 البناء من المصدر](#s12)

</div>


> ## ⚠️ Legal notice

> **All rights reserved.** Copyright © 2026 Abdelrahman A. Saeed. This repository and everything in it is the owner's property. Copying, republishing, modifying, redistributing or using any part of it, in whole or in part, is allowed **only** with the owner's personal permission, given by the owner's own mark. Any copy, fork, build or redistribution that does not carry the owner's mark is unauthorized use and is not permitted.
>
> **كل الحقوق محفوظة.** حقوق النشر © 2026 عبدالرحمن عبدالونيس سعيد. هذا المستودع وكل ما فيه ملك لصاحبه. النسخ أو إعادة النشر أو التعديل أو إعادة التوزيع أو استخدام أي جزء منه، كله أو بعضه، مسموح **فقط** بإذن شخصي من صاحب العمل، ويُوثَّق الإذن بعلامة الملكية الخاصة به. أي نسخة أو تفريعة أو بناء أو إعادة توزيع من غير علامة الملكية = استخدام غير مصرح به وغير مسموح.
>
> The owner's permission is the ownership marker `ABDO-OWN-usbformat-2026`, written in the source files listed below. A copy is authorized only if the owner has marked it with this marker. Removing, changing or forging the marker is not permitted.
>
> **إزاي الإذن بيتوثّق.** إذن صاحب العمل هو علامة الملكية `ABDO-OWN-usbformat-2026`، وهي مكتوبة في ملفات السورس المذكورة تحت. النسخة تعتبر مصرح بها فقط لو صاحب العمل حاطط عليها العلامة دي. إزالة العلامة أو تغييرها أو تزويرها غير مسموح.
>
> - `src/com/abdelrahman/usbformat/MainActivity.java`
> - `src/com/abdelrahman/usbformat/Formatter.java`
> - `src/com/abdelrahman/usbformat/Wiper.java`
> - `src/com/abdelrahman/usbformat/Bencher.java`
> - `src/com/abdelrahman/usbformat/UsbMassStorage.java`
> - `src/com/abdelrahman/usbformat/BlockDevice.java`
> - `src/com/abdelrahman/usbformat/LE.java`


<a id="s1"></a>

## 🎯 إيه هو البرنامج؟

بتوصل فلاشة USB بالهاتف بكابل OTG، والتطبيق يقرا بياناتها، وتختار نظام الملفات وحجم الكلاستر وجدول التقسيمات واسم الفوليوم، وتدوس FORMAT. التطبيق بيكتب البوت سكتور وجداول FAT والروت دايركتوري بنفسه على القطاعات، من غير أي أداة نظام ومن غير روت.

*Plug a USB drive in over an OTG cable, the app reads the drive, you pick the file system, cluster size, partition table and volume label, and press FORMAT. The app writes the boot sector, the FAT tables and the root directory itself, straight to the sectors, with no system tool and no root.*

أهم حاجة فيه: **مش بيطلب أي صلاحية أصلاً**، ولا حتى صلاحية إنترنت. اللي بيلمسه هو الفلاشة اللي بتوصلها بس.

*What matters most: it **asks for no permissions at all**, not even internet. The only thing it touches is the drive you plug in.*


<a id="s2"></a>

## ✨ أهم المزايا

| | الميزة | التفاصيل |
|---|---|---|
| 💾 | تهيئة على مستوى القطاعات | البوت سكتور، جدول FAT ونسخته الاحتياطية، الروت دايركتوري، وكتابة مباشرة عبر SCSI (READ(10) / WRITE(10) / SYNCHRONIZE CACHE) |
| 🗂️ | FAT16 وFAT32 وexFAT | التلاتة مكتوبين من الصفر، وكل واحد بيتحسب بالظبط على سعة الفلاشة |
| 🧱 | MBR أو GPT | جدول تقسيمات كامل، قسم واحد بياخد الفلاشة كلها |
| 📏 | حجم الكلاستر | تلقائي حسب السعة (زي أدوات الكمبيوتر) أو اختيار يدوي |
| 🏷️ | اسم الفوليوم | اسم بيظهر في الويندوز والموبايل |
| 🧽 | مسح آمن | NIST 800-88، ISM-6، DoD 5220.22-M، Schneier، Gutmann، مع تحقق بالقراءة |
| ⚡ | اختبار سرعة | متسلسل / عشوائي / الاتنين، قراءة فقط أو قراءة وكتابة (بيكتب نفس البيانات اللي قراها) |
| 🛡️ | رفض واضح | بدل ما يعمل حاجة غلط: FAT16 أكبر من 4 جيجا، FAT32 أصغر من اللازم، MBR أكبر من 2 تيرا |
| 🚫 | بدون صلاحيات | مفيش صلاحية إنترنت ولا أي صلاحية تانية، ولا إعلانات ولا تحليلات |


<a id="s3"></a>

## 🗂️ الصيغ المدعومة

| النوع | المدعوم | ملاحظة |
|---|---|---|
| أنظمة الملفات | FAT16، FAT32، exFAT | مفيش NTFS ولا ext2/3/4 (محتاجين مكتبات GPL أو روت) |
| جدول التقسيمات | MBR، GPT | MBR لحد 2 تيرا، GPT فوق كده |
| المسح الآمن | NIST 800-88، ISM-6، DoD 5220.22-M، Schneier، Gutmann | تحقق: بدون / عينة / كامل |
| اختبار السرعة | متسلسل، عشوائي، الاتنين | قراءة فقط، أو قراءة وكتابة |
| الأجهزة | فلاشات USB Mass Storage | class 8 / subclass 6 / protocol 80 |


<a id="s4"></a>

## 📥 التركيب من ملف APK / Install from the APK

1. افتح [صفحة الإصدارات](https://github.com/Abdelrahman1144/usb-format/releases/latest) ونزّل ملف الـ APK. / Open the [releases page](https://github.com/Abdelrahman1144/usb-format/releases/latest) and download the APK.
2. افتح الملف على الهاتف. لو أندرويد طلب السماح بالتثبيت من مصدر غير معروف، فعّله. / Open the file on the phone. If Android asks, allow installing from this source.
3. وصّل الفلاشة بكابل OTG، والتطبيق هيطلب إذن الوصول ليها، ووافق. / Plug the drive in over an OTG cable; the app asks for access to it, allow it.

<a id="s5"></a>

## 🔄 التحديث / Updates

التطبيق مش بيقرأ أي حاجة من سيرفر، فالتحديث بييجي بملف APK جديد من [صفحة الإصدارات](https://github.com/Abdelrahman1144/usb-format/releases). ثبّت النسخة الجديدة فوق القديمة بنفس مفتاح التوقيع. / The app reads nothing from a server, so updates arrive as a new APK on the [Releases page](https://github.com/Abdelrahman1144/usb-format/releases). Install it over the old version with the same signing key.

<a id="s6"></a>

## 🕘 سجل الإصدارات / Version history

| الإصدار | versionCode | اللي اتغير |
|---|---|---|
| `v1.1` | 2 | شاشة مسح آمن بخمس طرق مع تحقق، شاشة اختبار سرعة، شاشة مساعدة، شاشة توصيل OTG، وقائمة (⋮). |
| `v1.0` | 1 | أول نسخة: تهيئة FAT16 / FAT32 / exFAT على مستوى القطاعات، MBR أو GPT، حجم كلاستر، اسم فوليوم، مع تقدم وإلغاء. |

التفاصيل الكاملة في [CHANGELOG.md](CHANGELOG.md). / Full details in [CHANGELOG.md](CHANGELOG.md).


<a id="s7"></a>

## 📸 لقطات الشاشة / Screenshots

<div align="center">

<img src="docs/screens/01-main.png" width="190" alt="الشاشة الرئيسية">
<img src="docs/screens/05-wipe.png" width="190" alt="المسح الآمن">
<img src="docs/screens/06-bench.png" width="190" alt="اختبار السرعة">
<img src="docs/screens/04-otg.png" width="190" alt="توصيل OTG">
<img src="docs/screens/02-help.png" width="190" alt="المساعدة">

</div>


<a id="s8"></a>

## 📥 التحميل / Download

**[⬇️ أحدث إصدار · Latest release](https://github.com/Abdelrahman1144/usb-format/releases/latest)**

الخصوصية مكتوبة بالتفصيل في [PRIVACY.md](PRIVACY.md). / Privacy is written out in [PRIVACY.md](PRIVACY.md).

<a id="s9"></a>

## ✨ المزايا الكاملة بالعربية

- كشف الفلاشة أول ما تتوصل بالـ OTG، وطلب إذن الوصول ليها.
- قراءة بيانات الجهاز: الاسم، السعة، حجم القطاع، عدد القطاعات (INQUIRY + READ CAPACITY).
- تهيئة FAT16 وFAT32 وexFAT مكتوبة من الصفر: بوت سكتور، جدول FAT ونسخة احتياطية، الروت دايركتوري (وexFAT كمان bitmap وجدول up-case وشيك سام).
- جدول تقسيمات MBR أو GPT، بقسم واحد بياخد الفلاشة كلها.
- حجم كلاستر تلقائي حسب السعة، أو اختيار يدوي من القايمة.
- اسم فوليوم بيتكتب في البوت سكتور.
- تأكيد قبل التنفيذ (بكلمة عربية)، شريط تقدم باسم المرحلة، وزر إلغاء.
- رفض واضح قبل ما يبدأ لو الإعدادات مستحيلة على السعة دي.
- مسح آمن بخمس طرق: NIST 800-88 (تمريرة أصفار)، ISM-6 (تمريرتين عشوائي)، DoD 5220.22-M (3 تمريرات)، Schneier (7 تمريرات)، Gutmann (35 تمريرة). تحقق بالقراءة: بدون، عينة، أو كامل. ISM وDoD بيتحققوا كامل دايماً.
- اختبار سرعة: متسلسل، عشوائي، أو الاتنين، قراءة فقط أو قراءة وكتابة. وضع القراءة والكتابة بيقرا البلوك وبيكتب نفس البايتات في نفس المكان، فمحتوى الفلاشة بيفضل زي ما هو.
- شاشة مساعدة بتشرح كل خيار وكل طريقة مسح، وشاشة توصيل OTG بخطوات حسب الشركة (منها مسار OPPO) وزرار يفتح إعدادات USB.
- بدون أي صلاحيات، بدون إنترنت، بدون إعلانات، بدون تحليلات.

<a id="s10"></a>

## ✨ Full features in English

- Detects the USB drive as soon as it is plugged in over OTG, and asks for access to it.
- Reads the drive's identity, capacity, sector size and sector count (INQUIRY + READ CAPACITY).
- FAT16, FAT32 and exFAT written from scratch: boot sector, both FAT tables, root directory (plus the exFAT allocation bitmap, up-case table and checksum).
- MBR or GPT partition table, with a single partition covering the whole drive.
- Automatic cluster size for the drive's capacity, or a manual choice from the list.
- Volume label written into the boot sector.
- A confirmation step before anything is written, a progress bar with the current stage, and cancel.
- Clear refusals before starting when the settings cannot work on that capacity.
- Secure wipe with five methods: NIST 800-88 (one zero pass), ISM-6 (two random passes), DoD 5220.22-M (3 passes), Schneier (7 passes), Gutmann (35 passes). Read-back verification: none, sampled or full. ISM and DoD always verify fully.
- Speed test: sequential, random or both, read-only or read-write. Read-write mode writes back the exact bytes it just read to the same place, so the drive's contents stay as they were.
- Help screen explaining every option and every wipe method, and an OTG screen with per-brand steps (including the OPPO path) and a button that opens the USB settings.
- No permissions at all, no internet, no ads, no analytics.

<a id="s11"></a>

## 🔒 التوافق والخصوصية / Compatibility and privacy

| | English | العربية |
|---|---|---|
| 📱 | Android 6.0 (API 23) and newer. | أندرويد 6.0 (API 23) فأحدث. |
| 🚫 | The app asks for no permissions at all, so it cannot connect to the internet. | التطبيق مش بيطلب أي صلاحيات أصلاً، فمش قادر يتصل بالإنترنت. |
| 🔌 | Needs a real USB Mass Storage drive (class 8, subclass 6, protocol 80). Card readers and UASP drives are not supported. | محتاج فلاشة USB Mass Storage حقيقية (class 8، subclass 6، protocol 80). قارئات الكروت والأقراص اللي بتشتغل بـ UASP مش مدعومة. |
| ⚠️ | Not tested on a real flash drive yet. The formatter, wipe and speed test are covered by tests that run against a virtual disk image. | لسه ما اتجربش على فلاشة حقيقية. الاختبارات بتشتغل على صورة قرص وهمية، وهي اللي بتتحقق من بنية FAT وexFAT و MBR و GPT. |
| 🧾 | Original code written from scratch, no third-party libraries. | الكود أصلي ومكتوب من الصفر، وبدون أي مكتبات خارجية. |
| ⚠️ | A secure wipe shortens the life of a flash drive, and cannot guarantee every cell is erased because the drive remaps writes across cells (wear levelling). | المسح الآمن بيقلل عمر الفلاشة، ومش بيضمن مسح كل خلية لأن الفلاشة بتوزع الكتابة على خلايا مختلفة (wear levelling). |


<a id="s12"></a>

## 🧩 البناء من المصدر / Build from source

- الكود في `src/com/abdelrahman/usbformat/`، والموارد في `res/`. / Code in `src/com/abdelrahman/usbformat/`, resources in `res/`.
- الواجهة كلها مكتوبة بالكود (RTL عربي، ثيم غامق)، بدون مكتبات خارجية. / The whole interface is built in code (Arabic RTL, dark theme), with no third-party libraries.
- محتاج Android SDK build-tools 34 و JDK 17:

```sh
sh build.sh 2     # يطلع build/USBFormat-v2-unsigned.apk
```

- الاختبارات بتشتغل على صورة قرص وهمية، وبتتحقق من بنية FAT/exFAT/MBR/GPT ببارسر مستقل:

```sh
javac -encoding UTF-8 -d /tmp/t src/com/abdelrahman/usbformat/Formatter.java src/com/abdelrahman/usbformat/Wiper.java src/com/abdelrahman/usbformat/Bencher.java src/com/abdelrahman/usbformat/BlockDevice.java src/com/abdelrahman/usbformat/LE.java test/*.java
java -cp /tmp/t TestFormat       # 10 حالات تهيئة + حالات الرفض
java -cp /tmp/t TestWipeBench    # 12 اختبار مسح وسرعة
```

مفتاح التوقيع مش منشور. أي حد يبني التطبيق بنفسه بيوقّعه بمفتاحه، فمش هيتحدّث فوق النسخة الرسمية. / The signing key is not published, so a self-built copy will not update over the official build.

<a id="s13"></a>

## 👨‍💻 المطور / Developer

**عبدالرحمن عبدالونيس** — [@Abdelrahman1144](https://github.com/Abdelrahman1144)

تطبيقات أندرويد عربية، مجانية وبدون إعلانات. / Arabic-first Android apps. Free, no ads.

**صدقة جارية على والداي، الله يعطيهم الصحة والعافية.**

© جميع الحقوق محفوظة. / All rights reserved.
